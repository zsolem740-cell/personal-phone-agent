package hu.szemes.tars

import android.content.Context

/** Egyszerű beállítások (az API-kulcs csak a telefonon, az app saját tárhelyén van). */
class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("szemes_tars", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString("api_key", "").orEmpty()
        set(v) = prefs.edit().putString("api_key", v.trim()).apply()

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

    var geminiTts: Boolean
        get() = prefs.getBoolean("gemini_tts", false)
        set(v) = prefs.edit().putBoolean("gemini_tts", v).apply()

    var geminiVoice: String
        get() = prefs.getString("gemini_voice", "Kore").orEmpty().ifBlank { "Kore" }
        set(v) = prefs.edit().putString("gemini_voice", v).apply()

    var ttsModel: String
        get() = prefs.getString("tts_model", DEFAULT_TTS_MODEL).orEmpty().ifBlank { DEFAULT_TTS_MODEL }
        set(v) = prefs.edit().putString("tts_model", v.trim()).apply()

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
        get() = prefs.getString("big_key", "").orEmpty()
        set(v) = prefs.edit().putString("big_key", v.trim()).apply()

    var bigModel: String
        get() = prefs.getString("big_model", DEFAULT_BIG).orEmpty().ifBlank { DEFAULT_BIG }
        set(v) = prefs.edit().putString("big_model", v.trim()).apply()

    var groqKey: String
        get() = prefs.getString("groq_key", "").orEmpty()
        set(v) = prefs.edit().putString("groq_key", v.trim()).apply()

    var groqModel: String
        get() = prefs.getString("groq_model", DEFAULT_GROQ).orEmpty().ifBlank { DEFAULT_GROQ }
        set(v) = prefs.edit().putString("groq_model", v.trim()).apply()

    /** Tesztkapcsoló: ha be van kapcsolva, csak az OpenRouter agy válaszol (Gemini és Groq átugrása). Alapból ki. */
    var forceOpenRouter: Boolean
        get() = prefs.getBoolean("force_openrouter", false)
        set(v) = prefs.edit().putBoolean("force_openrouter", v).apply()

    /** Beszélgetések összegzése ülés végén (a nagy aggyal); csak a telefonon tárolódik. Alapból be. */
    var summarizeChats: Boolean
        get() = prefs.getBoolean("summarize_chats", true)
        set(v) = prefs.edit().putBoolean("summarize_chats", v).apply()

    /** Ellentmondás-ellenőrzés: ha egy új jegyzet ellentmond egy réginek, a társ rákérdez, melyik az igaz. Alapból be. */
    var checkContradictions: Boolean
        get() = prefs.getBoolean("check_contradictions", true)
        set(v) = prefs.edit().putBoolean("check_contradictions", v).apply()

    /** Értesítések olvasása (NotificationListenerService); az értesítés-szöveg csak a telefonon marad. Alapból ki. */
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

    companion object {
        const val DEFAULT_BIG = "openrouter/free"
        const val DEFAULT_GROQ = "llama-3.3-70b-versatile"
        const val DEFAULT_TTS_MODEL = "gemini-3.8-flash-lite-tts"
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        /** Alapértelmezett értesítés-appok (csomagnevek, vesszővel elválasztva). */
        const val DEFAULT_NOTIF_APPS = "com.facebook.orca,com.whatsapp,com.viber.voip,com.google.android.apps.messaging,com.google.android.gm,com.google.android.dialer"
    }
}
