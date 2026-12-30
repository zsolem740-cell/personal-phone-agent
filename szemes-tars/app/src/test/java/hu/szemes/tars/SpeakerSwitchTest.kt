package hu.szemes.tars

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Szigorú beszélőváltó alakok (0.3 terv, 4. lépés, 5. pont): a „most X
 * beszél / kérdez” és az „X kérdez” csak mondatvégen, vessző előtt vagy
 * „veled/hozzád” folytatással vált; az említés („telefonon”) nem.
 */
class SpeakerSwitchTest {

    private var speaker: Speaker? = null
    private val anna = Speaker("Anna", listOf("Annácska"), "családtag")
    private val peter = Speaker("Péter", listOf("Peti"), "a gazdád", owner = true)
    private val commands = LocalCommands(
        { _: String, _: JSONObject -> "OK" },
        { speaker = it },
        { listOf(peter, anna) }
    )

    @Test
    fun telefononEmlitesNemValt() {
        commands.handle("Most Anna beszél telefonon")
        assertNull(speaker)
    }

    @Test
    fun veledFolytatasValt() {
        commands.handle("Most Anna beszél veled")
        assertEquals(anna, speaker)
    }

    @Test
    fun mondatvegiBeszelValt() {
        commands.handle("Most Anna beszél.")
        assertEquals(anna, speaker)
    }

    @Test
    fun vesszosBeszelValt() {
        commands.handle("Most Anna beszél, kérdezni szeretne.")
        assertEquals(anna, speaker)
    }

    @Test
    fun kerdezFolytatassalNemValt() {
        commands.handle("Anna kérdez valamit")
        assertNull(speaker)
    }

    @Test
    fun kerdezMondatvegenValt() {
        commands.handle("Anna kérdez")
        assertEquals(anna, speaker)
    }

    @Test
    fun vagyokAlakMarad() {
        commands.handle("Anna vagyok.")
        assertEquals(anna, speaker)
    }
}
