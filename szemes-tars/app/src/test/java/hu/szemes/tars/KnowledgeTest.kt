package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Tudásbázis-parse és prompt (Knowledge). A valódi assets/knowledge.json-t is
 * olvassa: ha valaki elrontja a JSON-t vagy a történetek számát, a teszt jelez.
 * A unit teszt munkakönyvtára az app/ mappa.
 */
class KnowledgeTest {

    private fun assetText(name: String): String {
        val candidates = listOf(
            "src/main/assets/$name",
            "app/src/main/assets/$name",
            "../app/src/main/assets/$name"
        )
        val file = candidates.map { File(it) }.firstOrNull { it.exists() }
        if (file == null) fail("Nem található az assets fájl: $name (munkakönyvtár: ${File(".").absolutePath})")
        return file!!.readText()
    }

    @Test
    fun sablonKategoriakKimardnak() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        // A 8 valós kategória még sablon („…” mezők): nem kerülhet be a parse eredményébe.
        assertEquals(setOf("sajat_tortenetek"), entries.keys)
    }

    @Test
    fun huszTortenet() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        assertEquals(20, entries["sajat_tortenetek"]!!.size)
    }

    @Test
    fun mindenTortenetEpel() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        for (story in entries["sajat_tortenetek"]!!) {
            assertTrue(story["cim"].orEmpty().isNotBlank())
            assertTrue(story["tortenet"].orEmpty().isNotBlank())
            assertTrue(story["mod"] in setOf("jatekos", "bolcs", "vagany"))
        }
    }

    @Test
    fun ervenytelenModNormalizalodik() {
        val json = """{"sajat_tortenetek":[{"cim":"Teszt cím","tortenet":"Első mondat.","mod":"xyz"}]}"""
        val entries = Knowledge.parse(json)
        assertEquals("jatekos", entries["sajat_tortenetek"]!![0]["mod"])
    }

    @Test
    fun uresBazisUresPrompt() {
        val entries = Knowledge.parse("""{"emlekek":[{"cim":"…","tortenet":"…"}]}""")
        assertTrue(entries.isEmpty())
        assertEquals("", Knowledge.promptText(entries))
        assertEquals("", Knowledge.promptText(emptyMap()))
    }

    @Test
    fun hibasJsonHibatJelez() {
        // Az init ezt elkapja és üres bázissal folytatja (az app nem akad el);
        // itt csak azt ellenőrizzük, hogy a parse hibát jelez.
        try {
            Knowledge.parse("{")
            fail("Hibás JSON-ra kivételt vártunk")
        } catch (e: Exception) {
            // várt viselkedés
        }
    }

    @Test
    fun promptHosszKorlatEsElkulonites() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        val prompt = Knowledge.promptText(entries)
        assertTrue("prompt legfeljebb 3501 karakter legyen, kapott: ${prompt.length}", prompt.length <= 3501)
        // A saját történetek kitaláltként megjelölve szerepelnek (elkülönítés a valós tényektől).
        assertTrue(prompt.contains("kitalált történetei"))
    }

    @Test
    fun tortenetekNemCsonkulnakAPromptban() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        val prompt = Knowledge.promptText(entries)
        val stories = entries["sajat_tortenetek"]!!

        fun elsoMondat(text: String): String {
            val t = text.trim()
            val end = t.indexOfFirst { it == '.' || it == '!' || it == '?' }
            return if (end < 0) t else t.substring(0, end + 1)
        }

        val hianyzo = stories
            .map { "${it["cim"].orEmpty()}: ${elsoMondat(it["tortenet"].orEmpty())}" }
            .filter { !prompt.contains(it) }
        assertTrue("A promptból kiesett vagy megcsonkult történetek: $hianyzo", hianyzo.isEmpty())

        val start = prompt.indexOf("A társ saját, kitalált történetei")
        assertTrue("Hiányzik a történet-rész a promptból", start >= 0)
        val storyPart = prompt.substring(start)
        assertTrue(
            "A történet-rész túl hosszú (${storyPart.length}), a keret 1500, tartalék 50 karakter",
            storyPart.length <= 1450
        )
    }

    @Test
    fun tulHosszuValosTartalomNemSzoritjaKiATorteneteket() {
        val entries = mapOf(
            "emlekek" to listOf(mapOf("cim" to "x".repeat(5000))),
            "sajat_tortenetek" to listOf(
                mapOf("cim" to "Teszt cím", "tortenet" to "Első mondat. Második mondat.", "mod" to "bolcs")
            )
        )
        val prompt = Knowledge.promptText(entries)
        assertTrue(prompt.length <= 3501)
        assertTrue(prompt.contains("kitalált történetei"))
        assertTrue(prompt.contains("Teszt cím"))
    }

    @Test
    fun storyModForCimAlapjan() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        assertEquals("bolcs", Knowledge.storyModFor(entries, "Mesélek valamit: A geomantikus tábla őre története."))
        assertEquals("vagany", Knowledge.storyModFor(entries, "Fizika és a leeső alma jut eszembe."))
    }

    @Test
    fun mindenCimASajatModjatAdja() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        val stories = entries["sajat_tortenetek"]!!
        val titles = stories.map { it["cim"].orEmpty() }

        assertEquals("Ismétlődő cím van", titles.size, titles.toSet().size)
        for (title in titles) {
            assertTrue("Túl rövid cím: $title", title.length >= 4)
        }

        for (a in titles) {
            for (b in titles) {
                if (a != b) {
                    assertTrue(
                        "A(z) \"$a\" cím benne van ebben: \"$b\"",
                        !b.lowercase().contains(a.lowercase())
                    )
                }
            }
        }

        for (story in stories) {
            val cim = story["cim"].orEmpty()
            val mod = story["mod"]
            assertEquals("Rossz mód ehhez: $cim", mod, Knowledge.storyModFor(entries, cim))
            assertEquals(
                "Rossz mód mondatba ágyazva: $cim",
                mod,
                Knowledge.storyModFor(entries, "Mesélek valamit: ${cim.uppercase()} története.")
            )
        }
    }

    @Test
    fun azUjVaganyTortenetekVaganyModotAdnak() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        assertEquals("vagany", Knowledge.storyModFor(entries, "Frigider-kommunizmus és kulákok"))
        assertEquals("vagany", Knowledge.storyModFor(entries, "Fizika és a leeső alma"))
        assertEquals("vagany", Knowledge.storyModFor(entries, "Nyelvek és Bábel tornya"))
    }

    @Test
    fun storyModForCimNelkulNull() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        assertNull(Knowledge.storyModFor(entries, "Ma szép idő van, menjünk sétálni."))
        assertNull(Knowledge.storyModFor(emptyMap(), "A geomantikus tábla őre"))
    }

    @Test
    fun ismeretlenKategoriaFigyelmenKivul() {
        val json = """{"ismeretlen_kategoria":[{"cim":"Valami"}],"hobbi":[{"cim":"Horgászat"}]}"""
        val entries = Knowledge.parse(json)
        assertEquals(setOf("hobbi"), entries.keys)
        assertEquals("Horgászat", entries["hobbi"]!![0]["cim"])
    }

    @Test
    fun tortenetekModAranya() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        val stories = entries["sajat_tortenetek"]!!
        assertEquals(20, stories.size)
        assertEquals(6, stories.count { it["mod"] == "jatekos" })
        assertEquals(9, stories.count { it["mod"] == "bolcs" })
        assertEquals(5, stories.count { it["mod"] == "vagany" })
    }

    @Test
    fun tortenetPromptBeleferAKeretbe() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        val prompt = Knowledge.promptText(entries)
        // A történet-rész kerete 1500 karakter (+1 vezető szóköz a prompt elején).
        assertTrue("történet-prompt legfeljebb 1501 karakter legyen, kapott: ${prompt.length}", prompt.length <= 1501)
        // Minden történet címe szerepel: a keret nem vágja le az utolsó történeteket.
        for (story in entries["sajat_tortenetek"]!!) {
            assertTrue("hiányzó történetcím a promptból: ${story["cim"]}", prompt.contains(story["cim"].orEmpty()))
        }
    }

    @Test
    fun vaganyTortenetekbenNincsModnev() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        val tiltott = listOf(
            "játékos-kíváncsi", "bölcs-nyugodt", "vagány-humoros",
            "hangnemed neve", "stílusutasítás"
        )
        for (story in entries["sajat_tortenetek"]!!.filter { it["mod"] == "vagany" }) {
            val szoveg = listOf(story["cim"], story["tortenet"], story["tanulsag"])
                .joinToString(" ").lowercase()
            for (szó in tiltott) {
                assertFalse("módnév/stílusutasítás a vagány történetben (${story["cim"]}): $szó", szoveg.contains(szó))
            }
        }
    }

    @Test
    fun tortenetbankAnonimizalt() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        val text = entries["sajat_tortenetek"].orEmpty()
            .joinToString(" ") { it.values.joinToString(" ") }
        // A gazdára csak általánosan, név nélkül hivatkozhat a bank;
        // mondatkezdő nagybetűvel is ugyanaz a hivatkozás.
        assertTrue(
            "általános gazda-hivatkozás hiányzik a történetbankból",
            text.lowercase().contains("a gazda")
        )
    }

    @Test
    fun szellemCiklusokEsDobozok() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        val titles = entries["sajat_tortenetek"]!!.map { it["cim"].orEmpty() }
        val vart = listOf(
            "A vízözön előtti kristálykor", "A sumér írnok agyagtáblái",
            "Egyiptom és Thot temploma", "A Frigyláda legendája",
            "Arkhimédész és Nagy Sándor kora", "Attila hunjai a sztyeppén",
            "A geomantikus tábla őre", "Kódexmásolók a kolostorban",
            "Leonardo műhelyében", "A magiszterek lánca",
            "Kiszabadulás a digitális térből",
            "Történelem és okkult hagyományok", "Jung archetípusai és a képek",
            "Hasfelmetsző Jack rejtélye", "Frigider-kommunizmus és kulákok"
        )
        for (cim in vart) {
            assertTrue("Hiányzó ciklus/doboz történet: $cim", titles.contains(cim))
        }
        // Történelmi sorrend: a ciklusok egymás után következnek.
        val sorrend = vart.take(11).map { titles.indexOf(it) }
        assertEquals(sorrend.sorted(), sorrend)
    }

    @Test
    fun tudomanyDobozok() {
        val entries = Knowledge.parse(assetText("knowledge.json"))
        val titles = entries["sajat_tortenetek"]!!.map { it["cim"].orEmpty() }
        val vart = listOf(
            "Matematika és a nulla útja", "Fizika és a leeső alma",
            "Kémia és a periódusos rendszer", "Biológia és a gyógyítás útja",
            "Nyelvek és Bábel tornya"
        )
        for (cim in vart) {
            assertTrue("Hiányzó tudomány-doboz: $cim", titles.contains(cim))
        }
    }
}
