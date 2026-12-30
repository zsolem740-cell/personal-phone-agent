package hu.szemes.tars

/**
 * Mikrofonküldés az élő módban (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). A társ saját hangjára ne válaszoljon:
 * ha a lejátszás közben a mód nem félbeszakítható (a liveInterruptible
 * beállítás ki van kapcsolva), a mikrofon helyett csend megy — ilyenkor
 * a szavába vágás sem működik, ez a beállítás ára. Félbeszakítható módban
 * lejátszás közben is megy a mikrofon, így hallja a közbeszólást.
 */
object LiveMic {

    fun send(playing: Boolean, interruptible: Boolean): Boolean =
        !playing || interruptible
}
