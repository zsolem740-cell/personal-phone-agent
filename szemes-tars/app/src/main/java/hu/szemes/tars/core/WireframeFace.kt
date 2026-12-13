package hu.szemes.tars

import kotlin.math.PI
import kotlin.math.sin

/**
 * Drótvázas arc, 1. kör (2026-12-13).
 *
 * Finom zöld drótváz-kontúr a két szem körül ovális ívekkel és nagyon
 * halvány rács a háttérben, kódból rajzolva, kész 3D modell és külső
 * könyvtár nélkül. Csak rajzolási réteg a meglévő arc fölé: a szem,
 * a száj, a pislogás, a kacsintás és minden meglévő mozgás változatlan.
 * Térbeli hatás és színárnyalat ebben a körben nincs; fülek és
 * hajszálak sincsenek.
 *
 * A geometria tiszta Kotlin, Androidtól független, a LifeEngine és a
 * MicroBehavior mintájára; a MainActivity csak rajzol. A rács vonalai
 * normalizált (0..1) koordinátákkal előre számoltak, rajzoláskor csak
 * skálázódnak a vászon méretére.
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

    /** A rács legnagyobb átlátszósága: nagyon halvány marad. */
    const val GRID_MAX_ALPHA = 0.07f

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
     * Drótváz-kontúrok egy szem körül: két, a szemnél nagyobb ovális
     * ív, a belső határozottabb, a külső halványabb. Kikapcsolva üres.
     */
    fun contours(enabled: Boolean, cx: Float, cy: Float, eyeW: Float, eyeH: Float): List<Ellipse> {
        if (!enabled) return emptyList()
        return listOf(
            Ellipse(cx, cy, eyeW * 1.28f, eyeH * 1.10f, 0.38f),
            Ellipse(cx, cy, eyeW * 1.52f, eyeH * 1.20f, 0.20f),
        )
    }
}
