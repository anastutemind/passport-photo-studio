package com.aps.passportphoto.core

/** A signature lifted off its paper: how much ink lies on each point, 0 to 1, already cut to the writing. */
class Lifted(val w: Int, val h: Int, val ink: FloatArray, val left: Int, val top: Int)

/**
 * Lifts a signature off a photo of paper. The paper is rarely evenly lit, so ink is whatever is darker than the paper
 * right around it. Dust is dropped, and so is anything that runs in from the edge of the picture: that is the table,
 * the edge of the sheet or a finger.
 */
object Signature {
    /** [strength] 0..1: higher also keeps faint strokes. Null when there is no writing. */
    fun lift(px: IntArray, w: Int, h: Int, strength: Float = .5f): Lifted? {
        val luma = FloatArray(w * h) { val p = px[it]; ((p shr 16) and 0xFF) * .3f + ((p shr 8) and 0xFF) * .59f + (p and 0xFF) * .11f }
        val paper = paper(luma, w, h)
        val clear = .80f + .14f * strength.coerceIn(0f, 1f); val full = clear - .22f
        val ink = FloatArray(w * h) { ((clear - luma[it] / paper[it].coerceAtLeast(1f)) / (clear - full)).coerceIn(0f, 1f) }
        val blots = blots(ink, w, h); val dust = maxOf(6, w * h / 30000)
        val solid = blots.filter { it.points.size >= dust }
        val kept = solid.filter { !it.edge }.ifEmpty { return null }
        val keep = BooleanArray(w * h); kept.forEach { b -> b.points.forEach { keep[it] = true } }
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (i in keep.indices) if (keep[i]) { val x = i % w; val y = i / w; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }
        val cw = x1 - x0 + 1; val ch = y1 - y0 + 1
        return Lifted(cw, ch, FloatArray(cw * ch) { val i = (y0 + it / cw) * w + x0 + it % cw; if (keep[i]) ink[i] else 0f }, x0, y0)
    }

    /** Brightness of the bare paper everywhere: the bright end of each square, evened out between squares. */
    private fun paper(luma: FloatArray, w: Int, h: Int): FloatArray {
        val s = maxOf(8, maxOf(w, h) / 20); val cw = (w + s - 1) / s; val ch = (h + s - 1) / s
        val cell = FloatArray(cw * ch) { c ->
            val x0 = c % cw * s; val y0 = c / cw * s; val v = ArrayList<Float>()
            for (y in y0 until minOf(h, y0 + s) step 2) for (x in x0 until minOf(w, x0 + s) step 2) v += luma[y * w + x]
            v.sort(); v[(v.size * 8 / 10).coerceAtMost(v.size - 1)]
        }
        return FloatArray(w * h) { i ->
            val gx = ((i % w).toFloat() / s - .5f).coerceIn(0f, cw - 1f); val gy = ((i / w).toFloat() / s - .5f).coerceIn(0f, ch - 1f)
            val x = gx.toInt(); val y = gy.toInt(); val a = minOf(x + 1, cw - 1); val b = minOf(y + 1, ch - 1); val tx = gx - x; val ty = gy - y
            (cell[y * cw + x] * (1 - tx) + cell[y * cw + a] * tx) * (1 - ty) + (cell[b * cw + x] * (1 - tx) + cell[b * cw + a] * tx) * ty
        }
    }

    private class Blot(val points: IntArray, val edge: Boolean)
    private fun blots(ink: FloatArray, w: Int, h: Int): List<Blot> {
        val seen = BooleanArray(w * h); val out = ArrayList<Blot>(); val queue = IntArray(w * h)
        for (s in ink.indices) {
            if (seen[s] || ink[s] < .15f) continue
            var n = 0; var at = 0; var edge = false; queue[n++] = s; seen[s] = true
            while (at < n) {
                val i = queue[at++]; val x = i % w; val y = i / w; if (x == 0 || y == 0 || x == w - 1 || y == h - 1) edge = true
                for (yy in maxOf(0, y - 1)..minOf(h - 1, y + 1)) for (xx in maxOf(0, x - 1)..minOf(w - 1, x + 1)) { val j = yy * w + xx; if (!seen[j] && ink[j] >= .15f) { seen[j] = true; queue[n++] = j } }
            }
            out += Blot(queue.copyOf(n), edge)
        }
        return out
    }
}
