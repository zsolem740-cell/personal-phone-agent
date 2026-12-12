package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Hangmód-választás és tempó/hangmagasság szorzók (VoiceStyle). */
class VoiceStyleTest {

    @Test
    fun faradtHangulatEsViccBolcs() {
        // A legfontosabb szabály: rossz hangulatnál nincs viccelődés.
        assertEquals(VoiceMode.BOLCS, VoiceStyle.resolve(Mood.LAUGH, "fáradt", null))
    }

    @Test
    fun szomoruHangulatErosebbMintTortenetMod() {
        assertEquals(VoiceMode.BOLCS, VoiceStyle.resolve(Mood.LAUGH, "szomorú", "vagany"))
    }

    @Test
    fun betegHangulatMindigBolcs() {
        assertEquals(VoiceMode.BOLCS, VoiceStyle.resolve(Mood.HAPPY, "beteg", "jatekos"))
        assertEquals(VoiceMode.BOLCS, VoiceStyle.resolve(Mood.NEUTRAL, "beteg", null))
    }

    @Test
    fun tortenetBolcsMod() {
        assertEquals(VoiceMode.BOLCS, VoiceStyle.resolve(Mood.HAPPY, "boldog", "bolcs"))
    }

    @Test
    fun tortenetVaganyMod() {
        assertEquals(VoiceMode.VAGANY, VoiceStyle.resolve(Mood.NEUTRAL, null, "vagany"))
    }

    @Test
    fun ervenytelenTortenetModFigyelmenKivul() {
        assertEquals(VoiceMode.VAGANY, VoiceStyle.resolve(Mood.LAUGH, null, "xyz"))
        assertNull(VoiceStyle.fromStoryMod("xyz"))
        assertNull(VoiceStyle.fromStoryMod(null))
    }

    @Test
    fun nevetErzelemVagany() {
        assertEquals(VoiceMode.VAGANY, VoiceStyle.resolve(Mood.LAUGH, null, null))
    }

    @Test
    fun szomoruErzelemBolcs() {
        assertEquals(VoiceMode.BOLCS, VoiceStyle.resolve(Mood.SAD, null, null))
        assertEquals(VoiceMode.BOLCS, VoiceStyle.resolve(Mood.THINKING, null, null))
    }

    @Test
    fun alapEsetJatekos() {
        assertEquals(VoiceMode.JATEKOS, VoiceStyle.resolve(Mood.NEUTRAL, null, null))
        assertEquals(VoiceMode.JATEKOS, VoiceStyle.resolve(Mood.HAPPY, "boldog", null))
    }

    @Test
    fun tempoEsHangmagassagSzorzok() {
        assertEquals(0.88f, VoiceStyle.rateFor(1.0f, VoiceMode.BOLCS), 0.001f)
        assertEquals(0.95f, VoiceStyle.pitchFor(1.0f, VoiceMode.BOLCS), 0.001f)
        assertEquals(1.05f, VoiceStyle.rateFor(1.0f, VoiceMode.JATEKOS), 0.001f)
        assertEquals(1.10f, VoiceStyle.pitchFor(1.0f, VoiceMode.JATEKOS), 0.001f)
        assertEquals(1.00f, VoiceStyle.rateFor(1.0f, VoiceMode.VAGANY), 0.001f)
        assertEquals(1.05f, VoiceStyle.pitchFor(1.0f, VoiceMode.VAGANY), 0.001f)
    }

    @Test
    fun tempoEsHangmagassagKorlat() {
        // 0,5–2,0 közé szorítva szélső alapértékeknél is.
        assertEquals(2.0f, VoiceStyle.rateFor(2.0f, VoiceMode.JATEKOS), 0.001f)
        assertEquals(0.5f, VoiceStyle.rateFor(0.5f, VoiceMode.BOLCS), 0.001f)
        assertEquals(2.0f, VoiceStyle.pitchFor(2.0f, VoiceMode.JATEKOS), 0.001f)
        assertEquals(0.5f, VoiceStyle.pitchFor(0.5f, VoiceMode.BOLCS), 0.001f)
    }

    @Test
    fun geminiKvotavedelemKonstans() {
        // A Gemini-hang csak rövid válasznál szólal meg (szűk TTS-keret).
        assertEquals(200, VoiceStyle.GEMINI_MAX_CHARS)
    }
}
