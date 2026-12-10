package hu.szemes.tars

import android.content.Context
import android.content.Intent
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnosztikai napló: szolgáltatóváltások, hibák, válaszidők.
 * Nem tartalmaz API-kulcsot és beszélgetés-szöveget; a hibaüzenetekből a kulcsszerű részek kimaradnak.
 */
object DiagLog {
    private const val MAX_LINES = 300
    private const val MAX_BYTES = 100_000L
    private val lines = ArrayDeque<String>()
    private var file: File? = null
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)
    private val secret = Regex("(AIza[0-9A-Za-z_\\-]{20,}|gsk_[0-9A-Za-z]{20,}|sk-or-[0-9A-Za-z_\\-]{20,}|Bearer\\s+\\S+|key=[^&\\s]+)")

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "diag.log")
        file = f
        try {
            if (f.exists()) f.readLines().takeLast(MAX_LINES).forEach { lines.addLast(it) }
        } catch (_: Exception) {
        }
    }

    fun redact(s: String): String = s.replace(secret, "***")

    @Synchronized
    fun add(text: String) {
        val line = fmt.format(Date()) + " " + redact(text).replace('\n', ' ').take(300)
        lines.addLast(line)
        while (lines.size > MAX_LINES) lines.removeFirst()
        val f = file ?: return
        try {
            f.appendText(line + "\n")
            if (f.length() > MAX_BYTES) f.writeText(lines.joinToString("\n") + "\n")
        } catch (_: Exception) {
        }
    }

    fun ok(provider: String, ms: Long) = add("OK     $provider $ms ms")
    fun fail(provider: String, ms: Long, reason: String) = add("HIBA   $provider $ms ms: $reason")
    fun skip(provider: String, why: String) = add("KIHAGY $provider: $why")

    @Synchronized
    fun text(): String = if (lines.isEmpty()) "(üres napló)" else lines.joinToString("\n")

    /** Megosztás (levél, üzenet, vágólap stb.) az Android megosztó ablakán át. */
    fun share(context: Context) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Szemes társ diagnosztikai napló")
            putExtra(Intent.EXTRA_TEXT, "Szemes társ diagnosztikai napló\n\n" + text())
        }
        context.startActivity(Intent.createChooser(send, "Napló megosztása").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
