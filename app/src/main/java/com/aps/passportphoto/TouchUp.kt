package com.aps.passportphoto

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class Brush(val label: String, val help: String) {
    ERASE("Erase", "Removes everything under the circle."),
    EDGE("Smart edge", "Removes light background around dark hair and keeps the hair."),
    RESTORE("Bring back", "Brings back parts of the person that were removed."),
    DARKEN("Darken", "Darkens a light rim around the hair. Skin is left alone."),
    LIGHTEN("Lighten", "Lightens a dark rim around the hair. Skin is left alone."),
}

/** The brush editor for the cut-out. Works on a smaller copy so painting stays quick, and is applied to the full photo at the end. */
class TouchUp(photo: Bitmap, cut: Bitmap) {
    private val k = min(1f, 1200f / max(photo.width, photo.height))
    val w = max(1, (photo.width * k).toInt()); val h = max(1, (photo.height * k).toInt())
    private val colour = IntArray(w * h); private val base: ByteArray
    private var alpha = ByteArray(w * h); private var tone = FloatArray(w * h)
    private val undo = ArrayDeque<Pair<ByteArray, FloatArray>>()
    val image: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    /** Changes whenever [image] was redrawn, so the screen knows to draw again. */
    var version by mutableIntStateOf(0); private set
    var canUndo by mutableStateOf(false); private set
    private var row = IntArray(0)

    init {
        val p = Bitmap.createScaledBitmap(photo, w, h, true); p.getPixels(colour, 0, w, 0, 0, w, h)
        val c = Bitmap.createScaledBitmap(cut, w, h, true); val px = IntArray(w * h); c.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) alpha[i] = (px[i] ushr 24).toByte()
        base = alpha.copyOf(); draw(0, 0, w - 1, h - 1)
    }

    private fun draw(x0: Int, y0: Int, x1: Int, y1: Int) {
        val bw = x1 - x0 + 1; val n = bw * (y1 - y0 + 1); if (row.size < n) row = IntArray(n)
        var o = 0
        for (y in y0..y1) for (x in x0..x1) { val i = y * w + x; row[o++] = ((alpha[i].toInt() and 0xFF) shl 24) or (tint(colour[i], tone[i]) and 0xFFFFFF) }
        image.setPixels(row, 0, bw, x0, y0, bw, y1 - y0 + 1); version++
    }
    private fun tint(c: Int, t: Float): Int {
        if (t == 0f) return c
        fun f(v: Int) = (if (t < 0) v * (1 + t * .85f) else v + (255 - v) * t * .85f).toInt().coerceIn(0, 255)
        return (f((c shr 16) and 0xFF) shl 16) or (f((c shr 8) and 0xFF) shl 8) or f(c and 0xFF)
    }
    private fun luma(c: Int) = ((c shr 16) and 0xFF) * .3f + ((c shr 8) and 0xFF) * .59f + (c and 0xFF) * .11f
    private fun skin(c: Int): Boolean {
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF; if (max(r, max(g, b)) < 60) return false
        val cb = 128 - .168736f * r - .331264f * g + .5f * b; val cr = 128 + .5f * r - .418688f * g - .081312f * b
        return r > g && cb in 77f..135f && cr in 133f..180f
    }

    fun begin() { undo.addLast(alpha.copyOf() to tone.copyOf()); if (undo.size > 12) undo.removeFirst(); canUndo = true }
    fun undo() { val u = undo.removeLastOrNull() ?: return; alpha = u.first; tone = u.second; canUndo = undo.isNotEmpty(); draw(0, 0, w - 1, h - 1) }
    fun reset() { begin(); alpha = base.copyOf(); tone = FloatArray(w * h); draw(0, 0, w - 1, h - 1) }

    /** Paints from one point to the next, filling the gap so a fast stroke has no holes. */
    fun stroke(x0: Float, y0: Float, x1: Float, y1: Float, brush: Brush, radius: Float, softness: Float) {
        val d = hypot(x1 - x0, y1 - y0); val n = max(1, (d / (radius * .3f)).toInt())
        for (i in 1..n) dab(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, brush, radius, softness)
        draw((min(x0, x1) - radius).toInt().coerceIn(0, w - 1), (min(y0, y1) - radius).toInt().coerceIn(0, h - 1), (max(x0, x1) + radius).toInt().coerceIn(0, w - 1), (max(y0, y1) + radius).toInt().coerceIn(0, h - 1))
    }
    private fun dab(cx: Float, cy: Float, brush: Brush, r: Float, softness: Float) {
        val xs = max(0, (cx - r).toInt())..min(w - 1, (cx + r).toInt()); val ys = max(0, (cy - r).toInt())..min(h - 1, (cy + r).toInt())
        if (xs.isEmpty() || ys.isEmpty()) return
        val hard = (1 - softness).coerceIn(0f, .95f); var limit = 0f
        if (brush == Brush.EDGE) {   // the person's own brightness under the brush decides what counts as background
            var s = 0f; var n = 0
            for (y in ys) for (x in xs) { val i = y * w + x; if ((alpha[i].toInt() and 0xFF) > 180) { s += luma(colour[i]); n++ } }
            limit = (if (n > 10) s / n else 60f) + 35f
        }
        for (y in ys) for (x in xs) {
            val dx = x - cx; val dy = y - cy; val q = sqrt(dx * dx + dy * dy) / r; if (q > 1) continue
            val f = if (q <= hard) 1f else 1 - (q - hard) / (1 - hard); val i = y * w + x; val a = alpha[i].toInt() and 0xFF
            when (brush) {
                Brush.ERASE -> alpha[i] = (a * (1 - f)).toInt().toByte()
                Brush.EDGE -> alpha[i] = (a * (1 - f * ((luma(colour[i]) - limit) / 80f).coerceIn(0f, 1f))).toInt().toByte()
                Brush.RESTORE -> { alpha[i] = (a + (255 - a) * f).toInt().toByte(); tone[i] *= 1 - f }
                Brush.DARKEN, Brush.LIGHTEN -> if (a > 0 && !skin(colour[i])) tone[i] = (tone[i] + f * if (brush == Brush.DARKEN) -.05f else .05f).coerceIn(-1f, 1f)
            }
        }
    }

    /** The finished cut-out at the photo's full size. */
    fun finish(photo: Bitmap): Bitmap {
        val out = ImageUtils.wear(photo, alpha, w, h)
        if (tone.any { it != 0f }) {
            val line = IntArray(out.width)
            for (y in 0 until out.height) {
                val sy = min(h - 1, y * h / out.height) * w; out.getPixels(line, 0, out.width, 0, y, out.width, 1); var hit = false
                for (x in line.indices) { val t = tone[sy + min(w - 1, x * w / out.width)]; if (t != 0f) { line[x] = (line[x] and 0xFF000000.toInt()) or tint(line[x], t); hit = true } }
                if (hit) out.setPixels(line, 0, out.width, 0, y, out.width, 1)
            }
        }
        return out
    }
}
