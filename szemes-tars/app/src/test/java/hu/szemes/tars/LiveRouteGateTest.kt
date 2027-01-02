package hu.szemes.tars

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A LiveRouteGate egyszeri kapuja (hangút-javítás specifikáció,
 * 7. szakasz): a belépés és a kilépés is csak egyszer futhat le, és
 * kilépés után belépni már sosem lehet — így egyidejű zárásnál sem
 * maradhat bent a kommunikációs mód.
 */
class LiveRouteGateTest {

    @Test
    fun `ketszeri belepesbol csak az elso fut`() {
        val gate = LiveRouteGate()
        assertTrue(gate.beginEnter())
        assertFalse(gate.beginEnter())
    }

    @Test
    fun `kilepes belepes nelkul hamis, es utana belepes sem lehet`() {
        val gate = LiveRouteGate()
        assertFalse(gate.beginExit())
        assertFalse(gate.beginEnter())
    }

    @Test
    fun `belepes utan egy kilepes fut, ujra belepes nem lehet`() {
        val gate = LiveRouteGate()
        assertTrue(gate.beginEnter())
        assertTrue(gate.beginExit())
        assertFalse(gate.beginExit())
        assertFalse(gate.beginEnter())
    }
}
