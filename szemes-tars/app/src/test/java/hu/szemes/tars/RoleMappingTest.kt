package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Feltérképezés (szerepek 3. ciklus) tesztjei, kitalált nevekkel és példákkal. */
class RoleMappingTest {

    @Test
    fun csakErosJelKerulJavaslatba() {
        val reply = """
            {"mod":{"ertek":"bolcs","bizonyossag":"eros"},
             "hangnem":{"ertek":"nyugodtan, kevés viccel","bizonyossag":"kozepes"},
             "erdeklodes":{"ertek":"sakk és történelem","bizonyossag":"eros"},
             "kerulendo":{"ertek":"politika","bizonyossag":"eros"}}
        """.trimIndent()
        val suggestion = RoleMapping.parseBrainReply(reply)!!
        assertEquals("bolcs", suggestion.fields[RoleMapping.Field.MOD])
        assertEquals("sakk és történelem", suggestion.fields[RoleMapping.Field.ERDEKLODES])
        // Közepes bizonyosság és a kerülendő mező nem kerül javaslatba.
        assertFalse(suggestion.fields.containsKey(RoleMapping.Field.HANGNEM))
        assertEquals(2, suggestion.fields.size)
    }

    @Test
    fun serultValaszNincsJavaslat() {
        assertNull(RoleMapping.parseBrainReply("ez nem json"))
        assertNull(RoleMapping.parseBrainReply(""))
        assertNull(
            RoleMapping.parseBrainReply(
                """{"mod":{"ertek":"ismeretlen","bizonyossag":"eros"}}"""
            )
        )
        assertNull(
            RoleMapping.parseBrainReply(
                """{"hangnem":{"ertek":"viccesen","bizonyossag":"gyenge"}}"""
            )
        )
    }

    @Test
    fun hosszhatarok() {
        val reply = """{"hangnem":{"ertek":"${"x".repeat(500)}","bizonyossag":"eros"}}"""
        val suggestion = RoleMapping.parseBrainReply(reply)!!
        assertEquals(
            RoleNotes.MAX_HANGNEM,
            suggestion.fields[RoleMapping.Field.HANGNEM]?.length,
        )
    }

    @Test
    fun meglevoEsElvetettNemTerVissza() {
        val suggestion = RoleMapping.Suggestion(
            mapOf(
                RoleMapping.Field.HANGNEM to "nyugodtan",
                RoleMapping.Field.ERDEKLODES to "sakk",
            )
        )
        val existing = RoleNote(hangnem = "nyugodtan")
        val rejected = setOf(RoleMapping.fingerprint(RoleMapping.Field.ERDEKLODES, "sakk"))
        assertNull(RoleMapping.filtered(suggestion, existing, rejected))
        val kept = RoleMapping.filtered(suggestion, existing, emptySet())!!
        assertEquals(1, kept.fields.size)
        assertEquals("sakk", kept.fields[RoleMapping.Field.ERDEKLODES])
    }

    @Test
    fun jovahagyottMezoBeirasaTobbiValtozatlan() {
        val note = RoleNote("jatekos", "viccesen", "zene", "politika")
        val updated = RoleMapping.applyField(note, RoleMapping.Field.HANGNEM, "nyugodtan")
        assertEquals("jatekos", updated.mod)
        assertEquals("nyugodtan", updated.hangnem)
        assertEquals("zene", updated.erdeklodes)
        // A kerülendő mezőt az elemzés nem írhatja át.
        assertEquals("politika", updated.kerulendo)
    }

    @Test
    fun fokapcsoloEsNapiKorlat() {
        assertFalse(RoleMapping.canAnalyze(enabled = false, today = "2026-12-13", lastDay = null))
        assertTrue(RoleMapping.canAnalyze(enabled = true, today = "2026-12-13", lastDay = null))
        assertFalse(
            RoleMapping.canAnalyze(enabled = true, today = "2026-12-13", lastDay = "2026-12-13")
        )
        assertTrue(
            RoleMapping.canAnalyze(enabled = true, today = "2026-12-14", lastDay = "2026-12-13")
        )
    }

    @Test
    fun hangosKeresFelismerese() {
        assertFalse(RoleMapping.isRequest("Mit jegyeztél meg rólam?"))
        assertTrue(RoleMapping.isRequest("térképezz fel"))
        assertFalse(RoleMapping.isRequest("mesélj egy történetet"))
    }

    @Test
    fun taroloKorbejarasEsSerultFajl() {
        val store = RoleMapping.Store(
            pending = mapOf(
                RoleNotes.key("Péter") to RoleMapping.Suggestion(
                    mapOf(RoleMapping.Field.HANGNEM to "nyugodtan")
                )
            ),
            rejected = mapOf(RoleNotes.key("Péter") to setOf("abc123")),
            lastDay = mapOf(RoleNotes.key("Péter") to "2026-12-13"),
        )
        val (parsed, error) = RoleMapping.parseStore(RoleMapping.serializeStore(store))
        assertFalse(error)
        assertEquals(
            "nyugodtan",
            parsed.pending[RoleNotes.key("peter")]?.fields?.get(RoleMapping.Field.HANGNEM),
        )
        assertEquals(setOf("abc123"), parsed.rejected[RoleNotes.key("Péter")])
        assertEquals("2026-12-13", parsed.lastDay[RoleNotes.key("Péter")])

        val (empty, serult) = RoleMapping.parseStore("ez nem json")
        assertTrue(empty.pending.isEmpty())
        assertTrue(serult)
    }
}
