package hu.szemes.tars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Gépelt bevitel őre: üres vagy csak szóközből álló szöveg nem küldhető be,
 * a tartalom a széleken vágva érkezik a feldolgozásba.
 */
class TypedInputTest {

    @Test
    fun uresBevitelNemKuldheto() {
        assertNull(TypedInput.clean(""))
    }

    @Test
    fun csakSzokozNemKuldheto() {
        assertNull(TypedInput.clean("   \n\t  "))
    }

    @Test
    fun szovegVagvaErkezik() {
        assertEquals("Szia!", TypedInput.clean("  Szia!  "))
    }

    @Test
    fun belsoSzokozEsIrasjelMarad() {
        assertEquals("Mi újság van?", TypedInput.clean("Mi újság van?"))
    }
}
