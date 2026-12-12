package hu.szemes.tars

import org.junit.Assert.assertTrue
import org.junit.Test

/** A súgó tartalmának épsége (HelpContent). */
class HelpContentTest {

    @Test
    fun mindenCsoportEsElemEpel() {
        assertTrue(HelpContent.groups.isNotEmpty())
        for (group in HelpContent.groups) {
            assertTrue(group.title.isNotBlank())
            assertTrue(group.items.isNotEmpty())
            for (item in group.items) {
                assertTrue(item.title.isNotBlank())
                assertTrue(item.text.isNotBlank())
            }
        }
    }

    @Test
    fun beszelovaltasSugoElem() {
        val item = HelpContent.groups.flatMap { it.items }.firstOrNull { it.title == "Beszélőváltás" }
        assertTrue(item != null)
        assertTrue(item!!.example.contains("Most Andi beszél."))
    }

    @Test
    fun spokenAnswerFoKepessegek() {
        val s = HelpContent.spokenAnswer
        assertTrue(s.isNotBlank())
        assertTrue(s.contains("idő"))
        assertTrue(s.contains("időzítő"))
        assertTrue(s.contains("feladat"))
        assertTrue(s.contains("jegyzet"))
    }
}
