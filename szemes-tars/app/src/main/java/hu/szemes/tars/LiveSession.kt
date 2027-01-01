package hu.szemes.tars

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.SystemClock
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.ByteString
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Egy élő (Gemini Live) beszélgetés Android-bekötése: WebSocket-kapcsolat
 * okhttp-val, mikrofon (AudioRecord) és lejátszás (AudioTrack). A döntési
 * logika a live/ mappa tiszta függvényeiben él (LiveGate, LiveProtocol,
 * LiveTurns, LiveEndRules, LiveFallback, LiveCooldown, LiveIdle, LiveMic,
 * LiveNight, LiveStop); ez az osztály csak a hardvert és a szálakat köti
 * össze. A kulcs a WebSocket fejlécében utazik, sosem az URL-ben és sosem
 * a naplóban; a naplóba csak állapot, zárókód, időtartam, körszám és
 * tokenszám kerül (LiveLog).
 *
 * Szálak: a szerverüzenetek az okhttp szálain érkeznek, a mikrofon- és a
 * lejátszóhurok az osztály saját IO-hatókörében fut. A lezárás (finish)
 * egyszeri és minden szálról hívható.
 */
class LiveSession(
    context: Context,
    private val apiKey: String,
    private val model: String,
    private val voice: String,
    private val systemPrompt: String,
    private val seedHistory: Boolean,
    private val historyTurns: List<Message>,
    private val interruptible: Boolean,
    private val isNightNow: () -> Boolean,
    private val listener: Listener,
) {

    /** A ViewModel felé menő jelzések; a beszélő és a generáció a hívónál rögzül. */
    interface Listener {
        /** A setup kész: a beszélgetés él. */
        fun onConnected()

        /** A társ hangja szól-e éppen (az arc LISTENING/SPEAKING állapota). */
        fun onSpeakingChanged(speaking: Boolean)

        /** A társ válaszának addig beérkezett átirata (a felirat, ha a szöveges kijelzés be van kapcsolva). */
        fun onModelText(text: String)

        /** Egy lezárt körpár (felhasználó, társ): előzménybe és könyvelésbe való. */
        fun onTurnDone(user: String, model: String)

        /**
         * Az ülés véget ért, pontosan egyszer hívódik. A pendingUser a még
         * meg nem válaszolt mondat (hibás lezárulásnál a lánc kapja);
         * felhasználói kilépésnél mindig null.
         */
        fun onEnded(end: LiveEnd, pendingUser: String?, turns: Int, durationMs: Long)
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Él-e az ülés (a foglaltság-jelzésekhez). */
    @Volatile
    var isActive: Boolean = false
        private set

    private val ended = AtomicBoolean(false)
    private val setupDone = AtomicBoolean(false)
    private val goAway = AtomicBoolean(false)
    private val responseInFlight = AtomicBoolean(false)
    private val micHushed = AtomicBoolean(false)

    private var client: OkHttpClient? = null
    private var socket: WebSocket? = null
    private var micJob: Job? = null
    private var playJob: Job? = null
    private var tickerJob: Job? = null

    @Volatile
    private var recordRef: AudioRecord? = null

    @Volatile
    private var trackRef: AudioTrack? = null

    /**
     * A lejátszási számláló közös zárja: az írás könyvelése, az ürítés
     * és az olvasás ez alatt fut, különben a félbeszakítás ürítése és
     * egy egyidejű írás számlálása egymásba csúszna (PR #64 javítókör,
     * Claude 4. pontja). A zár alatt csak rövid, nem blokkoló művelet
     * futhat: a blokkoló write tele puffernél hosszan fogná a zárat,
     * és a mikrofonhurok (20 ms-onként olvas beszédállapotot) meg az
     * ürítés is erre várna — a közbeszólás eleje elveszne (PR #64
     * 2. javítókör, Claude 2. blokkolója).
     */
    private val playLock = Any()

    /** A lejátszónak ténylegesen beírt képkockák számlálója (a döntés a LivePlayCounteré). */
    private val playCounter = LivePlayCounter()

    /** Egy sorba került hangdarab az ürítési sorszámával: ürítés után a régi sorszámú darab eldobandó. */
    private class PlayChunk(val bytes: ByteArray, val generation: Long)

    private val audioChannel = Channel<PlayChunk>(Channel.UNLIMITED)

    private val turnsLock = Any()
    private val turns = LiveTurns()
    private val modelTextBuf = StringBuilder()
    private var turnCount = 0

    @Volatile
    private var startedAtElapsed = 0L

    @Volatile
    private var lastUserActivityElapsed = 0L

    private var nightSinceElapsed = 0L
    private var lastSpeakingSent = false

    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        // Hangfókusz elvesztése (pl. bejövő hívás): a Live kilép.
        if (change == AudioManager.AUDIOFOCUS_LOSS ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            finish(LiveEnd.USER, -1, "hangfókusz elveszett ($change)")
        }
    }

    /** Kapcsolódás indítása: hangfókusz, majd WebSocket. */
    fun start() {
        if (isActive) return
        isActive = true
        startedAtElapsed = SystemClock.elapsedRealtime()
        lastUserActivityElapsed = startedAtElapsed
        if (requestFocus()) {
            connect()
        } else {
            // Egyetlen rövid újrapróbálás: az imént leállított felismerő
            // vagy egy másik alkalmazás átmenetileg még tarthatja a
            // fókuszt; ha másodszorra sem kapjuk meg, a zárás oka a
            // naplóban is elkülönül a többi USER-zárástól.
            scope.launch {
                delay(FOCUS_RETRY_MS)
                if (ended.get()) return@launch
                if (requestFocus()) {
                    connect()
                } else if (audioManager?.mode == AudioManager.MODE_NORMAL) {
                    // Második elutasításnál is indulás fókusz nélkül, ha
                    // nincs folyamatban hívás (Claude javaslata, Zsolt
                    // jóváhagyásával): a lánc sem kér hangfókuszt, és az
                    // elutasítás oka így nem öli meg az ülést. Az ág a
                    // naplóban elkülönül, hogy a telefonos próba lássa.
                    DiagLog.add("élő mód fókusz nélkül indul")
                    connect()
                } else {
                    finish(LiveEnd.USER, -1, "hangfókusz elutasítva")
                }
            }
        }
        tickerJob = scope.launch { ticker() }
    }

    /** A WebSocket felépítése megadott hangfókusszal. */
    private fun connect() {
        val httpClient = OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
        client = httpClient
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("x-goog-api-key", apiKey)
            .build()
        socket = httpClient.newWebSocket(request, SocketListener())
        // Setup-időtúllépés: 6 mp alatt nincs setupComplete → a lánc veszi át.
        scope.launch {
            delay(SETUP_TIMEOUT_MS)
            if (!setupDone.get()) finish(LiveEnd.SETUP_TIMEOUT, -1, "setup időtúllépés")
        }
        // Ha a felépítés közben zárás érkezett (pl. a fókusz-újrapróbálás
        // várakozása alatt), a finish() takarítása már lefutott: az
        // újonnan létrejött kapcsolatot is bontani kell, különben
        // gazdátlanul marad és fogja a fókuszt (PR #65 javítókör,
        // Claude 1. pontja).
        if (ended.get()) teardown()
    }

    /** Felhasználói vagy rendszerkilépés kívülről (gomb, beszélőváltás, háttér, beállítások). */
    fun close(source: String = "külső zárás") {
        finish(LiveEnd.USER, -1, source)
    }

    /**
     * A félkész kör lezárása az előzménybe (háttérbe lépés előtt, a
     * specifikáció sorrendje szerint: félkész kör → összefoglaló → bontás).
     */
    fun flushTurn() {
        if (ended.get() || !setupDone.get()) return
        deliver(synchronized(turnsLock) { turns.onTurnComplete() })
    }

    private fun requestFocus(): Boolean {
        val am = appContext.getSystemService(AudioManager::class.java) ?: return false
        audioManager = am
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        focusRequest = req
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        val req = focusRequest ?: return
        try {
            audioManager?.abandonAudioFocusRequest(req)
        } catch (_: Exception) {
        }
        focusRequest = null
    }

    private inner class SocketListener : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send(
                LiveProtocol.setup(model, voice, systemPrompt, seedHistory),
            )
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            handleMessage(webSocket, text)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            // A szerver válaszai bináris keretben jönnek (a valódi
            // végponton mérve): az okhttp ezt külön metódusnak adja át.
            // A csak szöveges onMessage-szel minden válasz elveszett, és
            // minden indítás setup-időtúllépéssel halt volna el (PR #64
            // javítókör, Claude 1. pontja). A feldolgozás közös.
            handleMessage(webSocket, bytes.utf8())
        }

        private fun handleMessage(webSocket: WebSocket, raw: String) {
            // Lezárt ülésen érkező üzenet már nem indíthat semmit
            // (PR #65 javítókör, Claude 1. pontja).
            if (ended.get()) return
            for (event in LiveProtocol.parse(raw)) {
                when (event) {
                    LiveEvent.SetupComplete -> {
                        setupDone.set(true)
                        if (seedHistory && historyTurns.isNotEmpty()) {
                            webSocket.send(LiveProtocol.history(historyTurns))
                        }
                        startPlayback()
                        startMic()
                        listener.onConnected()
                    }
                    is LiveEvent.Usage ->
                        DiagLog.add(LiveLog.turnTokens(turnCount + 1, event.promptTokens))
                    is LiveEvent.UserText -> {
                        lastUserActivityElapsed = SystemClock.elapsedRealtime()
                        synchronized(turnsLock) { turns.onUserText(event.text) }
                    }
                    is LiveEvent.ModelText -> {
                        responseInFlight.set(true)
                        val accumulated = synchronized(turnsLock) {
                            turns.onModelText(event.text)
                            modelTextBuf.append(event.text).toString()
                        }
                        listener.onModelText(accumulated)
                    }
                    is LiveEvent.ModelAudio -> {
                        responseInFlight.set(true)
                        synchronized(turnsLock) { turns.onModelAudio() }
                        val bytes = try {
                            Base64.decode(event.base64Pcm, Base64.DEFAULT)
                        } catch (_: Exception) {
                            null
                        }
                        if (bytes != null && bytes.isNotEmpty()) {
                            // A darab a sorba kerüléskor érvényes ürítési
                            // sorszámot kapja: egy közbeni félbeszakítás
                            // után az író már nem írja be (LivePlayCounter).
                            val generation = synchronized(playLock) { playCounter.generation() }
                            audioChannel.trySend(PlayChunk(bytes, generation))
                        }
                    }
                    LiveEvent.Interrupted -> {
                        flushPlayback()
                        deliver(synchronized(turnsLock) { turns.onInterrupted() })
                    }
                    is LiveEvent.TurnComplete -> {
                        if (event.finished) {
                            // Csak átadás: goAway esetén sem zárunk itt —
                            // a hang nagy része még lejátszásra várhat, a
                            // zárás az őr dolga (Claude 5. pontja).
                            deliver(synchronized(turnsLock) { turns.onTurnComplete() })
                        }
                    }
                    LiveEvent.GoAway -> {
                        // Csak jelzés: a zárást az őr végzi, amikor a
                        // válasz kész és a hangja is lement — az azonnali
                        // zárás az utolsó választ vágná le (Claude
                        // 5. pontja).
                        goAway.set(true)
                    }
                }
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            val safeReason = LiveLog.redact(reason, apiKey)
            finish(LiveEndRules.classify(code, safeReason, timedOut = false), code, "szerveroldali zárás")
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            // Válasz nélkül hálózati hiba (1006); HTTP-válasznál a státuszkód
            // hordozza a hitelesítési/beállítási hibát is (401/403/404).
            val code = response?.code ?: 1006
            val safeReason = LiveLog.redact(response?.message ?: t.message ?: "", apiKey)
            finish(LiveEndRules.classify(code, safeReason, timedOut = false), code, "hálózati hiba")
        }
    }

    /**
     * Egy körpár átadása a hívónak. A leállító szó nem kerül előzménybe:
     * az ülés felhasználói kilépéssel zárul helyette.
     */
    private fun deliver(pair: Pair<String, String>?) {
        if (pair == null) return
        responseInFlight.set(false)
        synchronized(turnsLock) { modelTextBuf.setLength(0) }
        if (LiveStop.isStop(pair.first)) {
            finish(LiveEnd.USER, -1, "leállító szó")
            return
        }
        turnCount++
        listener.onTurnDone(pair.first, pair.second)
    }

    /** Mikrofon: 16 kHz PCM, 20 ms-os csomagok; lejátszás közben a LiveMic döntése szerint csend is mehet. */
    private fun startMic() {
        micJob = scope.launch {
            var record: AudioRecord? = null
            var aec: AcousticEchoCanceler? = null
            try {
                // Az engedélyt a kapu (LiveGate) már ellenőrizte — a
                // munkamenet csak megadott engedéllyel indul —, de a
                // hívási ponton is kifejezett őr kell (lint:
                // MissingPermission); ha az engedélyt közben
                // visszavonták, a lezárás ugyanaz, mintha a létrehozás
                // SecurityExceptiont dobott volna.
                if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    finish(LiveEnd.SERVER, -1, "mikrofonengedély hiányzik")
                    return@launch
                }
                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE_IN, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                )
                val rec = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE_IN,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf, CHUNK_BYTES * 4),
                )
                record = rec
                recordRef = rec
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    finish(LiveEnd.SERVER, -1, "mikrofon nem indult")
                    return@launch
                }
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
                }
                rec.startRecording()
                val buffer = ByteArray(CHUNK_BYTES)
                val silence = ByteArray(CHUNK_BYTES)
                while (!ended.get()) {
                    val read = rec.read(buffer, 0, buffer.size)
                    if (read <= 0) continue
                    val sendReal = LiveMic.send(isSpeakingNow(), interruptible) && !micHushed.get()
                    val chunk = if (sendReal) buffer.copyOf(read) else silence.copyOf(read)
                    socket?.send(LiveProtocol.audio(Base64.encodeToString(chunk, Base64.NO_WRAP)))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                // Az engedélyt az ellenőrzés és a hívás között vonták
                // vissza: ugyanaz a lezárás, mint más munkamenet-hibánál.
                if (!ended.get()) finish(LiveEnd.SERVER, -1, "mikrofonhiba")
            } catch (e: Exception) {
                if (!ended.get()) finish(LiveEnd.SERVER, -1, "mikrofonhiba")
            } finally {
                try {
                    record?.stop()
                } catch (_: Exception) {
                }
                record?.release()
                aec?.release()
                if (recordRef === record) recordRef = null
            }
        }
    }

    /** Lejátszás: 24 kHz PCM folyam (MODE_STREAM); a writer a csatornából ír a trackbe. */
    private fun startPlayback() {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE_OUT, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE_OUT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minBuf * 2, 4096))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        trackRef = track
        track.play()
        playJob = scope.launch {
            try {
                for (chunk in audioChannel) {
                    var offset = 0
                    while (offset < chunk.bytes.size) {
                        // Ürítés után a régi sorszámú darab maradéka
                        // eldobódik: a folytatódó írás a számlálót a
                        // fejpozíció fölé tornázná (beragadó
                        // beszédállapot, Claude 2. blokkolója). Az
                        // érvényesség-ellenőrzés ezért ugyanabban a
                        // zárblokkban fut, mint maga az írás: a két
                        // külön zár közötti résbe csúszó ürítés sem
                        // enged át régi sorszámú írást (Claude
                        // 3. miniköri feltétele).
                        // Nem blokkoló írás rövid zár alatt, a
                        // könyveléssel együtt: tele puffernél a write
                        // azonnal 0-val tér vissza, a zár nem fogja a
                        // mikrofonhurkot és az ürítést (Claude
                        // 2. blokkolója). A könyvelés bájtból számol
                        // képkockát (LivePlayCounter.onWriteBytes) —
                        // bájtértéket képkockaként számolva a társ az
                        // első válasz után végig „beszélt” volna
                        // (Claude 1. blokkolója).
                        val written = synchronized(playLock) {
                            if (!playCounter.isCurrent(chunk.generation)) {
                                null
                            } else {
                                val w = track.write(
                                    chunk.bytes, offset, chunk.bytes.size - offset,
                                    AudioTrack.WRITE_NON_BLOCKING,
                                )
                                playCounter.onWriteBytes(w)
                                w
                            }
                        }
                        if (written == null || written < 0) break
                        if (written == 0) {
                            // A puffer tele: zár nélkül rövid várakozás,
                            // utána újabb próbálkozás a maradékkal.
                            delay(WRITE_RETRY_MS)
                        } else {
                            offset += written
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    /** Félbeszakítás: a lejátszás azonnal áll, a sorban álló hang eldobódik. */
    private fun flushPlayback() {
        while (audioChannel.tryReceive().isSuccess) {
            // a függő hangdarabok eldobása
        }
        val track = trackRef ?: return
        try {
            // Az ürítés és a számláló visszaállítása közös zár alatt:
            // egyidejű íráskönyvelés nem csúszhat közéjük, és a régi
            // darab az ürítés után nem számít bele (Claude 4. pontja).
            // Az éppen írás alatt lévő darabot a sorszámváltás állítja
            // meg: az író a maradékát már nem írja be (Claude
            // 2. blokkolója).
            synchronized(playLock) {
                track.pause()
                track.flush()
                playCounter.onFlush(track.playbackHeadPosition.toLong())
                track.play()
            }
        } catch (_: Exception) {
        }
    }

    private fun isSpeakingNow(): Boolean {
        val track = trackRef ?: return false
        return try {
            val head = track.playbackHeadPosition.toLong()
            synchronized(playLock) { playCounter.isSpeaking(head) }
        } catch (_: Exception) {
            false
        }
    }

    /** Negyed másodperces őr: beszédállapot-jelzés, tétlenség, éjszakai átadás, goAway. */
    private suspend fun ticker() {
        while (!ended.get()) {
            delay(TICK_MS)
            if (ended.get()) break
            val now = SystemClock.elapsedRealtime()
            val speaking = isSpeakingNow()
            if (speaking != lastSpeakingSent) {
                lastSpeakingSent = speaking
                listener.onSpeakingChanged(speaking)
            }
            // A tétlenségi határ beszéd közben nem jár le (Claude
            // ajánlott 10. pontja): a hosszú válasz alatti csend nem
            // felhasználói tétlenség.
            if (LiveIdle.shouldStop(lastUserActivityElapsed, now, speaking)) {
                finish(LiveEnd.USER, -1, "tétlenség")
                break
            }
            val night = isNightNow()
            if (night && nightSinceElapsed == 0L) nightSinceElapsed = now
            if (!night) nightSinceElapsed = 0L
            when (LiveNight.action(night, speaking, nightSinceElapsed, now)) {
                LiveNight.Action.FINISH_TURN -> micHushed.set(true)
                LiveNight.Action.HAND_OVER -> {
                    finish(LiveEnd.NIGHT, -1, "éjszakai átadás")
                    break
                }
                LiveNight.Action.CONTINUE -> {}
            }
            // A goAway zárása az őr dolga (LiveGoAway): csak ha a válasz
            // kész és a hangja is lement (Claude 5. pontja).
            if (LiveGoAway.shouldClose(goAway.get(), responseInFlight.get(), speaking)) {
                finish(LiveEnd.GO_AWAY, -1, "goAway jelzés")
                break
            }
        }
    }

    /**
     * Az ülés lezárása, pontosan egyszer: a félkész kör rendezése (a függő
     * mondat a láncé, a megkezdett válasz előzménybe kerül), a hardver
     * felszabadítása minden ágon, naplósor, és a hívó értesítése.
     */
    private fun finish(end: LiveEnd, code: Int, source: String) {
        if (!ended.compareAndSet(false, true)) return
        isActive = false
        val pending = synchronized(turnsLock) { turns.pendingUser() }
        if (pending == null) {
            val pair = synchronized(turnsLock) { turns.onTurnComplete() }
            if (pair != null && !LiveStop.isStop(pair.first)) {
                turnCount++
                listener.onTurnDone(pair.first, pair.second)
            }
        }
        teardown()
        val durationMs = SystemClock.elapsedRealtime() - startedAtElapsed
        DiagLog.add(LiveLog.endLine(end, code, turnCount, durationMs, source))
        listener.onEnded(end, if (end == LiveEnd.USER) null else pending, turnCount, durationMs)
    }

    private fun teardown() {
        tickerJob?.cancel()
        micJob?.cancel()
        playJob?.cancel()
        // A mikrofon felszabadítása a mikrofonhurok finally ága dolga (ott
        // az élő példány); itt csak leállítjuk, hogy az olvasás feloldódjon.
        try {
            recordRef?.stop()
        } catch (_: Exception) {
        }
        recordRef = null
        try {
            trackRef?.pause()
            trackRef?.flush()
            trackRef?.stop()
        } catch (_: Exception) {
        }
        trackRef?.release()
        trackRef = null
        try {
            socket?.close(1000, null)
        } catch (_: Exception) {
        }
        socket = null
        client?.dispatcher?.executorService?.shutdown()
        client?.connectionPool?.evictAll()
        client = null
        abandonFocus()
        scope.coroutineContext[Job]?.cancel()
    }

    companion object {
        private const val ENDPOINT =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        private const val SAMPLE_RATE_IN = 16_000
        private const val SAMPLE_RATE_OUT = 24_000

        /** 20 ms hang 16 kHz-en, 16 bites monóban: 640 bájt. */
        private const val CHUNK_BYTES = 640
        private const val SETUP_TIMEOUT_MS = 6_000L

        /** Fókuszelutasításnál az egyetlen újrapróbálás késleltetése. */
        private const val FOCUS_RETRY_MS = 350L
        private const val TICK_MS = 250L

        /** Tele lejátszási puffernél ennyi várakozás két nem blokkoló íráspróbálkozás között. */
        private const val WRITE_RETRY_MS = 10L
    }
}
