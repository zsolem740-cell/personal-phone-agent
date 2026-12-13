package hu.szemes.tars

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Drótvázas arc, 1-3. kör (2026-12-13).
 *
 * 1. kör: finom zöld drótváz-kontúr a két szem körül ovális ívekkel és
 * nagyon halvány rács a háttérben. 2. kör: az egész arcforma drótváza
 * (homlok, orr, arc, áll vonalai) türkiz-zöld áramkörös jelleggel,
 * térbeli hatás a tekintet és az arckövetés finom elmozdulásával, és
 * drótváz-ívek a száj körül, amelyek a szájmozgással együtt nyílnak.
 *
 * Csak rajzolási réteg a meglévő arc fölé, kódból rajzolva, kész 3D
 * modell és külső könyvtár nélkül: a szem, a száj, a pislogás, a
 * kacsintás, a száj-szinkron, a Life Core prioritásai és minden
 * meglévő mozgás változatlan. 3. kör: a drótváz színárnyalata a
 * zöld tartományon belül igazodik a hangulathoz és az ötlet
 * súlyához, éjszaka és álmosan tompul; rázáskor a piros szem
 * marad az egyértelmű jelzés, a drótváz nem pirosodik.
 * Kikapcsolva pontosan a régi arc látszik.
 *
 * A geometria tiszta Kotlin, Androidtól független, a LifeEngine és a
 * MicroBehavior mintájára; a MainActivity csak rajzol. Az arcforma
 * vonalai normalizált (0..1) koordinátákkal számolnak, rajzoláskor
 * csak skálázódnak a vászon méretére.
 */
object WireframeFace {

    /** Egy drótváz-kontúr ellipszis, a szem középpontjához igazítva. */
    data class Ellipse(
        val cx: Float,
        val cy: Float,
        val width: Float,
        val height: Float,
        val alpha: Float,
    )

    /** Egy rácsvonal normalizált koordinátákkal (0..1), átlátszósággal. */
    data class GridLine(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val alpha: Float,
    )

    /** Egy pont normalizált (0..1) vászonkoordinátákkal. */
    data class Pt(val x: Float, val y: Float)

    /** Egy arcforma-vonal: pontsor normalizált koordinátákkal. */
    data class Polyline(val points: List<Pt>, val alpha: Float)

    /** Áramkör-csomópont az arcforma vonalain. */
    data class Node(val x: Float, val y: Float, val alpha: Float)

    /** A rács legnagyobb átlátszósága: nagyon halvány marad. */
    const val GRID_MAX_ALPHA = 0.07f

    /** A térbeli elmozdulás legnagyobb mértéke normalizált egységben. */
    const val MAX_SHIFT = 0.022f

    private const val GRID_COLUMNS = 12
    private const val GRID_ROWS = 18

    /**
     * Átlátszóság egy vonal helyén: középen a legerősebb, a szélek
     * felé elhalványul. A [fraction] 0..1 közötti hely a tengelyen.
     */
    fun alphaAt(fraction: Float): Float {
        val f = fraction.coerceIn(0f, 1f)
        return GRID_MAX_ALPHA * sin(PI.toFloat() * f)
    }

    /**
     * A háttérrács vonalai. Kikapcsolva üres: ilyenkor pontosan a
     * régi arc látszik, nulla többlet rajzolással.
     */
    fun grid(enabled: Boolean): List<GridLine> {
        if (!enabled) return emptyList()
        val lines = ArrayList<GridLine>(GRID_COLUMNS + GRID_ROWS)
        for (i in 1 until GRID_COLUMNS) {
            val x = i.toFloat() / GRID_COLUMNS
            lines.add(GridLine(x, 0f, x, 1f, alphaAt(x)))
        }
        for (j in 1 until GRID_ROWS) {
            val y = j.toFloat() / GRID_ROWS
            lines.add(GridLine(0f, y, 1f, y, alphaAt(y)))
        }
        return lines
    }

    /**
     * Térbeli elmozdulás a tekintetből: arckövetéskor a tekintet
     * iránya, különben a meglévő körbenézés (drift) finom része.
     * Korlátozott, hogy a hatás ne legyen szédítő.
     */
    fun shift(gazeX: Float, gazeY: Float, track: Float, drift: Float): Pt {
        val t = track.coerceIn(0f, 1f)
        val x = (gazeX.coerceIn(-1f, 1f) * t + drift.coerceIn(-1f, 1f) * 0.35f * (1f - t)) * MAX_SHIFT
        val y = gazeY.coerceIn(-1f, 1f) * t * MAX_SHIFT * 0.7f
        return Pt(x.coerceIn(-MAX_SHIFT, MAX_SHIFT), y.coerceIn(-MAX_SHIFT, MAX_SHIFT))
    }

    /**
     * Drótváz-kontúrok egy szem körül: két, a szemnél nagyobb ovális
     * ív, a belső határozottabb, a külső halványabb. A térbeli
     * elmozdulás a külső ívet jobban viszi, mint a belsőt.
     * Kikapcsolva üres.
     */
    fun contours(
        enabled: Boolean,
        cx: Float,
        cy: Float,
        eyeW: Float,
        eyeH: Float,
        shiftX: Float = 0f,
        shiftY: Float = 0f,
    ): List<Ellipse> {
        if (!enabled) return emptyList()
        return listOf(
            Ellipse(cx + shiftX * 0.5f, cy + shiftY * 0.5f, eyeW * 1.28f, eyeH * 1.10f, 0.38f),
            Ellipse(cx + shiftX, cy + shiftY, eyeW * 1.52f, eyeH * 1.20f, 0.20f),
        )
    }

    /** Szemöldök-ív egy szem fölött, a térbeli elmozdulással. */
    fun browArc(
        enabled: Boolean,
        cx: Float,
        cy: Float,
        eyeW: Float,
        eyeH: Float,
        shiftX: Float = 0f,
        shiftY: Float = 0f,
    ): Ellipse? {
        if (!enabled) return null
        return Ellipse(cx + shiftX * 0.8f, cy - eyeH * 0.52f + shiftY * 0.8f, eyeW * 1.15f, eyeH * 0.22f, 0.28f)
    }

    /**
     * Drótváz-ívek a száj körül: három ellipszisív, amelyek a száj
     * nyitottságával ([mouthOpen] 0..1) együtt nőnek. A száj
     * időzítése változatlan, csak az ívek követik. Kikapcsolva üres.
     */
    fun mouthArcs(
        enabled: Boolean,
        cx: Float,
        cy: Float,
        mouthW: Float,
        mouthOpen: Float,
        shiftX: Float = 0f,
        shiftY: Float = 0f,
    ): List<Ellipse> {
        if (!enabled) return emptyList()
        val open = mouthOpen.coerceIn(0f, 1f)
        return listOf(
            Ellipse(cx + shiftX, cy + shiftY, mouthW * 1.15f, mouthW * (0.42f + 0.55f * open), 0.30f),
            Ellipse(cx + shiftX, cy + shiftY, mouthW * 1.45f, mouthW * (0.62f + 0.75f * open), 0.19f),
            Ellipse(cx + shiftX, cy + shiftY, mouthW * 1.78f, mouthW * (0.85f + 0.95f * open), 0.11f),
        )
    }

    private fun ellipseArc(
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        startDeg: Float,
        endDeg: Float,
        alpha: Float,
        shift: Pt,
        depth: Float,
        segments: Int = 24,
    ): Polyline {
        val points = ArrayList<Pt>(segments + 1)
        for (i in 0..segments) {
            val deg = startDeg + (endDeg - startDeg) * i / segments
            val rad = deg * PI.toFloat() / 180f
            points.add(
                Pt(
                    cx + cos(rad) * w / 2f + shift.x * depth,
                    cy + sin(rad) * h / 2f + shift.y * depth,
                ),
            )
        }
        return Polyline(points, alpha)
    }

    private fun line(
        points: List<Pt>,
        alpha: Float,
        shift: Pt,
        depth: Float,
    ): Polyline = Polyline(points.map { Pt(it.x + shift.x * depth, it.y + shift.y * depth) }, alpha)

    /**
     * Az egész arcforma drótváza normalizált koordinátákkal: arc-
     * kontúr, homlokívek, orrnyereg és orr, arccsont-ívek, áll és
     * állkapocs, áramkör-ágak. A mélység ([Pt] elmozdulás szorzója)
     * vonalanként eltér: az orr közelebb van, jobban mozdul, a
     * kontúr távolabb, kevesebbet. Kikapcsolva üres.
     */
    fun face(enabled: Boolean, shift: Pt): List<Polyline> {
        if (!enabled) return emptyList()
        val lines = ArrayList<Polyline>()
        // Arc-kontúr két rétegben.
        lines.add(ellipseArc(0.5f, 0.47f, 0.68f, 0.84f, 0f, 360f, 0.16f, shift, 0.35f, 36))
        lines.add(ellipseArc(0.5f, 0.47f, 0.60f, 0.76f, 0f, 360f, 0.10f, shift, 0.45f, 36))
        // Homlokívek.
        lines.add(ellipseArc(0.5f, 0.30f, 0.52f, 0.34f, 200f, 340f, 0.14f, shift, 0.55f))
        lines.add(ellipseArc(0.5f, 0.30f, 0.42f, 0.26f, 205f, 335f, 0.11f, shift, 0.6f))
        lines.add(ellipseArc(0.5f, 0.30f, 0.32f, 0.18f, 210f, 330f, 0.09f, shift, 0.65f))
        // Függőleges meridiánok.
        lines.add(line(listOf(Pt(0.5f, 0.07f), Pt(0.5f, 0.30f), Pt(0.5f, 0.55f), Pt(0.5f, 0.88f)), 0.08f, shift, 0.7f))
        lines.add(ellipseArc(0.5f, 0.47f, 0.34f, 0.80f, 90f, 270f, 0.08f, shift, 0.55f))
        lines.add(ellipseArc(0.5f, 0.47f, 0.34f, 0.80f, -90f, 90f, 0.08f, shift, 0.55f))
        // Orrnyereg, orr és orrcimpák: közelebb van, jobban mozdul.
        lines.add(line(listOf(Pt(0.465f, 0.36f), Pt(0.465f, 0.52f), Pt(0.455f, 0.60f)), 0.18f, shift, 1f))
        lines.add(line(listOf(Pt(0.535f, 0.36f), Pt(0.535f, 0.52f), Pt(0.545f, 0.60f)), 0.18f, shift, 1f))
        lines.add(ellipseArc(0.5f, 0.60f, 0.13f, 0.07f, 15f, 165f, 0.20f, shift, 1f))
        lines.add(ellipseArc(0.465f, 0.615f, 0.05f, 0.035f, 0f, 180f, 0.16f, shift, 1f, 12))
        lines.add(ellipseArc(0.535f, 0.615f, 0.05f, 0.035f, 0f, 180f, 0.16f, shift, 1f, 12))
        // Arccsont- és arcívek.
        lines.add(ellipseArc(0.29f, 0.58f, 0.24f, 0.30f, -40f, 110f, 0.11f, shift, 0.65f))
        lines.add(ellipseArc(0.71f, 0.58f, 0.24f, 0.30f, 70f, 220f, 0.11f, shift, 0.65f))
        lines.add(line(listOf(Pt(0.20f, 0.42f), Pt(0.30f, 0.60f), Pt(0.38f, 0.72f)), 0.09f, shift, 0.6f))
        lines.add(line(listOf(Pt(0.80f, 0.42f), Pt(0.70f, 0.60f), Pt(0.62f, 0.72f)), 0.09f, shift, 0.6f))
        // Állkapocs és áll.
        lines.add(ellipseArc(0.5f, 0.62f, 0.46f, 0.42f, 25f, 155f, 0.13f, shift, 0.6f))
        lines.add(ellipseArc(0.5f, 0.66f, 0.34f, 0.36f, 30f, 150f, 0.11f, shift, 0.7f))
        lines.add(ellipseArc(0.5f, 0.84f, 0.14f, 0.07f, 15f, 165f, 0.16f, shift, 0.8f, 16))
        // Áramkör-ágak a homlokon és az arc oldalán.
        lines.add(line(listOf(Pt(0.36f, 0.20f), Pt(0.36f, 0.28f), Pt(0.41f, 0.28f)), 0.13f, shift, 0.6f))
        lines.add(line(listOf(Pt(0.64f, 0.20f), Pt(0.64f, 0.28f), Pt(0.59f, 0.28f)), 0.13f, shift, 0.6f))
        lines.add(line(listOf(Pt(0.24f, 0.52f), Pt(0.24f, 0.64f), Pt(0.30f, 0.64f)), 0.11f, shift, 0.55f))
        lines.add(line(listOf(Pt(0.76f, 0.52f), Pt(0.76f, 0.64f), Pt(0.70f, 0.64f)), 0.11f, shift, 0.55f))
        lines.add(line(listOf(Pt(0.42f, 0.76f), Pt(0.42f, 0.82f), Pt(0.47f, 0.82f)), 0.11f, shift, 0.7f))
        lines.add(line(listOf(Pt(0.58f, 0.76f), Pt(0.58f, 0.82f), Pt(0.53f, 0.82f)), 0.11f, shift, 0.7f))
        return lines
    }

    /** Áramkör-csomópontok az arcforma ágainak végén. Kikapcsolva üres. */
    fun nodes(enabled: Boolean, shift: Pt): List<Node> {
        if (!enabled) return emptyList()
        val raw = listOf(
            Pt(0.41f, 0.28f) to 0.6f,
            Pt(0.59f, 0.28f) to 0.6f,
            Pt(0.30f, 0.64f) to 0.55f,
            Pt(0.70f, 0.64f) to 0.55f,
            Pt(0.47f, 0.82f) to 0.7f,
            Pt(0.53f, 0.82f) to 0.7f,
            Pt(0.5f, 0.16f) to 0.65f,
            Pt(0.5f, 0.88f) to 0.7f,
        )
        return raw.map { (p, depth) ->
            Node(p.x + shift.x * depth, p.y + shift.y * depth, 0.30f)
        }
    }

    /**
     * A drótváz színárnyalata (3. kör): RGB összetevők 0..255 között,
     * mindig a zöld tartományban (a zöld összetevő a legerősebb),
     * plusz átlátszóság- és vonalvastagság-szorzó. A szín a társ
     * saját jelzése, nem diagnózis és nem minősítés.
     */
    data class Shade(
        val r: Int,
        val g: Int,
        val b: Int,
        val alphaScale: Float,
        val strokeScale: Float,
    )

    /**
     * Az ötlet súlya 0..1 között, a meglévő hangulatállapotból
     * becsülve, új belső állapot és AI-hívás nélkül: gondolkodás,
     * szomorúság és harag komolyabb, nevetés és játék könnyebb.
     */
    fun weight(mood: Mood): Float = when (mood) {
        Mood.THINKING, Mood.SAD -> 0.85f
        Mood.ANGRY -> 0.75f
        Mood.LISTENING, Mood.SPEAKING -> 0.55f
        Mood.SURPRISED -> 0.45f
        Mood.NEUTRAL -> 0.4f
        Mood.HAPPY, Mood.LOVE -> 0.25f
        Mood.WINK -> 0.2f
        Mood.LAUGH -> 0.1f
        Mood.SLEEPY -> 0.15f
    }

    /**
     * Színárnyalat a hangulathoz és az ötlet súlyához, a zöld
     * tartományon belül: nyugodt állapotban mélyebb zöld,
     * játékosnál világosabb, gondolkodásnál türkizesebb. Komoly
     * témánál a vonalak határozottabbak (vastagabbak, erősebbek)
     * és az árnyalat mélyebb, könnyű témánál halványabb és
     * világosabb. Éjszaka (23-05) és álmos állapotban tompul,
     * este (21 órától) részben; összhangban az esti lassulással.
     * Rázáskor (ANGRY) sem pirosodik: a piros szem marad a jelzés.
     */
    fun shade(mood: Mood, hour: Int): Shade {
        val w = weight(mood)
        // Alapárnyalat hangulatonként, mind zöld-domináns.
        var r: Float
        var g: Float
        var b: Float
        when (mood) {
            Mood.THINKING, Mood.LISTENING -> { r = 64f; g = 230f; b = 205f } // türkizesebb
            Mood.HAPPY, Mood.LAUGH, Mood.WINK, Mood.LOVE -> { r = 150f; g = 255f; b = 185f } // világosabb
            Mood.SAD -> { r = 70f; g = 205f; b = 165f } // mélyebb, csendesebb
            Mood.SLEEPY -> { r = 80f; g = 190f; b = 150f }
            else -> { r = 124f; g = 255f; b = 178f } // a meglévő zöld (0xFF7CFFB2)
        }
        // Súly: komolyabb témánál mélyebb árnyalat.
        val depth = 1f - 0.22f * w
        r *= depth; g *= depth; b *= depth
        // Tompítás: éjszaka erősebben, este részben, álmosan is.
        val h = ((hour % 24) + 24) % 24
        var dim = when {
            h >= 23 || h < 5 -> 0.55f
            h >= 21 -> 0.78f
            else -> 1f
        }
        if (mood == Mood.SLEEPY) dim *= 0.75f
        r *= dim; g *= dim; b *= dim
        return Shade(
            r = r.toInt().coerceIn(0, 255),
            g = g.toInt().coerceIn(0, 255),
            b = b.toInt().coerceIn(0, 255),
            // Komoly témánál határozottabb vonal, éjszaka halványabb.
            alphaScale = ((0.8f + 0.45f * w) * (0.65f + 0.35f * dim)).coerceIn(0.4f, 1.3f),
            strokeScale = (0.85f + 0.4f * w).coerceIn(0.8f, 1.3f),
        )
    }
}
