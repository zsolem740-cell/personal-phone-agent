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

    companion object {
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
    }
}
