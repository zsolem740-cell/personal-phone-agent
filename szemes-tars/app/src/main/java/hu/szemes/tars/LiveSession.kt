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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
    private val responseInFlight = AtomicBoolean(false)
    private val micHushed = AtomicBoolean(false)

    private var client: OkHttpClient? = null

    /** Az aktuális kapcsolat (PR C): a váltás ezt cseréli, a régi kapcsolat visszahívásai ettől hatástalanok. */
    @Volatile
    private var current: Connection? = null

    /** A folytatási állapot (PR C): minden elérése a resumeLock alatt. */
    private val resume = LiveResume()
    private val resumeLock = Any()
    private var micJob: Job? = null
    private var playJob: Job? = null
    private var tickerJob: Job? = null

    @Volatile
    private var recordRef: AudioRecord? = null

    @Volatile
    private var trackRef: AudioTrack? = null

    /**
     * A hangút bekötése (hangút-javítás): a kommunikációs mód és a
     * kimenet az ülésé, nem a kapcsolaté — a kapcsolatváltás (PR C)
     * nem nyúl hozzá, a teardown állítja vissza.
     */
    @Volatile
    private var route: LiveAudioRoute? = null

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

    /** A lejátszás indítási tartaléka (a döntés a LiveJitteré); minden elérése a playLock alatt. */
    private val jitter = LiveJitter()

    /** A mikrofon utócsend-kapuja (a döntés a LiveMicGateé): a hang lecsengése alatt is csend megy. */
    private val micGate = LiveMicGate()

    /** Igaz, ha a lejátszót a kapu nyitásakor (újra) kell indítani: induláskor és ürítés után. */
    @Volatile
    private var trackNeedsStart = true

    /**
     * Az írási sor: a darabok a saját írási pozíciójukat hordozzák
     * (LiveWriteQueue), a beszédállapot és a tartalékmérés a sorban
     * álló bájtokból dolgozik. Minden elérése a playLock alatt.
     */
    private val writeQueue = LiveWriteQueue()

    /** A modell a kör tartalmát legenerálta (generationComplete): a kapu és a mérés ezt használja. */
    private val generationDone = AtomicBoolean(false)

    /**
     * A körök kijelzési sorszáma (a tokensoré és a hang-mérősoré közös):
     * saját számláló 1-től, a kör első tartalmi eseményénél lép — a régi
     * turnCount+1 képlet 2-től indult (a hangjavító kör, Claude 5. pontja).
     * A turnsLock védi.
     */
    private var displayTurn = 0

    // A hangos kör mérőszámai (a hangjavító kör mérősora, Claude
    // 1. pontja); a statsLock védi őket. A tartalék-mintavétel az író
    // dolga, a többi a szerverüzeneteké és a körzárásé.
    private val statsLock = Any()
    private var statHasAudio = false
    private var statInterruptions = 0
    private var statUnderrunStart = -1
    private var statLastChunkAtMs = -1L
    private var statLongestGapMs = 0L
    private var statMinReserveMs = Long.MAX_VALUE
    private var statFrozen = false
    private var statUnderrunFrozen = 0

    /** Egy sorba került hangdarab az ürítési sorszámával: ürítés után a régi sorszámú darab eldobandó. */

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

    /** Megkaptuk-e a hangfókuszt (a requestFocus állítja): fókusz nélküli ülésben a hívásfigyelésnek kell. */
    @Volatile
    private var focusHeld = false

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
        // A hangút belépése elsőként, a WebSocket előtt: a kommunikációs
        // mód már él, mire a lejátszó és a mikrofon létrejön
        // (hangút-javítás specifikáció, 2.1). Ha a módváltás nem
        // sikerül, az ülés nem áll le — a naplóból látszik.
        val am = audioManager
        if (am != null) {
            val r = LiveAudioRoute(appContext, am)
            route = r
            r.enter()
        }
        val httpClient = OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
        client = httpClient
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("x-goog-api-key", apiKey)
            .build()
        val conn = Connection(id = 1, resuming = false, startedAtMs = SystemClock.elapsedRealtime())
        current = conn
        conn.socket = httpClient.newWebSocket(request, SocketListener(conn, null))
        // Setup-időtúllépés: 6 mp alatt nincs setupComplete → a lánc
        // veszi át. A settled verseny dönt: ha a setupComplete nyert,
        // az időzítő hatástalan.
        scope.launch {
            delay(SETUP_TIMEOUT_MS)
            if (conn.settled.compareAndSet(false, true)) {
                finish(LiveEnd.SETUP_TIMEOUT, -1, "setup időtúllépés")
            }
        }
        // Ha a felépítés közben zárás érkezett (pl. a fókusz-újrapróbálás
        // várakozása alatt), a finish() takarítása már lefutott: az
        // újonnan létrejött kapcsolatot is bontani kell, különben
        // gazdátlanul marad és fogja a fókuszt (PR #65 javítókör,
        // Claude 1. pontja). A teardown a current-et már nullázhatta,
        // ezért a socket kifejezett cancel() is kell (PR #71
        // javítókör, Claude 3. pontja).
        if (ended.get()) {
            try {
                conn.socket?.cancel()
            } catch (_: Exception) {
            }
            teardown()
        }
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
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        focusRequest = req
        val granted = am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        focusHeld = granted
        return granted
    }

    private fun abandonFocus() {
        val req = focusRequest ?: return
        try {
            audioManager?.abandonAudioFocusRequest(req)
        } catch (_: Exception) {
        }
        focusRequest = null
    }

    /**
     * Egy kapcsolat WebSocket-figyelője (PR C): minden kapcsolat saját
     * példányt kap a saját azonosítójával. Amelyik kapcsolat már nem az
     * aktuális, annak minden visszahívása hatástalan — kivéve a closed
     * teljesítését, amelyre a váltás várakozik.
     */
    private inner class SocketListener(
        private val conn: Connection,
        handle: String?,
    ) : WebSocketListener() {

        /** A folytatási azonosító ehhez a kapcsolathoz; a setup elküldése után elengedjük. */
        private var pendingHandle: String? = handle

        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send(
                LiveProtocol.setup(model, voice, systemPrompt, seedHistory, pendingHandle),
            )
            pendingHandle = null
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
            // Nem aktuális kapcsolat vagy lezárt ülés üzenete már nem
            // indíthat semmit (PR #65 javítókör, Claude 1. pontja; PR C:
            // a régi kapcsolat a váltás után is küldhet késői üzenetet).
            if (conn !== current) return
            if (ended.get()) return
            for (event in LiveProtocol.parse(raw)) {
                when (event) {
                    LiveEvent.SetupComplete -> {
                        // A settled verseny dönt: ha az időkorlát nyert,
                        // nem történik semmi.
                        if (!conn.settled.compareAndSet(false, true)) return
                        if (conn.resuming) {
                            // Folytatás: semmi más nem indul újra — a
                            // hangfókusz, a mikrofon, a lejátszó, az őr
                            // és a körszámláló az ülésé, nem a kapcsolaté.
                            val duration = synchronized(resumeLock) {
                                resume.onResumed(SystemClock.elapsedRealtime())
                            }
                            conn.ready = true
                            if (duration != null) {
                                DiagLog.add(LiveLog.resumedLine(conn.id, duration))
                            }
                        } else {
                            setupDone.set(true)
                            if (seedHistory && historyTurns.isNotEmpty()) {
                                webSocket.send(LiveProtocol.history(historyTurns))
                            }
                            conn.ready = true
                            startPlayback()
                            startMic()
                            listener.onConnected()
                        }
                    }
                    is LiveEvent.ResumptionUpdate -> {
                        // Váltás közben is tárolódik: az új kapcsolat
                        // azonosítója a setupComplete előtt is megjöhet
                        // (szerverpróba, 2027-01-02). Az érték sosem
                        // kerül naplóba, csak a ténye és az időpontja.
                        val now = SystemClock.elapsedRealtime()
                        val first = synchronized(resumeLock) {
                            resume.onUpdate(event.newHandle, event.resumable)
                        }
                        if (first) {
                            DiagLog.add(
                                LiveLog.handleLine(conn.id, (now - conn.startedAtMs) / 1000),
                            )
                        }
                    }
                    is LiveEvent.Usage -> {
                        val t = synchronized(turnsLock) { displayTurn }
                        DiagLog.add(LiveLog.turnTokens(t, event.promptTokens))
                    }
                    is LiveEvent.UserText -> {
                        lastUserActivityElapsed = SystemClock.elapsedRealtime()
                        synchronized(turnsLock) { turns.onUserText(event.text) }
                    }
                    is LiveEvent.ModelText -> {
                        noteResponseActivity()
                        val accumulated = synchronized(turnsLock) {
                            turns.onModelText(event.text)
                            modelTextBuf.append(event.text).toString()
                        }
                        listener.onModelText(accumulated)
                    }
                    is LiveEvent.ModelAudio -> {
                        noteResponseActivity()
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
                            synchronized(playLock) {
                                writeQueue.offer(bytes, playCounter.generation())
                            }
                            noteAudioArrival()
                        }
                    }
                    LiveEvent.Interrupted -> {
                        synchronized(statsLock) {
                            if (statHasAudio || responseInFlight.get()) statInterruptions++
                        }
                        flushPlayback()
                        deliver(synchronized(turnsLock) { turns.onInterrupted() })
                        // A válaszjelzés félbeszakításkor mindig leáll:
                        // ha a körhöz még nem érkezett szöveg, a deliver
                        // önmagában nem nullázná, és a következő kör
                        // sorszáma sem lépne (Claude ajánlott pontja).
                        responseInFlight.set(false)
                        generationDone.set(false)
                        emitAudioStats()
                    }
                    LiveEvent.GenerationComplete -> {
                        generationDone.set(true)
                        // A mérés itt megáll: a kör természetes végén a
                        // puffer rendes módon kiürül, és a késve érkező
                        // turnComplete-ig gyűlő kiürülések már nem a
                        // kör számlájára mennének (Claude 3. pontja).
                        synchronized(statsLock) {
                            if (statHasAudio && !statFrozen) {
                                statUnderrunFrozen = currentUnderrunDelta()
                                statFrozen = true
                            }
                        }
                    }
                    is LiveEvent.TurnComplete -> {
                        if (event.finished) {
                            // Csak átadás: goAway esetén sem zárunk itt —
                            // a hang nagy része még lejátszásra várhat, a
                            // zárás az őr dolga (Claude 5. pontja).
                            deliver(synchronized(turnsLock) { turns.onTurnComplete() })
                            emitAudioStats()
                        }
                    }
                    LiveEvent.GoAway -> {
                        // Csak jelzés: a döntést és a zárást az őr végzi
                        // (LiveResume) — az azonnali zárás az utolsó
                        // választ vágná le (Claude 5. pontja). A kiolvasás
                        // az aktuális kapcsolat kezdőidejéhez mér (PR C).
                        val now = SystemClock.elapsedRealtime()
                        val reading = LiveGoAwayTime.read(raw, conn.startedAtMs, now)
                        synchronized(resumeLock) {
                            resume.onGoAway(now, reading.timeLeftSeconds)
                        }
                        DiagLog.add(
                            LiveLog.goAwayLine(reading.elapsedSeconds, reading.timeLeftSeconds),
                        )
                    }
                }
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            if (conn !== current) return
            val safeReason = LiveLog.redact(reason, apiKey)
            finish(
                LiveEndRules.classifyFor(conn.resuming && !conn.ready, code, safeReason),
                code,
                "szerveroldali zárás",
            )
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            // A váltás erre vár a régi kapcsolatnál is: az ellenőrzés
            // előtt teljesítjük.
            conn.closed.complete(Unit)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            conn.closed.complete(Unit)
            if (conn !== current) return
            // Válasz nélkül hálózati hiba (1006); HTTP-válasznál a státuszkód
            // hordozza a hitelesítési/beállítási hibát is (401/403/404).
            val code = response?.code ?: 1006
            val safeReason = LiveLog.redact(response?.message ?: t.message ?: "", apiKey)
            finish(
                LiveEndRules.classifyFor(conn.resuming && !conn.ready, code, safeReason),
                code,
                "hálózati hiba",
            )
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
                // A szűrő tényleges állapota a naplóba (hangút-javítás,
                // 5. szakasz): eddig nem látszott, hogy a create adott-e
                // példányt és a bekapcsolás sikerült-e.
                DiagLog.add(
                    LiveLog.routeAecLine(
                        available = AcousticEchoCanceler.isAvailable(),
                        attached = aec != null,
                        enabled = aec?.enabled == true,
                    ),
                )
                rec.startRecording()
                val buffer = ByteArray(CHUNK_BYTES)
                val silence = ByteArray(CHUNK_BYTES)
                while (!ended.get()) {
                    val read = rec.read(buffer, 0, buffer.size)
                    if (read <= 0) continue
                    val sendReal = micGate.sendReal(
                        isSpeakingNow(), interruptible, SystemClock.elapsedRealtime(),
                    ) && !micHushed.get()
                    val chunk = if (sendReal) buffer.copyOf(read) else silence.copyOf(read)
                    // Csak kész kapcsolatra megy hang (PR C): váltás
                    // közben az olvasás folytatódik, a darab eldobódik —
                    // a váltás alatt mondott szó így veszik el, nem
                    // keveredik a régi kapcsolat végével.
                    val conn = current
                    if (conn?.ready == true) {
                        conn.socket?.send(LiveProtocol.audio(Base64.encodeToString(chunk, Base64.NO_WRAP)))
                    }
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

    /** A kör első tartalmi eseménye: a kijelzési sorszám itt lép, a válaszjelzés itt áll. */
    private fun noteResponseActivity() {
        if (!responseInFlight.getAndSet(true)) {
            generationDone.set(false)
            synchronized(turnsLock) { displayTurn++ }
        }
    }

    /** Egy hangdarab érkezése: a kör mérőszámainak (szünet, kiürülés-alap) rögzítése. */
    private fun noteAudioArrival() {
        val now = SystemClock.elapsedRealtime()
        synchronized(statsLock) {
            if (!statHasAudio) {
                statHasAudio = true
                statUnderrunStart = try {
                    trackRef?.underrunCount ?: -1
                } catch (_: Exception) {
                    -1
                }
                statLongestGapMs = 0
                statMinReserveMs = Long.MAX_VALUE
            } else if (statLastChunkAtMs >= 0) {
                val gap = now - statLastChunkAtMs
                if (gap > statLongestGapMs) statLongestGapMs = gap
            }
            statLastChunkAtMs = now
        }
    }

    /**
     * A hangos kör mérősorának naplózása és a mérőszámok nullázása
     * (körzáráskor és félbeszakításkor; hang nélküli körnél nem ír sort).
     */
    /** A kör eddigi kiürülései a lejátszó számlálójából (mérési segéd, -1 alapnál 0). */
    private fun currentUnderrunDelta(): Int {
        if (statUnderrunStart < 0) return 0
        val endCount = try {
            trackRef?.underrunCount ?: -1
        } catch (_: Exception) {
            -1
        }
        return if (endCount >= statUnderrunStart) endCount - statUnderrunStart else 0
    }

    private fun emitAudioStats() {
        val turn = synchronized(turnsLock) { displayTurn }
        val line = synchronized(statsLock) {
            if (!statHasAudio) return
            val underruns = if (statFrozen) statUnderrunFrozen else currentUnderrunDelta()
            val minReserve = if (statMinReserveMs == Long.MAX_VALUE) 0L else statMinReserveMs
            val built = LiveLog.audioLine(turn, statInterruptions, underruns, statLongestGapMs, minReserve)
            statHasAudio = false
            statInterruptions = 0
            statUnderrunStart = -1
            statLastChunkAtMs = -1
            statLongestGapMs = 0
            statMinReserveMs = Long.MAX_VALUE
            statFrozen = false
            statUnderrunFrozen = 0
            built
        }
        // A lejátszás tényleges kimenete a hangút naplójába — a
        // statsLockon kívül (hangút-javítás specifikáció, 4.2).
        val playedType = try {
            trackRef?.routedDevice?.type
        } catch (_: Exception) {
            null
        }
        route?.notePlayback(playedType)
        DiagLog.add(line)
    }

    /** Lejátszás: 24 kHz PCM folyam (MODE_STREAM); az író a tartalék-kapun át ír a trackbe. */
    private fun startPlayback() {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE_OUT, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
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
            // Nagyobb puffer (kb. 500 ms): a szónyi darabok érkezési
            // ritmusát van hova kisimítani (a hangjavító kör, Claude
            // 3. pontja).
            .setBufferSizeInBytes(maxOf(minBuf, SAMPLE_RATE_OUT * LivePlayCounter.BYTES_PER_FRAME * PLAY_BUFFER_MS / 1000))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        // Kis indítási küszöb: az alapérték a teljes puffer lenne, és a
        // rövid válasz a tartalék-kapu nyitása után sem szólalna meg,
        // a beszédállapot pedig beragadna (Claude 3. pontja).
        try {
            track.setStartThresholdInFrames(SAMPLE_RATE_OUT * START_THRESHOLD_MS / 1000)
        } catch (_: Exception) {
        }
        trackRef = track
        // A track csak a kapu első nyitásakor indul: a gyűjtési idő
        // így nem termel hamis kiürülést a mérősorba.
        trackNeedsStart = true
        playJob = scope.launch {
            try {
                while (!ended.get()) {
                    // Ürítés utáni régi sorszámú darabok eldobása.
                    synchronized(playLock) { writeQueue.dropStale(playCounter.generation()) }
                    // A kapu döntése a sorban álló hangmennyiség és a
                    // generálás állapota alapján (LiveJitter). A döntés,
                    // a track indítása és a jelző egyetlen zárblokkban
                    // fut: egy közé eső félbeszakítás sem hagyhat
                    // szünetelő lejátszót hamis jelzővel, amely miatt a
                    // következő félbeszakításig nem szólna hang
                    // (Claude 2. pontja).
                    val queuedMs = synchronized(playLock) { writeQueue.queuedBytes() }.toLong() * 1000 /
                        (SAMPLE_RATE_OUT * LivePlayCounter.BYTES_PER_FRAME)
                    val gateOpen = synchronized(playLock) {
                        if (!jitter.isPlaying() &&
                            jitter.shouldStart(SystemClock.elapsedRealtime(), queuedMs, generationDone.get())
                        ) {
                            jitter.onStarted()
                        }
                        if (jitter.isPlaying() && trackNeedsStart) {
                            try {
                                track.play()
                            } catch (_: Exception) {
                            }
                            trackNeedsStart = false
                        }
                        jitter.isPlaying()
                    }
                    if (!gateOpen) {
                        // Zárt kapunál a sorban álló első darab indítja a
                        // gyűjtési időzítőt (a LiveJitter csak az első
                        // hívást jegyzi meg, az ismétlés ártalmatlan).
                        synchronized(playLock) {
                            if (!writeQueue.isEmpty()) jitter.onChunk(SystemClock.elapsedRealtime())
                        }
                    }
                    // Írás nyitott kapunál: nem blokkoló, rövid zár alatt,
                    // a könyveléssel együtt. A darab a saját írási
                    // pozícióját hordozza (LiveWriteQueue): részleges
                    // írás után a folytatás onnan megy tovább, ahol a
                    // puffer megtelt — a darab sosem íródik elölről
                    // (Claude blokkolója).
                    var wroteAny = false
                    if (gateOpen) {
                        while (true) {
                            val w = synchronized(playLock) {
                                val head = writeQueue.head()
                                if (head == null || !playCounter.isCurrent(head.generation)) {
                                    null
                                } else {
                                    val r = track.write(
                                        head.bytes, head.offset, head.remaining,
                                        AudioTrack.WRITE_NON_BLOCKING,
                                    )
                                    if (r > 0) {
                                        playCounter.onWriteBytes(r)
                                        writeQueue.onWritten(r)
                                    } else if (r < 0) {
                                        // Írási hiba: a darab eldobandó,
                                        // különben a sorban maradva a társ
                                        // tartósan „beszélőnek” látszana
                                        // (Claude ajánlása a #66 verdiktben).
                                        writeQueue.dropHead()
                                    }
                                    r
                                }
                            }
                            if (w == null || w <= 0) break
                            wroteAny = true
                            if (synchronized(playLock) { writeQueue.isEmpty() }) break
                        }
                    }
                    // A tartalék mintavétele ÍRÁS UTÁN, csak nyitott
                    // kapunál, és amíg a generálás tart: a gyűjtés alatti
                    // minta szinte mindig 0 közeli lenne, az írás előtti
                    // sorméret és az írás utáni írottmennyiség együtt
                    // pedig kétszer számolna (Claude 3. pontja).
                    synchronized(statsLock) {
                        if (statHasAudio && gateOpen && !statFrozen) {
                            val headPos = try {
                                track.playbackHeadPosition.toLong()
                            } catch (_: Exception) {
                                0L
                            }
                            val reserveMs = synchronized(playLock) {
                                val unplayedBytes = (playCounter.writtenFrames() - headPos)
                                    .coerceAtLeast(0) * LivePlayCounter.BYTES_PER_FRAME
                                (writeQueue.queuedBytes() + unplayedBytes) * 1000 /
                                    (SAMPLE_RATE_OUT * LivePlayCounter.BYTES_PER_FRAME)
                            }
                            if (reserveMs < statMinReserveMs) statMinReserveMs = reserveMs
                        }
                    }
                    // Kiürülés: a sor üres, a lejátszó mindent lejátszott —
                    // a kapu bezár, a következő kör újra gyűjt. (A mérést
                    // ez nem torzítja: a kiürülésszámláló a
                    // generationComplete-nél már megállt.)
                    if (gateOpen) {
                        val drained = synchronized(playLock) {
                            val headPos = try {
                                track.playbackHeadPosition.toLong()
                            } catch (_: Exception) {
                                -1L
                            }
                            writeQueue.isEmpty() && headPos >= 0 && !playCounter.isSpeaking(headPos)
                        }
                        if (drained) synchronized(playLock) { jitter.onUnderrun() }
                    }
                    if (!wroteAny) {
                        delay(WRITER_POLL_MS)
                    } else if (gateOpen && synchronized(playLock) { !writeQueue.isEmpty() }) {
                        delay(WRITE_RETRY_MS)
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
        val track = trackRef ?: return
        try {
            // Az ürítés és a számláló visszaállítása közös zár alatt:
            // egyidejű íráskönyvelés nem csúszhat közéjük, és a régi
            // darab az ürítés után nem számít bele (Claude 4. pontja).
            // Az éppen írás alatt lévő darabot a sorszámváltás állítja
            // meg: az író a maradékát már nem írja be (Claude
            // 2. blokkolója).
            synchronized(playLock) {
                writeQueue.clear()
                track.pause()
                track.flush()
                playCounter.onFlush(track.playbackHeadPosition.toLong())
                // A tartalék-kapu is nullázódik, és a track csak a kapu
                // újranyitásakor indul újra (az író dolga): az azonnali
                // play() a gyűjtési idő alatt hamis kiürülést termelne.
                jitter.onFlush()
                trackNeedsStart = true
            }
        } catch (_: Exception) {
        }
    }

    private fun isSpeakingNow(): Boolean {
        // A sorban álló, még be nem írt hang is beszéd: a tartalék
        // gyűjtése alatt a mikrofon már csendet küld, különben a társ
        // a saját, még meg sem szólalt hangjára is reagálhatna, és a
        // beszédállapot-jelzés sem villogna (Claude 4. pontja).
        val track = trackRef ?: return false
        return try {
            val head = track.playbackHeadPosition.toLong()
            synchronized(playLock) {
                writeQueue.queuedBytes() > 0 || playCounter.isSpeaking(head)
            }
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
            // Fókusz nélküli ülésben nincs fókuszfigyelő, amely
            // híváskor kiléptetne: a hívásmódot az őr nézi, a döntés
            // a LiveCallWatché (Claude kis köre, PR #68). Hogy mi
            // számít hívásnak, a LiveRoute dönti: a saját
            // kommunikációs módunk nem az (hangút-javítás, 4.3).
            // Ismeretlen mód (nincs AudioManager) nem léptet ki.
            val am = audioManager
            val modeNormal = am == null || !LiveRoute.isCall(am.mode, route?.held == true)
            if (LiveCallWatch.shouldExit(focusHeld, modeNormal)) {
                finish(LiveEnd.USER, -1, "hívás")
                break
            }
            // Az újrakapcsolódás döntése az őr dolga (LiveResume,
            // PR C): nyugodt pillanatban váltás az utolsó jó
            // azonosítóval, határidőn függő mondattal átadás a
            // láncnak (E4), azonosító nélkül a mai út. A függő
            // mondatot a turnsLock alatt olvassuk ki, és csak utána
            // vesszük fel a resumeLockot: a zárak egymásba nem
            // ágyazhatók.
            val pendingUser = synchronized(turnsLock) { turns.pendingUser() }
            val action = synchronized(resumeLock) {
                resume.decide(now, responseInFlight.get(), speaking, pendingUser != null)
            }
            when (action) {
                LiveResume.Action.HAND_OVER -> {
                    finish(LiveEnd.GO_AWAY, -1, "goAway jelzés")
                    break
                }
                LiveResume.Action.SWITCH -> switchConnection()
                LiveResume.Action.WAIT -> {}
            }
        }
    }

    /**
     * A kapcsolatváltás menete (PR C specifikáció, 3.2; a sorrend a
     * PR #71 javítókörében pontosítva, Claude 1–3. pontja):
     * 1. beginSwitch, majd az új kapcsolat lesz az aktuális — ettől a
     *    régi kapcsolat minden visszahívása hatástalan, így a félkész
     *    kör lezárásába már nem csúszhat be késői hangdarab.
     * 2. A régi socket azonnal, helyben zárul (nem blokkol): kilépéskor
     *    sem maradhat nyitva, mert a teardown csak az aktuális
     *    kapcsolatot ismeri.
     * 3. A félkész kör lezárása és a jelzők rendezése; ha közben
     *    leállító szó zárta az ülést, a váltás itt megszakad.
     * 4. Az 5 mp-es időzítő és a külön indított rész: várakozás a régi
     *    kapcsolat tényleges zárására (legfeljebb 1 mp, utána cancel),
     *    majd az új socket az azonosítóval, előzmény nélkül. A
     *    hálózati rész külön indításban fut: az őr nem állhat meg.
     * Bármely hiba vagy az 5 mp-es időtúllépés GO_AWAY zárást ad (E6);
     * goAway-enként nincs második próba.
     */
    private fun switchConnection() {
        val now = SystemClock.elapsedRealtime()
        val handle = synchronized(resumeLock) { resume.beginSwitch(now) } ?: return
        val httpClient = client ?: return
        val old = current
        val conn = Connection(
            id = (old?.id ?: 0) + 1,
            resuming = true,
            startedAtMs = now,
        )
        current = conn
        try {
            old?.socket?.close(1000, null)
        } catch (_: Exception) {
        }
        deliver(synchronized(turnsLock) { turns.onTurnComplete() })
        emitAudioStats()
        // A deliver(null) ezeket nem végzi el: kifejezetten rendezendők.
        responseInFlight.set(false)
        generationDone.set(true)
        synchronized(turnsLock) { modelTextBuf.setLength(0) }
        // Ha közben leállító szó zárta az ülést, a váltás megszakad.
        if (ended.get()) return
        scope.launch {
            delay(LiveResume.TIMEOUT_MS)
            if (conn.settled.compareAndSet(false, true)) {
                finish(LiveEnd.GO_AWAY, -1, "újrakapcsolódás időtúllépés")
            }
        }
        scope.launch {
            if (old != null) {
                val closedCleanly = withTimeoutOrNull(LiveResume.CLOSE_WAIT_MS) {
                    old.closed.await()
                    true
                } ?: false
                if (!closedCleanly) {
                    try {
                        old.socket?.cancel()
                    } catch (_: Exception) {
                    }
                }
            }
            if (ended.get()) return@launch
            val request = Request.Builder()
                .url(ENDPOINT)
                .header("x-goog-api-key", apiKey)
                .build()
            conn.socket = httpClient.newWebSocket(request, SocketListener(conn, handle))
            // Ha a létrehozás közben zárás érkezett, a takarítás már
            // lefutott és a current nullázva van: az új socketet
            // kifejezetten bontani kell, különben gazdátlan marad
            // (Claude 3. pontja).
            if (ended.get()) {
                try {
                    conn.socket?.cancel()
                } catch (_: Exception) {
                }
                teardown()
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
        try {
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
                current?.socket?.close(1000, null)
            } catch (_: Exception) {
            }
            current = null
            synchronized(resumeLock) { resume.clear() }
            client?.dispatcher?.executorService?.shutdown()
            client?.connectionPool?.evictAll()
            client = null
        } finally {
            // A hangút kilépése minden ágon, az onEnded előtt: különben
            // a lánc felismerője és hangja hívásmódban indulna
            // (hangút-javítás specifikáció, 2.2 és 4.2). A sorrend:
            // hangút, hangfókusz, hatókör.
            try {
                route?.exit()
            } catch (_: Exception) {
            }
            route = null
            abandonFocus()
            scope.coroutineContext[Job]?.cancel()
        }
    }

    /**
     * Egy WebSocket-kapcsolat állapota (PR C). Okhttp-típust hordoz,
     * ezért nem a live/ mappába való. A settled az első befejeződésé:
     * setupComplete vagy hiba/időtúllépés, amelyik előbb szerezte meg.
     * A closed a socket tényleges lezárulásakor teljesül — a váltás a
     * régi kapcsolatnál erre vár, mielőtt az újat megnyitná (E5).
     */
    private class Connection(val id: Int, val resuming: Boolean, val startedAtMs: Long) {
        @Volatile
        var socket: WebSocket? = null
        val settled = AtomicBoolean(false)

        /** Mehet-e mikrofonhang erre a kapcsolatra (setupComplete után). */
        @Volatile
        var ready: Boolean = false
        val closed = CompletableDeferred<Unit>()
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

        /** A lejátszási puffer célmérete ezredmásodpercben (kb. 500 ms hang). */
        private const val PLAY_BUFFER_MS = 500

        /** A lejátszó indítási küszöbe ezredmásodpercben (kb. 20 ms hang). */
        private const val START_THRESHOLD_MS = 20

        /** Az íróhurok várakozása üres sornál vagy zárt kapunál. */
        private const val WRITER_POLL_MS = 15L

        /** Tele lejátszási puffernél ennyi várakozás két nem blokkoló íráspróbálkozás között. */
        private const val WRITE_RETRY_MS = 10L
    }
}
