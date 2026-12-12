package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateKnowledgeTest {
    @Test
    fun ervenyesPrivatesFajl() {
        val r = PrivateKnowledge.validate(
            """{"private_knowledge_version":1,"emlekek":[{"cim":"Teszt","tortenet":"Kitalált példa"}],
               "beszelok":[{"nev":"Péter","becenevek":["Peti"],"szerep":"a gazdád"}]}"""
        )
        assertTrue(r is PrivateKnowledge.Result.Ok)
        val data = (r as PrivateKnowledge.Result.Ok).data
        assertEquals(1, data.entryCount)
        assertEquals("Péter", data.speakers[0].name)
        assertTrue(data.speakers[0].owner)
    }

    @Test
    fun sajatTortenetTiltott() {
        val r = PrivateKnowledge.validate("""{"sajat_tortenetek":[]}""")
        assertTrue(r is PrivateKnowledge.Result.Error)
    }

    @Test
    fun ismeretlenKategoriaTiltott() {
        val r = PrivateKnowledge.validate("""{"titok":[{"cim":"x"}]}""")
        assertTrue(r is PrivateKnowledge.Result.Error)
    }

    @Test
    fun hibasJsonElutasitva() {
        assertTrue(PrivateKnowledge.validate("nem json") is PrivateKnowledge.Result.Error)
    }

    @Test
    fun osszefesulesEgeszBejegyzesekkel() {
        val priv = mapOf("emlekek" to listOf(mapOf("cim" to "A", "tortenet" to "rövid")))
        val (text, omitted) = PrivateKnowledge.realPrompt(emptyMap(), priv, 2000)
        assertTrue(text.contains("rövid"))
        assertEquals(0, omitted)
        val long = mapOf("emlekek" to listOf(mapOf("cim" to "B", "tortenet" to "x".repeat(500))))
        val (text2, omitted2) = PrivateKnowledge.realPrompt(emptyMap(), long, 200)
        assertEquals("", text2)
        assertEquals(1, omitted2)
    }

    @Test
    fun kikapcsoltPrivatNemKerulPromptba() {
        val builtin = Knowledge.parse("""{"sajat_tortenetek":[{"cim":"Teszt történet","tortenet":"Első mondat.","mod":"jatekos"}]}""")
        val priv = mapOf("emlekek" to listOf(mapOf("cim" to "Titok", "tortenet" to "privát példa")))
        assertFalse(Knowledge.promptText(builtin, emptyMap()).contains("privát példa"))
        assertTrue(Knowledge.promptText(builtin, priv).contains("privát példa"))
    }
}
