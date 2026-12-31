package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Az előzmény-magozás előzményfeltétele (PR #64 javítókör, Claude
 * 3. pontja): bekapcsolt historyConfig mellett a szerver előbb a lezárt
 * clientContent üzenetre vár — üres előzménynél a kliens nem küld ilyet,
 * és a társ süket maradna. Magozás ezért csak nem üres előzménynél van,
 * a modellfeltétel változatlanul él mellette.
 */
class LiveConfigSeedTest {

    @Test
    fun `magozas van, ha a modell tudja es van elozmeny`() {
        assertTrue(LiveConfig.seedsHistory("gemini-4-live", hasHistory = true))
        assertTrue(LiveConfig.seedsHistory("models/gemini-4-live", hasHistory = true))
    }

    @Test
    fun `ures elozmenynel nincs magozas`() {
        assertFalse(LiveConfig.seedsHistory("gemini-4-live", hasHistory = false))
        assertFalse(LiveConfig.seedsHistory("models/gemini-4-live", hasHistory = false))
    }

    @Test
    fun `mas modellnel elozmennyel sincs magozas`() {
        assertFalse(LiveConfig.seedsHistory("gemini-live-1", hasHistory = true))
        assertFalse(LiveConfig.seedsHistory("", hasHistory = true))
    }

    @Test
    fun `mas modellnel es ures elozmenynel sincs magozas`() {
        assertFalse(LiveConfig.seedsHistory("gemini-live-1", hasHistory = false))
    }
}
