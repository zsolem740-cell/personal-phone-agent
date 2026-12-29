package hu.szemes.tars

/**
 * Felismerési hibakódok osztályozása (tiszta, Android-függés nélkül,
 * JVM-teszttel ellenőrizhető). A számértékek az android.speech.SpeechRecognizer
 * ERROR_* állandóival egyeznek — a SpeechInput hibaleírója (describe) is
 * ezekkel a kódokkal dolgozik, ott a 12/13 már eddig is „a magyar nyelv nem
 * érhető el a felismerőben” leírást kapott.
 */
object RecognitionError {

    /** Nem volt hiba: a kód -1 (pl. szándékos megszakítás vagy üres eredmény). */
    const val NONE = -1

    const val NETWORK_TIMEOUT = 1 // SpeechRecognizer.ERROR_NETWORK_TIMEOUT
    const val NETWORK = 2 // SpeechRecognizer.ERROR_NETWORK
    const val AUDIO = 3 // SpeechRecognizer.ERROR_AUDIO
    const val SERVER = 4 // SpeechRecognizer.ERROR_SERVER
    const val CLIENT = 5 // SpeechRecognizer.ERROR_CLIENT
    const val SPEECH_TIMEOUT = 6 // SpeechRecognizer.ERROR_SPEECH_TIMEOUT
    const val NO_MATCH = 7 // SpeechRecognizer.ERROR_NO_MATCH
    const val RECOGNIZER_BUSY = 8 // SpeechRecognizer.ERROR_RECOGNIZER_BUSY
    const val INSUFFICIENT_PERMISSIONS = 9 // SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
    const val LANGUAGE_NOT_SUPPORTED = 12 // SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
    const val LANGUAGE_UNAVAILABLE = 13 // SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

    /**
     * Nyelvi hiba-e: a felismerő nem tud magyarul (12 vagy 13). Az
     * isOnDeviceRecognitionAvailable csak a készüléken belüli felismerő
     * meglétét jelzi, a nyelvi támogatását nem — ha az on-device felismerő
     * ezen hal el, a jelzés önmagában kevés, előbb vissza kell esni a
     * normál felismerőre (RecognizerChoice.fallbackAfter).
     */
    fun isLanguageError(errorCode: Int): Boolean =
        errorCode == LANGUAGE_NOT_SUPPORTED || errorCode == LANGUAGE_UNAVAILABLE

    /**
     * Erre a hibára szóljon-e az „offline nem hallak” jelzés (a hálózat
     * hiányát és a jelzés egyszeriségét az OfflineNoticeGate nézi)?
     * Hálózat nélkül minden valódi felismerési hibára igen — különben a
     * társ megint némán nem reagálna. A kivételek nem a társ elérhetetlenségét
     * jelentik, és a jelzés szövege sem illene rájuk:
     * - csend (NO_MATCH, SPEECH_TIMEOUT): a felhasználó nem szólt, vagy nem
     *   volt érthető beszéd — a csendet a hallgatási ciklus külön kezeli;
     * - foglalt felismerő (RECOGNIZER_BUSY): átmeneti állapot, a hallgatás
     *   újrapróbálja;
     * - hiányzó mikrofon-engedély (INSUFFICIENT_PERMISSIONS): arra külön,
     *   saját út és szöveg van;
     * - „nem volt hiba” (NONE): szándékos megszakítás vagy üres eredmény —
     *   a megszakítást a hívó amúgy is külön, INTERRUPTED úton kezeli.
     */
    fun isNotifiable(errorCode: Int): Boolean = when (errorCode) {
        NONE, NO_MATCH, SPEECH_TIMEOUT, RECOGNIZER_BUSY, INSUFFICIENT_PERMISSIONS -> false
        else -> true
    }
}
