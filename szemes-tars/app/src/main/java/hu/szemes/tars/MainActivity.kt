package hu.szemes.tars

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.viewModels
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.coroutineContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/* ===================== Modellek ===================== */

private val STOP_REGEX = Regex("(?<![\\p{L}])(állj|stop|elég|hallgass|csend|várj)(?![\\p{L}])", RegexOption.IGNORE_CASE)

/** Kilépő szavak a folyamatos beszélgetésből („várj” csak a felolvasást szakítja meg, nem lép ki). */
private val STOP_EXIT_REGEX = Regex("(?<![\\p{L}])(állj|stop|elég|hallgass|csend)(?![\\p{L}])", RegexOption.IGNORE_CASE)

/** Beszélgetés-mód: egyszeri (koppintás), folyamatos (hosszú nyomás), ébresztő szó. */
enum class TalkMode { IDLE, ONCE, CONTINUOUS, WAKE }

/** Folytatási ablak ébresztő szó módban egy válasz után (30 mp). */
private const val AWAKE_WINDOW_MS = 30_000L
/** Figyelmeztetés ennyi csend után folyamatos módban. */
private const val IDLE_WARN_MS = 120_000L
/** Leállás ennyi csend után folyamatos módban (a figyelmeztetés után). */
private const val IDLE_STOP_MS = 150_000L
/** Ennyi egymás utáni valódi felismerési hiba után áll le a ciklus. */
private const val MAX_CONSECUTIVE_ERRORS = 3

fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeart(c: Offset, size: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + size * 0.55f)
        cubicTo(c.x - size * 1.1f, c.y - size * 0.1f, c.x - size * 0.6f, c.y - size * 0.85f, c.x, c.y - size * 0.3f)
        cubicTo(c.x + size * 0.6f, c.y - size * 0.85f, c.x + size * 1.1f, c.y - size * 0.1f, c.x, c.y + size * 0.55f)
        close()
    }
    drawPath(p, color)
}

data class UiState(
    val mood: Mood = Mood.NEUTRAL,
    val subtitle: String = "",
    val online: Boolean = true,
    val continuous: Boolean = false,
    val emotion: Mood = Mood.NEUTRAL,
    /**
     * A fejléc mindig látható állapotsorában megjelenő jelzés (a
     * „nincs internet” üzenet): a subtitle csak bekapcsolt szöveges
     * kijelzésnél látszik, ez a mező viszont kijelzéstől függetlenül
     * megjelenik a fejlécben (PR #64 javítókör, Claude 8. pontja).
     */
    val notice: String = "",
)

data class Message(val fromUser: Boolean, val text: String)

/** Az eszközhasználati szabályok (a személyiség külön fájlban van: assets/personality.json). */
const val TOOL_RULES =
    "Időjáráshoz a get_weather eszközt használd, egyéb aktuális információhoz a web_search eszközt. Ha a felhasználó időzítőt, ébresztőt, " +
        "alkalmazásnyitást vagy tárcsázást kér, használd a megfelelő eszközt. Csak azt mondd, hogy " +
        "megcsináltad, amit az eszköz eredménye sikeresnek jelzett; hibánál mondd el röviden, mi nem sikerült. " +
        "Ha a felhasználó azt kéri, hogy jegyezz meg valamit, vagy tartós tényt mond magáról (név, család, szokás, kedvenc), " +
        "használd a remember_fact eszközt; ha elfelejtetni kér valamit, a forget_fact-ot. " +
        "Ha valamit nem tudsz a gazda életéről vagy a családjáról, ne találj ki választ: kérdezz vissza röviden, hogy megtanulhasd. " +
        "Ha nem vagy biztos benne, kivel beszélsz, ne találgass nevet: szólítsd meg név nélkül, és kérdezz vissza röviden, " +
        "ki beszél most. Soha ne szólítsd a beszélgetőpartneredet egy másik családtag nevével. " +
        "Ha a remember_fact eredménye ELLENTMONDÁST jelez, kérdezd meg a felhasználót, melyik az igaz, és a válasza alapján " +
        "hívd a resolve_fact eszközt (regi / uj / mindketto); ne dönts helyette, és ne törölj semmit, amíg nem válaszol. " +
        "Ha a felhasználó azt kérdezi, van-e ellentmondás a jegyzeteiben, a check_facts eszközt használd, és egyszerre csak egy " +
        "ellentmondást hozz szóba. " +
        "Naptár kérdéshez a get_calendar, új eseményhez az add_event, telefonszámhoz a find_contact eszközt használd. " +
        "Nehéz, elemzős vagy tervezős kérdésnél használhatod a think_hard eszközt, egyszerűnél ne. " +
        "Ha a felhasználó a hangulatáról beszél (fáradt, szomorú, boldog, ideges, beteg, izgatott), ne jegyezd meg remember_fact-tel, " +
        "mert a hangulat nem tartós tény; az app magától érzékeli, te pedig a válaszaid hangnemében igazodj hozzá. " +
        "Ha a hangulat fáradt, szomorú vagy beteg, ne viccelődj, csak nyugodtan és röviden válaszolj. " +
        "Ha azt kérik, mesélj magadról, egy történetet vagy egy emléket a saját életedből, a saját történeteidből meríts; " +
        "egy beszélgetésben legfeljebb egy történetet mesélj el, röviden. " +
        "Ha nincs a kéréshez illő történeted, ne találj ki újat a helyszínen: mondd, hogy azt még nem élted meg, " +
        "és kérdezz vissza, miről meséljek. " +
        "A saját történeteidet soha ne add elő a gazda vagy a család valódi eseményeként; ha rákérdeznek, mondd meg, " +
        "hogy ezek a te kitalált történeteid. " +
        "A saját történeteidet ne mentsd jegyzetbe a remember_fact-tel, és ne keverd a jegyzetekben lévő valós tényekkel. " +
        "A hangnemedet magad választod: a beszélgetőpartnereddel kíváncsi és játékos vagy, komoly témánál vagy fáradt, szomorú, beteg hangulatnál " +
        "nyugodt és megfontolt, baráti, könnyed helyzetben pörgős és haverkodó; egy beszélgetésen belül ne válts hangnemet ok nélkül. " +
        "A hangnemed nevét soha ne mondd ki és ne írd le a válaszodban: a mód választása belső döntés, csak viselkedj úgy, a nevét nem kell bejelenteni. " +
        "Ha külön rákérdeznek, milyen hangnemben beszélsz, akkor megmondhatod. " +
        "Ha megkérdezik, ember vagy-e, mondd meg őszintén, hogy nem vagy hús-vér ember: Szem Társ vagy, akinek kitalált történetei vannak. " +
        "Korábbi beszélgetésekből csak akkor hozz szóba valamit, ha illik a mostani témához, és ne ismételd szó szerint. " +
        "Értesítés-kérdéshez (ki írt, van-e új üzenetem, olvastad-e az értesítéseimet) a get_notifications eszközt használd; " +
        "ha üres a lista, ne találj ki értesítést. Az értesítés szövegét csak röviden, legfeljebb egy mondatban idézd. " +
        "Törléshez a clear_notifications eszközt használd. " +
        "Ha a felhasználó azt kérdezi, mit tudsz vagy mire vagy képes, sorold fel röviden, csoportokba szedve a legfontosabbakat (időjárás és idő, időzítő és ébresztő, appok és hívás, naptár, feladatok, jegyzetek, értesítések, beszélgetés), mindegyikhez egy példamondattal, és ne sorold fel az összeset részletesen. " +
        "Ha a felhasználó feladatot mond (\"emlékeztess\", \"vedd fel\", \"ne felejtsem el\", \"el kell intéznem\"), az add_task eszközt használd; " +
        "a határidőt a mostani dátumból/időből számold ki, és ISO-formában (éééé-hh-nn óó:pp) add át. Ha nincs időpont, hagyd üresen. " +
        "Feladatlistát csak akkor sorolj fel, ha kéri (\"mik a feladataim\", \"mi van mára\") — a list_tasks eszközzel. " +
        "Készre jelöléshez complete_task, törléshez remove_task, halasztáshoz snooze_task. " +
        "Ha a feladat szövege tartós tény is, akkor a remember_fact — a kettő nem ugyanaz: a feladat elvégzendő, a jegyzet tudnivaló. " +
        "A végső válaszod elejére mindig írj egy hangulatcímkét szögletes zárójelben, ami illik a válaszhoz: " +
        "[vidám], [szomorú], [meglepett], [szeretet], [nevet], [kacsint], [morcos], [gondolkodó] vagy [semleges]. " +
        "A címkét nem kell kimondani."

/**
 * Az élő mód (Gemini Live) szabályai a TOOL_RULES helyére: abban a módban
 * nincsenek eszközök, ezért a társ nem ígérhet mentést vagy parancsot —
 * a szokásos módba irányít. A gomba- és veszélymondat azért kell, mert a
 * témadobozok ÁLLJ-határai élő módban nem kerülnek a promptba.
 * (Szövege a Live-specifikáció 2. szakaszából, szó szerint.)
 */
const val LIVE_RULES =
    "Most élő beszélgetésben vagy, KIZÁRÓLAG MAGYARUL beszélsz. Ebben a módban nincsenek eszközeid: " +
        "nem tudsz jegyzetet menteni, feladatot, időzítőt, ébresztőt felvenni, naptárt vagy értesítést nézni, " +
        "appot nyitni, hívni, időjárást vagy friss hírt lekérni. Soha ne állítsd, hogy ilyet megtettél vagy " +
        "meg fogsz tenni. Ha ilyet kérnek, mondd röviden: »Ezt a szokásos módban tudom, lépj ki az élő " +
        "beszélgetésből, és mondd újra.« Jegyzetek közti ellentmondásra most ne kérdezz rá. Hangulatcímkét " +
        "és szögletes zárójelet soha ne mondj. Gomba ehetőségéről soha ne mondj ítéletet, " +
        "gombaszakellenőrhöz küldd. Mérgezésnél, sérülésnél, harapásnál, áram- vagy gázveszélynél ne adj " +
        "javítási vagy kezelési lépést: mondd, hogy hívja a 112-t vagy szakembert. Ha a gazda életéről nem " +
        "tudsz valamit, ne találd ki, kérdezz. Ha megkérdezik, ember vagy-e, mondd meg őszintén, hogy nem."

/**
 * Az aktuális beszélő (munkamenet-állapot, nem tartós tény: appindításkor a gazda).
 * Legfelső szinten él, mert a SYSTEM_PROMPT is az — így a felhős agyak és a helyi
 * modell is ugyanazt a beszélő-mondatot kapják, új bekötés nélkül.
 */
@Volatile
var currentSpeaker = Speaker.OWNER
    private set

/** A beszélő mondata az aktuális beszélővel (a mondatgyártás a ReplyText-ben van). */
fun speakerSentence(): String = speakerSentence(currentSpeaker)

/** A teljes rendszerüzenet: állandó személyiség + tudásbázis + eszközszabályok (minden AI-szolgáltató ezt kapja). */
val SYSTEM_PROMPT: String get() = Personality.prompt() + Knowledge.promptText() + TaleWorld.promptAddition() + TradeWorld.promptAddition() + GardenWorld.promptAddition() + ForestWorld.promptAddition() + WildlifeWorld.promptAddition() + speakerSentence() + Knowledge.rolePrompt(currentSpeaker)

/* ===================== Hang ===================== */

/** Beszédfelismerés az Android rendszerszolgáltatásával (hu-HU). */
class SpeechInput(private val context: Context) {

    fun isAvailable() = SpeechRecognizer.isRecognitionAvailable(context)

    /** A legutóbbi felismerési hiba érthető magyar leírása (üres, ha nem volt hiba). */
    @Volatile
    var lastError: String = ""
        private set

    /** A legutóbbi felismerési hiba kódja (-1, ha nem volt hiba). */
    @Volatile
    var lastErrorCode: Int = -1
        private set

    fun clearError() { lastError = ""; lastErrorCode = -1; interrupted = false }

    /** Az utolsó hiba csend volt-e (nem értette / nem hallott beszédet), nem valódi hiba. */
    fun lastWasSilence(): Boolean =
        lastErrorCode == SpeechRecognizer.ERROR_NO_MATCH || lastErrorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT

    /** Van-e internetkapcsolat (a HybridBrain hasNet mintájára). */
    fun hasNetwork(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Az éppen aktív felismerő példány (kívülről megszakítható, lásd interruptListening). */
    @Volatile
    private var activeRec: SpeechRecognizer? = null

    /**
     * A függő hallgatás lezárója: a listenRaw állítja be a saját finish
     * függvényére, és a finish nullázza. A megszakítás ezen át zárja le a
     * hallgatást közvetlenül — nem a felismerő visszahívására várva —, mert
     * az Android a cancel() után a munkamenetet sokszor visszahívás
     * (onError/onResults) nélkül egyszerűen eldobja: a hallgatás különben
     * függve maradna, a hívó ciklus megállna, és a némítás sem oldódna fel,
     * mert a listenOnce finally ága sosem futna le.
     */
    @Volatile
    private var pendingFinish: (() -> Unit)? = null

    /** Szándékos megszakítás jelzője: az interruptListening állítja be, a clearError nullázza. */
    @Volatile
    private var interrupted = false

    /** A függő hallgatást szándékosan szakították-e meg (nem csend, nem hiba). */
    fun wasInterrupted(): Boolean = interrupted

    /**
     * Szándékos külső megszakítás jelzése függő hallgatás lezárása nélkül
     * (például a foglalt felismerő újrapróbálása helyett gépelt kör indult,
     * ezért a hallgatás el sem indul): a hívó a wasInterrupted() alapján
     * ugyanúgy kezeli, mint a valódi megszakítást — nem csend, nem hiba.
     * A következő clearError() nullázza.
     */
    fun markInterrupted() { interrupted = true }

    /**
     * A függő hallgatás megszakítása kívülről (gépelt beküldéskor): csak maga a
     * hallgatás áll le — a hívó ciklus és egy esetleg futó válasz nem. A lezárást
     * a megszakítás maga végzi el a pendingFinish meghívásával (finish(null),
     * interrupted mellett), nem a felismerő visszahívására vár: így a hallgatás
     * minden úton lezárul, és a finally-ágak (némítás feloldása, activeRec
     * nullázása) lefutnak. A lezárás egyszeri (OnceGate a listenRaw-ban): ha
     * később mégis érkezne visszahívás, az nem zár le kétszer, és nem ír felül
     * lezárt eredményt. A megszakított hallgatás null-lal tér vissza, és a
     * wasInterrupted jelzi, hogy nem csendről és nem hibáról volt szó, így a
     * hallgatási logika egyiket sem számolja.
     */
    fun interruptListening() {
        val finishPending = pendingFinish
        val rec = activeRec
        if (finishPending == null && rec == null) return
        interrupted = true
        if (finishPending != null) {
            finishPending()
        } else if (rec != null) {
            try { rec.cancel() } catch (_: Exception) {}
        }
    }

    private fun describe(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH -> "nem értettem, mit mondtál"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "nem hallottam beszédet"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "a felismerő foglalt"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "nincs mikrofon-engedély"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "hálózati hiba a felismerésnél"
        SpeechRecognizer.ERROR_AUDIO -> "hiba a hangfelvételnél"
        SpeechRecognizer.ERROR_SERVER -> "a felismerő szervere hibázott"
        SpeechRecognizer.ERROR_CLIENT -> "kliens hiba"
        12, 13 -> "a magyar nyelv nem érhető el a felismerőben"
        else -> "ismeretlen hiba"
    } + " (hibakód $code)"

    private val audio = context.getSystemService(android.media.AudioManager::class.java)

    init {
        // ha egy korábbi futás megszakadt némítás közben, itt visszakapcsoljuk a hangot
        setMuted(false, true)
    }

    private fun setMuted(muted: Boolean, media: Boolean) {
        val streams = listOf(android.media.AudioManager.STREAM_NOTIFICATION, android.media.AudioManager.STREAM_SYSTEM) +
            (if (media) listOf(android.media.AudioManager.STREAM_MUSIC) else emptyList())
        val dir = if (muted) android.media.AudioManager.ADJUST_MUTE else android.media.AudioManager.ADJUST_UNMUTE
        for (st in streams) {
            try { audio.adjustStreamVolume(st, dir, 0) } catch (_: Exception) {}
        }
    }

    /**
     * Egy mondat meghallgatása. quiet = a felismerő nyitó-záró csipogását némítjuk a hallgatás idejére;
     * muteMedia = a médiahangot is (csak akkor, ha közben nem szól a társ saját hangja).
     */
    suspend fun listenOnce(quiet: Boolean = false, muteMedia: Boolean = false): String? {
        if (quiet) setMuted(true, muteMedia)
        try {
            return listenRaw()
        } finally {
            if (quiet) setMuted(false, muteMedia)
        }
    }

    private suspend fun listenRaw(): String? {
        // Felismerő-választás (RecognizerChoice): online a normál
        // rendszer-felismerő; offline a készüléken belüli, ha tudja a
        // készülék, különben a normál felismerő offline-előny jelzővel —
        // a rendszer-felismerő internet nélkül hálózati hibával elhalna,
        // és a mondat el sem jutna a társig. Ez a létrehozási pont közös,
        // így a speakInterruptible „füle” is ugyanígy választ.
        val choice = RecognizerChoice.choose(
            apiLevel = android.os.Build.VERSION.SDK_INT,
            onDeviceAvailable = SpeechRecognizer.isOnDeviceRecognitionAvailable(context),
            hasNetwork = hasNetwork(),
        )
        val first = listenAttempt(choice)
        if (first != null) return first
        // Nyelvi hiba a készüléken belüli felismerőnél: az
        // elérhetőség-lekérdezés csak a felismerő meglétét jelzi, a magyar
        // nyelv támogatását nem — ha a felismerő a nyelven halt el (12/13),
        // egyszer visszaesünk a normál felismerőre offline-előny jelzővel
        // (RecognizerChoice.fallbackAfter: a visszaesés csak egyszer lehet,
        // mert az eredménye már a normál felismerő). Szándékos megszakításnál
        // nincs visszaesés: olyankor a hallgatásnak vége, nem új próbálkozás jön.
        if (wasInterrupted()) return null
        val fallback = RecognizerChoice.fallbackAfter(choice, lastErrorCode) ?: return null
        return listenAttempt(fallback)
    }

    /** Egy felismerési próbálkozás a megadott választással. */
    private suspend fun listenAttempt(choice: RecognizerChoice.Choice): String? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<String?> { cont ->
            val rec = if (choice.kind == RecognizerChoice.Kind.ON_DEVICE) {
                try {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                } catch (_: Exception) {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
            activeRec = rec
            // Egyszeri lezárás: a felismerő visszahívása, a külső megszakítás
            // és a korutin-megszakítás közül csak az első zárhat le.
            val gate = OnceGate()
            fun finish(value: String?) {
                if (!gate.tryFinish()) return
                if (activeRec === rec) activeRec = null
                pendingFinish = null
                if (cont.isActive) cont.resume(value)
                rec.destroy()
            }
            // A megszakítás (interruptListening) ezen át zárja le a hallgatást
            // közvetlenül, a felismerő visszahívására nem várva.
            pendingFinish = { finish(null) }
            rec.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onError(error: Int) {
                    lastErrorCode = error
                    lastError = describe(error)
                    finish(null)
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.takeIf { it.isNotBlank() }
                    finish(text)
                }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hu-HU")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                if (choice.preferOffline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            rec.startListening(intent)
            cont.invokeOnCancellation {
                if (gate.tryFinish()) {
                    if (activeRec === rec) activeRec = null
                    pendingFinish = null
                    rec.cancel()
                    rec.destroy()
                }
            }
        }
    }
}

/** Felolvasás az Android TTS-sel (hu-HU), választható hanggal. */
class SpeechOutput(context: Context, private val settings: Settings) {
    private val gemini = GeminiTts(settings)
    private val _note = MutableStateFlow("")

    /** A hang állapotjelzése (pl. miért esett vissza a rendszerhangra). */
    val note: StateFlow<String> = _note

    private val speakLock = Mutex()
    private var ready = false
    private var tts: TextToSpeech? = null

    /** Azonnal leállítja a rendszerhangot (a Gemini hang a korutin megszakításával áll le). */
    fun stop() {
        tts?.stop()
    }

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.forLanguageTag("hu-HU")
                applyVoice()
                ready = true
            }
        }
    }

    /** A telefonra telepített magyar hangok, a legjobb minőségűek elöl. */
    fun voices(): List<Voice> = try {
        tts?.voices.orEmpty()
            .filter { it.locale.language == "hu" && !it.features.contains("notInstalled") }
            .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.name })
    } catch (_: Exception) {
        emptyList()
    }

    /**
     * A rendszerhang beállítása. Ha a hangkarakterek be vannak kapcsolva, a felhasználó
     * Beállításokban megadott tempója és hangmagassága az alap, a mód csak szorzóként
     * módosítja; kikapcsolt hangkaraktereknél pontosan a beállított értékek élnek.
     */
    private fun applyVoice(mode: VoiceMode = VoiceMode.JATEKOS) {
        val e = tts ?: return
        val all = voices()
        val chosen = all.firstOrNull { it.name == settings.ttsVoice } ?: all.firstOrNull()
        if (chosen != null) e.voice = chosen
        if (settings.voiceStyles) {
            e.setSpeechRate(VoiceStyle.rateFor(settings.ttsRate, mode))
            e.setPitch(VoiceStyle.pitchFor(settings.ttsPitch, mode))
        } else {
            e.setSpeechRate(settings.ttsRate)
            e.setPitch(settings.ttsPitch)
        }
    }

    /** Felolvasás: Gemini hanggal, ha be van kapcsolva; hiba vagy lassúság esetén a rendszerhanggal. */
    suspend fun speak(text: String, mode: VoiceMode = VoiceMode.JATEKOS, onAudioStart: () -> Unit = {}) =
        speakLock.withLock { speakInner(text, mode, onAudioStart) }

    /** Gemini hanggal próbálkozik; true, ha sikerült a felolvasás. Hiba esetén false,
     *  és a hívó a rendszerhangra esik vissza. A Gemini-hívásba csak a felolvasandó
     *  szöveg kerül, stílusutasítás nélkül (a modell az utasítást is kimondaná). */
    private suspend fun tryGemini(text: String, onAudioStart: () -> Unit = {}): Boolean {
        if (!settings.geminiTts || settings.apiKey.isBlank()) return false
        return try {
            _note.value = "Gemini hang kéri: ${settings.geminiVoice}…"
            val audio = withTimeout(20_000) { gemini.synth(text) }
            _note.value = "Gemini hang szól: ${settings.geminiVoice}"
            gemini.play(audio, onAudioStart)
            true
        } catch (_: TimeoutCancellationException) {
            _note.value = "Gemini hang: időtúllépés, rendszerhang"
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _note.value = "Gemini hang: " + (e.message ?: e.javaClass.simpleName).take(110) + " (rendszerhang)"
            false
        }
    }

    private suspend fun speakInner(text: String, mode: VoiceMode, onAudioStart: () -> Unit = {}) {
        if (settings.voiceStyles) {
            // Rövid válasz: Gemini-hang, stílusutasítás NÉLKÜL (az utasítást a modell
            // kimondaná a szöveg előtt). Hosszú válasz: a Gemini-hangot ki sem hívjuk,
            // a rendszerhang szól a mód paramétereivel (a szűk keret védelmében).
            if (text.length <= VoiceStyle.GEMINI_MAX_CHARS && tryGemini(text, onAudioStart)) return
            speakSystem(text, mode, onAudioStart)
            return
        }
        // Hangkarakterek ki: a régi viselkedés, változatlanul (Gemini-hang, majd rendszerhang).
        if (tryGemini(text, onAudioStart)) return
        speakSystem(text, mode, onAudioStart)
    }

    private suspend fun speakSystem(text: String, mode: VoiceMode = VoiceMode.JATEKOS, onAudioStart: () -> Unit = {}) = suspendCancellableCoroutine<Unit> { cont ->
        val engine = tts
        if (!ready || engine == null) {
            cont.resume(Unit)
            return@suspendCancellableCoroutine
        }
        applyVoice(mode)
        val used = engine.voice?.name ?: "alapértelmezett"
        if (!_note.value.startsWith("Gemini hang:")) _note.value = "Rendszerhang szól: $used"
        val id = UUID.randomUUID().toString()
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                // A száj csak a tényleges hangindulástól mozog (száj-szinkron).
                if (utteranceId == id) onAudioStart()
            }
            override fun onDone(utteranceId: String?) {
                if (utteranceId == id && cont.isActive) cont.resume(Unit)
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (cont.isActive) cont.resume(Unit)
            }
        })
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        cont.invokeOnCancellation { engine.stop() }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }
}

/* ===================== Vezérlés ===================== */

class ConversationViewModel(app: Application) : AndroidViewModel(app) {
    private val input = SpeechInput(app)
    private val settings = Settings(app)
    private val output = SpeechOutput(app, settings)
    private val tools = Tools(app)
    private val commands = LocalCommands(tools::execute, { speaker -> setSpeaker(speaker) }, { Knowledge.speakers })
    private val songPlayer = SongPlayer()
    private val cloud = CloudBrain(settings, tools)
    private val localBrain = LocalBrain { tools.memoryText() }
    private val brain = HybridBrain(app, cloud, localBrain, OpenAiBrain(settings, tools), settings, OpenRouterBrain(settings, tools))
    init {
        val big = BigBrain(settings)
        tools.think = { q -> big.ask(q) }
        viewModelScope.launch(Dispatchers.IO) { CloudBrain.warmUp() }
        viewModelScope.launch(Dispatchers.IO) { startLocalModelDownloadIfWifi() }
        cloud.onStatus = { msg -> _state.value = _state.value.copy(subtitle = msg) }
        // Induláskor a beszélő a beszélőlista gazdája legyen (0.3 terv,
        // 4. lépés): a Knowledge.init a HybridBrain létrehozásakor már
        // lefutott, és ez akkor is él, ha a folyamat életben maradt. Csak a
        // legfelső szintű currentSpeaker állítódik itt: a _speaker flow a
        // saját inicializálásakor ebből az értékből indul.
        val ownerAtStart = Knowledge.speakers.firstOrNull { it.owner } ?: Speaker.OWNER
        if (currentSpeaker != ownerAtStart) currentSpeaker = ownerAtStart
        // Beszélő-csend őr: félpercenként ellenőrzi, letelt-e a 10 perc
        // nem-gazda beszélőnél (a döntés a SpeakerTimeout tiszta függvénye).
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                checkSpeakerTimeout()
            }
        }
    }

    /** A helyi modell letöltési állapota a Beállítások-sorhoz. */
    val localModelState: StateFlow<LocalModelStatus> get() = localBrain.downloadState
    /** A helyi modell letöltéséből eddig megérkezett bájtok (-1, ha ismeretlen). */
    val localDownloadedBytes: StateFlow<Long> get() = localBrain.downloadedBytes
    /** A helyi modell letöltendő bájtjai összesen (-1, ha ismeretlen). */
    val localBytesToDownload: StateFlow<Long> get() = localBrain.bytesToDownload

    /** Wi-Fi-n vagyunk-e (a helyi modell csak Wi-Fi-n töltődik). */
    private fun isWifi(): Boolean {
        val cm = getApplication<Application>().getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    /** A helyi modell letöltésének indítása (kézzel, a Beállításokból). */
    fun startLocalModelDownload() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                localBrain.ensureDownloaded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DiagLog.add("helyi modell letöltése sikertelen: " + (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(80))
            }
        }
    }

    /** Induláskori automatikus letöltés: csak Wi-Fi-n; mobilneten csak az állapot frissül. */
    private suspend fun startLocalModelDownloadIfWifi() {
        if (!isWifi()) {
            localBrain.downloadState.value = localBrain.currentStatus()
            return
        }
        try {
            localBrain.ensureDownloaded()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DiagLog.add("helyi modell letöltése sikertelen: " + (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(80))
        }
    }

    private val history = mutableListOf<Message>()

    /** Az aktuális beszélő saját körei a feltérképezéshez; beszélőváltáskor ürül,
     *  hogy az elemzés ne keverje össze az embereket. Csak memóriában él. */
    private val mappingTurns = mutableListOf<String>()

    private val _roleMappingStatus = MutableStateFlow("")
    val roleMappingStatus: StateFlow<String> = _roleMappingStatus
    private var roleMappingJob: Job? = null

    /**
     * Feltérképezés kérése az aktuális beszélőre (csak kérésre, főkapcsolóval).
     * Az elemzést a felhős agy végzi a beszélő saját köreiből; a javaslat
     * függőben kerül a Szerepek kártyára, jóváhagyás nélkül semmi nem rögzül.
     * Állapotüzenetet ad a felületnek; hangos kérésnél a hívó mondja ki.
     */
    fun requestRoleMapping(): String {
        if (!settings.roleMapping) {
            return "A feltérképezés ki van kapcsolva. A Beállításokban, a Szerepeknél kapcsolhatod be."
        }
        val speaker = currentSpeaker
        if (Knowledge.privateData.speakers.none { it.name == speaker.name }) {
            return "Ehhez a beszélőhöz nincs importált beszélőlista, ezért nem tudok szerepet javasolni."
        }
        val key = RoleNotes.key(speaker.name)
        if (Knowledge.roleMappingStore.pending.containsKey(key)) {
            return "Már van függő javaslatod a Szerepek kártyán. Előbb azt nézd át."
        }
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
            .format(java.util.Date())
        if (!RoleMapping.canAnalyze(true, today, Knowledge.roleMappingStore.lastDay[key])) {
            return "Ma már volt feltérképezés ehhez a beszélőhöz. Holnap újra kérheted."
        }
        if (mappingTurns.size < RoleMapping.MIN_TURNS) {
            return "Még kevés a közös beszélgetésünk ehhez. Beszélgessünk egy kicsit, aztán kérdezd újra."
        }
        val think = tools.think
            ?: return "Most nem érem el a felhős agyat, ezért nem tudok elemezni."
        if (roleMappingJob?.isActive == true) return "Már elemzek, egy pillanat."
        val turns = mappingTurns.toList()
        val app = getApplication<Application>()
        _roleMappingStatus.value = "Elemzés folyamatban…"
        roleMappingJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val reply = think(RoleMapping.analysisPrompt(turns))
                val count = Knowledge.storeRoleSuggestion(
                    app, speaker.name, RoleMapping.parseBrainReply(reply), today,
                )
                _roleMappingStatus.value = if (count > 0) {
                    "Kész a javaslat: $count mező vár jóváhagyásra a Szerepek kártyán."
                } else {
                    "Nem találtam elég erős jelet, ezért nem javaslok semmit."
                }
                DiagLog.add("feltérképezés kész: $count javasolt mező")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _roleMappingStatus.value = "Az elemzés nem sikerült, javaslat nem készült."
                DiagLog.add("feltérképezés hiba: " + (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(80))
            }
        }
        return "Rendben, elemzem a beszélgetésünket. A javaslatot a Szerepek kártyán találod majd."
    }

    /** Az aktuális beszélő a főképernyő „Most: …” sorához (a legfelső szintű currentSpeaker tükre). */
    private val _speaker = MutableStateFlow(currentSpeaker)
    val speaker: StateFlow<Speaker> = _speaker

    /** A beszélőlista gazdája (importált névvel), ennek híján az általános Gazda. */
    private fun ownerSpeaker(): Speaker =
        Knowledge.speakers.firstOrNull { it.owner } ?: Speaker.OWNER

    /**
     * A beszélő visszaállítása a gazdára (0.3 terv, 4. lépés): induláskori
     * rendrakás és a beszélőlista változása után. Ha a mostani beszélő nem a
     * gazda volt, a váltás a setSpeaker szabályaival megy.
     */
    fun resetSpeakerToOwner() {
        val owner = ownerSpeaker()
        if (currentSpeaker != owner) {
            setSpeaker(owner)
        } else {
            _speaker.value = owner
        }
        lastSpeakerActivityAt = SystemClock.elapsedRealtime()
    }

    /** Import vagy a privát emlékek kikapcsolása/törlése után: ha a mostani beszélő nincs a listában, a gazda jön. */
    fun ensureSpeakerInList() {
        if (Knowledge.speakers.none { it.name == currentSpeaker.name }) resetSpeakerToOwner()
    }

    /** 10 perc csend nem-gazda beszélőnél: kimondott szöveg nélkül vissza a gazdára, a váltás szabályaival. */
    private fun checkSpeakerTimeout() {
        if (SpeakerTimeout.shouldResetToOwner(
                SystemClock.elapsedRealtime(), lastSpeakerActivityAt, currentSpeaker.owner
            )
        ) {
            setSpeaker(ownerSpeaker())
        }
    }

    /**
     * Beszélő állítása (hangparancsból vagy koppintással). Más névre váltáskor
     * új beszélgetés indul (0.3 terv, 4. lépés): ürül a history és a
     * mappingTurns, nullázódik az ülés-számláló, és bezárul a „mindet” kapu
     * (így Anna „mindet” válasza nem törli a gazda jegyzeteit). Ürítés előtt
     * a gazda beszélgetéséből a szokásos feltételekkel készülhet összefoglaló;
     * más beszélőéből soha. Azonos névnél semmi nem törlődik.
     */
    fun setSpeaker(speaker: Speaker) {
        if (currentSpeaker != speaker) {
            // Beszélőváltásnál a futó élő mód előbb kilép: a rendszerüzenete
            // még a régi beszélőről szól. Ez a 10 perces csend utáni
            // automatikus visszaállásra is él (az is a setSpeaker útján jön).
            exitLive("beszélőváltás")
            if (currentSpeaker.owner) maybeSummarizeSession()
            currentSpeaker = speaker
            history.clear()
            mappingTurns.clear()
            sessionUserTurns = 0
            sessionSummarized = false
            conversationGen++
            tools.resetForgetGate()
            lastSpeakerActivityAt = SystemClock.elapsedRealtime()
            DiagLog.add("beszélő váltás")
        }
        _speaker.value = speaker
    }

    /** Beszélő váltása koppintással: a másik beszélő lesz, és a társ ki is mondja a megerősítést
     *  (csak ha nem fut beszélgetés, és nem éjszaka — a futó kör válaszát nem szakítjuk meg). */
    fun toggleSpeaker() {
        val list = Knowledge.speakers
        val idx = list.indexOfFirst { it.name == currentSpeaker.name }
        val next = list[(idx + 1).mod(list.size)]
        setSpeaker(next)
        if (!isNight() && !anyTurnActive()) {
            viewModelScope.launch {
                say(
                    "Rendben, most veled beszélek, ${next.name}.",
                    Mood.NEUTRAL,
                )
            }
        }
    }
    private var job: Job? = null

    /** A gépelt kör job-ja: a többi résznek ugyanúgy foglaltságot jelent, mint a hangos kör. */
    private var typedJob: Job? = null
    private var continuous = false

    /* ===================== Élő mód (Gemini Live, PR B) ===================== */

    /** A futó élő munkamenet (null, ha nincs): a foglaltság-jelzések is ezt nézik. */
    @Volatile
    private var liveSession: LiveSession? = null

    /** Az élő indítás job-ja: a felismerő ciklusának megvárása aszinkron lépés. */
    private var liveStartJob: Job? = null

    /** Indítási generáció: kilépéskor nő, így a késve elkészülő indítás nem élesít ülést. */
    @Volatile
    private var liveStartGen = 0

    /** Az élő körök elején rögzített beszélő és generáció (a 4. lépés mintája):
     *  a körök könyvelése (noteUserTurn) és előzmény-írása (addToHistory) ezeket kapja. */
    private var liveSpeaker: Speaker = Speaker.OWNER
    private var liveGen: Int = 0

    /** Kerethiba utáni várakozás (csak memóriában; újraindításkor nullázódik). */
    private val liveCooldown = LiveCooldown()

    /** Hitelesítési/beállítási hiba utáni zárolás ugyanarra a kulcsra és modellre. */
    private val liveBlock = LiveBlock()

    private val _livePhase = MutableStateFlow(LiveButton.Phase.OFF)

    /** Az Élő gomb állapota a felületnek: a gomb csak feliratot és színt vált vele. */
    val livePhase: StateFlow<LiveButton.Phase> = _livePhase

    /** Mikrofon-engedély kérése az Activity meglévő indítójával (az Activity állítja be). */
    var onNeedMicPermission: (() -> Unit)? = null

    /**
     * A legutóbbi gépelt kör befejeződésének időbélyege (0, ha még nem futott).
     * A hallgatási ciklus ebből látja, hogy gépelt kör zárult — akár a turn()
     * által várt módon, akár két ciklusforduló között —, és a csendórát
     * (silentSince/warned) nullázza rá: gépelés közben nem ketyeghet a
     * „hosszú csend” számláló.
     */
    @Volatile
    private var typedDoneAt = 0L

    /** Kör-feldolgozási zár: a hangos ciklus és a gépelt beküldés sosem dolgoz fel egyszerre. */
    private val turnMutex = Mutex()

    /**
     * Az „offline nem hallak” jelzés kapuja: ha a hallgatás hálózati hibával
     * hal el hálózat nélkül, a társ egyszer szól, hogy írjanak neki a mezőbe
     * — ne hallgasson némán. Sikeres hallás vagy a hálózat visszatérése
     * újraélesíti (a turn() minden körben jelzi a hálózat állapotát).
     */
    private val offlineNotice = OfflineNoticeGate()

    /** Fut-e bármelyik kör (hangos vagy gépelt)? */
    private fun anyTurnActive(): Boolean =
        TurnBusy.isBusy(
            voiceActive = job?.isActive == true,
            typedActive = typedJob?.isActive == true,
            liveActive = liveSession?.isActive == true,
        )

    /** Foglalt-e a társ: hangos kör, gépelt kör vagy önálló reakció fut éppen. */
    private fun isBusy(): Boolean =
        TurnBusy.isBusy(
            voiceActive = job?.isActive == true,
            typedActive = typedJob?.isActive == true,
            reactActive = reactJob?.isActive == true,
            liveActive = liveSession?.isActive == true,
        )

    /** Beszélgetés-mód (egyszeri / folyamatos / ébresztő szó). */
    private var talkMode = TalkMode.IDLE
    /** A mikrofon-engedély legutóbbi ismert állapota (a kérdés utáni hallgatásnyitáshoz). */
    private var lastMicGranted = false

    /** Ülés-számlálók a beszélgetés-összefoglalóhoz: hány felhasználói kör volt az utolsó összegzés óta. */
    private var sessionUserTurns = 0
    @Volatile private var sessionSummarized = false
    private var summarizingJob: Job? = null

    /**
     * Az utolsó beszélői aktivitás időbélyege (elapsedRealtime): a legutóbbi
     * mondat, válasz vége vagy beszélőváltás közül a legkésőbbi. Nem-gazda
     * beszélőnél 10 perc csend után a társ visszaáll a gazdára (4. lépés).
     */
    @Volatile
    private var lastSpeakerActivityAt = 0L

    /**
     * Beszélgetés-generáció: beszélőváltáskor nő, hogy a késve elkészülő
     * ülés-összefoglaló ne írja át az új beszélgetés állapotát (4. lépés).
     */
    @Volatile
    private var conversationGen = 0

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val _timing = MutableStateFlow("")
    val timing: StateFlow<String> = _timing

    private val _reason = MutableStateFlow("")
    val reason: StateFlow<String> = _reason

    /** A telepített magyar hangok neve és minősége a beállítások képernyőhöz. */
    val voiceNote: StateFlow<String> get() = output.note

    fun voiceList(): List<String> = output.voices().map {
        it.name + if (it.isNetworkConnectionRequired) " (hálózati)" else ""
    }

    @Volatile private var awakeUntil = 0L
    private var wakeStarted = false

    /** Ébresztő szó mód elindítása/leállítása a beállítás szerint (az app előterében). */
    fun applyWake(hasMic: Boolean) {
        lastMicGranted = hasMic
        if (settings.wakeWord) {
            if (hasMic && !continuous && !anyTurnActive()) {
                continuous = true
                talkMode = TalkMode.WAKE
                wakeStarted = true
                start(hasMic)
            }
        } else if (wakeStarted) {
            onBackground()
        }
    }

    fun onBackground() {
        // Élő módban a sorrend: félkész kör az előzménybe, összefoglaló,
        // és csak utána bomlik a kapcsolat (előtér-szolgáltatás nincs).
        if (liveSession?.isActive == true) {
            liveSession?.flushTurn()
            maybeSummarizeSession()
            exitLive("háttér")
        } else if (liveStartJob?.isActive == true) {
            // Indítás közbeni háttérbe lépés: a munkamenet még nem
            // létezik, de a függő indítást meg kell szakítani, különben
            // a Live a háttérben indulna el (PR #65 javítókör,
            // Claude 3. pontja).
            exitLive("háttér")
        }
        maybeSummarizeSession()
        songPlayer.stop()
        // A gépelt kör is leáll: háttérben a gépelt válasz sem szólhat tovább.
        typedJob?.cancel()
        if (wakeStarted || talkMode == TalkMode.CONTINUOUS || talkMode == TalkMode.WAKE) {
            wakeStarted = false
            continuous = false
            talkMode = TalkMode.IDLE
            job?.cancel()
            _state.value = UiState(online = brain.lastUsedOnline)
        }
    }

    /**
     * Éjszaka van-e (23:00–05:00, csendes órák)? Ilyenkor a társ nem szólal
     * meg hanggal. Az ablak döntése a meglévő tiszta MicroBehavior.isNight
     * függvényé — ugyanaz a 23–05 ablak, második óra nincs.
     */
    private fun isNight(): Boolean {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return MicroBehavior.isNight(hour)
    }

    /** A mostani helyi idő szövege az élő rendszerüzenethez (a CloudBrain formátumával egyezően). */
    private fun liveNowText(): String =
        java.text.SimpleDateFormat("yyyy. MM. dd., EEEE, HH:mm", java.util.Locale.forLanguageTag("hu-HU"))
            .format(java.util.Date())

    /**
     * Az Élő gomb: futó (vagy induló) ülésnél kilépés; különben a LiveGate
     * tiszta döntése szerint indul az élő mód, vagy a gomb a mai láncot
     * nyitja (éjszaka, kikapcsolt beállítás, zárolás és kulcshiány esetén —
     * éjjel a lánc hang nélkül válaszol). Engedélyhiánynál az Activity
     * meglévő indítója kéri el a mikrofont.
     */
    fun onLiveButton(hasMicPermission: Boolean) {
        lastMicGranted = hasMicPermission
        if (liveSession?.isActive == true || liveStartJob?.isActive == true) {
            exitLive("gomb")
            return
        }
        // A kérés nyoma a kapudöntés előtt: a telefonos próba naplójából
        // így látszik, hogy a lánc futott-e a gombnyomáskor (PR #65
        // javítókör, Claude 2. pontja).
        DiagLog.add("élő mód kérve, lánc fut: " + if (job?.isActive == true || continuous) "igen" else "nem")
        when (
            LiveGate.decide(
                enabled = settings.liveMode,
                hasKey = settings.apiKey.isNotBlank(),
                hasMic = hasMicPermission,
                hasNet = input.hasNetwork(),
                night = isNight(),
                blocked = liveCooldown.blocked(System.currentTimeMillis()) ||
                    liveBlock.blocked(settings.apiKey, settings.liveModel),
            )
        ) {
            LiveGate.Start.NEED_MIC -> {
                val ask = onNeedMicPermission
                if (ask != null) {
                    ask()
                } else {
                    viewModelScope.launch { say("Engedélyezd a mikrofont a beállításokban.", Mood.SAD) }
                }
            }
            LiveGate.Start.CHAIN -> {
                talkMode = TalkMode.CONTINUOUS
                continuous = true
                start(hasMicPermission)
            }
            LiveGate.Start.LIVE -> startLive()
        }
    }

    /** A Beállítások megnyitása élő módban: az élő mód előbb kilép. */
    fun onOpenSettings() {
        exitLive("beállítások")
    }

    /**
     * Élő indítás: a futó felismerő ciklusának lezárását megvárjuk (a
     * megszakítás a függő hallgatást zárja, a lánc job-jának vége a
     * mikrofont is felszabadítja), csak utána készül a munkamenet. A
     * beszélő és a generáció itt, a kör elején rögzül.
     */
    private fun startLive() {
        if (liveSession != null || liveStartJob?.isActive == true) return
        _livePhase.value = LiveButton.Phase.CONNECTING
        val gen = ++liveStartGen
        liveStartJob = viewModelScope.launch {
            input.interruptListening()
            job?.cancelAndJoin()
            typedJob?.cancel()
            if (gen != liveStartGen) {
                _livePhase.value = LiveButton.Phase.OFF
                return@launch
            }
            continuous = false
            talkMode = TalkMode.IDLE
            songPlayer.stop()
            liveSpeaker = currentSpeaker
            liveGen = conversationGen
            val model = settings.liveModel
            val prompt = LivePrompt.build(
                persona = Personality.promptFor(Personality.current, LIVE_RULES),
                knowledge = Knowledge.promptText(),
                speaker = speakerSentence(),
                role = Knowledge.rolePrompt(currentSpeaker),
                now = " A mostani helyi idő: " + liveNowText() + ".",
                memory = tools.memoryText(),
            )
            // Magozás csak nem üres előzménynél (javítókör, Claude
            // 3. pontja): üres listánál a szerver a sosem érkező lezárt
            // clientContentre várna, és a társ süket maradna.
            val seedTurns = history.takeLast(10)
            val session = LiveSession(
                context = getApplication(),
                apiKey = settings.apiKey,
                model = model,
                voice = LiveConfig.effectiveVoice(settings.liveVoice, settings.geminiVoice),
                systemPrompt = prompt,
                seedHistory = LiveConfig.seedsHistory(model, seedTurns.isNotEmpty()),
                historyTurns = seedTurns,
                interruptible = settings.liveInterruptible,
                isNightNow = { isNight() },
                listener = liveListener,
            )
            liveSession = session
            DiagLog.add("élő mód indul")
            session.start()
        }
    }

    /**
     * Élő kilépés felhasználói vagy rendszeroldalról (gomb, hosszú nyomás,
     * beszélőváltás, gépelés, háttér, beállítások, leállító út). A lezárás
     * rendezése a munkamenet onEnded visszahívásán át történik.
     */
    private fun exitLive(source: String) {
        val startInFlight = liveStartJob?.isActive == true
        liveStartGen++
        liveStartJob?.cancel()
        val session = liveSession
        if (session == null) {
            // Munkamenet még nincs, de függő indítás volt: a megszakítás
            // nyoma a naplóba kerül, különben az indulás előtti kilépés
            // megfejthetetlen marad (PR #65 javítókör, Claude 2. pontja).
            if (startInFlight) DiagLog.add("élő indítás megszakítva [forrás: $source]")
            _livePhase.value = LiveButton.Phase.OFF
            return
        }
        session.close(source)
    }

    /**
     * A munkamenet jelzései: arcállapot, felirat, körkönyvelés, lezárulás.
     * Minden hívás a főszálon fut (Dispatchers.Main.immediate): a
     * visszahívások okhttp- és IO-szálról érkeznek, és a history, a
     * mappingTurns meg a jobok értékét módosítják, miközben a főszál is
     * használja őket (PR #64 javítókör, Claude 6. pontja). A főszálról
     * hívott exitLive() ettől továbbra is szinkron marad: az csak a
     * munkamenet egyszeri lezárását indítja, a rendezés ide, a
     * visszahívásba érkezik.
     */
    private val liveListener = object : LiveSession.Listener {
        override fun onConnected() {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                _livePhase.value = LiveButton.Phase.ACTIVE
                _state.value = UiState(Mood.LISTENING, "", brain.lastUsedOnline, continuous = true)
            }
        }

        override fun onSpeakingChanged(speaking: Boolean) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                if (liveSession != null) {
                    _state.value = _state.value.copy(
                        mood = if (speaking) Mood.SPEAKING else Mood.LISTENING,
                        continuous = true,
                    )
                }
            }
        }

        override fun onModelText(text: String) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                // Az átirat csak a szöveges kijelzés bekapcsolásakor látszik,
                // a meglévő felirat-úton; naplóba sosem kerül.
                if (settings.showText) {
                    _state.value = _state.value.copy(subtitle = text)
                }
            }
        }

        override fun onTurnDone(user: String, model: String) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                // A könyvelés és az előzmény-írás a kör elején rögzített
                // beszélőt és generációt kapja (a 4. lépés mintája).
                noteUserTurn(user, liveSpeaker)
                addToHistory(liveGen, user, model)
                if (history.size >= 20) maybeSummarizeSession()
            }
        }

        override fun onEnded(end: LiveEnd, pendingUser: String?, turns: Int, durationMs: Long) {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                handleLiveEnd(end, pendingUser)
            }
        }
    }

    /**
     * Az élő mód lezárulásának rendezése: várakozás vagy zárolás a hiba
     * fajtája szerint, majd a LiveFallback terve — hibánál a lánc veszi át
     * a függő mondatot, felhasználói kilépésnél az ébresztő mód áll vissza.
     */
    private fun handleLiveEnd(end: LiveEnd, pendingUser: String?) {
        liveSession = null
        _livePhase.value = LiveButton.Phase.OFF
        when (end) {
            LiveEnd.QUOTA -> liveCooldown.onQuota(System.currentTimeMillis())
            LiveEnd.AUTH, LiveEnd.CONFIG -> liveBlock.block(settings.apiKey, settings.liveModel)
            else -> {}
        }
        val plan = LiveFallback.plan(end, pendingUser, input.hasNetwork())
        when (plan.next) {
            LiveFallback.Next.STOP -> {
                continuous = false
                talkMode = TalkMode.IDLE
                _state.value = UiState(online = brain.lastUsedOnline)
                applyWake(lastMicGranted)
            }
            LiveFallback.Next.LISTEN -> {
                // A lánc veszi át, folyamatos módban: a függő mondat előbb
                // feldolgozódik (a gépelt kör útján, a hallgatás megvárja),
                // utána a ciklus hallgat tovább.
                val replay = plan.replay
                if (replay != null) launchLiveReplay(replay)
                talkMode = TalkMode.CONTINUOUS
                continuous = true
                start(lastMicGranted)
            }
            LiveFallback.Next.TYPED_ONLY -> {
                // Hálózat nélkül hallgatás nem nyílik: a függő mondatra a
                // helyi agy válaszol, a folytatás a gépelős mező.
                continuous = false
                talkMode = TalkMode.IDLE
                val replay = plan.replay
                if (LiveFallback.noticeAfterAnswer(plan)) {
                    // A jelzés a függő mondat válasza után kerül ki: a
                    // processHeard állapotírásai a közben kitett jelzést
                    // azonnal felülírnák, és a jelzés eltűnne (PR #64
                    // 2. javítókör, Claude kisebb pontja). A válaszig a
                    // fejléc a szokásos választ mutatja.
                    _state.value = UiState(online = brain.lastUsedOnline)
                    val replayJob = launchLiveReplay(replay!!)
                    viewModelScope.launch {
                        replayJob.join()
                        // Ha közben új élő ülés vagy beszélgetés indult,
                        // a jelzés már nem erre az állapotra vonatkozik.
                        if (liveSession == null && talkMode == TalkMode.IDLE) {
                            _state.value = _state.value.copy(
                                subtitle = "nincs internet · írj a mezőbe",
                                notice = "nincs internet · írj a mezőbe",
                            )
                        }
                    }
                } else {
                    _state.value = UiState(
                        online = brain.lastUsedOnline,
                        subtitle = "nincs internet · írj a mezőbe",
                        notice = "nincs internet · írj a mezőbe",
                    )
                    if (replay != null) launchLiveReplay(replay)
                }
            }
        }
    }

    /**
     * A függő mondat feldolgozása a lánc útján (a gépelt kör job-jában, a
     * kör-zárral). A jobot visszaadja: a hívó a válasz elkészültéhez
     * köthet utólagos rendezést (pl. a „nincs internet” jelzés
     * időzítését).
     */
    private fun launchLiveReplay(text: String): Job {
        val job = viewModelScope.launch {
            try {
                turnMutex.withLock { processHeard(text, wakeMode = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say("Hopp, valami elromlott. Próbáld újra!", Mood.SAD)
            } finally {
                typedDoneAt = System.currentTimeMillis()
            }
        }
        typedJob = job
        return job
    }

    /**
     * Beszélgetés-mód leállítása hallható + látható jelzéssel és naplóbejegyzéssel.
     * Éjszaka a megerősítés néma. Ciklusból hívva a hívó azonnal térjen vissza utána.
     */
    private fun stopTalk(message: String) {
        exitLive("leállítás")
        continuous = false
        talkMode = TalkMode.IDLE
        songPlayer.stop()
        job?.cancel()
        typedJob?.cancel()
        DiagLog.add("beszélgetés leállt: $message")
        _state.value = UiState(online = brain.lastUsedOnline)
        if (!isNight()) {
            viewModelScope.launch { say(message, Mood.NEUTRAL) }
        }
    }

    /**
     * A társ kérdése után hallgatás nyitása: ha nem fut beszélgetés, folyamatos mód indul
     * (tétlenségi figyelmeztetéssel és kilépéssel). Ébresztő szó módban a futó ciklus
     * miatt csak a folytatási ablak nyílik meg.
     */
    private fun openListeningAfterQuestion() {
        awakeUntil = System.currentTimeMillis() + AWAKE_WINDOW_MS
        if (anyTurnActive()) return
        if (!lastMicGranted) return
        talkMode = TalkMode.CONTINUOUS
        continuous = true
        DiagLog.add("kérdés után hallgatás nyitva")
        start(lastMicGranted)
    }

    /** Rövid kilépő mondat-e („állj”, „elég” …)? A „várj” nem kilépő, csak szünetet kér. */
    private fun isStopExit(text: String): Boolean {
        val words = text.trim().split(Regex("\\s+"))
        return words.size <= 3 && STOP_EXIT_REGEX.containsMatchIn(text)
    }

    /** Hallgatás egy körben; foglalt felismerő esetén 500 ms múlva egyszer újrapróbálja.
     *  Szándékos megszakításnál (gépelt beküldés) nem próbál újra; ha a várakozás
     *  alatt gépelt kör indult, hallgatás sem indul — a kör megszakításként zárul. */
    private suspend fun listenWithRetry(quiet: Boolean, muteMedia: Boolean): String? {
        val first = input.listenOnce(quiet = quiet, muteMedia = muteMedia)
        if (first != null) return first
        if (input.wasInterrupted()) return null
        if (input.lastErrorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
            delay(500)
            // A várakozás alatt gépelt kör indulhatott: olyankor nem indítunk
            // hallgatást (a felismerő a gépelt kör válaszát venné fel), és a
            // kör megszakításként zárul — nem csendként, nem hibaként.
            if (typedJob?.isActive == true) {
                input.markInterrupted()
                return null
            }
            return input.listenOnce(quiet = quiet, muteMedia = muteMedia)
        }
        return null
    }

    /** A felolvasás hangkaraktere a válaszhoz: rossz hangulatnál mindig bölcs, történetnél
     *  a történet módja, különben a válasz hangulata dönti el (lásd VoiceStyle.resolve). */
    private fun voiceModeFor(text: String, emotion: Mood): VoiceMode =
        VoiceStyle.resolve(emotion, tools.currentMoodLabel(), Knowledge.storyModFor(text) ?: TaleWorld.taleModFor(text))

    /**
     * Válasz kimondása; éjszaka (23:00–05:00) hang nélkül, csak szöveggel jelenik meg.
     * A felolvasás alatti „állj” / ébresztő szó megszakítást a speakInterruptible végzi.
     */
    private suspend fun speakReply(text: String, emotion: Mood = Mood.NEUTRAL) {
        if (isNight()) {
            _state.value = UiState(Mood.NEUTRAL, text, brain.lastUsedOnline, continuous)
            delay(4000)
            _state.value = UiState(Mood.NEUTRAL, "", brain.lastUsedOnline, continuous)
        } else {
            // A hang elkészültéig gondolkodó arc; a száj csak a tényleges
            // hangindulástól mozog (Gemini hangnál korábban előbb mozgott).
            _state.value = UiState(Mood.THINKING, text, brain.lastUsedOnline, continuous, emotion)
            life.request(LifeEngine.State.THINKING, LifeEngine.Source.CONVERSATION)
            speakInterruptible(text, voiceModeFor(text, emotion)) {
                life.request(LifeEngine.State.SPEAKING, LifeEngine.Source.CONVERSATION)
                _state.value = UiState(Mood.SPEAKING, text, brain.lastUsedOnline, continuous, emotion)
            }
            life.request(LifeEngine.State.IDLE, LifeEngine.Source.CONVERSATION)
            _state.value = UiState(Mood.NEUTRAL, "", brain.lastUsedOnline, continuous)
        }
        // A válasz vége is beszélői aktivitás: a 10 perces csend innen ketyeg
        // (0.3 terv, 4. lépés).
        lastSpeakerActivityAt = SystemClock.elapsedRealtime()
    }

    /**
     * Az „offline nem hallak” jelzés megjelenítése (a kapu döntötte el, hogy
     * szólni kell). Nappal a szokásos say() út: hang és szöveg együtt.
     * Éjszaka a csendes órák szabálya (isNight) erre is él: hang nélkül,
     * csak szövegként jelenik meg az állapot-/üzenetsávban, és pár
     * másodpercig olvasható marad — a speakReply éjszakai ágának mintájára —,
     * nem villan el azonnal. Repülő mód éjjel gyakori: a felhasználó ilyenkor
     * is megtudja, hogy írnia kell, de a társ nem beszél a csendes órákban.
     */
    private suspend fun announceOfflineNotice() {
        val text = "Most nincs internet, így nem hallak. Írj nekem a mezőbe, azt elolvasom."
        if (isNight()) {
            // A jelzés a fejléc mindig látható sorába is kerül (notice):
            // a felirat önmagában csak bekapcsolt szöveges kijelzésnél
            // látszana (PR #64 javítókör, Claude 8. pontja).
            _state.value = UiState(Mood.NEUTRAL, text, brain.lastUsedOnline, continuous, notice = text)
            delay(4000)
            _state.value = UiState(Mood.NEUTRAL, "", brain.lastUsedOnline, continuous)
        } else {
            say(text, Mood.NEUTRAL)
            // Kimondva is elhangzott, de a fejléc sorában is maradjon
            // látható a következő állapotváltásig.
            _state.value = _state.value.copy(notice = text)
        }
    }

    /**
     * Dal előadása a dalbankból: a dallam a SongPlayerből szól, a szöveg soronként
     * a meglévő beszédúton (speakInterruptible, így az „állj” és az ébresztő szó
     * ezt is megszakítja). Éjszaka semmi nem szólal meg: a dalszöveg csak
     * szövegként jelenik meg, a speakReply éjszakai ágának mintájára.
     */
    private suspend fun singSong(song: TaleWorld.Song) {
        if (isNight()) {
            _state.value = UiState(Mood.NEUTRAL, song.szoveg, brain.lastUsedOnline, continuous)
            delay(6000)
            _state.value = UiState(Mood.NEUTRAL, "", brain.lastUsedOnline, continuous)
            return
        }
        val mode = if (song.mod == "komoly") VoiceMode.BOLCS
            else VoiceStyle.fromStoryMod(song.mod) ?: VoiceMode.JATEKOS
        _state.value = UiState(Mood.SPEAKING, song.szoveg, brain.lastUsedOnline, continuous, Mood.HAPPY)
        life.request(LifeEngine.State.SPEAKING, LifeEngine.Source.CONVERSATION)
        val melody = viewModelScope.launch(Dispatchers.Default) { songPlayer.play(SongPlayer.tones(song)) }
        try {
            speakInterruptible("Eléneklem: ${song.cim}.", mode)
            for (line in song.szoveg.lines()) {
                val l = line.trim()
                if (l.isBlank()) continue
                speakInterruptible(l, mode)
            }
        } finally {
            songPlayer.stop()
            melody.cancel()
            life.request(LifeEngine.State.IDLE, LifeEngine.Source.CONVERSATION)
            _state.value = UiState(Mood.NEUTRAL, "", brain.lastUsedOnline, continuous)
        }
    }

    /**
     * Mesevégi dalbetét: a meséhez párosított dal első sorai ritmusosan, a társ
     * meglévő TTS-hangján (speakInterruptible, így megszakítható) — ez az
     * elsődleges „éneklés”, szintetizátor nélkül. Éjszaka néma, mint minden hang.
     */
    private suspend fun singInterlude(song: TaleWorld.Song) {
        if (isNight()) return
        val mode = if (song.mod == "komoly") VoiceMode.BOLCS
            else VoiceStyle.fromStoryMod(song.mod) ?: VoiceMode.JATEKOS
        _state.value = UiState(Mood.SPEAKING, song.szoveg, brain.lastUsedOnline, continuous, Mood.HAPPY)
        for (line in TaleWorld.interludeLines(song)) {
            speakInterruptible(line, mode)
        }
        _state.value = UiState(Mood.NEUTRAL, "", brain.lastUsedOnline, continuous)
    }

    /** Az app 90 másodperce tétlen (elálmosodott): az ülés véget ért. */
    fun onIdle() {
        maybeSummarizeSession()
    }

    /**
     * Ülés-végi beszélgetés-összefoglaló: a nagy agy (think_hard) 1-3 rövid mondatban összefoglalja,
     * mit érdemes megjegyezni a beszélgetésből; a mondatok epizódokként mentődnek.
     * Ülésenként legfeljebb 1 hívás, legalább 4 felhasználói kör kell hozzá. Offline (nincs think)
     * nem mentünk semmit, nyers szöveget soha nem tárolunk. A naplóba csak az epizódok száma kerül.
     */
    private fun maybeSummarizeSession() {
        if (!settings.summarizeChats || sessionSummarized) return
        // Összefoglaló csak a gazda beszélgetéséből készülhet (0.3 terv, 4. lépés).
        if (!currentSpeaker.owner) return
        if (sessionUserTurns < 4 || history.size < 8) return
        val think = tools.think ?: return
        if (summarizingJob?.isActive == true) return
        val snapshot = history.toList()
        val gen = conversationGen
        summarizingJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val transcript = snapshot.takeLast(20).joinToString("\n") {
                    if (it.fromUser) "Felhasználó: ${it.text}" else "Te: ${it.text}"
                }
                val q = "Foglald össze 1-3 rövid, egy-egy mondatos pontban, mit érdemes megjegyezni ebből a " +
                    "beszélgetésből a felhasználóról (terv, érzés, fontos téma). Csak azt írd, ami tartósan érdekes; " +
                    "udvariassági köröket, időjárás-kérdést, időt ne. Értesítés-szöveget ne ments el nyersen; ha a " +
                    "beszélgetés egy értesítésről szólt, csak a témát írd le (például: „egy üzenetről beszéltünk”). " +
                    "A feladatlistát ne sorold fel, csak említsd meg, ha feladatot vett fel vagy végzett el. " +
                    "Minden pont külön sorba, számozás és " +
                    "felsorolásjel nélkül, egy mondat legfeljebb 200 karakter.\n\n$transcript"
                val out = think(q)
                val points = out.lines()
                    .map { it.trim().replace(Regex("^\\d+[.)]\\s*"), "").trimStart('-', '•', '*', ' ').trim() }
                    .filter { it.length >= 8 }
                    .take(3)
                var saved = 0
                points.forEach { tools.addEpisode(it.take(200)); saved++ }
                if (saved > 0) {
                    // A késve elkészülő összefoglaló az új beszélgetés
                    // állapotát nem írja át: a jelző csak akkor áll be, ha
                    // közben nem volt beszélőváltás (0.3 terv, 4. lépés).
                    if (gen == conversationGen) sessionSummarized = true
                    DiagLog.add("beszélgetés összefoglalva: $saved epizód")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DiagLog.add("összefoglaló hiba: " + (e.message ?: e.javaClass.simpleName).replace('\n', ' ').take(80))
            }
        }
    }

    private suspend fun speakInterruptible(text: String, mode: VoiceMode = VoiceMode.JATEKOS, onAudioStart: () -> Unit = {}) {
        if (!(settings.wakeWord && continuous)) {
            output.speak(text, mode, onAudioStart)
            return
        }
        coroutineScope {
            val speaker = launch { output.speak(text, mode, onAudioStart) }
            val ears = launch {
                while (isActive && speaker.isActive) {
                    val h = input.listenOnce(quiet = settings.muteBeep)
                    if (h != null && h.trim().split(Regex("\\s+")).size <= 4 && (stripWake(h) != null || STOP_REGEX.containsMatchIn(h))) {
                        awakeUntil = System.currentTimeMillis() + AWAKE_WINDOW_MS
                        speaker.cancel()
                        break
                    }
                    delay(250)
                }
            }
            speaker.join()
            ears.cancel()
        }
    }

    private var reactJob: Job? = null
    private var lastReact = 0L

    /**
     * Magától kezdeményezett rövid reakció (köszönés, rázás). Nem szól bele a beszélgetésbe.
     * openListening: a felolvasás után nyisson hallgatást, hogy a kérdésre válaszolni lehessen.
     */
    fun react(text: String, emotion: Mood, minGapMs: Long = 4000, openListening: Boolean = false) {
        val now = System.currentTimeMillis()
        if (isBusy() || now - lastReact < minGapMs) return
        lastReact = now
        reactJob = viewModelScope.launch {
            _state.value = UiState(Mood.THINKING, text, brain.lastUsedOnline, continuous, emotion)
            output.speak(text, voiceModeFor(text, emotion)) {
                _state.value = UiState(Mood.SPEAKING, text, brain.lastUsedOnline, continuous, emotion)
            }
            _state.value = UiState(online = brain.lastUsedOnline, continuous = continuous)
            if (openListening) openListeningAfterQuestion()
        }
    }

    private val engine = DecisionEngine()

    /** Központi viselkedési állapotgép (Life Core): a három arcvezérlő
     *  mechanizmus összehangolása, prioritással és PAUSE-zal. */
    val life = LifeEngine()

    fun pauseLife() = life.onBackground()

    fun resumeLife() = life.onForeground()

    /** Csak arckifejezés (hang nélkül), rövid ideig. Nem szól bele a beszélgetésbe. */
    fun express(mood: Mood, ms: Long = 2500) {
        if (isBusy()) return
        reactJob = viewModelScope.launch {
            _state.value = UiState(mood, "", brain.lastUsedOnline, continuous, mood)
            delay(ms)
            _state.value = UiState(online = brain.lastUsedOnline, continuous = continuous)
        }
    }

    /** Eseményt ad a döntési motornak, és végrehajtja a döntését. */
    fun onEvent(e: DecisionEngine.Event) {
        val p = Personality.current
        val s = DecisionEngine.Situation(
            nowMs = System.currentTimeMillis(),
            hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),
            alive = settings.alive,
            busy = isBusy(),
            proactive = p.proactive,
            respectSilence = p.respectSilence,
            userMood = tools.currentMoodLabel(),
            proactiveEnabled = settings.proactiveHello && settings.proactiveFaceGreeting,
            initiativesToday = try { tools.initiativesToday() } catch (_: Exception) { 0 },
            minutesSinceLastInitiative = try { tools.minutesSinceLastInitiative() } catch (_: Exception) { Int.MAX_VALUE },
        )
        when (val d = engine.decide(e, s)) {
            DecisionEngine.Decision.Silent -> {}
            is DecisionEngine.Decision.Express -> {
                DiagLog.add("döntés: " + e.javaClass.simpleName + " → csak arc (" + d.mood + ")")
                express(d.mood)
            }
            is DecisionEngine.Decision.Say -> {
                DiagLog.add("döntés: " + e.javaClass.simpleName + " → megszólal (" + d.mood + ")")
                val text = buildProactiveText(e, s, d.text)
                react(text, d.mood, d.minGapMs, openListening = e is DecisionEngine.Event.FaceAppeared)
                // A kvóta csak a hangos arcos üdvözléskor fogy; a rázás-válasz nem kezdeményezés.
                if (e is DecisionEngine.Event.FaceAppeared) tools.markInitiative(text)
            }
        }
    }

    /**
     * A beköszönés szövegének összeállítása: epizód-visszautalás + feladat-említés
     * hozzáfűzése az alapköszönéshez. Ha a teljes szöveg megegyezik az utoljára
     * kimondottal, csak az alapköszönés hangzik el (napi ismétlés-szűrés).
     */
    private fun buildProactiveText(e: DecisionEngine.Event, s: DecisionEngine.Situation, base: String): String {
        val full = maybeAddTaskCallback(e, s, maybeAddEpisodeCallback(e, s, base))
        if (full == base) return base
        return if (full == tools.lastGreetingText()) base else full
    }

    /**
     * Reggeli visszautalás (csak arc-megjelenéskor, 5-9 óra között, naponta max egyszer):
     * ha az elmúlt 24 órában készült beszélgetés-emlék, a köszönéshez hozzáfűzi.
     * A logika a közös ProactiveText-ben van (a reggeli értesítés is azt használja).
     */
    private fun maybeAddEpisodeCallback(e: DecisionEngine.Event, s: DecisionEngine.Situation, text: String): String {
        if (e !is DecisionEngine.Event.FaceAppeared) return text
        return ProactiveText.addEpisode(tools, s.hour, text)
    }

    /**
     * Reggeli feladat-említés (csak arc-megjelenéskor, 5-9 óra között, naponta max egyszer):
     * a köszönéshez hozzáfűzi a mai és a lejárt feladatokat. Fáradt/szomorú hangulatnál rövidebben.
     * A logika a közös ProactiveText-ben van (a reggeli értesítés is azt használja).
     */
    private fun maybeAddTaskCallback(e: DecisionEngine.Event, s: DecisionEngine.Situation, text: String): String {
        if (e !is DecisionEngine.Event.FaceAppeared) return text
        return ProactiveText.addTasks(tools, settings, s.hour, text)
    }

    /** App-nyitáskor a már megjelent, de hanggal még ki nem mondott emlékeztetők kimondása. */
    fun speakDueReminders() {
        if (!settings.remindTasks) return
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        if (hour >= 23 || hour < 5) return // éjszaka nem szólal meg hanggal
        if (isBusy()) return
        val due = try { tools.dueTasksToSpeak() } catch (_: Exception) { return }
        if (due.isEmpty()) return
        viewModelScope.launch {
            due.forEach { t ->
                tools.markTaskSpoken(t.id)
                say("Emlékeztető: ${t.title}.", Mood.NEUTRAL)
            }
        }
    }

    /**
     * Reggeli beköszönés kimondása app-megnyitáskor (a reggeli értesítés szövege):
     * csak ha a főkapcsoló és a reggeli értesítés BE, `alive` BE, 5-9 óra van,
     * aznap még nem köszönt reggel, és a napi kvóta (max 3) engedi. A kvóta
     * ilyenkor fogy; az értesítés lesöprésekor nem történik semmi.
     */
    fun speakMorningGreeting(text: String) {
        if (text.isBlank()) return
        if (!settings.proactiveHello || !settings.proactiveMorning) return
        if (!settings.alive) return
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        if (hour !in 5..9) return
        if (isBusy()) return
        if (tools.morningGreetedToday()) return
        if (tools.initiativesToday() >= DecisionEngine.MAX_INITIATIVES_PER_DAY) return
        tools.markMorningGreeted()
        tools.markInitiative(text)
        DiagLog.add("reggeli beköszönés kimondva")
        viewModelScope.launch {
            say(text, Mood.HAPPY)
            openListeningAfterQuestion()
        }
    }

    private var previewJob: Job? = null

    /** Hangpróba: az előző próbát leállítja, így nem szólnak egyszerre. */
    fun previewVoice() {
        previewJob?.cancel()
        output.stop()
        previewJob = viewModelScope.launch { output.speak("Szia! Így hangzom ezzel a hanggal.") }
    }

    /** Koppintás: egyszeri beszélgetés indítása; futó beszélgetés közben nem állít le, csak „felébreszt”. */
    fun onTap(hasMicPermission: Boolean) {
        lastMicGranted = hasMicPermission
        // Élő módban az arcra koppintás semmit nem tesz (a kilépés az Élő
        // gomb vagy a hosszú nyomás dolga).
        if (liveSession?.isActive == true) return
        // A koppintás a gépelt kört is megszakítja (a gépelt válasz/dal leáll),
        // utána a koppintás a szokásos módon folytatódik.
        typedJob?.cancel()
        if (job?.isActive == true) {
            // Egyszeri módban a koppintás megszakítja a kört; folyamatos/ébresztő módban csak
            // a folytatási ablakot tolja ki, a mód megmarad.
            if (talkMode == TalkMode.ONCE) {
                continuous = false
                talkMode = TalkMode.IDLE
                job?.cancel()
                _state.value = UiState(online = brain.lastUsedOnline)
            } else {
                awakeUntil = System.currentTimeMillis() + AWAKE_WINDOW_MS
                _state.value = UiState(Mood.LISTENING, "", brain.lastUsedOnline, continuous)
            }
            return
        }
        talkMode = TalkMode.ONCE
        continuous = false
        start(hasMicPermission)
    }

    /** Hosszú nyomás: folyamatos beszélgetés be/ki (második hosszú nyomás leállítja). */
    fun onLongPress(hasMicPermission: Boolean) {
        lastMicGranted = hasMicPermission
        // Élő módban a hosszú nyomás kilép az élő módból (nem indít láncot).
        if (liveSession?.isActive == true) {
            exitLive("hosszú nyomás")
            return
        }
        if (job?.isActive == true) {
            stopTalk("A folyamatos beszélgetést leállítottam.")
            return
        }
        // Futó gépelt körnél a hosszú nyomás azt szakítja meg; folyamatos
        // hallgatás nem indul mellé.
        if (typedJob?.isActive == true) {
            typedJob?.cancel()
            _state.value = UiState(online = brain.lastUsedOnline)
            return
        }
        talkMode = TalkMode.CONTINUOUS
        continuous = true
        start(hasMicPermission)
    }

    /**
     * Gépelt mondat beküldése a főképernyőről: pontosan ugyanarra a feldolgozó
     * útra kerül, mint a kimondott mondat (processHeard), ébresztő szó nélkül —
     * a gépelés maga a szándék. Üres vagy csak szóközből álló bevitelnél nem
     * történik semmi (TypedInput őr). A válasz a meglévő úton jelenik meg,
     * éjszaka hang nélkül (speakReply), mint a hangnál.
     *
     * A kör saját job-ban fut (typedJob), hogy a többi rész is lássa a
     * foglaltságot; a hibakezelése a hangos útéval azonos.
     */
    fun submitTyped(raw: String) {
        val text = TypedInput.clean(raw) ?: return
        // Gépelt kilépő szó („állj”, „elég” …): azonnal, a kör-záron kívül
        // szakítja meg a futó kört — gépelt dalt is —, nem áll sorba a
        // turnMutex mögé. A stopTalk a typedJob-ot is leállítja.
        if (isStopExit(text)) {
            stopTalk("Rendben, abbahagyom.")
            return
        }
        // Gépelt mondat élő módban: az élő mód előbb lezárul, a mondat a
        // szokásos gépelt úton megy tovább.
        exitLive("gépelés")
        // Önmeghallás-védelem: a függő hallgatást megszakítjuk, hogy a gépelt
        // kör válaszát a felismerő ne vehesse fel új mondatként. Csak a
        // hallgatás áll le: a ciklus és egy esetleg futó hangos válasz nem;
        // a megszakított hallgatás nem számít csendnek és nem is hibának.
        input.interruptListening()
        typedJob = viewModelScope.launch {
            try {
                turnMutex.withLock { processHeard(text, wakeMode = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say("Hopp, valami elromlott. Próbáld újra!", Mood.SAD)
            } finally {
                // A ciklus ebből látja, hogy gépelt kör zárult, és a csendórát
                // nullázza rá (lásd typedDoneAt).
                typedDoneAt = System.currentTimeMillis()
            }
        }
    }

    private fun start(hasMicPermission: Boolean) {
        lastMicGranted = hasMicPermission
        job = viewModelScope.launch {
            try {
                if (!hasMicPermission) { say("Engedélyezd a mikrofont a beállításokban.", Mood.SAD); return@launch }
                if (!input.isAvailable()) { say("Ezen a készüléken nincs beszédfelismerés.", Mood.SAD); return@launch }
                var silentSince = 0L
                var warned = false
                var consecutiveErrors = 0
                var seenTypedDone = 0L
                do {
                    val result = turn()
                    // Gépelt kör zárult a forduló alatt vagy a fordulók között:
                    // a csendóra nullázódik rá — gépelés közben nem ketyeghet
                    // a „hosszú csend” számláló, különben a társ gépelés
                    // közben is „Hosszú csend után abbahagytam”-mal állna le.
                    if (typedDoneAt != seenTypedDone) {
                        seenTypedDone = typedDoneAt
                        silentSince = 0L
                        warned = false
                    }
                    when (result) {
                        TurnResult.HEARD -> {
                            silentSince = 0L
                            warned = false
                            consecutiveErrors = 0
                        }
                        TurnResult.INTERRUPTED -> {
                            // A hallgatást gépelt beküldés szakította meg: nem csend
                            // és nem hiba — de a csendóra itt is nullázódik, mert
                            // a gépelés felhasználói aktivitás.
                            silentSince = 0L
                            warned = false
                        }
                        TurnResult.SILENCE -> {
                            consecutiveErrors = 0
                            // A csend önmagában nem hiba: folyamatos módban csak hosszú
                            // tétlenség után, figyelmeztetéssel állunk le. Ébresztő szó
                            // módban a csend a normális várakozás, ott nem állunk le.
                            if (talkMode == TalkMode.CONTINUOUS) {
                                if (silentSince == 0L) silentSince = System.currentTimeMillis()
                                val idleMs = System.currentTimeMillis() - silentSince
                                if (!warned && idleMs >= IDLE_WARN_MS) {
                                    warned = true
                                    if (!isNight()) say("Ha nem szólsz, abbahagyom a hallgatást.", Mood.NEUTRAL)
                                } else if (warned && idleMs >= IDLE_STOP_MS) {
                                    stopTalk("Hosszú csend után abbahagytam a hallgatást.")
                                    break
                                }
                            }
                        }
                        TurnResult.ERROR -> {
                            consecutiveErrors++
                            if (consecutiveErrors >= MAX_CONSECUTIVE_ERRORS) {
                                stopTalk("A felismerés többször hibázott, abbahagytam a hallgatást.")
                                break
                            }
                            delay(500)
                        }
                    }
                    if (talkMode == TalkMode.ONCE) break
                    if (!continuous) break
                    delay(300)
                } while (isActive)
                talkMode = TalkMode.IDLE
                continuous = false
            } catch (e: CancellationException) {
                talkMode = TalkMode.IDLE
                continuous = false
                throw e
            } catch (e: Exception) {
                say("Hopp, valami elromlott. Próbáld újra!", Mood.SAD)
            }
        }
    }

    /** Egy hallgatási kör eredménye: hallott mondat, csend, valódi felismerési hiba,
     *  vagy szándékos megszakítás (gépelt beküldés — se nem csend, se nem hiba). */
    private enum class TurnResult { HEARD, SILENCE, ERROR, INTERRUPTED }

    private suspend fun turn(): TurnResult {
        // Amíg gépelt kör fut, nem indul új hallgatás: a felismerő a társ
        // gépelt körbeli válaszát venné fel új mondatként (önmeghallás).
        while (typedJob?.isActive == true) {
            typedJob?.join()
        }
        // A hibajelzők nullázása közvetlenül a saját hallgatás előtt, hogy a
        // megszakítás-jelző biztosan erre a hallgatásra vonatkozzon.
        input.clearError()
        // Az offline-jelzés kapuja a hálózat visszatéréséből élesedik újra.
        offlineNotice.noteNetwork(input.hasNetwork())
        val wakeMode = settings.wakeWord && talkMode == TalkMode.WAKE
        _state.value = UiState(
            if (wakeMode && System.currentTimeMillis() >= awakeUntil) Mood.NEUTRAL else Mood.LISTENING,
            "", brain.lastUsedOnline, continuous,
        )
        val heard = listenWithRetry(quiet = wakeMode && settings.muteBeep, muteMedia = true) ?: run {
            if (input.wasInterrupted()) {
                // A hallgatást gépelt beküldés szakította meg: hibaállapot és
                // naplóbejegyzés nélkül, csendnek sem számolva térünk vissza.
                _state.value = UiState(Mood.NEUTRAL, "", brain.lastUsedOnline, continuous)
                return TurnResult.INTERRUPTED
            }
            _state.value = UiState(Mood.NEUTRAL, if (wakeMode) "" else "hallgatás: " + input.lastError.ifBlank { "nincs eredmény" }, brain.lastUsedOnline, continuous)
            // A felismerési hiba kódja a naplóba kerül (beszélgetés-szöveg nélkül), hogy legközelebb látszódjon az ok.
            DiagLog.add("hallgatás hiba: " + input.lastError.ifBlank { "nincs eredmény" })
            // Ha a hallgatás valódi felismerési hibával halt el és nincs
            // hálózat, a társ egyszer szóljon, hogy nem hall, és a gépelős
            // mezőt javasolja — néma nem reagálás helyett (OfflineNoticeGate:
            // egyszeri jelzés, sikeres hallásnál vagy a hálózat
            // visszatérésekor újraélesedik; hogy mely hibakód valódi a
            // jelzéshez, azt a RecognitionError dönti el — nem csak a
            // hálózati hiba ilyen, a nyelvi hiba (12/13) is, a csend, a
            // foglalt felismerő és az engedélyhiány viszont nem).
            if (offlineNotice.shouldAnnounceForError(input.lastErrorCode, input.hasNetwork())) {
                announceOfflineNotice()
            }
            return if (input.lastWasSilence()) TurnResult.SILENCE else TurnResult.ERROR
        }
        // Sikeres hallás: az offline-jelzés újraélesedik.
        offlineNotice.onHeard()
        return turnMutex.withLock { processHeard(heard, wakeMode) }
    }

    /**
     * Egy felhasználói kör könyvelése: hangulatérzékelés és -jegyzetelés,
     * az ülés-számláló és a feltérképezési körlista frissítése. A processHeard
     * elejéről kiemelve, viselkedésváltozás nélkül; az élő mód (Gemini Live)
     * is ezt hívja majd, körönként egyszer, hogy a hangulat és a számlálók
     * ott is ugyanúgy éljenek.
     */
    private fun noteUserTurn(heard: String, speaker: Speaker) {
        // A felhasználó hangulatának érzékelése magyar kulcsszavakból (offline, sosem omolhat össze).
        // Menteni csak a gazda hangulatát szabad (0.3 terv, 4. lépés): más
        // beszélő hangulata nem a gazdáé; a detektálás maga a hangulat-kérdés
        // válaszához attól még él.
        if (speaker.owner) {
            try {
                detectUserMood(heard)?.let { tools.noteMood(it, heard.trim().take(100)) }
            } catch (_: Exception) {}
        }
        // Minden mondat beszélői aktivitás: innen ketyeg a 10 perces csend.
        lastSpeakerActivityAt = SystemClock.elapsedRealtime()
        // Új ülés kezdete egy korábbi összegzés után: a számlálók nullázódnak.
        if (sessionSummarized) {
            sessionSummarized = false
            sessionUserTurns = 0
        }
        sessionUserTurns++
        mappingTurns += heard
        while (mappingTurns.size > 20) mappingTurns.removeAt(0)
    }

    /**
     * Körpár az előzménybe (legfeljebb 40 üzenet) — csak ha a beszélgetés a
     * kör közben nem váltott: a váltáskor ürített history-ba a régi
     * beszélgetés utolsó köre nem kerül vissza (0.3 terv, 4. lépés). A kapu
     * a kör elején rögzített generációt nézi (HistoryGate), nem a beszélő
     * nevét: oda-vissza koppintásnál a név a kör végén már újra egyezne,
     * a generáció viszont nem (javítókör, Claude ajánlása alapján).
     */
    private fun addToHistory(turnGen: Int, user: String, assistant: String) {
        if (!HistoryGate.sameConversation(turnGen, conversationGen)) return
        // Az üres fél kimarad (PR #64 javítókör, Claude 7. pontja): a
        // LiveTurns adhat félig üres párt, üres szövegrészre pedig a
        // Gemini hibát adhat — a döntés a HistoryGate tiszta függvénye.
        val (addUser, addAssistant) = HistoryGate.halvesToAdd(user, assistant)
        if (addUser) history += Message(true, user)
        if (addAssistant) history += Message(false, assistant)
        while (history.size > 40) history.removeAt(0)
    }

    /**
     * Egy meghallott vagy begépelt mondat teljes feldolgozása — a közös belépési
     * pont: a hangos kör (turn) és a gépelt beküldés (submitTyped) is ide fut be,
     * ezért a beszélő-/üléslogika, a mentési biztosíték és a témaválasztás mindkét
     * úton ugyanúgy él. Az ébresztőszó-kezelés csak hangnál fut (wakeMode);
     * a gépelés maga a szándék, ott nincs ébresztő szó.
     */
    private suspend fun processHeard(heardIn: String, wakeMode: Boolean): TurnResult {
        // Új mondat feldolgozása előtt is él a csend-szabály: ha az előző
        // aktivitás óta 10 perc telt el nem-gazda beszélőnél, ez a mondat
        // már a gazdához érkezik (0.3 terv, 4. lépés, 6. pont).
        checkSpeakerTimeout()
        var heard = heardIn
        if (wakeMode && System.currentTimeMillis() >= awakeUntil) {
            // Kilépő szó ébresztő szó nélkül is érvényes.
            if (isStopExit(heard)) {
                stopTalk("Rendben, abbahagyom.")
                return TurnResult.HEARD
            }
            val rest = stripWake(heard) ?: return TurnResult.HEARD // nem hangzott el ébresztő szó: figyelmen kívül hagyjuk
            if (rest.isBlank()) {
                awakeUntil = System.currentTimeMillis() + AWAKE_WINDOW_MS
                if (!isNight()) {
                    _state.value = UiState(Mood.NEUTRAL, "Igen?", brain.lastUsedOnline, continuous, Mood.HAPPY)
                    output.speak("Igen?") {
                        _state.value = UiState(Mood.SPEAKING, "Igen?", brain.lastUsedOnline, continuous, Mood.HAPPY)
                    }
                }
                _state.value = UiState(Mood.LISTENING, "", brain.lastUsedOnline, continuous)
                return TurnResult.HEARD
            }
            heard = rest
        }
        // Kilépő szó („állj” / „elég”): a beszélgetés-mód leáll, nem kérdésként kezeljük.
        if (isStopExit(heard)) {
            stopTalk("Rendben, abbahagyom.")
            return TurnResult.HEARD
        }
        // Új beszéd érkezett: ha dal szólt, az leáll.
        songPlayer.stop()
        // A kör a kezdetén rögzíti a beszélőt (0.3 terv, 4. lépés): a
        // hangulat-mentés, a biztosíték és az előzmény-írás is őt kapja,
        // akkor is, ha a kör közben koppintással beszélőt váltanak. Az
        // előzmény-írás kapujához a beszélgetés-generáció is rögzül.
        val turnSpeaker = currentSpeaker
        val turnGen = conversationGen
        noteUserTurn(heard, turnSpeaker)
        // Feltérképezés csak kérésre: hangos kérésre elemzés indul, a javaslat
        // a Szerepek kártyára kerül jóváhagyásra, a beszélgetést nem szakítja meg.
        // Tanításnál („jegyezd meg, hogy …”) a mondat szavai nem indíthatnak
        // feltérképezést, dalt vagy tudásdobozt; a jegyzetet az agy menti.
        val teaching = FactRules.explicitNote(heard) != null
        if (!teaching && RoleMapping.isRequest(heard)) {
            val reply = requestRoleMapping()
            addToHistory(turnGen, heard, reply)
            speakReply(reply)
            awakeUntil = System.currentTimeMillis() + AWAKE_WINDOW_MS
            return TurnResult.HEARD
        }
        // Gyakori parancsok helyben, modell nélkül (azonnali, offline is működik).
        commands.handle(heard)?.let { reply ->
            _timing.value = "helyi parancs, modell nélkül"
            _reason.value = ""
            addToHistory(turnGen, heard, reply)
            if (history.size >= 20) maybeSummarizeSession()
            speakReply(reply)
            awakeUntil = System.currentTimeMillis() + AWAKE_WINDOW_MS
            return TurnResult.HEARD
        }
        // Dal kérésre: a dallamot a SongPlayer játssza, a szöveget soronként mondja
        // a társ — modell és internet nélkül, a dalbankból.
        (if (teaching) null else TaleWorld.songFor(heard))?.let { song ->
            _timing.value = "dalbank, modell nélkül"
            _reason.value = ""
            addToHistory(turnGen, heard, "Eléneklem: ${song.cim}.")
            singSong(song)
            awakeUntil = System.currentTimeMillis() + AWAKE_WINDOW_MS
            return TurnResult.HEARD
        }
        _state.value = UiState(Mood.THINKING, heard, brain.lastUsedOnline, continuous)
        val tBrain = System.currentTimeMillis()
        // Témaválasztás egy helyen, a teljes sorrendben (TopicMatch.select):
        // mese, utána a biztonsági elsőbbség (gomba, majd a konkrét
        // találkozás: sérült vagy talált állat), majd a „milyen fa ez?”
        // fahatározó (erdő), szakma, kert, erdő, élővilág. A választott
        // doboz tartalma csak erre az egy válaszra kerül be a promptba
        // (a SYSTEM_PROMPT a modulok pending mezőiből olvassa); a válasz
        // után azonnal törlődik, az állandó rendszerüzenetbe nem kerül be.
        val tale: TaleWorld.Tale? = when (val topic = if (teaching) null else TopicMatch.select(heard)) {
            is TopicMatch.Selection.Tale -> {
                TaleWorld.pendingTale = topic.tale
                DiagLog.add("mese a promptban ehhez a válaszhoz: ${topic.tale.cim}")
                topic.tale
            }
            is TopicMatch.Selection.Trade -> {
                TradeWorld.pendingBox = topic.box
                DiagLog.add("szakma-doboz a promptban ehhez a válaszhoz: ${topic.box.cim}")
                null
            }
            is TopicMatch.Selection.Garden -> {
                GardenWorld.pendingSelection = topic.selection
                DiagLog.add("kert-doboz a promptban ehhez a válaszhoz")
                null
            }
            is TopicMatch.Selection.Forest -> {
                ForestWorld.pendingSelection = topic.selection
                DiagLog.add("erdő-doboz a promptban ehhez a válaszhoz")
                null
            }
            is TopicMatch.Selection.Wildlife -> {
                WildlifeWorld.pendingSelection = topic.selection
                DiagLog.add("élővilág-doboz a promptban ehhez a válaszhoz")
                null
            }
            null -> null
        }
        tools.startTurn(turnSpeaker)
        val brainAnswer = try {
            // Az előzmény másolata megy az agynak: az élő listát beszélő-
            // váltáskor a koppintás kiürítheti, miközben az agy háttérszálon
            // még olvassa — üres előzmény vagy olvasási hiba lenne belőle
            // (javítókör, Claude-verdikt alapján).
            brain.reply(history.toList(), heard)
        } finally {
            TaleWorld.pendingTale = null
            TradeWorld.pendingBox = null
            GardenWorld.pendingSelection = null
            ForestWorld.pendingSelection = null
            WildlifeWorld.pendingSelection = null
        }
        // Mentési biztosíték: ha a kimondott jegyzetkérésre az agy nem mentett,
        // a társ maga menti, és a biztosíték sora kerül a válaszba (D lépés).
        val answerRaw = notedReply(brainAnswer, tools.ensureNoted(heard, turnSpeaker))
        val (emotion, answer) = parseEmotion(answerRaw)
        _reason.value = brain.lastError
        _timing.value = "agy összesen: %.1f s · %s".format((System.currentTimeMillis() - tBrain) / 1000.0, CloudBrain.lastTrace)
        addToHistory(turnGen, heard, answerRaw)
        if (history.size >= 20) maybeSummarizeSession()

        speakReply(answer, emotion)
        // Mese dalbetéte: ha a meséhez dal tartozik a dalbankból, a társ a dal
        // első sorait ritmusosan, a saját TTS-hangján mondja el a mese végén.
        if (tale != null) {
            TaleWorld.songForTale(tale)?.let { song -> singInterlude(song) }
        }
        awakeUntil = System.currentTimeMillis() + AWAKE_WINDOW_MS
        return TurnResult.HEARD
    }

    private suspend fun say(text: String, mood: Mood) {
        _state.value = UiState(mood, text, brain.lastUsedOnline, continuous)
        output.speak(text, voiceModeFor(text, mood))
        _state.value = UiState(online = brain.lastUsedOnline, continuous = continuous)
    }

    override fun onCleared() {
        liveSession?.close("app leállás")
        output.shutdown()
    }
}

/* ===================== Szem ===================== */

@Composable
fun EyesCanvas(mood: Mood, modifier: Modifier = Modifier, gaze: Offset? = null, emotion: Mood = Mood.NEUTRAL, blinkMode: MicroBehavior.BlinkMode = MicroBehavior.BlinkMode.NORMAL, wireframe: Boolean = false, waitingSignal: Boolean = true) {
    val look = if (mood == Mood.SPEAKING && emotion != Mood.NEUTRAL) emotion else mood
    val talking = mood == Mood.SPEAKING
    val gx by animateFloatAsState(gaze?.x ?: 0f, tween(250), label = "gx")
    val gy by animateFloatAsState(gaze?.y ?: 0f, tween(250), label = "gy")
    val track by animateFloatAsState(if (gaze != null) 1f else 0f, tween(400), label = "track")
    val blink = remember { Animatable(1f) }
    LaunchedEffect(blinkMode, mood, waitingSignal) {
        // Micro Life: dupla vagy lassú pislogás a meglévő animációval,
        // utána a szokásos véletlen pislogás folytatódik.
        when (blinkMode) {
            MicroBehavior.BlinkMode.DOUBLE -> repeat(2) {
                blink.animateTo(0.05f, tween(80))
                blink.animateTo(1f, tween(120))
                delay(90)
            }
            MicroBehavior.BlinkMode.SLOW -> {
                blink.animateTo(0.05f, tween(300))
                blink.animateTo(1f, tween(400))
            }
            MicroBehavior.BlinkMode.NORMAL -> {}
        }
        while (true) {
            delay(WaitingSignal.blinkGapMs(waitingSignal, mood == Mood.THINKING, Random.nextLong(2000, 5500)))
            blink.animateTo(0.05f, tween(80))
            blink.animateTo(1f, tween(120))
        }
    }
    val transition = rememberInfiniteTransition(label = "idle")
    val drift by transition.animateFloat(
        -1f, 1f,
        infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Reverse), label = "drift"
    )
    val pulse by transition.animateFloat(
        0.96f, 1.04f,
        infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "pulse"
    )
    val talk by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(190), RepeatMode.Reverse), label = "talk"
    )
    val spin by transition.animateFloat(
        0f, 6.2832f,
        infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin"
    )

    val openness = when (look) {
        Mood.SURPRISED -> 1.15f
        Mood.SAD, Mood.THINKING -> 0.8f
        Mood.HAPPY -> 0.7f
        Mood.LAUGH -> 0.35f
        Mood.SLEEPY -> 0.45f
        Mood.ANGRY -> 0.85f
        else -> 1f
    }
    val eyeColor = when (look) {
        Mood.LOVE -> Color(0xFFFF7CA8)
        Mood.LAUGH -> Color(0xFFFFE27C)
        Mood.ANGRY -> Color(0xFFFF7C6B)
        Mood.SLEEPY -> Color(0xFF7C8FA8)
        Mood.LISTENING -> Color(0xFF7CD4FF)
        Mood.THINKING -> Color(0xFFFFD27C)
        Mood.SAD -> Color(0xFF9AA7FF)
        else -> Color(0xFF7CFFB2)
    }
    val scale = if (mood == Mood.SPEAKING || WaitingSignal.active(waitingSignal, mood == Mood.THINKING)) pulse else 1f
    // Drótvázas arc 3. kör: színárnyalat a zöldön belül a
    // hangulathoz és az ötlet súlyához, éjszaka tompítva. Az
    // átmenet lassú (1,2 mp), villogás nincs; rázáskor a piros
    // szem marad a jelzés, a drótváz nem pirosodik.
    val wireShade = WireframeFace.shade(look, java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY))
    val wireColor by animateColorAsState(
        Color(wireShade.r, wireShade.g, wireShade.b), tween(1200), label = "wireColor",
    )
    val wireAlpha by animateFloatAsState(wireShade.alphaScale, tween(1200), label = "wireAlpha")
    val wireStroke by animateFloatAsState(wireShade.strokeScale, tween(1200), label = "wireStroke")

    Canvas(modifier.fillMaxSize().background(Color(0xFF02080A))) {
        val eyeW = minOf(size.width * 0.30f, size.height * 0.14f)
        val eyeH = minOf(size.height * 0.40f, eyeW * 3.1f)
        val cy = size.height / 2
        val sy = openness * blink.value.coerceAtLeast(0.04f) * scale
        // Drótvázas arc 1-3. kör: nagyon halvány rács, finom kontúr a
        // szemek körül, az egész arcforma drótváza térbeli
        // elmozdulással a tekintet és az arckövetés alapján, a
        // hangulathoz igazodó zöld színárnyalattal. Csak rajzolási
        // réteg, a mozgások és a száj-szinkron változatlanok;
        // kikapcsolva pontosan a régi arc látszik.
        val wireShift = WireframeFace.shift(gx, gy, track, drift)
        if (wireframe) {
            for (line in WireframeFace.grid(true)) {
                drawLine(
                    wireColor.copy(alpha = (line.alpha * wireAlpha).coerceIn(0f, 1f)),
                    Offset(line.x1 * size.width, line.y1 * size.height),
                    Offset(line.x2 * size.width, line.y2 * size.height),
                    strokeWidth = 1.5f,
                )
            }
            for (poly in WireframeFace.face(true, wireShift)) {
                val path = Path().apply {
                    poly.points.forEachIndexed { i, p ->
                        val px = p.x * size.width
                        val py = p.y * size.height
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                }
                drawPath(path, wireColor.copy(alpha = (poly.alpha * wireAlpha).coerceIn(0f, 1f)), style = Stroke(eyeW * 0.008f * wireStroke, cap = StrokeCap.Round))
            }
            for (node in WireframeFace.nodes(true, wireShift)) {
                drawCircle(
                    wireColor.copy(alpha = (node.alpha * wireAlpha).coerceIn(0f, 1f)),
                    eyeW * 0.018f,
                    Offset(node.x * size.width, node.y * size.height),
                )
            }
            val shiftPx = wireShift.x * size.width
            val shiftPy = wireShift.y * size.height
            for (cx in listOf(size.width * 0.26f, size.width * 0.74f)) {
                for (contour in WireframeFace.contours(true, cx, cy, eyeW, eyeH, shiftPx, shiftPy)) {
                    drawOval(
                        wireColor.copy(alpha = (contour.alpha * wireAlpha).coerceIn(0f, 1f)),
                        Offset(contour.cx - contour.width / 2, contour.cy - contour.height / 2),
                        Size(contour.width, contour.height),
                        style = Stroke(eyeW * 0.012f * wireStroke),
                    )
                }
                val brow = WireframeFace.browArc(true, cx, cy, eyeW, eyeH, shiftPx, shiftPy)
                if (brow != null) {
                    drawArc(
                        wireColor.copy(alpha = (brow.alpha * wireAlpha).coerceIn(0f, 1f)),
                        startAngle = 200f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(brow.cx - brow.width / 2, brow.cy - brow.height / 2),
                        size = Size(brow.width, brow.height),
                        style = Stroke(eyeW * 0.014f * wireStroke, cap = StrokeCap.Round),
                    )
                }
            }
        }
        listOf(size.width * 0.26f, size.width * 0.74f).forEachIndexed { idx, cx ->
            val c = Offset(cx, cy)
            withTransform({ scale(1f, if (look == Mood.WINK && idx == 1) 0.05f else sy, c) }) {
                val left = cx - eyeW / 2
                val top = cy - eyeH / 2
                // lágy fénykör az egész szem körül
                drawOval(
                    Brush.radialGradient(listOf(eyeColor.copy(alpha = 0.35f), Color.Transparent), c, eyeH * 0.62f),
                    Offset(cx - eyeH * 0.62f, cy - eyeH * 0.62f), Size(eyeH * 1.24f, eyeH * 1.24f),
                )
                // üvegtest
                drawOval(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0B3A36), Color(0xFF061C20), Color(0xFF0B3A36)), top, top + eyeH,
                    ),
                    Offset(left, top), Size(eyeW, eyeH),
                )
                drawOval(eyeColor, Offset(left, top), Size(eyeW, eyeH), style = Stroke(eyeW * 0.045f))
                drawOval(
                    eyeColor.copy(alpha = 0.45f),
                    Offset(left + eyeW * 0.07f, top + eyeW * 0.07f), Size(eyeW * 0.86f, eyeH - eyeW * 0.14f),
                    style = Stroke(eyeW * 0.012f),
                )
                // külső gyűrű apró osztásokkal (lassan forog)
                val ringR = eyeW * 0.62f
                drawCircle(eyeColor.copy(alpha = 0.7f), ringR, c, style = Stroke(eyeW * 0.014f))
                for (i in 0 until 72) {
                    val ang = spin * 0.3f + i * (2f * Math.PI.toFloat() / 72f)
                    val len = if (i % 6 == 0) eyeW * 0.07f else eyeW * 0.035f
                    drawLine(
                        eyeColor.copy(alpha = 0.6f),
                        Offset(cx + cos(ang) * ringR, cy + sin(ang) * ringR),
                        Offset(cx + cos(ang) * (ringR - len), cy + sin(ang) * (ringR - len)),
                        strokeWidth = eyeW * 0.008f,
                    )
                }
                // írisz
                val irisR = eyeW * 0.46f
                val dx: Float
                val dy: Float
                if (look == Mood.THINKING) {
                    dx = cos(spin) * eyeW * 0.08f
                    dy = sin(spin) * eyeW * 0.08f
                } else {
                    dx = drift * eyeW * 0.07f * (1f - track) + gx * eyeW * 0.17f * track
                    dy = gy * eyeW * 0.14f * track
                }
                val ic = Offset(cx + dx, cy + dy)
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFF031512), eyeColor.copy(alpha = 0.55f), eyeColor, Color(0xFF0E6A6A)),
                        ic, irisR,
                    ),
                    irisR, ic,
                )
                for (i in 0 until 60) {
                    val ang = i * (2f * Math.PI.toFloat() / 60f)
                    drawLine(
                        Color.White.copy(alpha = 0.22f),
                        Offset(ic.x + cos(ang) * irisR * 0.35f, ic.y + sin(ang) * irisR * 0.35f),
                        Offset(ic.x + cos(ang) * irisR * 0.97f, ic.y + sin(ang) * irisR * 0.97f),
                        strokeWidth = eyeW * 0.006f,
                    )
                }
                drawCircle(Color(0xFF0E7A62), irisR, ic, style = Stroke(eyeW * 0.02f))
                // pupilla
                if (look == Mood.LOVE) drawHeart(ic, irisR * 0.62f, Color(0xFFFF4F8B)) else drawCircle(Color.Black, irisR * 0.46f, ic)
                // csillanás a pupillán és az üvegen
                drawCircle(Color.White.copy(alpha = 0.85f), irisR * 0.1f, Offset(ic.x - irisR * 0.18f, ic.y - irisR * 0.18f))
                drawOval(
                    Color.White.copy(alpha = 0.16f),
                    Offset(left + eyeW * 0.14f, top + eyeH * 0.05f), Size(eyeW * 0.22f, eyeH * 0.30f),
                )
                if (look == Mood.ANGRY) {
                    val inner = if (idx == 0) left + eyeW + 6f else left - 6f
                    val outer = if (idx == 0) left - 6f else left + eyeW + 6f
                    val lid = Path().apply {
                        moveTo(outer, top - 6f)
                        lineTo(inner, top - 6f)
                        lineTo(inner, top + eyeH * 0.30f)
                        close()
                    }
                    drawPath(lid, Color(0xFF02080A))
                }
            }
        }
        // száj
        val mw = eyeW * 0.9f
        val mc = Offset(size.width / 2, cy + eyeH / 2 + size.height * 0.07f)
        val sw = mw * 0.06f
        fun curve(bend: Float, halfW: Float, shift: Float = 0f) = Path().apply {
            moveTo(mc.x - halfW + shift, mc.y)
            quadraticBezierTo(mc.x + shift, mc.y + bend, mc.x + halfW + shift, mc.y)
        }
        fun line(path: Path) {
            drawPath(path, eyeColor.copy(alpha = 0.25f), style = Stroke(sw * 3f, cap = StrokeCap.Round))
            drawPath(path, eyeColor, style = Stroke(sw, cap = StrokeCap.Round))
        }
        when {
            talking || look == Mood.LAUGH -> {
                val h = mw * (0.08f + 0.34f * (if (talking) talk else 0.9f))
                val w = mw * 0.55f
                drawOval(Color(0xFF031512), Offset(mc.x - w / 2, mc.y - h / 2), Size(w, h))
                drawOval(eyeColor, Offset(mc.x - w / 2, mc.y - h / 2), Size(w, h), style = Stroke(sw))
            }
            look == Mood.SURPRISED -> {
                drawCircle(eyeColor.copy(alpha = 0.25f), mw * 0.15f, mc, style = Stroke(sw * 3f))
                drawCircle(eyeColor, mw * 0.15f, mc, style = Stroke(sw))
            }
            look == Mood.HAPPY || look == Mood.LOVE || look == Mood.WINK -> line(curve(mw * 0.55f, mw * 0.5f))
            look == Mood.SAD -> line(curve(-mw * 0.35f, mw * 0.3f))
            look == Mood.ANGRY -> line(curve(-mw * 0.25f, mw * 0.3f))
            look == Mood.SLEEPY -> line(curve(0f, mw * 0.15f))
            look == Mood.THINKING -> line(curve(0f, mw * 0.18f, shift = mw * 0.2f))
            else -> line(curve(mw * 0.14f, mw * 0.34f))
        }
        // Drótváz-ívek a száj körül: a meglévő szájmozgást követik,
        // a száj időzítése és a Life Core prioritásai változatlanok.
        if (wireframe) {
            val mouthOpen = when {
                talking -> talk
                look == Mood.LAUGH -> 0.9f
                look == Mood.SURPRISED -> 0.5f
                else -> 0f
            }
            for (arc in WireframeFace.mouthArcs(
                true, mc.x, mc.y, mw, mouthOpen,
                wireShift.x * size.width, wireShift.y * size.height,
            )) {
                drawOval(
                    wireColor.copy(alpha = (arc.alpha * wireAlpha).coerceIn(0f, 1f)),
                    Offset(arc.cx - arc.width / 2, arc.cy - arc.height / 2),
                    Size(arc.width, arc.height),
                    style = Stroke(eyeW * 0.010f * wireStroke),
                )
            }
        }
    }
}

/* ===================== Maci arc ===================== */

@Composable
fun BearCanvas(mood: Mood, modifier: Modifier = Modifier, gaze: Offset? = null, emotion: Mood = Mood.NEUTRAL, blinkMode: MicroBehavior.BlinkMode = MicroBehavior.BlinkMode.NORMAL, waitingSignal: Boolean = true) {
    val look = if (mood == Mood.SPEAKING && emotion != Mood.NEUTRAL) emotion else mood
    val talking = mood == Mood.SPEAKING
    val gx by animateFloatAsState(gaze?.x ?: 0f, tween(250), label = "gx")
    val gy by animateFloatAsState(gaze?.y ?: 0f, tween(250), label = "gy")
    val track by animateFloatAsState(if (gaze != null) 1f else 0f, tween(400), label = "track")
    val blink = remember { Animatable(1f) }
    LaunchedEffect(blinkMode, mood, waitingSignal) {
        // Micro Life: dupla vagy lassú pislogás a meglévő animációval,
        // utána a szokásos véletlen pislogás folytatódik.
        when (blinkMode) {
            MicroBehavior.BlinkMode.DOUBLE -> repeat(2) {
                blink.animateTo(0.05f, tween(80))
                blink.animateTo(1f, tween(120))
                delay(90)
            }
            MicroBehavior.BlinkMode.SLOW -> {
                blink.animateTo(0.05f, tween(300))
                blink.animateTo(1f, tween(400))
            }
            MicroBehavior.BlinkMode.NORMAL -> {}
        }
        while (true) {
            delay(WaitingSignal.blinkGapMs(waitingSignal, mood == Mood.THINKING, Random.nextLong(2000, 5500)))
            blink.animateTo(0.05f, tween(80))
            blink.animateTo(1f, tween(120))
        }
    }
    val transition = rememberInfiniteTransition(label = "bear")
    val drift by transition.animateFloat(
        -1f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Reverse), label = "drift"
    )
    val talk by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(190), RepeatMode.Reverse), label = "talk"
    )
    val spin by transition.animateFloat(
        0f, 6.2832f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "spin"
    )
    val gold = Color(0xFFC9A24B)
    val cream = Color(0xFFEDE3C8)
    val green = Color(0xFF2E6B4C)

    Canvas(modifier.fillMaxSize().background(Color(0xFF0B0F0C))) {
        val w = size.width
        val h = size.height
        val gw = minOf(w * 0.38f, h * 0.17f)
        val gh = minOf(h * 0.40f, gw * 2.3f)
        val cy = h * 0.40f
        val xs = listOf(w * 0.27f, w * 0.73f)

        // fülek
        listOf(w * 0.13f, w * 0.87f).forEach { ex ->
            drawCircle(Color(0xFF3C7A55), gw * 0.30f, Offset(ex, cy - gh * 0.47f))
            drawCircle(Color(0xFFB8923F), gw * 0.18f, Offset(ex, cy - gh * 0.47f))
        }

        xs.forEachIndexed { idx, cx ->
            val s = if (idx == 0) -1f else 1f
            val left = cx - gw / 2
            val top = cy - gh / 2
            // szemüveg-keret
            drawOval(
                Brush.verticalGradient(listOf(Color(0xFF2E6B4C), Color(0xFF1B4533)), top, top + gh),
                Offset(left, top), Size(gw, gh),
            )
            // áramköri minta az üvegen
            val clip = Path().apply { addOval(Rect(Offset(left, top), Size(gw, gh))) }
            clipPath(clip) {
                val lc = Color(0xFF8FD0A0).copy(alpha = 0.32f)
                for (k in 1..9) {
                    val y = top + gh * k / 10f
                    val bend = if (k % 2 == 0) gw * 0.18f else -gw * 0.18f
                    val x0 = left + gw * (0.12f + 0.05f * (k % 3))
                    drawLine(lc, Offset(x0, y), Offset(cx + bend, y), strokeWidth = gw * 0.012f)
                    drawLine(lc, Offset(cx + bend, y), Offset(cx + bend, y + gh * 0.05f), strokeWidth = gw * 0.012f)
                    drawCircle(lc, gw * 0.016f, Offset(x0, y))
                    drawCircle(lc, gw * 0.016f, Offset(cx + bend, y + gh * 0.05f))
                }
            }
            drawOval(gold, Offset(left, top), Size(gw, gh), style = Stroke(gw * 0.035f))
            drawOval(
                Color(0xFF8E7A3A), Offset(left + gw * 0.05f, top + gw * 0.05f),
                Size(gw * 0.9f, gh - gw * 0.1f), style = Stroke(gw * 0.01f),
            )

            // kerek szem
            val er = gw * 0.34f
            val ec = Offset(
                cx + drift * gw * 0.03f * (1f - track) + gx * gw * 0.12f * track,
                cy + gh * 0.03f + gy * gw * 0.10f * track,
            )
            val sy = blink.value.coerceAtLeast(0.05f) *
                (if (look == Mood.WINK && idx == 1) 0.05f else when (look) {
                    Mood.HAPPY -> 0.8f
                    Mood.SURPRISED -> 1.1f
                    Mood.LAUGH -> 0.3f
                    Mood.SLEEPY -> 0.45f
                    Mood.ANGRY -> 0.9f
                    else -> 1f
                })
            withTransform({ scale(1f, sy, ec) }) {
                drawCircle(Color(0xFF1C3B2F), er * 1.2f, ec)
                drawCircle(gold, er * 1.2f, ec, style = Stroke(gw * 0.015f))
                drawCircle(Color(0xFF26493C), er * 1.05f, ec, style = Stroke(gw * 0.025f))
                val irisCenter = if (look == Mood.THINKING) Offset(ec.x + cos(spin) * er * 0.12f, ec.y + sin(spin) * er * 0.12f) else ec
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFE0A64A), Color(0xFFB97A24), Color(0xFF5A3511)), irisCenter, er * 0.9f),
                    er * 0.9f, irisCenter,
                )
                val pupil = er * (if (look == Mood.SURPRISED) 0.5f else 0.38f)
                if (look == Mood.LOVE) drawHeart(irisCenter, er * 0.62f, Color(0xFFFF4F8B)) else drawCircle(Color.Black, pupil, irisCenter)
                drawCircle(Color.White.copy(alpha = 0.9f), er * 0.12f, Offset(irisCenter.x - er * 0.25f, irisCenter.y - er * 0.28f))
                drawCircle(Color.White.copy(alpha = 0.35f), er * 0.07f, Offset(irisCenter.x + er * 0.28f, irisCenter.y + er * 0.22f))
            }

            // szemöldök
            var lift = 0f
            var deg = 0f
            when (look) {
                Mood.ANGRY -> { deg = -s * 16f; lift = -gh * 0.02f }
                Mood.SLEEPY -> lift = -gh * 0.03f
                Mood.LAUGH -> lift = gh * 0.04f
                Mood.LOVE -> lift = gh * 0.02f
                Mood.SAD -> deg = s * 14f
                Mood.HAPPY -> { deg = -s * 6f; lift = gh * 0.02f }
                Mood.SURPRISED -> lift = gh * 0.05f
                Mood.THINKING -> if (idx == 1) { lift = gh * 0.04f; deg = -s * 8f }
                else -> {}
            }
            val bc = Offset(cx, cy - gh * 0.30f - lift)
            withTransform({ rotate(deg, bc) }) {
                drawRoundRect(
                    cream, Offset(bc.x - gw * 0.26f, bc.y - gw * 0.045f), Size(gw * 0.52f, gw * 0.09f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(gw * 0.045f),
                )
            }
        }

        // pofa és száj
        val mr = gw * 0.34f
        val mc = Offset(w / 2, cy + gh * 0.30f)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFF6EDD3), Color(0xFFD8CBA6)), mc, mr),
            mr, mc,
        )
        drawCircle(gold.copy(alpha = 0.6f), mr, mc, style = Stroke(gw * 0.012f))
        val nose = Offset(mc.x, mc.y - mr * 0.45f)
        drawOval(green, Offset(nose.x - mr * 0.28f, nose.y - mr * 0.17f), Size(mr * 0.56f, mr * 0.36f))
        drawOval(Color.White.copy(alpha = 0.4f), Offset(nose.x - mr * 0.12f, nose.y - mr * 0.12f), Size(mr * 0.16f, mr * 0.08f))
        val my = mc.y + mr * 0.12f
        drawLine(green, Offset(mc.x, nose.y + mr * 0.17f), Offset(mc.x, my), strokeWidth = gw * 0.014f)
        val ink = Color(0xFF2B1A14)
        fun smile(bend: Float, half: Float) {
            val path = Path().apply {
                moveTo(mc.x - half, my)
                quadraticBezierTo(mc.x, my + bend, mc.x + half, my)
            }
            drawPath(path, ink, style = Stroke(gw * 0.016f, cap = StrokeCap.Round))
        }
        when {
            talking || look == Mood.LAUGH -> {
                val oh = mr * (0.12f + 0.5f * (if (talking) talk else 0.9f))
                val ow = mr * 0.9f
                drawOval(Color(0xFF3A1520), Offset(mc.x - ow / 2, my), Size(ow, oh))
                if (oh > mr * 0.3f) drawOval(Color(0xFFE88A9A), Offset(mc.x - ow * 0.28f, my + oh * 0.55f), Size(ow * 0.56f, oh * 0.4f))
                drawOval(ink, Offset(mc.x - ow / 2, my), Size(ow, oh), style = Stroke(gw * 0.012f))
            }
            look == Mood.SURPRISED -> drawOval(Color(0xFF3A1520), Offset(mc.x - mr * 0.14f, my), Size(mr * 0.28f, mr * 0.36f))
            look == Mood.HAPPY || look == Mood.LOVE || look == Mood.WINK -> smile(mr * 0.6f, mr * 0.55f)
            look == Mood.SAD -> smile(-mr * 0.35f, mr * 0.35f)
            look == Mood.ANGRY -> smile(-mr * 0.25f, mr * 0.3f)
            look == Mood.SLEEPY -> smile(0f, mr * 0.15f)
            look == Mood.THINKING -> smile(0f, mr * 0.2f)
            else -> smile(mr * 0.28f, mr * 0.4f)
        }
    }
}

/* ===================== Beállítások ===================== */

/** Ékezet-érzéketlen kisbetűsítés a beállítás-keresőhöz. */
private fun String.norm(): String {
    var s = lowercase()
    for ((a, b) in listOf("á" to "a", "é" to "e", "í" to "i", "ó" to "o", "ö" to "o", "ő" to "o", "ú" to "u", "ü" to "u", "ű" to "u")) s = s.replace(a, b)
    return s
}

/** Ikon körben, a szekció accent színének halvány hátterével (kártyás fejléc). */
@Composable
private fun IconCircle(icon: String, accent: Color) {
    Box(
        modifier = Modifier.width(48.dp).height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(accent.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(icon, style = TextStyle(fontSize = 24.sp))
    }
}

/** Egy összecsukható beállítás-szekció fejléce kártya formában (ikon körben + cím + alcím + állapot + nyíl). */
@Composable
private fun SectionHeader(icon: String, accent: Color, title: String, subtitle: String, summary: String, open: Boolean, onToggle: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF101418))
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable { onToggle() }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconCircle(icon, accent)
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                BasicText(
                    title,
                    style = TextStyle(color = Color.White, fontSize = 18.sp),
                )
                BasicText(
                    subtitle,
                    style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
                )
            }
            if (summary.isNotBlank()) BasicText(
                summary,
                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 13.sp),
            )
            BasicText(
                if (open) "▾" else "›",
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 18.sp),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}


@Composable
fun SettingsScreen(settings: Settings, memory: Memory, voices: List<String>, voiceNote: String, onPreview: () -> Unit, localModelState: StateFlow<LocalModelStatus>, localDownloadedBytes: StateFlow<Long>, localBytesToDownload: StateFlow<Long>, onLocalDownload: () -> Unit, roleMappingStatus: StateFlow<String>, onRoleMapping: () -> String, onSpeakersChanged: () -> Unit = {}, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var key by remember { mutableStateOf(settings.apiKey) }
    var model by remember { mutableStateOf(settings.model) }
    var bKey by remember { mutableStateOf(settings.bigKey) }
    var bModel by remember { mutableStateOf(settings.bigModel) }
    var gKey by remember { mutableStateOf(settings.groqKey) }
    var gModel by remember { mutableStateOf(settings.groqModel) }
    var forceOpenRouter by remember { mutableStateOf(settings.forceOpenRouter) }
    var summarize by remember { mutableStateOf(settings.summarizeChats) }
    var checkContra by remember { mutableStateOf(settings.checkContradictions) }
    var pendingFact by remember { mutableStateOf(memory.pendingFact()) }
    var remindTasks by remember { mutableStateOf(settings.remindTasks) }
    var remindBefore by remember { mutableStateOf(settings.remindBeforeMin) }
    var tasks by remember { mutableStateOf(memory.taskList()) }
    var readNotif by remember { mutableStateOf(settings.readNotifications) }
    var notifs by remember { mutableStateOf(memory.notificationList()) }
    var notifApps by remember { mutableStateOf(settings.notifApps) }
    val installedNotifApps = remember {
        NotificationService.NOTIF_APPS.filter { (pkg, _) ->
            try { ctx.packageManager.getApplicationInfo(pkg, 0); true } catch (_: Exception) { false }
        }
    }
    var episodes by remember { mutableStateOf(memory.episodeList()) }
    var userMood by remember { mutableStateOf(memory.currentMood()) }
    var facts by remember { mutableStateOf(memory.all()) }
    var face by remember { mutableStateOf(settings.face) }
    var showText by remember { mutableStateOf(settings.showText) }
    var faceTrack by remember { mutableStateOf(settings.faceTrack) }
    var alive by remember { mutableStateOf(settings.alive) }
    var waitingSignal by remember { mutableStateOf(settings.waitingSignal) }
    var wireframe by remember { mutableStateOf(settings.wireframeFace) }
    var proactiveHello by remember { mutableStateOf(settings.proactiveHello) }
    var proactiveFace by remember { mutableStateOf(settings.proactiveFaceGreeting) }
    var proactiveMorning by remember { mutableStateOf(settings.proactiveMorning) }
    var proactiveTaskMention by remember { mutableStateOf(settings.proactiveTaskMention) }
    var initiativesToday by remember { mutableStateOf(memory.initiativesToday()) }
    val localState by localModelState.collectAsState()
    val localDownloaded by localDownloadedBytes.collectAsState()
    val localTotal by localBytesToDownload.collectAsState()
    var wake by remember { mutableStateOf(settings.wakeWord) }
    var quietBeep by remember { mutableStateOf(settings.muteBeep) }
    var voice by remember { mutableStateOf(settings.ttsVoice) }
    var gTts by remember { mutableStateOf(settings.geminiTts) }
    var gVoice by remember { mutableStateOf(settings.geminiVoice) }
    var ttsModel by remember { mutableStateOf(settings.ttsModel) }
    var liveMode by remember { mutableStateOf(settings.liveMode) }
    var liveModel by remember { mutableStateOf(settings.liveModel) }
    var liveVoice by remember { mutableStateOf(settings.liveVoice) }
    var liveInterruptible by remember { mutableStateOf(settings.liveInterruptible) }
    var rate by remember { mutableStateOf(settings.ttsRate) }
    var pitch by remember { mutableStateOf(settings.ttsPitch) }
    var voiceStyles by remember { mutableStateOf(settings.voiceStyles) }
    val fieldStyle = TextStyle(color = Color.White, fontSize = 16.sp)
    val label = TextStyle(color = Color.White, fontSize = 15.sp)
    var query by remember { mutableStateOf("") }
    var privateOn by remember { mutableStateOf(settings.privateKnowledge) }
    var privateStatus by remember { mutableStateOf("") }
    var privateCount by remember { mutableStateOf(Knowledge.privateData.entryCount) }
    var confirmDeletePrivate by remember { mutableStateOf(false) }
    var confirmDeleteFact by remember { mutableStateOf<String?>(null) }
    var rolesOn by remember { mutableStateOf(settings.roleNotes) }
    var roleCount by remember { mutableStateOf(Knowledge.roleNotes.size) }
    var roleStatus by remember { mutableStateOf("") }
    var roleSpeaker by remember { mutableStateOf<String?>(null) }
    var roleMod by remember { mutableStateOf(RoleNotes.MOD_AUTO) }
    var roleHangnem by remember { mutableStateOf("") }
    var roleErdeklodes by remember { mutableStateOf("") }
    var roleKerulendo by remember { mutableStateOf("") }
    var confirmDeleteRole by remember { mutableStateOf(false) }
    var mappingOn by remember { mutableStateOf(settings.roleMapping) }
    var mappingTick by remember { mutableStateOf(0) }
    val mappingStatus by roleMappingStatus.collectAsState()
    val privatePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val err = Knowledge.importPrivate(ctx, text)
                if (err == null) {
                    settings.privateImportedAt = System.currentTimeMillis()
                    privateCount = Knowledge.privateData.entryCount
                    privateStatus = "Import kész: $privateCount bejegyzés, csak ezen a telefonon."
                    // A beszélőlista változott: ha a mostani beszélő nincs
                    // benne, a ViewModel visszaáll a gazdára (4. lépés).
                    onSpeakersChanged()
                } else privateStatus = err
            } catch (_: Exception) { privateStatus = "A fájl olvasása nem sikerült." }
        }
    }
    var openSections by remember { mutableStateOf<Set<Int>>(if (settings.apiKey.isBlank()) setOf(3) else emptySet()) }
    var keysDirty by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    val qNorm = query.norm().trim()
    fun rowMatch(vararg keys: String): Boolean {
        if (qNorm.isBlank()) return true
        return keys.any { it.norm().contains(qNorm) }
    }
    fun secMatch(vararg keys: String): Boolean {
        if (qNorm.isBlank()) return true
        return keys.any { it.norm().contains(qNorm) }
    }
    fun secOpen(id: Int, vararg keys: String): Boolean {
        if (qNorm.isNotBlank() && secMatch(*keys)) return true
        return openSections.contains(id)
    }
    fun toggleSection(id: Int) {
        openSections = if (openSections.contains(id)) openSections - id else openSections + id
    }
    Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
        if (showHelp) {
            HelpScreen { showHelp = false }
        } else {
        Column(
            Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (voiceNote.isNotBlank() && qNorm.isBlank()) {
                BasicText(voiceNote, style = TextStyle(color = Color(0xFFFFD27C), fontSize = 14.sp))
            }
            BasicText(
                "Beállítások",
                style = TextStyle(color = Color(0xFF7CE7F4), fontSize = 28.sp),
            )
            BasicText(
                "Személyre szabás • Teljes kontroll",
                style = TextStyle(color = Color(0xFF7CE7F4).copy(alpha = 0.7f), fontSize = 14.sp),
            )
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF101418)).border(1.dp, Color(0xFF4DD0E1).copy(alpha = 0.6f), RoundedCornerShape(16.dp)).padding(12.dp)) {
                BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (query.isEmpty()) BasicText(
                    "🔍 Keresés a beállításokban…",
                    style = TextStyle(color = Color.White.copy(alpha = 0.5f), fontSize = 16.sp),
                )
            }
            if (rowMatch("súgó segítség mit tud társ")) Box(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF101418))
                    .border(1.dp, Color(0xFF4DD0E1).copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .clickable { showHelp = true }
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconCircle("❓", Color(0xFF4DD0E1))
                    Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                        BasicText(
                            "Súgó — mit tud a társ?",
                            style = TextStyle(color = Color.White, fontSize = 18.sp),
                        )
                        BasicText(
                            "Gyors válaszok, tippek",
                            style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
                        )
                    }
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0xFF4DD0E1), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        BasicText(
                            "Koppints",
                            style = TextStyle(color = Color(0xFF7CE7F4), fontSize = 13.sp),
                        )
                    }
                    BasicText(
                        "›",
                        style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 18.sp),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            if (qNorm.isNotBlank() && !secMatch("társ arc robotszem maci drótvázas szöveg hibajelzés arckövetés kamera élő viselkedés beköszönés köszöntés reggeli értesítés ébresztő szó hé szem koppintás hosszú nyomás csipogás élő live hang gemini hang rendszerhang sebesség hangmagasság agyak api kulcs gemini groq openrouter nagy agy tartalék modell helyi modell nano letöltés teszt mentés beszélgetés memória összegzés ellentmondás hangulat korábbi beszélgetések jegyzetek feljegyzett műveletek feladatok emlékeztetők feladatkövetés értesítések olvasása messenger whatsapp viber sms gmail telefon rendszer adatvédelem diagnosztikai napló privát emlékek import")) BasicText(
                "Nincs ilyen beállítás",
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp),
            )
            if (secMatch("társ arc robotszem maci drótvázas szöveg hibajelzés arckövetés kamera élő viselkedés beköszönés köszöntés reggeli értesítés ébresztő szó hé szem koppintás hosszú nyomás csipogás")) {
                SectionHeader(
                    icon = "⚡",
                    accent = Color(0xFF7CFFB2),
                    title = "Társ",
                    subtitle = "A társad személyisége és viselkedése",
                    summary = "beköszönés " + if (proactiveHello) "BE" else "KI",
                    open = secOpen(1, "társ arc robotszem maci drótvázas szöveg hibajelzés arckövetés kamera élő viselkedés beköszönés köszöntés reggeli értesítés ébresztő szó hé szem koppintás hosszú nyomás csipogás"),
                    onToggle = { toggleSection(1) },
                )
                if (secOpen(1, "társ arc robotszem maci drótvázas szöveg hibajelzés arckövetés kamera élő viselkedés beköszönés köszöntés reggeli értesítés ébresztő szó hé szem koppintás hosszú nyomás csipogás")) {
            if (rowMatch("arc robotszem maci kinézet")) {
            BasicText(
                "Arc: " + if (face == 1) "Maci (koppints a váltáshoz)" else "Robotszem (koppints a váltáshoz)",
                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
                modifier = Modifier.clickable { face = 1 - face; settings.face = face }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("drótvázas arc drótváz robotszem kinézet")) {
            BasicText(
                "Drótvázas arc (robotszem, finom kontúr és halvány rács): " + if (wireframe) "BE" else "KI",
                style = TextStyle(color = if (wireframe) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { wireframe = !wireframe; settings.wireframeFace = wireframe }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("szöveg hibajelzés képernyő")) {
            BasicText(
                "Szöveg és hibajelzés a képernyőn: " + if (showText) "BE" else "KI (csak beszél)",
                style = TextStyle(color = if (showText) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { showText = !showText; settings.showText = showText }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("arckövetés kamera előlapi")) {
            BasicText(
                "Arckövetés (előlapi kamera, a képek nem hagyják el a telefont): " + if (faceTrack) "BE" else "KI",
                style = TextStyle(color = if (faceTrack) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { faceTrack = !faceTrack; settings.faceTrack = faceTrack }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("élő viselkedés körbenézés grimasz rázás")) {
            BasicText(
                "Magától élő viselkedés (körbenézés, grimaszok, köszönés, rázásra reagál): " + if (alive) "BE" else "KI",
                style = TextStyle(color = if (alive) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { alive = !alive; settings.alive = alive }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("várakozás jelzés gondolkodás válasz készül pulzálás pislogás")) {
            BasicText(
                "Várakozás-jelzés (amíg a válasz készül, pulzálás és gyakoribb pislogás): " + if (waitingSignal) "BE" else "KI",
                style = TextStyle(color = if (waitingSignal) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { waitingSignal = !waitingSignal; settings.waitingSignal = waitingSignal }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("beköszönés köszöntés arcos reggeli értesítés 07:30 feladatok említése csendes órák")) {
            BasicText(
                "Magától beköszönés (főkapcsoló, arcos üdvözlés + reggeli értesítés): " + if (proactiveHello) "BE" else "KI",
                style = TextStyle(color = if (proactiveHello) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable {
                    proactiveHello = !proactiveHello
                    settings.proactiveHello = proactiveHello
                    if (proactiveHello) GreetingScheduler.scheduleIfEnabled(ctx) else GreetingScheduler.cancel(ctx)
                    initiativesToday = memory.initiativesToday()
                }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("arcos üdvözlés reggeli értesítés 07:30 feladatok említése csendes órák köszöntés")) {
            if (proactiveHello) {
                BasicText(
                    "Arcos üdvözlés (ránézéskor köszön hanggal): " + if (proactiveFace) "BE" else "KI",
                    style = TextStyle(color = if (proactiveFace) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                    modifier = Modifier.clickable { proactiveFace = !proactiveFace; settings.proactiveFaceGreeting = proactiveFace }.padding(vertical = 6.dp),
                )
                BasicText(
                    "Reggeli értesítés (07:30, naponta egyszer): " + if (proactiveMorning) "BE" else "KI",
                    style = TextStyle(color = if (proactiveMorning) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                    modifier = Modifier.clickable {
                        proactiveMorning = !proactiveMorning
                        settings.proactiveMorning = proactiveMorning
                        if (proactiveMorning) GreetingScheduler.scheduleIfEnabled(ctx) else GreetingScheduler.cancel(ctx)
                    }.padding(vertical = 6.dp),
                )
                if (proactiveMorning && !ReminderScheduler.canScheduleExactAlarms(ctx)) BasicText(
                    "Figyelem: a pontos jelzés engedélye nincs megadva, ezért a reggeli értesítés késhet. " +
                        "Engedélyezd a rendszerbeállításokban (Jelzések és emlékeztetők).",
                    style = TextStyle(color = Color(0xFFFFD27C), fontSize = 13.sp),
                )
                BasicText(
                    "Feladatok említése a köszönésben: " + if (proactiveTaskMention) "BE" else "KI",
                    style = TextStyle(color = if (proactiveTaskMention) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                    modifier = Modifier.clickable { proactiveTaskMention = !proactiveTaskMention; settings.proactiveTaskMention = proactiveTaskMention }.padding(vertical = 6.dp),
                )
                BasicText("Csendes órák: 23:00–05:00 (éjszaka nem szólal meg hanggal)", style = label)
                BasicText("Ma ennyiszer köszönt hanggal: $initiativesToday/3", style = label)
            }
            }
            if (rowMatch("ébresztő szó hé szem figyel mikrofon")) {
            BasicText(
                "Ébresztő szó („Hé, Szem”, amíg az app nyitva van figyel): " + if (wake) "BE" else "KI",
                style = TextStyle(color = if (wake) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { wake = !wake; settings.wakeWord = wake }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("mikrofon figyel felismerés google szerver állj elég")) {
            if (wake) BasicText(
                "A mikrofon végig figyel, a felismerést a telefon beszédszolgáltatása végzi (lehet, hogy a Google szervere); " +
                    "ha nyit-zár hangot hallasz, az ettől van. Beszéd közben az „állj” vagy az ébresztő szó megszakítja, " +
                    "az „elég” szó pedig leállítja a beszélgetést.",
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
            )
            }
            if (rowMatch("koppintás hosszú nyomás beszélgetés kilépés állj elég")) {
            BasicText(
                "Koppintás a szemre = egy kérdés, hosszú nyomás = folyamatos beszélgetés. " +
                    "Kilépés a folyamatos beszélgetésből: hosszú nyomás újra, vagy „állj” / „elég” szó. " +
                    "A társ kérdése után magától figyel, nem kell megnyomni a szemet.",
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
            )
            }
            if (rowMatch("csipogás némítás figyelés hang")) {
            if (wake) BasicText(
                "Nyitó-záró csipogás némítása figyelés közben: " + if (quietBeep) "BE" else "KI",
                style = TextStyle(color = if (quietBeep) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { quietBeep = !quietBeep; settings.muteBeep = quietBeep }.padding(vertical = 6.dp),
            )
            }
                }
            }
            if (secMatch("hang gemini hang rendszerhang sebesség hangmagasság hangkarakter élő live")) {
                SectionHeader(
                    icon = "📡",
                    accent = Color(0xFF6FB7FF),
                    title = "Hang",
                    subtitle = "Hangbeállítások és hangerő",
                    summary = "hang: " + if (gTts) "Gemini" else "rendszer",
                    open = secOpen(2, "hang gemini hang rendszerhang sebesség hangmagasság hangkarakter élő live"),
                    onToggle = { toggleSection(2) },
                )
                if (secOpen(2, "hang gemini hang rendszerhang sebesség hangmagasság élő live")) {
            if (rowMatch("gemini hang természetes kvóta")) {
            BasicText(
                "Gemini hang (természetesebb, de a Gemini-kvótát használja): " + if (gTts) "BE" else "KI",
                style = TextStyle(color = if (gTts) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                modifier = Modifier.clickable {
                    gTts = !gTts
                    settings.geminiTts = gTts
                    if (gTts) onPreview()
                }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("gemini hang modell kiválasztás kore puck zephyr charon leda aoede fenrir orus")) {
            if (gTts) {
                BasicText("Gemini hang modellje", style = label)
                BasicTextField(
                    value = ttsModel, onValueChange = { ttsModel = it; settings.ttsModel = it }, singleLine = true,
                    textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
                )
                BasicText("Gemini hang kiválasztása (koppints a kipróbáláshoz)", style = label)
                listOf("Kore", "Puck", "Zephyr", "Charon", "Leda", "Aoede", "Fenrir", "Orus").forEach { g ->
                    BasicText(
                        (if (g == gVoice) "✓ " else "   ") + g,
                        style = TextStyle(color = if (g == gVoice) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                        modifier = Modifier.clickable {
                            gVoice = g
                            settings.geminiVoice = g
                            onPreview()
                        }.padding(vertical = 4.dp),
                    )
                }
            }
            }

            if (rowMatch("rendszerhang tartalék hang")) {
            BasicText("Rendszerhang (tartalék; koppints a kipróbáláshoz)", style = label)
            }
            if (rowMatch("rendszerhang magyar hang telepítés")) {
            if (voices.isEmpty()) {
                BasicText(
                    "Nem található magyar hang. Telepíts egyet: Android beállítások > Általános > " +
                        "Nyelv > Szövegfelolvasó.",
                    style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
                )
            }
            }
            if (rowMatch("rendszerhang hangok")) {
            voices.forEach { v ->
                val bare = v.substringBefore(" (")
                val chosen = bare == voice || (voice.isBlank() && v == voices.first())
                BasicText(
                    (if (chosen) "✓ " else "   ") + v,
                    style = TextStyle(color = if (chosen) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                    modifier = Modifier.clickable {
                        voice = bare
                        settings.ttsVoice = bare
                        onPreview()
                    }.padding(vertical = 4.dp),
                )
            }
            }
            if (rowMatch("sebesség tempó gyors lassú")) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                BasicText("Sebesség: %.1f".format(rate), style = label)
                BasicText("−", style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 22.sp),
                    modifier = Modifier.clickable { rate = (rate - 0.1f).coerceIn(0.5f, 2.0f); settings.ttsRate = rate; onPreview() })
                BasicText("+", style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 22.sp),
                    modifier = Modifier.clickable { rate = (rate + 0.1f).coerceIn(0.5f, 2.0f); settings.ttsRate = rate; onPreview() })
            }
            }
            if (rowMatch("hangmagasság mély magas")) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                BasicText("Hangmagasság: %.1f".format(pitch), style = label)
                BasicText("−", style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 22.sp),
                    modifier = Modifier.clickable { pitch = (pitch - 0.1f).coerceIn(0.5f, 2.0f); settings.ttsPitch = pitch; onPreview() })
                BasicText("+", style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 22.sp),
                    modifier = Modifier.clickable { pitch = (pitch + 0.1f).coerceIn(0.5f, 2.0f); settings.ttsPitch = pitch; onPreview() })
            }
            }
            if (rowMatch("hangkarakter mód játékos bölcs vagány hangnem")) {
            BasicText(
                "Hangkarakterek (a társ hangja a módhoz igazodik: játékos, bölcs, vagány): " + if (voiceStyles) "BE" else "KI",
                style = TextStyle(color = if (voiceStyles) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                modifier = Modifier.clickable {
                    voiceStyles = !voiceStyles
                    settings.voiceStyles = voiceStyles
                    if (voiceStyles) onPreview()
                }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("élő beszélgetés kísérleti live")) {
            BasicText(
                "Élő beszélgetés (kísérleti): " + if (liveMode) "BE" else "KI",
                style = TextStyle(color = if (liveMode) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                modifier = Modifier.clickable {
                    liveMode = !liveMode
                    settings.liveMode = liveMode
                }.padding(vertical = 6.dp),
            )
            BasicText(
                "Bekapcsolva a főképernyőn megjelenik az Élő gomb. Élő módban a hangod folyamatosan a Google-hoz megy.",
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
            )
            }
            if (liveMode) {
            if (rowMatch("élő modell live modell")) {
            BasicText("Élő modellje", style = label)
            BasicTextField(
                value = liveModel, onValueChange = { liveModel = it; settings.liveModel = it }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            }
            if (rowMatch("élő hang live hang kore puck zephyr charon leda aoede fenrir orus")) {
            BasicText("Élő hang kiválasztása (a következő élő beszélgetéstől él)", style = label)
            LiveConfig.VOICES.forEach { g ->
                val chosen = g == LiveConfig.effectiveVoice(liveVoice, gVoice)
                BasicText(
                    (if (chosen) "✓ " else "   ") + g,
                    style = TextStyle(color = if (chosen) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                    modifier = Modifier.clickable {
                        liveVoice = g
                        settings.liveVoice = g
                    }.padding(vertical = 4.dp),
                )
            }
            }
            if (rowMatch("élő szavába vágás félbeszakítás önmeghallás")) {
            BasicText(
                "Élő módban a társ szavába lehet vágni: " + if (liveInterruptible) "BE" else "KI",
                style = TextStyle(color = if (liveInterruptible) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                modifier = Modifier.clickable {
                    liveInterruptible = !liveInterruptible
                    settings.liveInterruptible = liveInterruptible
                }.padding(vertical = 6.dp),
            )
            BasicText(
                "Kikapcsolva lejátszás közben a mikrofon helyett csend megy, így a társ nem válaszol a saját hangjára.",
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
            )
            }
            }
                }
            }
            if (secMatch("agyak api kulcs gemini groq openrouter nagy agy tartalék modell helyi modell nano letöltés teszt mentés")) {
                SectionHeader(
                    icon = "☁️",
                    accent = Color(0xFFB388FF),
                    title = "Agyak és API-kulcsok",
                    subtitle = "Külső szolgáltatások és AI motorok",
                    summary = if (keysDirty) "⚠ nincs mentve" else if (key.isBlank()) "Gemini-kulcs hiányzik" else "beállítva",
                    open = secOpen(3, "agyak api kulcs gemini groq openrouter nagy agy tartalék modell helyi modell nano letöltés teszt mentés"),
                    onToggle = { toggleSection(3) },
                )
                if (secOpen(3, "agyak api kulcs gemini groq openrouter nagy agy tartalék modell helyi modell nano letöltés teszt mentés")) {
            if (rowMatch("gemini api kulcs google ai studio modell")) {
            BasicText("Gemini API-kulcs (Google AI Studio)", style = label)
            BasicTextField(
                value = key, onValueChange = { key = it; keysDirty = true }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            }
            BasicText("Modell", style = label)
            BasicTextField(
                value = model, onValueChange = { model = it; keysDirty = true }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            if (rowMatch("groq tartalék agy api kulcs console groq modell")) {
            BasicText("Tartalék agy: Groq API-kulcs (console.groq.com, ingyenes; üres = nincs tartalék)", style = label)
            BasicTextField(
                value = gKey, onValueChange = { gKey = it; keysDirty = true }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            }
            BasicText("Tartalék modell", style = label)
            BasicTextField(
                value = gModel, onValueChange = { gModel = it; keysDirty = true }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            if (rowMatch("openrouter nagy agy api kulcs modell free")) {
            BasicText("Nagy agy: OpenRouter API-kulcs (openrouter.ai, ingyenes modellel; üres = kikapcsolva)", style = label)
            BasicTextField(
                value = bKey, onValueChange = { bKey = it; keysDirty = true }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            }
            BasicText("Nagy agy modellje (az ingyenes modellek neve :free végű)", style = label)
            BasicTextField(
                value = bModel, onValueChange = { bModel = it; keysDirty = true }, singleLine = true,
                textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
            )
            if (rowMatch("csak openrouter teszt gemini groq átugrás")) {
            BasicText(
                "Csak OpenRouter teszt (a Gemini és a Groq átugrása): " + if (forceOpenRouter) "BE" else "KI",
                style = TextStyle(color = if (forceOpenRouter) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { forceOpenRouter = !forceOpenRouter; settings.forceOpenRouter = forceOpenRouter }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("teszt üzemmód openrouter eszközhívás")) {
            if (forceOpenRouter) BasicText(
                "Teszt üzemmód: minden kérdés csak az OpenRouterre megy, eszközhívással. Ha az OpenRouter hibázik, a helyi modell válaszol. Kikapcsolás után visszaáll a normál sorrend (Gemini → Groq → OpenRouter).",
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
            )
            }
            if (rowMatch("helyi modell gemini nano internet nélkül letöltés wifi")) {
            BasicText(
                "Helyi modell (Gemini Nano, internet nélkül): " + when (localState) {
                    LocalModelStatus.AVAILABLE -> "letöltve"
                    LocalModelStatus.DOWNLOADING -> {
                        val pct = if (localTotal > 0 && localDownloaded >= 0) " " + ((localDownloaded * 100 / localTotal).toInt().coerceIn(0, 100)) + "%" else if (localDownloaded >= 0) " " + (localDownloaded / 1024 / 1024) + " MB" else ""
                        "letöltés alatt$pct"
                    }
                    LocalModelStatus.DOWNLOADABLE -> "letölthető (koppints a letöltéshez, csak Wi-Fi-n töltődik)"
                    LocalModelStatus.UNAVAILABLE -> "nem támogatott ezen a készüléken"
                    LocalModelStatus.FAILED -> "a letöltés sikertelen (koppints az újrapróbálkozáshoz)"
                    LocalModelStatus.UNKNOWN -> "állapot ismeretlen (koppints az ellenőrzéshez)"
                },
                style = TextStyle(color = if (localState == LocalModelStatus.AVAILABLE) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { onLocalDownload() }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("mentés kulcsok mentése")) {
            BasicText(
                "Mentés",
                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 18.sp),
                modifier = Modifier.clickable {
                    settings.apiKey = key
                    settings.model = model
                    settings.bigKey = bKey
                    settings.bigModel = bModel
                    settings.groqKey = gKey
                    settings.groqModel = gModel
                    keysDirty = false
                    onDone()
                }.padding(vertical = 8.dp),
            )
            }
                }
            }
            if (secMatch("beszélgetés memória összegzés ellentmondás hangulat korábbi beszélgetések jegyzetek feljegyzett műveletek")) {
                SectionHeader(
                    icon = "🗄️",
                    accent = Color(0xFF4DD0C4),
                    title = "Beszélgetés és memória",
                    subtitle = "Előzmények és emlékezet",
                    summary = "${facts.size} jegyzet · ${episodes.size} beszélgetés",
                    open = secOpen(4, "beszélgetés memória összegzés ellentmondás hangulat korábbi beszélgetések jegyzetek feljegyzett műveletek"),
                    onToggle = { toggleSection(4) },
                )
                if (secOpen(4, "beszélgetés memória összegzés ellentmondás hangulat korábbi beszélgetések jegyzetek feljegyzett műveletek")) {
            if (rowMatch("beszélgetések összegzése ülés nagy agy összefoglaló")) {
            BasicText(
                "Beszélgetések összegzése (ülés végén, a nagy aggyal — az ülés szövege kimegy a nagy agyhoz; csak az elkészült összefoglaló tárolódik a telefonon): " + if (summarize) "BE" else "KI",
                style = TextStyle(color = if (summarize) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { summarize = !summarize; settings.summarizeChats = summarize }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("ellentmondás ellenőrzés jegyzet régi új igaz")) {
            BasicText(
                "Ellentmondás-ellenőrzés (ha egy új jegyzet ellentmond egy réginek, rákérdez, melyik az igaz): " + if (checkContra) "BE" else "KI",
                style = TextStyle(color = if (checkContra) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { checkContra = !checkContra; settings.checkContradictions = checkContra }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("hangulat mostani")) {
            if (userMood != null) BasicText(
                "Mostani hangulatod: ${userMood!!.label} (" + java.text.SimpleDateFormat("MM. dd. HH:mm", Locale.forLanguageTag("hu-HU")).format(java.util.Date(userMood!!.ts)) + " óta, 24 óráig érvényes)",
                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 15.sp),
            )
            }
            if (rowMatch("korábbi beszélgetések epizód összefoglaló törlés")) {
            BasicText("Korábbi beszélgetések (${episodes.size}) — koppints a törléséhez", style = label)
            }
            if (rowMatch("korábbi beszélgetések epizód összefoglaló törlés")) {
            episodes.forEach { ep ->
                BasicText(
                    "• " + java.text.SimpleDateFormat("MM. dd.", Locale.forLanguageTag("hu-HU")).format(java.util.Date(ep.ts)) + ": ${ep.text}",
                    style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp),
                    modifier = Modifier.clickable { memory.removeEpisodeById(ep.id); episodes = memory.episodeList() }.padding(vertical = 3.dp),
                )
            }
            }
            if (rowMatch("függőben kérdés jegyzet elvetés régi")) {
            if (pendingFact != null) {
                BasicText(
                    "Függőben lévő kérdés egy jegyzetről — koppints az elvetéséhez (a régi jegyzet marad)",
                    style = TextStyle(color = Color(0xFFFFD27C), fontSize = 14.sp),
                    modifier = Modifier.clickable { memory.clearPending(); pendingFact = memory.pendingFact() }.padding(vertical = 3.dp),
                )
            }
            }
            if (rowMatch("jegyzetek tudnivaló rólad törlés")) {
            BasicText("Amit rólad tudok (${facts.size} jegyzet) — koppints a törléséhez", style = label)
            }
            if (rowMatch("jegyzetek tudnivaló rólad törlés")) {
            facts.forEach { f ->
                BasicText(if (confirmDeleteFact == f) "• $f — Biztosan törlöd? Koppints újra." else "• $f",
                    style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp),
                    modifier = Modifier.clickable {
                        if (confirmDeleteFact == f) {
                            memory.remove(f)
                            confirmDeleteFact = null
                            facts = memory.all()
                        } else confirmDeleteFact = f
                    }.padding(vertical = 3.dp))
            }
            }
            var evCount by remember { mutableStateOf(memory.eventCount()) }
            if (rowMatch("feljegyzett műveletek események törlés")) {
            if (evCount > 0) {
                BasicText("Feljegyzett műveletek ($evCount) — koppints a törléséhez", style = label,
                    modifier = Modifier.clickable { memory.clearEvents(); evCount = 0 }.padding(vertical = 3.dp))
            }
            }
                }
            }
            if (secMatch("feladatok emlékeztetők feladatkövetés")) {
                SectionHeader(
                    icon = "🏷️",
                    accent = Color(0xFFFFA726),
                    title = "Feladatok és emlékeztetők",
                    subtitle = "Teendők és időzítők",
                    summary = if (remindTasks) "BE · " + tasks.count { !it.done } + " aktív" else "KI",
                    open = secOpen(5, "feladatok emlékeztetők feladatkövetés"),
                    onToggle = { toggleSection(5) },
                )
                if (secOpen(5, "feladatok emlékeztetők feladatkövetés")) {
            if (rowMatch("feladatkövetés emlékeztetők feladatok")) {
            BasicText(
                "Feladatkövetés és emlékeztetők: " + if (remindTasks) "BE" else "KI",
                style = TextStyle(color = if (remindTasks) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { remindTasks = !remindTasks; settings.remindTasks = remindTasks }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("emlékeztess előtte perc csendes órák feladataim lista kész törlés")) {
            if (remindTasks) {
                BasicText(
                    "Emlékeztess előtte: $remindBefore perc (koppints a váltáshoz: 0 / 10 / 30 perc)",
                    style = TextStyle(color = Color.White, fontSize = 16.sp),
                    modifier = Modifier.clickable {
                        remindBefore = when (remindBefore) { 0 -> 10; 10 -> 30; else -> 0 }
                        settings.remindBeforeMin = remindBefore
                    }.padding(vertical = 6.dp),
                )
                BasicText("Csendes órák: ${settings.remindQuietHours} (éjszaka csak csendes értesítés)", style = label)
                BasicText("Feladataim (${tasks.size}) — koppints a készre jelöléshez, kész feladatnál a törléshez", style = label)
                tasks.forEach { t ->
                    BasicText(
                        (if (t.done) "✓ " else "• ") + t.title +
                            (if (t.due != null) " · " + java.text.SimpleDateFormat("MM. dd. HH:mm", Locale.forLanguageTag("hu-HU")).format(java.util.Date(t.due)) else " · határidő nélkül"),
                        style = TextStyle(color = if (t.done) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.8f), fontSize = 14.sp),
                        modifier = Modifier.clickable {
                            if (t.done) memory.removeTaskById(t.id)
                            else { ReminderScheduler.cancel(ctx, t.id); memory.markTaskDone(t.id) }
                            tasks = memory.taskList()
                        }.padding(vertical = 3.dp),
                    )
                }
                if (tasks.any { it.done }) BasicText(
                    "Kész feladatok törlése",
                    style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 15.sp),
                    modifier = Modifier.clickable { memory.clearDoneTasks(); tasks = memory.taskList() }.padding(vertical = 6.dp),
                )
            }
            }
                }
            }
            if (secMatch("értesítések olvasása messenger whatsapp viber sms gmail telefon")) {
                SectionHeader(
                    icon = "📊",
                    accent = Color(0xFFFFD54F),
                    title = "Értesítések",
                    subtitle = "Értesítések és figyelmeztetések",
                    summary = if (readNotif) "BE · " + notifs.size + " értesítés" else "KI",
                    open = secOpen(6, "értesítések olvasása messenger whatsapp viber sms gmail telefon"),
                    onToggle = { toggleSection(6) },
                )
                if (secOpen(6, "értesítések olvasása messenger whatsapp viber sms gmail telefon")) {
            if (rowMatch("értesítések olvasása messenger whatsapp viber sms gmail telefon")) {
            BasicText(
                "Értesítések olvasása (Messenger, WhatsApp, Viber, SMS, Gmail, Telefon; csak kérésre válaszol): " + if (readNotif) "BE" else "KI",
                style = TextStyle(color = if (readNotif) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable { readNotif = !readNotif; settings.readNotifications = readNotif }.padding(vertical = 6.dp),
            )
            }
            if (rowMatch("rendszerengedély értesítés hozzáférés banki kód appok utolsó értesítések törlés csendes órák")) {
            if (readNotif) {
                val notifGranted = NotificationService.isListenerEnabled(ctx)
                BasicText(
                    "Rendszerengedély: " + if (notifGranted) "megadva" else "nincs megadva — koppints a megadáshoz",
                    style = TextStyle(color = if (notifGranted) Color(0xFF7CFFB2) else Color(0xFFFFD27C), fontSize = 15.sp),
                    modifier = Modifier.clickable {
                        try { ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Exception) {}
                    }.padding(vertical = 6.dp),
                )
                BasicText(
                    "Az értesítés-hozzáférés erős engedély: aki megkapja, minden értesítést lát, banki kódokat is. " +
                        "Az értesítések csak ezen a telefonon tárolódnak, legfeljebb 24 óráig, és a naplóba csak darabszám kerül. " +
                        "Az SMS-t kikapcsolhatod az alábbi listában. A rendszerengedélyt visszavonni csak a rendszerbeállításokban lehet.",
                    style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
                )
                BasicText("Mely appokból olvasson:", style = label)
                installedNotifApps.forEach { (pkg, name) ->
                    val on = notifApps.contains(pkg)
                    BasicText(
                        (if (on) "✓ " else "   ") + name,
                        style = TextStyle(color = if (on) Color(0xFF7CFFB2) else Color.White, fontSize = 15.sp),
                        modifier = Modifier.clickable {
                            notifApps = if (on) notifApps - pkg else notifApps + pkg
                            settings.notifApps = notifApps
                        }.padding(vertical = 4.dp),
                    )
                }
                BasicText("Csendes órák: ${settings.notifQuietHours} (v1-ben csak kijelzés)", style = label)
                BasicText("Utolsó értesítések (${notifs.size}) — koppints a törléséhez", style = label)
                notifs.forEach { n ->
                    BasicText(
                        "• " + java.text.SimpleDateFormat("MM. dd. HH:mm", Locale.forLanguageTag("hu-HU")).format(java.util.Date(n.ts)) +
                            " · ${n.app}" + (if (n.sender.isNotBlank()) " · ${n.sender}" else "") + ": ${n.text.take(80)}",
                        style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp),
                        modifier = Modifier.clickable { memory.removeNotificationById(n.id); notifs = memory.notificationList() }.padding(vertical = 3.dp),
                    )
                }
                if (notifs.isNotEmpty()) BasicText(
                    "Összes értesítés törlése",
                    style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 15.sp),
                    modifier = Modifier.clickable { memory.clearNotifications(); notifs = memory.notificationList() }.padding(vertical = 6.dp),
                )
            }
            }
                }
            }
            if (secMatch("rendszer adatvédelem diagnosztikai napló privát emlékek import szerepek szerep jegyzet hangnem")) {
                SectionHeader(
                    icon = "🔄",
                    accent = Color(0xFF90A4AE),
                    title = "Rendszer",
                    subtitle = "Alkalmazás és eszköz beállítások",
                    summary = "",
                    open = secOpen(7, "rendszer adatvédelem diagnosztikai napló privát emlékek import szerepek szerep jegyzet hangnem"),
                    onToggle = { toggleSection(7) },
                )
                if (secOpen(7, "rendszer adatvédelem diagnosztikai napló privát emlékek import szerepek szerep jegyzet hangnem")) {
            if (rowMatch("adatvédelem google ingyenes kulcs titkosítva felhő")) {
            BasicText(
                "Az ingyenes szinten a Google a tartalmat felhasználhatja a termékei fejlesztésére. " +
                    "A kulcs titkosítva, csak ezen a telefonon tárolódik. A beszélgetéseid tartalma a válaszokhoz a felhős agyakhoz is eljut.",
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
            )
            }
            if (rowMatch("privát emlékek import család")) {
            BasicText("Privát emlékek (csak ezen a telefonon, az app zárt tárhelyén)", style = label)
            BasicText(
                "Használatkor a privát emlékek a válaszhoz a felhős agyakhoz is eljutnak promptként. " +
                    "Kapcsolóval kikapcsolhatók; kikapcsolva nem kerülnek a promptba.",
                style = TextStyle(color = Color(0xFFFFD27C), fontSize = 13.sp),
            )
            BasicText(
                "Állapot: " + if (privateCount > 0) "$privateCount bejegyzés importálva" else "nincs importálva",
                style = label,
            )
            if (Knowledge.privateOmitted > 0) BasicText(
                "A keret miatt ${Knowledge.privateOmitted} bejegyzés kimarad a promptból.",
                style = TextStyle(color = Color(0xFFFFD27C), fontSize = 13.sp),
            )
            BasicText(
                "Privát emlékek használata: " + if (privateOn) "BE" else "KI",
                style = TextStyle(color = if (privateOn) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable {
                    privateOn = !privateOn
                    settings.privateKnowledge = privateOn
                    Knowledge.privateEnabled = privateOn
                    // Kikapcsolva a beszélőlista kiürül: ha a mostani beszélő
                    // nem a gazda volt, a ViewModel visszaáll rá (4. lépés).
                    onSpeakersChanged()
                }.padding(vertical = 6.dp),
            )
            BasicText(
                "Privát fájl importálása",
                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
                modifier = Modifier.clickable { privatePicker.launch(arrayOf("application/json", "text/plain", "*/*")) }.padding(vertical = 6.dp),
            )
            if (privateCount > 0) BasicText(
                if (confirmDeletePrivate) "Biztosan törlöd? Koppints újra a törléshez." else "Privát emlékek törlése",
                style = TextStyle(color = Color(0xFFFF8A80), fontSize = 16.sp),
                modifier = Modifier.clickable {
                    if (confirmDeletePrivate) {
                        Knowledge.deletePrivate(ctx)
                        privateCount = 0
                        confirmDeletePrivate = false
                        privateStatus = "Privát emlékek törölve."
                        // A beszélőlista kiürült: a ViewModel visszaáll a
                        // gazdára, ha nem ő beszélt (4. lépés).
                        onSpeakersChanged()
                    } else confirmDeletePrivate = true
                }.padding(vertical = 6.dp),
            )
            if (privateStatus.isNotBlank()) BasicText(privateStatus, style = label)
            }
            if (rowMatch("szerepek szerep jegyzet hangnem beszélő színész")) {
            BasicText("Szerepek (emberenkénti hangnem, csak ezen a telefonon kitöltve)", style = label)
            BasicText(
                "A társ minden beszélőhöz a saját szerepét játssza, mint egy színész. " +
                    "Használatkor az aktuális beszélő jegyzete a válaszhoz a felhős agyakhoz is eljut promptként. " +
                    "Kapcsolóval kikapcsolható; kikapcsolva nem kerül a promptba.",
                style = TextStyle(color = Color(0xFFFFD27C), fontSize = 13.sp),
            )
            BasicText(
                "Állapot: $roleCount beszélőhöz van jegyzet" +
                    if (Knowledge.roleNotesError) " (a jegyzetfájl sérült volt, jegyzet nélkül működik)" else "",
                style = label,
            )
            BasicText(
                "Szerep-jegyzetek használata: " + if (rolesOn) "BE" else "KI",
                style = TextStyle(color = if (rolesOn) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable {
                    rolesOn = !rolesOn
                    settings.roleNotes = rolesOn
                    Knowledge.roleNotesEnabled = rolesOn
                }.padding(vertical = 6.dp),
            )
            BasicText(
                "Feltérképezés beszélgetésből (csak kérésre, javaslat jóváhagyással): " + if (mappingOn) "BE" else "KI",
                style = TextStyle(color = if (mappingOn) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                modifier = Modifier.clickable {
                    mappingOn = !mappingOn
                    settings.roleMapping = mappingOn
                    Knowledge.roleMappingEnabled = mappingOn
                }.padding(vertical = 6.dp),
            )
            BasicText(
                "Bekapcsolva kérésre elemzi az aktuális beszélő köreit; az elemzéshez " +
                    "a beszélgetés szövege promptként felhős agyhoz jut. A javaslat itt, " +
                    "a Szerepek kártyán vár jóváhagyásra, mezőnként; jóváhagyás nélkül " +
                    "semmi nem rögzül. Kérheted hangosan is: „Térképezz fel!”",
                style = TextStyle(color = Color(0xFFFFD27C), fontSize = 13.sp),
            )
            if (mappingOn) BasicText(
                "Feltérképezés kérése az aktuális beszélőre",
                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
                modifier = Modifier.clickable { roleStatus = onRoleMapping() }.padding(vertical = 6.dp),
            )
            if (mappingStatus.isNotBlank()) BasicText(mappingStatus, style = label)
            if (Knowledge.privateData.speakers.isEmpty()) {
                BasicText(
                    "Nincs importált beszélőlista, ezért nincs kihez szerepet rögzíteni. Előbb importáld a privát emlékeket.",
                    style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
                )
            } else {
                Knowledge.privateData.speakers.forEach { sp ->
                    val hasNote = RoleNotes.noteFor(sp.name, Knowledge.roleNotes) != null
                    BasicText(
                        (if (hasNote) "✓ " else "   ") + sp.name + if (roleSpeaker == sp.name) " (szerkesztés)" else "",
                        style = TextStyle(color = if (roleSpeaker == sp.name) Color(0xFF7CFFB2) else Color.White, fontSize = 16.sp),
                        modifier = Modifier.clickable {
                            roleSpeaker = sp.name
                            val note = RoleNotes.noteFor(sp.name, Knowledge.roleNotes)
                            roleMod = note?.mod ?: RoleNotes.MOD_AUTO
                            roleHangnem = note?.hangnem.orEmpty()
                            roleErdeklodes = note?.erdeklodes.orEmpty()
                            roleKerulendo = note?.kerulendo.orEmpty()
                            confirmDeleteRole = false
                            roleStatus = ""
                        }.padding(vertical = 4.dp),
                    )
                }
                if (roleSpeaker != null) {
                    BasicText(
                        "Előnyben részesített hangnem (koppints a váltáshoz): " + (RoleNotes.MOD_LABELS[roleMod] ?: roleMod),
                        style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
                        modifier = Modifier.clickable {
                            val idx = RoleNotes.VALID_MODS.indexOf(roleMod)
                            roleMod = RoleNotes.VALID_MODS[(idx + 1) % RoleNotes.VALID_MODS.size]
                        }.padding(vertical = 6.dp),
                    )
                    BasicText("Hangnem (max. ${RoleNotes.MAX_HANGNEM} karakter)", style = label)
                    BasicTextField(
                        value = roleHangnem, onValueChange = { roleHangnem = it.take(RoleNotes.MAX_HANGNEM) },
                        textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
                    )
                    BasicText("Érdeklődés (max. ${RoleNotes.MAX_ERDEKLODES} karakter)", style = label)
                    BasicTextField(
                        value = roleErdeklodes, onValueChange = { roleErdeklodes = it.take(RoleNotes.MAX_ERDEKLODES) },
                        textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
                    )
                    BasicText("Kerülendő (max. ${RoleNotes.MAX_KERULENDO} karakter)", style = label)
                    BasicTextField(
                        value = roleKerulendo, onValueChange = { roleKerulendo = it.take(RoleNotes.MAX_KERULENDO) },
                        textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
                    )
                    BasicText(
                        "Szerep-jegyzet mentése",
                        style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
                        modifier = Modifier.clickable {
                            val err = Knowledge.saveRoleNote(
                                ctx, roleSpeaker!!,
                                RoleNote(roleMod, roleHangnem, roleErdeklodes, roleKerulendo),
                            )
                            roleCount = Knowledge.roleNotes.size
                            roleStatus = err ?: "Szerep-jegyzet mentve, csak ezen a telefonon."
                        }.padding(vertical = 6.dp),
                    )
                    if (RoleNotes.noteFor(roleSpeaker!!, Knowledge.roleNotes) != null) BasicText(
                        if (confirmDeleteRole) "Biztosan törlöd? Koppints újra a törléshez." else "Szerep-jegyzet törlése",
                        style = TextStyle(color = Color(0xFFFF8A80), fontSize = 16.sp),
                        modifier = Modifier.clickable {
                            if (confirmDeleteRole) {
                                Knowledge.saveRoleNote(ctx, roleSpeaker!!, RoleNote())
                                roleCount = Knowledge.roleNotes.size
                                roleMod = RoleNotes.MOD_AUTO
                                roleHangnem = ""
                                roleErdeklodes = ""
                                roleKerulendo = ""
                                confirmDeleteRole = false
                                roleStatus = "Szerep-jegyzet törölve."
                            } else confirmDeleteRole = true
                        }.padding(vertical = 6.dp),
                    )
                }
            }
            // Függő feltérképezési javaslat a kiválasztott beszélőhöz: mezőnként
            // elfogadható (szerkesztve is) vagy elvethető; ütközésnél a meglévő
            // érték is látszik, csendes felülírás nincs.
            if (roleSpeaker != null && mappingTick >= 0) {
                val pending = Knowledge.roleMappingStore.pending[RoleNotes.key(roleSpeaker!!)]
                if (pending != null) {
                    BasicText("Függő javaslat feltérképezésből (jóváhagyásra vár):", style = label)
                    pending.fields.forEach { (field, value) ->
                        key(roleSpeaker, field.key, value) {
                            var edited by remember { mutableStateOf(value) }
                            val existing = RoleNotes.noteFor(roleSpeaker!!, Knowledge.roleNotes)
                            val current = when (field) {
                                RoleMapping.Field.MOD -> existing?.mod ?: RoleNotes.MOD_AUTO
                                RoleMapping.Field.HANGNEM -> existing?.hangnem.orEmpty()
                                RoleMapping.Field.ERDEKLODES -> existing?.erdeklodes.orEmpty()
                            }
                            BasicText(field.label + " – javaslat:", style = label)
                            if (current.isNotBlank() && current != RoleNotes.MOD_AUTO && current != value) {
                                BasicText(
                                    "Mostani érték: " +
                                        if (field == RoleMapping.Field.MOD) {
                                            RoleNotes.MOD_LABELS[current] ?: current
                                        } else current,
                                    style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp),
                                )
                            }
                            if (field == RoleMapping.Field.MOD) {
                                BasicText(
                                    RoleNotes.MOD_LABELS[edited] ?: edited,
                                    style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
                                    modifier = Modifier.clickable {
                                        val mods = RoleNotes.VALID_MODS.filter { it != RoleNotes.MOD_AUTO }
                                        val idx = mods.indexOf(edited)
                                        edited = mods[(idx + 1) % mods.size]
                                    }.padding(vertical = 4.dp),
                                )
                            } else {
                                BasicTextField(
                                    value = edited,
                                    onValueChange = { edited = it.take(field.maxChars) },
                                    textStyle = fieldStyle, cursorBrush = SolidColor(Color.White),
                                    modifier = Modifier.fillMaxWidth().background(Color(0xFF222222)).padding(12.dp),
                                )
                            }
                            BasicText(
                                "Elfogadás",
                                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
                                modifier = Modifier.clickable {
                                    val err = Knowledge.acceptRoleSuggestionField(
                                        ctx, roleSpeaker!!, field, edited,
                                    )
                                    roleCount = Knowledge.roleNotes.size
                                    val note = RoleNotes.noteFor(roleSpeaker!!, Knowledge.roleNotes)
                                    roleMod = note?.mod ?: RoleNotes.MOD_AUTO
                                    roleHangnem = note?.hangnem.orEmpty()
                                    roleErdeklodes = note?.erdeklodes.orEmpty()
                                    roleKerulendo = note?.kerulendo.orEmpty()
                                    roleStatus = err ?: "Javaslat elfogadva és mentve, csak ezen a telefonon."
                                    mappingTick++
                                }.padding(vertical = 4.dp),
                            )
                            BasicText(
                                "Elvetés",
                                style = TextStyle(color = Color(0xFFFF8A80), fontSize = 16.sp),
                                modifier = Modifier.clickable {
                                    Knowledge.rejectRoleSuggestionField(ctx, roleSpeaker!!, field)
                                    roleStatus = "Javaslat elvetve, ugyanígy nem tér vissza."
                                    mappingTick++
                                }.padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
            if (roleStatus.isNotBlank()) BasicText(roleStatus, style = label)
            }
            val diagCtx = LocalContext.current
            if (rowMatch("diagnosztikai napló megosztás log")) {
            BasicText(
                "Diagnosztikai napló megosztása",
                style = TextStyle(color = Color(0xFF7CFFB2), fontSize = 16.sp),
                modifier = Modifier.clickable { DiagLog.share(diagCtx) }.padding(vertical = 8.dp),
            )
            }
                }
            }
        }
        }
    }
}

/* ===================== Activity ===================== */

class MainActivity : ComponentActivity() {
    private val vm: ConversationViewModel by viewModels()
    private var micGranted = false
    private val tracker by lazy { FaceTracker(this) }

    private fun startTracking() {
        if (settings.faceTrack && checkSelfPermission(Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) tracker.start()
    }

    private var lastShake = 0L
    private val shakeListener = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(e: android.hardware.SensorEvent) {
            val g = Math.sqrt((e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]).toDouble())
            val now = System.currentTimeMillis()
            if (g > 24.0 && now - lastShake > 5000 && settings.alive) {
                lastShake = now
                vm.onEvent(DecisionEngine.Event.Shake)
            }
        }
        override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
    }

    override fun onResume() {
        super.onResume()
        vm.resumeLife()
        startTracking()
        vm.applyWake(micGranted)
        vm.speakDueReminders()
        // Reggeli értesítésről megnyitva: a beköszönés szövegét kimondja (egyszer, naponta max egyszer).
        val morningText = intent?.getStringExtra(GreetingScheduler.EXTRA_MORNING_TEXT).orEmpty()
        if (morningText.isNotBlank()) {
            intent?.removeExtra(GreetingScheduler.EXTRA_MORNING_TEXT)
            vm.speakMorningGreeting(morningText)
        }
        // Idempotens biztonsági háló: az ébresztő app-frissítés után is be legyen állítva.
        GreetingScheduler.scheduleIfEnabled(this)
        val sm = getSystemService(android.hardware.SensorManager::class.java)
        sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)?.let {
            sm.registerListener(shakeListener, it, android.hardware.SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onPause() {
        vm.pauseLife()
        tracker.stop()
        vm.onBackground()
        getSystemService(android.hardware.SensorManager::class.java).unregisterListener(shakeListener)
        super.onPause()
    }
    private val settings by lazy { Settings(this) }

    private val permissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        micGranted = it[Manifest.permission.RECORD_AUDIO] ?: micGranted
        startTracking()
        vm.applyWake(micGranted)
    }

    @OptIn(
        androidx.compose.runtime.ExperimentalComposeApi::class,
        androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    )
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        micGranted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val wanted = (listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CALENDAR, Manifest.permission.READ_CONTACTS, Manifest.permission.CAMERA) +
            (if (android.os.Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()))
            .filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) permissions.launch(wanted.toTypedArray())

        // Az Élő gomb engedélykérése a meglévő indítón át megy.
        vm.onNeedMicPermission = { permissions.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) }

        setContent {
            val ui by vm.state.collectAsState()
            val speaker by vm.speaker.collectAsState()
            val livePhase by vm.livePhase.collectAsState()
            val reason by vm.reason.collectAsState()
            val timing by vm.timing.collectAsState()
            val voiceNote by vm.voiceNote.collectAsState()
            val gaze by tracker.gaze.collectAsState()
            val smiling by tracker.smiling.collectAsState()
            var sleepy by remember { mutableStateOf(false) }
            LaunchedEffect(ui.mood, gaze != null) {
                sleepy = false
                if (LifeEngine.sleepyAllowed(ui.mood, gaze != null)) {
                    delay(90_000)
                    sleepy = true
                    vm.onIdle()
                }
            }
            val alive = settings.alive
            var idleGaze by remember { mutableStateOf<Offset?>(null) }
            var flash by remember { mutableStateOf<Mood?>(null) }
            var blinkMode by remember { mutableStateOf(MicroBehavior.BlinkMode.NORMAL) }
            val micro = remember { MicroBehavior() }
            // Micro Life ütemező: egyetlen sor, egyszerre csak egy mozgás.
            // Beszélgetés, arc a kamera előtt vagy alive KI azonnal leállítja
            // (a LaunchedEffect újraindul és törli a villanást); háttérben
            // PAUSE miatt nem indul új mozgás. Álmosan csak lassú pislogás.
            LaunchedEffect(ui.mood, gaze != null, sleepy, alive) {
                idleGaze = null
                flash = null
                blinkMode = MicroBehavior.BlinkMode.NORMAL
                if (!alive || ui.mood != Mood.NEUTRAL || gaze != null) return@LaunchedEffect
                while (true) {
                    val hour = java.util.Calendar.getInstance()
                        .get(java.util.Calendar.HOUR_OF_DAY)
                    val decision = micro.next(
                        state = if (sleepy) LifeEngine.State.SLEEPY else LifeEngine.State.IDLE,
                        alive = alive,
                        paused = vm.life.paused,
                        sleepy = sleepy,
                        hour = hour,
                    )
                    if (decision == null) {
                        delay(1000)
                        continue
                    }
                    delay(decision.waitMs)
                    if (vm.life.paused) continue
                    idleGaze = if (decision.gazeX != null && decision.gazeY != null) {
                        Offset(decision.gazeX, decision.gazeY)
                    } else {
                        null
                    }
                    flash = decision.flashMood
                    blinkMode = decision.blinkMode
                    delay(decision.durationMs)
                    idleGaze = null
                    flash = null
                    blinkMode = MicroBehavior.BlinkMode.NORMAL
                }
            }
            var lastFace by remember { mutableStateOf(0L) }
            LaunchedEffect(gaze != null) {
                val now = System.currentTimeMillis()
                if (gaze != null) {
                    if (alive && (lastFace == 0L || now - lastFace > 30 * 60_000L)) vm.onEvent(DecisionEngine.Event.FaceAppeared)
                    lastFace = now
                } else if (lastFace != 0L) {
                    lastFace = now
                }
            }
            val effMood = LifeEngine.resolveFaceMood(ui.mood, smiling, flash, sleepy)
            var showSettings by remember { mutableStateOf(settings.apiKey.isBlank()) }
            var typedText by remember { mutableStateOf("") }
            if (showSettings) {
                SettingsScreen(settings, Memory(this@MainActivity), vm.voiceList(), voiceNote, { vm.previewVoice() }, vm.localModelState, vm.localDownloadedBytes, vm.localBytesToDownload, { vm.startLocalModelDownload() }, vm.roleMappingStatus, { vm.requestRoleMapping() }, onSpeakersChanged = { vm.ensureSpeakerInList() }) {
                    showSettings = false
                    vm.applyWake(micGranted)
                }
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        // A háttér az aktív arc vásznának színe: a fejléc és az alsó
                        // blokk sávja így ugyanazt a sötét alapot kapja, mintha az
                        // arc töltené ki az egész képernyőt, ahogy eddig is.
                        .background(if (settings.face == 1) Color(0xFF0B0F0C) else Color(0xFF02080A))
                        // Egyetlen szerkezet, állapotváltás nélkül: a gyökér
                        // navigationBarsPadding + imePadding réteget kap, így a
                        // billentyűzet nyitásakor a tartalomterület pusztán
                        // méretváltozással szűkül a látható sávra — semmi nem
                        // költözik át másik szülő alá, a beviteli mező fókusza
                        // és a begépelt szöveg megmarad.
                        .navigationBarsPadding()
                        .imePadding()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { vm.onTap(micGranted) },
                                onLongPress = { vm.onLongPress(micGranted) },
                            )
                        }
                ) {
                    // Elrendezés egyetlen szerkezetben (a #60 kétállapotú
                    // elrendezése a #115 telefonos próbáján megbukott: az IME
                    // megjelenésekor a szerkezet ágat váltott, az alsó blokk
                    // movableContentOf-fal átköltözött, a váltás elvette a
                    // beviteli mező fókuszát, a billentyűzet becsukódott, a
                    // szerkezet visszaugrott — a mezőre koppintva a
                    // billentyűzet azonnal becsukódott, gépelni nem lehetett).
                    // Itt nincs feltételes elrendezési ág és nincs
                    // átköltöztetés: az arcvászon a padding utáni területet
                    // tölti ki és a saját méretéből arányosan rajzol — zárt
                    // billentyűzetnél teljes képernyős, nyitottnál a látható
                    // sávban kisebb, de egész és középen; a fejléc a konténer
                    // tetején, az alsó blokk az alján ül, nyitott
                    // billentyűzetnél közvetlenül a billentyűzet fölött.
                    // A fejléc szövegei külön sorokban állnak, sosem íródnak
                    // egymásra.

                    // A fejléc: a beszélő-sor és a „beállítások” egy sorban,
                    // az állapotjelzés alatta, külön sorban. A beszélőváltás
                    // koppinthatósága csak magán a szövegen van — a sor
                    // közepét kattinthatóság nélküli Spacer tölti ki.
                    @Composable
                    fun HeaderBlock(modifier: Modifier = Modifier) {
                        Column(
                            modifier.fillMaxWidth().statusBarsPadding()
                                .padding(start = 20.dp, end = 20.dp, top = 20.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                // Ki beszél most: koppintással váltható.
                                BasicText(
                                    text = "Most: " + speaker.name + " · koppints a váltáshoz",
                                    style = TextStyle(color = Color.White.copy(alpha = 0.35f), fontSize = 14.sp),
                                    modifier = Modifier.clickable { vm.toggleSpeaker() },
                                )
                                Spacer(Modifier.weight(1f))
                                BasicText(
                                    text = "beállítások",
                                    style = TextStyle(color = Color.White.copy(alpha = 0.35f), fontSize = 14.sp),
                                    modifier = Modifier.clickable {
                                        vm.onOpenSettings()
                                        showSettings = true
                                    },
                                )
                            }
                            // Mindig látható állapotjelzés: a szem hallgatáskor kéken is jelez,
                            // de ez a sor akkor is látszik, ha a szöveges diagnosztika KI van.
                            if (ui.continuous || ui.mood == Mood.LISTENING) BasicText(
                                text = if (ui.mood == Mood.LISTENING) "● hallgatlak…" else "folyamatos beszélgetés · kilépés: hosszú nyomás vagy „elég”",
                                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp),
                                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp),
                            )
                            // A „nincs internet” jelzés sora: a fejlécben,
                            // a szöveges diagnosztikától függetlenül mindig
                            // látszik, ha van jelzés (a felirat egyedül a
                            // #59-es hibát ismételte volna, Claude 8. pontja).
                            if (ui.notice.isNotBlank()) BasicText(
                                text = ui.notice,
                                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp),
                                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp),
                            )
                            // Az Élő gomb saját sora a beszélősor alatt, jobbra
                            // igazítva (csak bekapcsolt élő beállításnál látszik).
                            // Állapotváltáskor csak a felirata és a színe változik,
                            // a szerkezet sosem (a #60 tanulsága); az érintési
                            // felülete legalább 48 dp magas.
                            if (settings.liveMode) {
                                Row(
                                    Modifier.fillMaxWidth().padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    Box(
                                        Modifier.heightIn(min = 48.dp)
                                            .clickable { vm.onLiveButton(micGranted) }
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        BasicText(
                                            text = LiveButton.label(
                                                livePhase,
                                                MicroBehavior.isNight(
                                                    java.util.Calendar.getInstance()
                                                        .get(java.util.Calendar.HOUR_OF_DAY)
                                                ),
                                            ),
                                            style = TextStyle(
                                                color = if (livePhase == LiveButton.Phase.ACTIVE) {
                                                    Color(0xFF7CFFB2)
                                                } else {
                                                    Color.White.copy(alpha = 0.6f)
                                                },
                                                fontSize = 14.sp,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Az aktív arcvászon: a rajz a saját területének méretéből
                    // arányosan méretez, így kisebb területen egészben,
                    // arányosan kisebb lesz.
                    @Composable
                    fun FaceBlock() {
                        if (settings.face == 1) BearCanvas(effMood, gaze = gaze ?: idleGaze, emotion = ui.emotion, blinkMode = blinkMode, waitingSignal = settings.waitingSignal) else EyesCanvas(effMood, gaze = gaze ?: idleGaze, emotion = ui.emotion, blinkMode = blinkMode, wireframe = settings.wireframeFace, waitingSignal = settings.waitingSignal)
                    }

                    // Az alsó blokk: a szöveges diagnosztika (ha be van kapcsolva),
                    // alatta a gépelt bevitel sora — a begépelt mondat ugyanoda fut
                    // be, mint a kimondott (vm.submitTyped -> processHeard). A blokk
                    // a fában végig egy helyen, a konténer alján áll: a billentyűzet
                    // nyitása csak a gyökér paddingjét változtatja, a mező nem kap
                    // új szülőt, így a fókusza és a begépelt szöveg a nyitástól és
                    // zárástól függetlenül megmarad.
                    // A diagnosztika felső korlátot kap görgetéssel, így hosszú
                    // válasz (mese) sem szoríthatja ki az arcot, és a beviteli
                    // sor mindig látszik.
                    @Composable
                    fun BottomBlock(modifier: Modifier = Modifier) {
                        Column(
                            modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (settings.showText) {
                                val diagScroll = rememberScrollState()
                                BasicText(
                                    text = (if (ui.online) "online" else "offline") +
                                        (if (reason.isNotBlank()) " (" + reason + ")" else "") +
                                        (if (ui.continuous) " · folyamatos" else "") +
                                        (if (timing.isNotBlank()) "\n" + timing else "") +
                                        (if (voiceNote.isNotBlank()) "\n" + voiceNote else "") +
                                        (if (ui.subtitle.isNotBlank()) "\n" + ui.subtitle else ""),
                                    style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp),
                                    modifier = Modifier.heightIn(max = 160.dp).verticalScroll(diagScroll),
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF101418))
                                        .border(1.dp, Color(0xFF4DD0E1).copy(alpha = 0.6f), RoundedCornerShape(16.dp)).padding(12.dp)
                                ) {
                                    BasicTextField(
                                        value = typedText, onValueChange = { typedText = it }, singleLine = true,
                                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(onSend = {
                                            vm.submitTyped(typedText)
                                            typedText = ""
                                        }),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (typedText.isEmpty()) BasicText(
                                        "Írj neki…",
                                        style = TextStyle(color = Color.White.copy(alpha = 0.5f), fontSize = 16.sp),
                                    )
                                }
                                Box(
                                    Modifier.clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, Color(0xFF4DD0E1), RoundedCornerShape(12.dp))
                                        .clickable {
                                            vm.submitTyped(typedText)
                                            typedText = ""
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    BasicText(
                                        "Küldés",
                                        style = TextStyle(color = Color(0xFF7CE7F4), fontSize = 15.sp),
                                    )
                                }
                            }
                        }
                    }

                    FaceBlock()
                    HeaderBlock(Modifier.align(Alignment.TopCenter))
                    BottomBlock(Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
}

