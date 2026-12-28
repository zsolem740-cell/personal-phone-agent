package hu.szemes.tars

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

/**
 * AI-router. Online: Gemini, majd Groq, majd OpenRouter (csak ha van hozzá kulcs), végül a helyi modell.
 * Ha egy szolgáltató 429-et ad (kvóta) vagy időtúllépés van, rövid szünetet kap, és a következő kérések
 * ki sem próbálják, így nem a hibára várunk újra és újra. Minden próbálkozás a DiagLog-ba kerül.
 */
class HybridBrain(
    private val context: Context,
    private val cloud: Brain,
    private val local: Brain,
    private val backup: Brain? = null,
    private val settings: Settings? = null,
    private val third: Brain? = null,
) : Brain {

    init {
        DiagLog.init(context)
        Personality.init(context)
        Knowledge.init(context)
        TaleWorld.init(context)
        TradeWorld.init(context)
        GardenWorld.init(context)
        ForestWorld.init(context)
        WildlifeWorld.init(context)
    }

    @Volatile
    var lastUsedOnline = true
        private set

    /** A legutóbbi visszaesés rövid oka (üres, ha az első felhős agy rendben válaszolt). */
    @Volatile
    var lastError: String = ""
        private set

    private class Slot(val name: String, val brain: Brain, val enabled: () -> Boolean, val timeoutMs: Long)

    private val slots: List<Slot> = buildList {
        add(Slot("Gemini", cloud, { true }, 25_000))
        if (backup != null) add(Slot("Groq", backup, { settings?.groqKey?.isNotBlank() == true }, 20_000))
        if (third != null) add(Slot("OpenRouter", third, { settings?.bigKey?.isNotBlank() == true }, 25_000))
    }

    /** Szolgáltató neve -> mikorig kihagyjuk (ms, rendszeridő). */
    private val pausedUntil = ConcurrentHashMap<String, Long>()

    private fun reason(e: Throwable) = (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(120)

    private fun hasNet(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override suspend fun reply(history: List<Message>, userText: String): String {
        val notes = mutableListOf<String>()
        // Tesztkapcsoló: ha be van kapcsolva, csak az OpenRouter slot próbálkozik,
        // a Gemini és a Groq átugrása. Hibánál / kulcs hiányában a helyi modell
        // válaszol, a normál sorrend ilyenkor sem tér vissza.
        val forcedOpenRouter = settings?.forceOpenRouter == true
        val activeSlots = if (forcedOpenRouter) slots.filter { it.name == "OpenRouter" } else slots
        if (forcedOpenRouter && activeSlots.none { it.enabled() }) notes += "csak OpenRouter teszt: nincs OpenRouter kulcs"
        if (hasNet()) {
            for (s in activeSlots) {
                if (!s.enabled()) continue
                val left = (pausedUntil[s.name] ?: 0L) - System.currentTimeMillis()
                if (left > 0) {
                    DiagLog.skip(s.name, "szünet még ${left / 1000} s")
                    notes += "${s.name}: szünet"
                    continue
                }
                val t0 = System.currentTimeMillis()
                try {
                    val r = withTimeout(s.timeoutMs) { s.brain.reply(history, userText) }
                    DiagLog.ok(s.name, System.currentTimeMillis() - t0)
                    lastUsedOnline = true
                    lastError = if (notes.isEmpty()) "" else notes.joinToString(" | ") + " → ${s.name} válaszolt"
                    return r
                } catch (_: TimeoutCancellationException) {
                    // a withTimeout kivétele CancellationException leszármazott: ezt NEM dobjuk tovább, visszaesünk
                    DiagLog.fail(s.name, System.currentTimeMillis() - t0, "időtúllépés")
                    pausedUntil[s.name] = System.currentTimeMillis() + 20_000
                    notes += "${s.name}: időtúllépés"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val why = reason(e)
                    DiagLog.fail(s.name, System.currentTimeMillis() - t0, why)
                    if (why.contains("429")) pausedUntil[s.name] = System.currentTimeMillis() + 60_000
                    notes += "${s.name}: $why"
                }
            }
        } else {
            DiagLog.add("nincs internet, helyi modell")
            notes += "nincs internet"
        }
        lastUsedOnline = false
        lastError = notes.joinToString(" | ")
        val t1 = System.currentTimeMillis()
        return try {
            val r = local.reply(history, userText)
            DiagLog.ok("Helyi", System.currentTimeMillis() - t1)
            r
        } catch (_: TimeoutCancellationException) {
            DiagLog.fail("Helyi", System.currentTimeMillis() - t1, "időtúllépés")
            lastError += " | helyi: időtúllépés"
            "Most nem érem el az okos agyamat. Próbáld újra egy kicsit később."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DiagLog.fail("Helyi", System.currentTimeMillis() - t1, reason(e))
            lastError += " | helyi: " + reason(e)
            "Most nem érem el az okos agyamat. Próbáld újra egy kicsit később."
        }
    }
}

