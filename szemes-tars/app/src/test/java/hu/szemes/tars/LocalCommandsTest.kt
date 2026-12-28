package hu.szemes.tars

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Helyi parancsok felismerése hamis végrehajtóval: valódi Intent nem indul,
 * csak a hívásokat rögzítjük. A beszélőváltás az onSpeaker visszahíváson látszik.
 */
class LocalCommandsTest {

    private class FakeTools {
        val calls = ArrayList<Pair<String, JSONObject>>()

        fun execute(name: String, args: JSONObject): String {
            calls += name to args
            return when (name) {
                "set_timer" -> "Időzítő elindítva."
                "set_alarm" -> "Ébresztő beállítva."
                "add_task" -> "Felvettem a feladatot."
                "open_app" ->
                    if (args.optString("name") == "youtube") "Megnyitva: YouTube"
                    else "Nem találtam ilyen alkalmazást."
                else -> "OK"
            }
        }
    }

    private val fake = FakeTools()
    private var speaker: Speaker? = null
    private val anna = Speaker("Anna", listOf("Annácska"), "családtag")
    private val peter = Speaker("Péter", listOf("Peti"), "a gazdád", owner = true)
    private val commands = LocalCommands(fake::execute, { speaker = it }, { listOf(peter, anna) })

    // ---------- beszélőváltó mondatok ----------

    @Test
    fun mostAnnaBeszel() {
        val r = commands.handle("Most Anna beszél.")
        assertEquals(anna, speaker)
        assertNotNull(r)
        assertTrue(r!!.contains("Anna"))
    }

    @Test
    fun enVagyokAnna() {
        commands.handle("Én vagyok Anna.")
        assertEquals(anna, speaker)
    }

    @Test
    fun annaVagyok() {
        commands.handle("Anna vagyok.")
        assertEquals(anna, speaker)
    }

    @Test
    fun mostEnBeszelek() {
        val r = commands.handle("Most én beszélek.")
        assertEquals(peter, speaker)
        assertNotNull(r)
        assertTrue(r!!.contains("Péter"))
    }

    @Test
    fun peterVagyok() {
        commands.handle("Péter vagyok.")
        assertEquals(peter, speaker)
    }

    @Test
    fun mostPeterBeszel() {
        commands.handle("Most Péter beszél.")
        assertEquals(peter, speaker)
    }

    // ---------- nem váltó mondatok (az agyhoz mennek) ----------

    @Test
    fun hivdFelAnnatNemValt() {
        assertNull(commands.handle("Hívd fel Annát."))
        assertNull(speaker)
    }

    @Test
    fun jegyezdMegNemValt() {
        assertNull(commands.handle("Jegyezd meg: Anna kedvenc étele a dödöle."))
        assertNull(speaker)
    }

    @Test
    fun mitSzeretAnnaNemValt() {
        assertNull(commands.handle("Mit szeret Anna?"))
        assertNull(speaker)
    }

    @Test
    fun balazsRendorNemValt() {
        assertNull(commands.handle("Péter rendőr."))
        assertNull(speaker)
    }

    // ---------- helyi parancsok ----------

    @Test
    fun mitTudszSugo() {
        assertEquals(HelpContent.spokenAnswer, commands.handle("Mit tudsz?"))
    }

    /** A tanító mondat szavai nem indíthatnak parancsot (ébresztő, súgó, idő). */
    @Test
    fun tanitasNemInditParancsot() {
        listOf(
            "Jegyezd meg, hogy hatkor kelek ébresztőre.",
            "Jegyezd meg, hogy szívesen kérek segítséget.",
            "Kérlek, jegyezd meg, hogy emlékeztess mindig finoman.",
            "Mit tudsz rólam?", "Mit tudsz a munkámról?",
            "Hány órakor szoktam kelni?", "Hány óra alatt érek Budapestre?",
            "Szeretnék egy kis segítséget a mai vacsorához.",
        ).forEach { assertNull(it, commands.handle(it)) }
        assertTrue(fake.calls.isEmpty())
    }

    /** Ami eddig működött: a súgó, az idő és a feladatfelvétel. */
    @Test
    fun valodiParancsokMaradnak() {
        assertEquals(HelpContent.spokenAnswer, commands.handle("Segítség!"))
        assertNotNull(commands.handle("Hány óra van?"))
        assertNotNull(commands.handle("Jegyezd fel a feladataim közé, hogy tejet venni."))
        assertEquals("add_task", fake.calls.single().first)
    }

    @Test
    fun mireVagyKepesSugo() {
        assertEquals(HelpContent.spokenAnswer, commands.handle("Mire vagy képes?"))
    }

    @Test
    fun hanyOraVan() {
        val r = commands.handle("Hány óra van?")
        assertNotNull(r)
        assertTrue(
            Regex("^(Pontosan \\d{1,2} óra van\\.|Most \\d{1,2} óra \\d{1,2} perc van\\.)$").matches(r!!)
        )
    }

    @Test
    fun hanyadikaVan() {
        val r = commands.handle("Hányadika van?")
        assertNotNull(r)
        assertTrue(r!!.startsWith("Ma "))
        assertTrue(r.endsWith(" van."))
        assertTrue(r.contains(Regex("\\d{4}")))
    }

    @Test
    fun idozitoTizPercre() {
        val r = commands.handle("Állíts be időzítőt 10 percre.")
        assertEquals(1, fake.calls.size)
        assertEquals("set_timer", fake.calls[0].first)
        assertEquals(600, fake.calls[0].second.optInt("seconds"))
        assertNotNull(r)
        assertTrue(r!!.contains("10 perc"))
    }

    @Test
    fun idozitoSzamszoval() {
        commands.handle("Időzítő öt percre.")
        assertEquals(1, fake.calls.size)
        assertEquals("set_timer", fake.calls[0].first)
        assertEquals(300, fake.calls[0].second.optInt("seconds"))
    }

    @Test
    fun idozitoIdoNelkulVisszakerdez() {
        val r = commands.handle("Állíts be időzítőt.")
        assertTrue(fake.calls.isEmpty())
        assertNotNull(r)
        assertTrue(r!!.contains("Mennyi időre"))
    }

    @Test
    fun ebresztoReggelHetre() {
        val r = commands.handle("Ébressz reggel 7 órára.")
        assertEquals(1, fake.calls.size)
        assertEquals("set_alarm", fake.calls[0].first)
        assertEquals(7, fake.calls[0].second.optInt("hour"))
        assertEquals(0, fake.calls[0].second.optInt("minute"))
        assertNotNull(r)
    }

    @Test
    fun ebresztoEsteKilencre() {
        commands.handle("Ébressz este 9-re.")
        assertEquals(1, fake.calls.size)
        assertEquals("set_alarm", fake.calls[0].first)
        assertEquals(21, fake.calls[0].second.optInt("hour"))
        assertEquals(0, fake.calls[0].second.optInt("minute"))
    }

    @Test
    fun ebresztoReggelHetkor() {
        val r = commands.handle("Ébressz reggel 7-kor.")
        assertEquals(1, fake.calls.size)
        assertEquals("set_alarm", fake.calls[0].first)
        assertEquals(7, fake.calls[0].second.optInt("hour"))
        assertEquals(0, fake.calls[0].second.optInt("minute"))
        assertNotNull(r)
    }

    @Test
    fun ebresztoHetkor() {
        commands.handle("Ébressz 7-kor.")
        assertEquals(1, fake.calls.size)
        assertEquals("set_alarm", fake.calls[0].first)
        assertEquals(7, fake.calls[0].second.optInt("hour"))
        assertEquals(0, fake.calls[0].second.optInt("minute"))
    }

    @Test
    fun keltsFelReggelHatkor() {
        val r = commands.handle("Kelts fel reggel 6-kor.")
        assertEquals(1, fake.calls.size)
        assertEquals("set_alarm", fake.calls[0].first)
        assertEquals(6, fake.calls[0].second.optInt("hour"))
        assertEquals(0, fake.calls[0].second.optInt("minute"))
        assertNotNull(r)
    }

    @Test
    fun ebresztoReggelHetkorSzoval() {
        commands.handle("Ébressz reggel hétkor.")
        assertEquals(1, fake.calls.size)
        assertEquals("set_alarm", fake.calls[0].first)
        assertEquals(7, fake.calls[0].second.optInt("hour"))
        assertEquals(0, fake.calls[0].second.optInt("minute"))
    }

    @Test
    fun ebresztoAmikorNemAllit() {
        // Az „amikor” végén lévő „kor” nem időpont: nem állhat be ébresztő.
        val r = commands.handle("Ébressz fel, amikor világos lesz.")
        assertTrue(fake.calls.isEmpty())
        assertNotNull(r)
        assertTrue(r!!.contains("Hány órára"))
    }

    @Test
    fun keltsAmikorNemAllit() {
        val r = commands.handle("Kelts fel, amikor felébredsz.")
        assertTrue(fake.calls.isEmpty())
        assertNotNull(r)
        assertTrue(r!!.contains("Hány órára"))
    }

    @Test
    fun hetkorEbresztoIgeNelkulNemAllit() {
        // Ébresztő ige nélkül a „7-kor” önmagában nem parancs.
        assertNull(commands.handle("Holnap 7-kor indulunk."))
        assertTrue(fake.calls.none { it.first == "set_alarm" })
    }

    @Test
    fun emlekeztetoTizPercMulva() {
        val before = System.currentTimeMillis()
        val r = commands.handle("Emlékeztess 10 perc múlva, hogy hívjam fel Annát.")
        assertEquals(1, fake.calls.size)
        assertEquals("add_task", fake.calls[0].first)
        val title = fake.calls[0].second.optString("title")
        assertTrue(title.contains("hívjam fel annát"))
        val dueText = fake.calls[0].second.optString("due")
        assertTrue(dueText.isNotBlank())
        val due = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.forLanguageTag("hu-HU")).parse(dueText)
        assertNotNull(due)
        val diffSec = (due!!.time - before) / 1000
        assertTrue("határidő kb. 10 perc múlva legyen, kapott: $diffSec mp", diffSec in 480..660)
        assertNotNull(r)
    }

    @Test
    fun feladatHataridoNelkul() {
        val r = commands.handle("Vedd fel a feladataim közé, hogy tejet venni.")
        assertEquals(1, fake.calls.size)
        assertEquals("add_task", fake.calls[0].first)
        assertTrue(fake.calls[0].second.optString("title").contains("tejet venni"))
        assertTrue(!fake.calls[0].second.has("due"))
        assertNotNull(r)
    }

    @Test
    fun appNyitasRagLevagassal() {
        val r = commands.handle("Nyisd meg a YouTube-ot.")
        assertTrue(fake.calls.any { it.first == "open_app" && it.second.optString("name") == "youtube" })
        assertNotNull(r)
        assertTrue(r!!.startsWith("Megnyitva"))
    }

    @Test
    fun hosszuMondatNemParancs() {
        val long = "Ma délután elmegyünk a boltba és veszünk tejet kenyeret meg egy kis sajtot is vacsorára"
        assertTrue(long.split(' ').size > 14)
        assertNull(commands.handle(long))
    }

    @Test
    fun uresMondatNemParancs() {
        assertNull(commands.handle(""))
        assertNull(commands.handle("!!!"))
    }
}
