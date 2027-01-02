package hu.szemes.tars

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor

/**
 * A Live hangút Android-bekötése (a döntések a LiveRoute tiszta
 * függvényei, az egyszeri kapu a LiveRouteGate): az ülés elején
 * kommunikációs módot kér, kijelöli a kimeneti eszközt, és minden
 * kilépési úton visszaállítja a normál módot. A hardveres
 * visszhangszűrés csak ezen a hangúton hat — enélkül a társ
 * hangszórón önmagát hallja, és a szerver félbeszakítja.
 *
 * A belépés, a kilépés és az eszközfigyelő törzse ugyanazon a záron
 * fut: egyidejű zárásnál sem maradhat bent a mód. Ha a módváltás nem
 * sikerül, az ülés nem áll le — a naplóból látszik, és a „szavába
 * vágás: KI” beállítás továbbra is véd. A naplósorok a LiveLog
 * hangút-sorai: csak mód- és eszköznevek és számok.
 */
class LiveAudioRoute(private val context: Context, private val am: AudioManager) {

    // A context a felület (a specifikáció 4.1 felülete): a bekötés az
    // alkalmazás-kontextus AudioManagerével dolgozik, amit a hívó ad
    // át; a kontextus kell a módváltási engedély ellenőrzéséhez is.
    private val gate = LiveRouteGate()
    private val lock = Any()

    /** Él-e a saját módkérésünk (a ticker hívásfigyelése olvassa). */
    @Volatile
    var held: Boolean = false
        private set

    /**
     * Kértünk-e módot: a setMode előtt áll be, és a kilépés ezt
     * nézi, nem a held értékét. Ha a kérés és a visszaolvasás
     * között csörgés jön, a held hamis lesz, a kért mód viszont
     * a miénk marad — kilépéskor vissza kell vonni.
     */
    private var modeRequested = false

    private var active = false
    private var enteredAtMs = 0L
    private var modeListener: AudioManager.OnModeChangedListener? = null
    private var deviceCallback: AudioDeviceCallback? = null
    private var chosenType: Int? = null
    private var playbackType: Int? = null
    private var playbackLogged = false

    /**
     * Belépés a connect() elején, a hangfókusz után és a WebSocket
     * előtt: így a mód már él, mire a lejátszó és a mikrofon létrejön.
     * A kimenet kijelölése sikertelen módváltásnál is lefut, mert a
     * kommunikációs használatú hang akkor is a fülhallgató-hangszóróra
     * mehetne.
     */
    fun enter() {
        synchronized(lock) {
            if (!gate.beginEnter()) return
            active = true
            enteredAtMs = SystemClock.elapsedRealtime()
            val modeBefore = am.mode
            val listener = AudioManager.OnModeChangedListener { mode ->
                // Erős bizonyíték: a figyelő csak azután szól, hogy a
                // hangrendszer a módot hiba nélkül átvette.
                val elapsed = SystemClock.elapsedRealtime() - enteredAtMs
                DiagLog.add(LiveLog.routeModeLiveLine(LiveRoute.modeName(mode), elapsed))
            }
            modeListener = listener
            try {
                am.addOnModeChangedListener(Dispatchers.IO.asExecutor(), listener)
            } catch (_: Exception) {
            }
            val permitted = permissionGranted()
            if (LiveRoute.shouldSetMode(modeBefore)) {
                // A jelzők a setMode előtt állnak be: a kilépés a
                // modeRequested alapján akkor is visszavon, ha a
                // visszaolvasás közbeeső csörgés miatt már nem a
                // saját módunkat mutatja, és a hívásfigyelés sem
                // láthatja a résben hívásnak a saját módunkat.
                modeRequested = true
                held = true
                try {
                    am.mode = AudioManager.MODE_IN_COMMUNICATION
                } catch (_: Exception) {
                }
                val modeAfter = am.mode
                held = modeAfter == AudioManager.MODE_IN_COMMUNICATION
                DiagLog.add(
                    LiveLog.routeEnterLine(
                        LiveRoute.modeName(modeBefore),
                        LiveRoute.modeName(modeAfter),
                        permitted,
                    ),
                )
            } else {
                // Más hívás él: módot nem kérünk, a held hamis marad.
                held = false
                DiagLog.add(
                    LiveLog.routeEnterLine(
                        LiveRoute.modeName(modeBefore),
                        LiveRoute.modeName(modeBefore),
                        permitted,
                    ),
                )
            }
            applyOutputLocked(force = true)
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
                    onDevicesChanged()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
                    onDevicesChanged()
                }
            }
            deviceCallback = callback
            try {
                am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Kilépés: többször hívható, a kapu miatt csak az első fut le.
     * Sorrend: eszközfigyelő le, módfigyelő le, kijelölés törlése,
     * mód vissza normálra, naplósor — minden lépés külön try-ban,
     * egyik hibája sem akadályozhatja a mód visszaállítását. A módot
     * csak akkor vonjuk vissza, ha mi is kértük (modeRequested).
     */
    fun exit() {
        synchronized(lock) {
            if (!gate.beginExit()) return
            active = false
            val modeBefore = try {
                am.mode
            } catch (_: Exception) {
                AudioManager.MODE_NORMAL
            }
            deviceCallback?.let { callback ->
                try {
                    am.unregisterAudioDeviceCallback(callback)
                } catch (_: Exception) {
                }
            }
            deviceCallback = null
            modeListener?.let { listener ->
                try {
                    am.removeOnModeChangedListener(listener)
                } catch (_: Exception) {
                }
            }
            modeListener = null
            try {
                am.clearCommunicationDevice()
            } catch (_: Exception) {
            }
            chosenType = null
            if (modeRequested) {
                try {
                    am.mode = AudioManager.MODE_NORMAL
                } catch (_: Exception) {
                }
                modeRequested = false
            }
            held = false
            val modeAfter = try {
                am.mode
            } catch (_: Exception) {
                modeBefore
            }
            DiagLog.add(
                LiveLog.routeExitLine(LiveRoute.modeName(modeBefore), LiveRoute.modeName(modeAfter)),
            )
        }
    }

    /**
     * A lejátszás tényleges kimenetének naplózása: az első hangos kör
     * végén mindig, utána csak változáskor. A hívó a statsLockon kívül
     * hívja (az emitAudioStats végén).
     */
    fun notePlayback(deviceType: Int?) {
        synchronized(lock) {
            if (!active) return
            // Közbevágáskor a lejátszó már áll, mire a mérés fut, és
            // a routedDevice ilyenkor üres: ha már volt naplózott
            // kimenet, az üres értéket figyelmen kívül hagyjuk,
            // különben hamis „ismeretlen” sor születne.
            if (deviceType == null && playbackType != null) return
            if (playbackLogged && deviceType == playbackType) return
            playbackLogged = true
            playbackType = deviceType
            DiagLog.add(LiveLog.routePlaybackLine(LiveRoute.outputName(deviceType)))
        }
    }

    /** Megvan-e a módváltáshoz kellő engedély (a belépéssor „engedély” mezője). */
    private fun permissionGranted(): Boolean =
        try {
            context.checkSelfPermission(Manifest.permission.MODIFY_AUDIO_SETTINGS) ==
                PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }

    /**
     * Eszközváltozás ülés közben (bedugás, kihúzás, Bluetooth): a
     * választás újrafut, de új kijelölés és naplósor csak akkor kell,
     * ha a választott típus megváltozott. A figyelő a felvételkor
     * azonnal jelez — az akkori típus még egyezik, sor nem íródik.
     */
    private fun onDevicesChanged() {
        synchronized(lock) {
            if (!active) return
            applyOutputLocked(force = false)
        }
    }

    /** A kimenet kijelölése a LiveRoute sorrendje szerint; a záron belül hívandó. */
    private fun applyOutputLocked(force: Boolean) {
        val devices = try {
            am.availableCommunicationDevices
        } catch (_: Exception) {
            emptyList()
        }
        val picked = LiveRoute.pickOutput(devices.map { it.type })
        if (!force && picked == chosenType) return
        val device = devices.firstOrNull { it.type == picked }
        val accepted = if (device != null) {
            try {
                am.setCommunicationDevice(device)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
        // A választott típust csak elfogadott kijelölésnél jegyezzük
        // meg: elutasítás után a következő eszközjelzés újra próbálja.
        if (accepted) chosenType = picked
        val volume = try {
            am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
        } catch (_: Exception) {
            0
        }
        val volumeMax = try {
            am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
        } catch (_: Exception) {
            0
        }
        DiagLog.add(LiveLog.routeOutputLine(LiveRoute.outputName(picked), accepted, volume, volumeMax))
    }
}
