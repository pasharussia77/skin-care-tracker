package com.pasha.skincare.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import kotlin.math.max

/**
 * Draws the sunrise / moonrise sky for a routine.
 * Uses plain android.graphics so the same code can later paint the home-screen widgets.
 *
 * k = treatments done, n = treatments in the session.
 * Morning: sun climbs from a sliver on the horizon to the top; moon fades out.
 * Evening: sun sinks back to a sliver; moon and stars fade in.
 */
object SkyRenderer {
    val MORNING_STOPS = intArrayOf(
        0xFFF4B8CB.toInt(), 0xFFFBDCE6.toInt(), 0xFFFFEEEA.toInt(), 0xFFFFF8F2.toInt(), 0xFFFFFEFB.toInt(),
    )
    val NIGHT_STOPS = intArrayOf(
        0xFFF9FCFF.toInt(), 0xFFE8F2FF.toInt(), 0xFF9EC1F2.toInt(), 0xFF5E8BD6.toInt(), 0xFF33559E.toInt(),
    )

    const val MORNING_ACCENT = 0xFFF27AA2.toInt()
    const val NIGHT_ACCENT = 0xFF6F9DEB.toInt()
    private const val MORNING_DARK_INK = 0xFF4A2340.toInt()
    private const val NIGHT_DARK_INK = 0xFF142652.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    private fun ramp(stops: IntArray, t: Float): Int {
        val x = t.coerceIn(0f, 1f) * (stops.size - 1)
        val i = minOf(stops.size - 2, x.toInt())
        return ColorUtils.blendARGB(stops[i], stops[i + 1], x - i)
    }

    fun progress(k: Int, n: Int): Float = if (n <= 0) 0f else (k.toFloat() / n).coerceIn(0f, 1f)

    /** Top and bottom sky colours. */
    fun skyColors(k: Int, n: Int, morning: Boolean): Pair<Int, Int> {
        val t = progress(k, n)
        // Each step moves the colours by the same amount all the way to the end, so the last screen is
        // clearly the lightest (morning) or darkest (evening) and never repeats the one before it.
        return if (morning) {
            ramp(MORNING_STOPS, -0.22f + t * 1.22f) to ramp(MORNING_STOPS, 0.08f + t * 0.92f)
        } else {
            ramp(NIGHT_STOPS, 0.22f + t * 0.78f) to ramp(NIGHT_STOPS, t * 0.95f)
        }
    }

    /** True when dark text/outlines read better than white on this sky. */
    fun inkIsDark(k: Int, n: Int, morning: Boolean): Boolean {
        val (top, bottom) = skyColors(k, n, morning)
        val mid = ColorUtils.blendARGB(top, bottom, 0.5f)
        val dark = if (morning) MORNING_DARK_INK else NIGHT_DARK_INK
        return ColorUtils.calculateContrast(dark, mid) > ColorUtils.calculateContrast(WHITE, mid)
    }

    fun inkColor(k: Int, n: Int, morning: Boolean): Int =
        if (inkIsDark(k, n, morning)) (if (morning) MORNING_DARK_INK else NIGHT_DARK_INK) else WHITE

    fun accent(morning: Boolean): Int = if (morning) MORNING_ACCENT else NIGHT_ACCENT

    private fun alpha(color: Int, a: Float): Int =
        ColorUtils.setAlphaComponent(color, (a.coerceIn(0f, 1f) * 255).toInt())

    fun draw(canvas: Canvas, w: Float, h: Float, k: Int, n: Int, morning: Boolean, topFrac: Float = -1f) {
        val t = progress(k, n)
        val (top, bottom) = skyColors(k, n, morning)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Sky
        p.shader = LinearGradient(0f, 0f, 0f, h, top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, p)
        p.shader = null

        val horizon = h * 0.84f
        val r = w * 0.10f
        // highest position: the sun disc touches the top edge (same in the app and the widgets)
        val topY = if (topFrac < 0f) w * 0.10f else h * topFrac
        val lowY = horizon - h * 0.053f + r * 0.55f // sun centre where only a sliver shows
        val sunT = if (morning) t else 1f - t
        val sunY = lowY - sunT * (lowY - topY)
        // from the centre at the bottom, drifting to the right as it climbs
        val sunX = w * (0.5f + 0.22f * sunT)
        // sun and moon always look as pale as they do behind the frosted rows, so they never change as they pass them
        val pale = if (morning) 0.36f else 0.42f
        fun soft(c: Int) = ColorUtils.blendARGB(c, WHITE, pale)

        // Stars (evening)
        val starAlpha = if (morning) 0f else max(0f, (t - 0.35f) / 0.65f)
        if (starAlpha > 0.01f) {
            p.color = alpha(WHITE, starAlpha)
            val stars = floatArrayOf(
                0.13f, 0.12f, 0.31f, 0.30f, 0.47f, 0.08f, 0.66f, 0.37f, 0.19f, 0.46f,
                0.88f, 0.33f, 0.57f, 0.20f, 0.08f, 0.62f, 0.86f, 0.55f,
            )
            var i = 0
            while (i < stars.size) {
                canvas.drawCircle(stars[i] * w, stars[i + 1] * h * 0.8f, w * 0.006f, p)
                i += 2
            }
        }

        // Glow around the sun
        val glow = if (morning) {
            ColorUtils.blendARGB(0xFFFFB27A.toInt(), 0xFFFFE6B0.toInt(), sunT)
        } else {
            ColorUtils.blendARGB(0xFFFFB08A.toInt(), 0xFFFFE2C0.toInt(), sunT)
        }
        p.shader = RadialGradient(
            sunX, sunY, r * 4.2f,
            alpha(glow, 0.45f + 0.35f * sunT), alpha(glow, 0f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(sunX, sunY, r * 4.2f, p)
        p.shader = null

        // Moon (thin crescent, fixed place)
        val moonAlpha = if (morning) 1f - t else t
        if (moonAlpha > 0.02f) {
            val mx = w * 0.77f
            val my = h * 0.14f
            val mr = w * 0.055f
            val crescent = Path().apply { addCircle(mx, my, mr, Path.Direction.CW) }
            val cut = Path().apply { addCircle(mx + mr * 0.55f, my - mr * 0.35f, mr * 0.92f, Path.Direction.CW) }
            crescent.op(cut, Path.Op.DIFFERENCE)
            p.shader = RadialGradient(
                mx, my, mr * (if (morning) 3f else 4.4f),
                alpha(0xFFFFF3DC.toInt(), (if (morning) 0.18f else 0.30f) * moonAlpha), alpha(0xFFFFF3DC.toInt(), 0f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(mx, my, mr * (if (morning) 3f else 4.4f), p)
            p.shader = null
            // night: dimmer, softer cream; morning keeps its earlier look
            p.color = if (morning) alpha(soft(0xFFFFF3DC.toInt()), moonAlpha) else alpha(0xFFE9DDC8.toInt(), 0.72f * moonAlpha)
            canvas.drawPath(crescent, p)
        }

        // Sun: defined disc with a soft halo
        val core = soft(if (morning) 0xFFFFB444.toInt() else 0xFFFFA356.toInt())
        p.style = Paint.Style.FILL
        p.color = alpha(core, 0.45f)
        canvas.drawCircle(sunX, sunY, r * 1.35f, p)
        p.color = core
        canvas.drawCircle(sunX, sunY, r, p)
        p.color = alpha(soft(0xFFFFE9A8.toInt()), 0.55f)
        canvas.drawCircle(sunX - r * 0.18f, sunY - r * 0.2f, r * 0.55f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = w * 0.006f
        p.color = alpha(soft(0xFFFFF4D2.toInt()), 0.85f)
        canvas.drawCircle(sunX, sunY, r, p)
        p.style = Paint.Style.FILL

        // Mist above the horizon
        p.shader = LinearGradient(
            0f, horizon - h * 0.2f, 0f, horizon + h * 0.03f,
            alpha(WHITE, 0f), alpha(WHITE, 0.28f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, horizon - h * 0.2f, w, horizon + h * 0.03f, p)
        p.shader = null

        // Ridges (thin strip of ground)
        val shadow = if (morning) 0xFFB8607F.toInt() else 0xFF2A4A92.toInt()
        fun ridge(y: Float, amt: Float, c1: Float, c2: Float) {
            val path = Path()
            path.moveTo(0f, y - h * 0.02f)
            path.cubicTo(w * 0.20f, y - h * c1, w * 0.40f, y + h * 0.01f, w * 0.60f, y - h * 0.035f)
            path.cubicTo(w * 0.80f, y - h * c2, w * 0.90f, y - h * 0.015f, w, y - h * 0.03f)
            path.lineTo(w, h)
            path.lineTo(0f, h)
            path.close()
            p.color = ColorUtils.blendARGB(bottom, shadow, amt)
            canvas.drawPath(path, p)
        }
        ridge(horizon, 0.22f, 0.06f, 0.055f)
        ridge(horizon + h * 0.03f, 0.45f, 0.05f, 0.07f)
        ridge(horizon + h * 0.06f, 0.65f, 0.045f, 0.05f)
    }
}
