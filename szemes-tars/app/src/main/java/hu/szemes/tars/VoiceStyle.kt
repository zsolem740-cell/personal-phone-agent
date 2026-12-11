package hu.szemes.tars

/**
 * A társ három hangkaraktere (módja): ugyanaz a fő hang szólal meg, csak a tempó
 * és a hangmagasság (rendszerhang) tér el módonként. A módot a társ választja
 * a helyzetből; a hangkarakter sosem önálló személyiség.
 *
 * A Gemini-hanghoz NEM tartozik stílusutasítás: a 2026-12-11-i telefonos teszt
 * megmutatta, hogy a Gemini TTS-modell a szöveg elé fűzött "Beszélj ... hangon:"
 * utasítást is kimondja a válasz előtt. Ezért a Gemini-hívásba csak a
 * felolvasandó szöveg kerül; a módok közti különbséget a rendszerhang
 * tempó/hangmagasság szorzói adják.
 */
enum class VoiceMode { JATEKOS, BOLCS, VAGANY }

object VoiceStyle {

    /** Gemini-hang csak ilyen hosszú (vagy rövidebb) válasznál szólal meg,
     *  hogy a szűk Gemini TTS-keret ne fogyjon el egy beszélgetés alatt. */
    const val GEMINI_MAX_CHARS = 200

    /** Rendszerhang-tempó szorzók módonként; a felhasználó Beállításokban megadott tempója az alap. */
    fun rateMult(mode: VoiceMode): Float = when (mode) {
        VoiceMode.JATEKOS -> 1.05f
        VoiceMode.BOLCS -> 0.88f
        VoiceMode.VAGANY -> 1.00f
    }

    /** Rendszerhang-hangmagasság szorzók módonként; a felhasználó beállítása az alap. */
    fun pitchMult(mode: VoiceMode): Float = when (mode) {
        VoiceMode.JATEKOS -> 1.10f
        VoiceMode.BOLCS -> 0.95f
        VoiceMode.VAGANY -> 1.05f
    }

    /** A módhoz igazított rendszerhang-tempó (0,5–2,0 közé szorítva, ahogy a Beállítások is engedi). */
    fun rateFor(base: Float, mode: VoiceMode): Float = (base * rateMult(mode)).coerceIn(0.5f, 2.0f)

    /** A módhoz igazított rendszerhang-hangmagasság (0,5–2,0 közé szorítva). */
    fun pitchFor(base: Float, mode: VoiceMode): Float = (base * pitchMult(mode)).coerceIn(0.5f, 2.0f)

    /** A történet "mod" mezőjének értéke -> hangkarakter; érvénytelen értékre null. */
    fun fromStoryMod(mod: String?): VoiceMode? = when (mod) {
        "jatekos" -> VoiceMode.JATEKOS
        "bolcs" -> VoiceMode.BOLCS
        "vagany" -> VoiceMode.VAGANY
        else -> null
    }

    /**
     * A felolvasás hangkaraktere a válaszhoz. Sorrend:
     * 1. rossz hangulat (fáradt / szomorú / beteg) -> mindig bölcs-nyugodt, bármi is a mód;
     * 2. történetmesélés -> a történet "mod" mezője;
     * 3. a válasz hangulata (érzelemcímke): nevet -> vagány, szomorú / gondolkodó -> bölcs;
     * 4. egyébként játékos-kíváncsi (alap).
     */
    fun resolve(emotion: Mood, userMood: String?, storyMod: String?): VoiceMode {
        if (userMood == "fáradt" || userMood == "szomorú" || userMood == "beteg") return VoiceMode.BOLCS
        fromStoryMod(storyMod)?.let { return it }
        return when (emotion) {
            Mood.LAUGH -> VoiceMode.VAGANY
            Mood.SAD, Mood.THINKING -> VoiceMode.BOLCS
            else -> VoiceMode.JATEKOS
        }
    }
}
