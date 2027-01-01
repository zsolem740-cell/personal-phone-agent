package hu.szemes.tars

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Egyszerű beállítások (az API-kulcs titkosítva, csak a telefonon, az app saját tárhelyén van). */
class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("szemes_tars", Context.MODE_PRIVATE)

    /** Titkosított kulcstároló (szemes_tars_keys). Ha nem elérhető, null, és a kulcsok simán tárolódnak. */
    private val securePrefs: SharedPreferences? = createSecurePrefs(context.applicationContext)

    init {
        migrateKeysToSecureStorage()
    }

    /** Titkosított tároló létrehozása; hiba esetén null (sima tárolásra esünk vissza). */
    private fun createSecurePrefs(context: Context): SharedPreferences? {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "szemes_tars_keys",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            DiagLog.add("titkosított tároló nem elérhető, sima tárolás: " + (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(80))
            null
        }
    }

    /** Első induláskor a sima fájlban lévő kulcsok átmásolása a titkosítottba. */
    private fun migrateKeysToSecureStorage() {
        val secure = securePrefs ?: return
        for (name in arrayOf("api_key", "big_key", "groq_key")) {
            if (!prefs.contains(name)) continue
            val oldValue = prefs.getString(name, "").orEmpty()
            if (oldValue.isBlank()) {
                prefs.edit().remove(name).apply()
                continue
            }
            secure.edit().putString(name, oldValue).apply()
            val check = secure.getString(name, null)
            if (check == oldValue) {
                prefs.edit().remove(name).apply()
            } else {
                DiagLog.add("kulcs-migráció sikertelen: $name")
            }
        }
    }

    /** Kulcs olvasása: először a titkosítottból, ha ott nincs, a sima fájlból (migráció előtti állapot). */
    private fun readKey(name: String): String {
        val secure = securePrefs
        if (secure != null) {
            val fromSecure = secure.getString(name, null)
            if (fromSecure != null) return fromSecure
        }
        return prefs.getString(name, "").orEmpty()
    }

    /** Kulcs írása: a titkosítottba, ha elérhető; a sima fájlban nem marad másolat. */
    private fun writeKey(name: String, value: String) {
        val secure = securePrefs
        if (secure != null) {
            secure.edit().putString(name, value).apply()
            if (prefs.contains(name)) prefs.edit().remove(name).apply()
        } else {
            prefs.edit().putString(name, value).apply()
        }
    }

    var apiKey: String
        get() = readKey("api_key")
        set(v) = writeKey("api_key", v.trim())

    var model: String
        get() = prefs.getString("model", DEFAULT_MODEL).orEmpty().ifBlank { DEFAULT_MODEL }
        set(v) = prefs.edit().putString("model", v.trim()).apply()

    var ttsVoice: String
        get() = prefs.getString("tts_voice", "").orEmpty()
        set(v) = prefs.edit().putString("tts_voice", v).apply()

    var ttsRate: Float
        get() = prefs.getFloat("tts_rate", 1.0f)
        set(v) = prefs.edit().putFloat("tts_rate", v).apply()

    var ttsPitch: Float
        get() = prefs.getFloat("tts_pitch", 1.0f)
        set(v) = prefs.edit().putFloat("tts_pitch", v).apply()

    /** Hangkarakterek: a társ hangja a módhoz igazodik (játékos / bölcs / vagány). Alapból be. */
    var voiceStyles: Boolean
        get() = prefs.getBoolean("voice_styles", true)
        set(v) = prefs.edit().putBoolean("voice_styles", v).apply()

    var geminiTts: Boolean
        get() = prefs.getBoolean("gemini_tts", false)
        set(v) = prefs.edit().putBoolean("gemini_tts", v).apply()

    var geminiVoice: String
        get() = prefs.getString("gemini_voice", "Kore").orEmpty().ifBlank { "Kore" }
        set(v) = prefs.edit().putString("gemini_voice", v).apply()

    var ttsModel: String
        get() = prefs.getString("tts_model", DEFAULT_TTS_MODEL).orEmpty().ifBlank { DEFAULT_TTS_MODEL }
        set(v) = prefs.edit().putString("tts_model", v.trim()).apply()

    /** Élő beszélgetés (Gemini Live, kísérleti): a főképernyőn megjelenik az Élő gomb. Alapból KI —
     *  élő módban a nyers hang folyamatosan a Google-hoz megy, ezért a gazda kapcsolja be tudatosan. */
    var liveMode: Boolean
        get() = prefs.getBoolean("live_mode", false)
        set(v) = prefs.edit().putBoolean("live_mode", v).apply()

    /** Az élő mód modellje (szerkeszthető, mint a ttsModel: a modellsor gyorsan változik). */
    var liveModel: String
        get() = prefs.getString("live_model", DEFAULT_LIVE_MODEL).orEmpty().ifBlank { DEFAULT_LIVE_MODEL }
        set(v) = prefs.edit().putString("live_model", v.trim()).apply()

    /** Az élő mód hangja a nyolc jelölt közül; üresen a Gemini TTS hangja (geminiVoice) él. */
    var liveVoice: String
        get() = prefs.getString("live_voice", "").orEmpty()
        set(v) = prefs.edit().putString("live_voice", v).apply()

    /** Élő módban a társ szavába lehet vágni. KI állásban lejátszás közben a mikrofon helyett
     *  csend megy, így a társ nem válaszol a saját hangjára (önmeghallás-védelem). Alapból KI:
     *  a #121-es telefonos próba mérősora minden körben önmeghallást mutatott BE állásban
     *  (Claude 6. pontja). Aki már beállította, annak a mentett értéke él tovább. */
    var liveInterruptible: Boolean
        get() = prefs.getBoolean("live_interruptible", false)
        set(v) = prefs.edit().putBoolean("live_interruptible", v).apply()

    /** 0 = robotszem, 1 = maci arc. */
    var face: Int
        get() = prefs.getInt("face", 0)
        set(v) = prefs.edit().putInt("face", v).apply()

    /** Szöveg és diagnosztika a képernyőn (alapból ki: csak beszél). */
    var showText: Boolean
        get() = prefs.getBoolean("show_text", false)
        set(v) = prefs.edit().putBoolean("show_text", v).apply()

    /** Arckövetés az előlapi kamerával. */
    var faceTrack: Boolean
        get() = prefs.getBoolean("face_track", true)
        set(v) = prefs.edit().putBoolean("face_track", v).apply()

    /** Drótvázas arc (robotszem): finom zöld kontúr a szemek körül és halvány rács. Csak rajzolás, mozgásváltozás nélkül. Alapból ki. */
    var wireframeFace: Boolean
        get() = prefs.getBoolean("wireframe_face", false)
        set(v) = prefs.edit().putBoolean("wireframe_face", v).apply()

    /** Várakozás-jelzés: amíg a válasz készül, pulzálás és gyakoribb pislogás jelzi, hogy a társ dolgozik. Alapból be. */
    var waitingSignal: Boolean
        get() = prefs.getBoolean("waiting_signal", DEFAULT_WAITING_SIGNAL)
        set(v) = prefs.edit().putBoolean("waiting_signal", v).apply()

    /** Magától élő viselkedés: körbenézés, grimaszok, köszönés, rázásra reagálás. */
    var alive: Boolean
        get() = prefs.getBoolean("alive", true)
        set(v) = prefs.edit().putBoolean("alive", v).apply()

    /** Ébresztő szó ("Hé, Szem"): amíg az app nyitva van, folyamatosan figyel, és csak erre a szóra reagál. */
    var wakeWord: Boolean
        get() = prefs.getBoolean("wake_word", false)
        set(v) = prefs.edit().putBoolean("wake_word", v).apply()

    /** Ébresztő szó módban a felismerő nyitó-záró csipogásának némítása (alapból be). */
    var muteBeep: Boolean
        get() = prefs.getBoolean("mute_beep", true)
        set(v) = prefs.edit().putBoolean("mute_beep", v).apply()

    var bigKey: String
        get() = readKey("big_key")
        set(v) = writeKey("big_key", v.trim())

    var bigModel: String
        get() = prefs.getString("big_model", DEFAULT_BIG).orEmpty().ifBlank { DEFAULT_BIG }
        set(v) = prefs.edit().putString("big_model", v.trim()).apply()

    var groqKey: String
        get() = readKey("groq_key")
        set(v) = writeKey("groq_key", v.trim())

    var groqModel: String
        get() = prefs.getString("groq_model", DEFAULT_GROQ).orEmpty().ifBlank { DEFAULT_GROQ }
        set(v) = prefs.edit().putString("groq_model", v.trim()).apply()

    /** Tesztkapcsoló: ha be van kapcsolva, csak az OpenRouter agy válaszol (Gemini és Groq átugrása). Alapból ki. */
    var forceOpenRouter: Boolean
        get() = prefs.getBoolean("force_openrouter", false)
        set(v) = prefs.edit().putBoolean("force_openrouter", v).apply()

    /** Beszélgetések összegzése ülés végén (a nagy aggyal); az ülés szövege kimegy a nagy agyhoz; csak az összefoglaló tárolódik a telefonon. Alapból be. */
    var summarizeChats: Boolean
        get() = prefs.getBoolean("summarize_chats", true)
        set(v) = prefs.edit().putBoolean("summarize_chats", v).apply()

    /** Ellentmondás-ellenőrzés: ha egy új jegyzet ellentmond egy réginek, a társ rákérdez, melyik az igaz. Alapból be. */
    var checkContradictions: Boolean
        get() = prefs.getBoolean("check_contradictions", true)
        set(v) = prefs.edit().putBoolean("check_contradictions", v).apply()

    /** Értesítések olvasása (NotificationListenerService); az értesítés-szöveg csak a telefonon marad, kivéve ha rákérdezel — akkor a felhős agyhoz kerül. Alapból ki. */
    var readNotifications: Boolean
        get() = prefs.getBoolean("read_notifications", false)
        set(v) = prefs.edit().putBoolean("read_notifications", v).apply()

    /** Mely appok értesítéseit olvassa (csomagnevek halmaza). */
    var notifApps: Set<String>
        get() = prefs.getString("notif_apps", DEFAULT_NOTIF_APPS).orEmpty()
            .split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
            .ifEmpty { DEFAULT_NOTIF_APPS.split(",").toSet() }
        set(v) = prefs.edit().putString("notif_apps", v.joinToString(",")).apply()

    /** Feladatkövetés és emlékeztetők főkapcsolója. Alapból be. */
    var remindTasks: Boolean
        get() = prefs.getBoolean("remind_tasks", true)
        set(v) = prefs.edit().putBoolean("remind_tasks", v).apply()

    /** Alapértelmezett előzetes emlékeztetés percekben (0 = pont a határidőkor). */
    var remindBeforeMin: Int
        get() = prefs.getInt("remind_before_min", 0)
        set(v) = prefs.edit().putInt("remind_before_min", v.coerceIn(0, 120)).apply()

    /** Csendes órák az emlékeztetőknél is (23:00–05:00, v1-ben fix, csak kijelzés). */
    var remindQuietHours: String
        get() = prefs.getString("remind_quiet_hours", "23:00–05:00").orEmpty().ifBlank { "23:00–05:00" }
        set(v) = prefs.edit().putString("remind_quiet_hours", v.trim()).apply()

    /** Csendes órák (v1-ben csak kijelzés; éjszaka a proaktív megszólalás néma). */
    var notifQuietHours: String
        get() = prefs.getString("notif_quiet_hours", "23:00–05:00").orEmpty().ifBlank { "23:00–05:00" }
        set(v) = prefs.edit().putString("notif_quiet_hours", v.trim()).apply()

    /** Magától beköszönés főkapcsolója (arcos üdvözlés + reggeli értesítés). Alapból ki. */
    var proactiveHello: Boolean
        get() = prefs.getBoolean("proactive_hello", false)
        set(v) = prefs.edit().putBoolean("proactive_hello", v).apply()

    /** Arcos üdvözlés (csak akkor él, ha a főkapcsoló be van kapcsolva). Alapból be. */
    var proactiveFaceGreeting: Boolean
        get() = prefs.getBoolean("proactive_face_greeting", true)
        set(v) = prefs.edit().putBoolean("proactive_face_greeting", v).apply()

    /** Reggeli értesítés 07:30-kor (csak akkor él, ha a főkapcsoló be van kapcsolva). Alapból ki. */
    var proactiveMorning: Boolean
        get() = prefs.getBoolean("proactive_morning", false)
        set(v) = prefs.edit().putBoolean("proactive_morning", v).apply()

    /** Feladatok említése a köszönésben (csak akkor él, ha a főkapcsoló be van kapcsolva). Alapból be. */
    var proactiveTaskMention: Boolean
        get() = prefs.getBoolean("proactive_task_mention", true)
        set(v) = prefs.edit().putBoolean("proactive_task_mention", v).apply()

    /** Privát emlékek használata (csak a telefonon importált fájlból). Alapból be. */
    var privateKnowledge: Boolean
        get() = prefs.getBoolean("private_knowledge", true)
        set(v) = prefs.edit().putBoolean("private_knowledge", v).apply()

    /** Szerep-jegyzetek használata (emberenkénti hangnem, csak a telefonon kitöltve). Alapból KI: a jegyzet a felhős agyakhoz is eljut, ezért a gazda kapcsolja be tudatosan. */
    var roleNotes: Boolean
        get() = prefs.getBoolean("role_notes", DEFAULT_ROLE_NOTES)
        set(v) = prefs.edit().putBoolean("role_notes", v).apply()

    /** Feltérképezés beszélgetésből: javaslat a szerep-jegyzetre, csak kérésre és jóváhagyással. Alapból ki. */
    var roleMapping: Boolean
        get() = prefs.getBoolean("role_mapping", false)
        set(v) = prefs.edit().putBoolean("role_mapping", v).apply()

    var privateImportedAt: Long
        get() = prefs.getLong("private_imported_at", 0L)
        set(v) = prefs.edit().putLong("private_imported_at", v).apply()

    companion object {
        const val DEFAULT_BIG = "openrouter/free"
        const val DEFAULT_ROLE_NOTES = false
        const val DEFAULT_WAITING_SIGNAL = true
        const val DEFAULT_GROQ = "openai/gpt-oss-120b"
        const val DEFAULT_TTS_MODEL = "gemini-3.8-flash-lite-tts"
        const val DEFAULT_LIVE_MODEL = "gemini-4-live"
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        /** Alapértelmezett értesítés-appok (csomagnevek, vesszővel elválasztva). */
        const val DEFAULT_NOTIF_APPS = "com.facebook.orca,com.whatsapp,com.viber.voip,com.google.android.apps.messaging,com.google.android.gm,com.google.android.dialer"
    }
}
