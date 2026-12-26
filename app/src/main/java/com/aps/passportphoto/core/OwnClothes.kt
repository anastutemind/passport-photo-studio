package com.aps.passportphoto.core

import kotlin.math.abs

/**
 * Finds the person's own clothes beside the neck, so new ones can be laid over them.
 *
 * Works on a small copy of the cut-out person. Colours are learnt from the photo itself: clothes from the shoulders,
 * hair and skin from the head. A point beside the jaw is clothing only when it is far from every hair and skin colour
 * and joined to the shoulders. When in doubt it stays: a collar that shows can be rubbed out, a hole in a face can't.
 */
object OwnClothes {
    private fun ramp(from: Float, to: Float, v: Float) = ((v - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    private fun gap(a: Int, b: Int): Int {
        val r = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF); val g = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF); val l = (a and 0xFF) - (b and 0xFF)
        return 2 * r * r + 4 * g * g + 3 * l * l
    }
    private fun thin(all: List<Int>, most: Int = 40) = if (all.size <= most) all else List(most) { all[it * all.size / most] }

    /** How much of each point to take away, 0 to 1. [face] is the width of the face; all lengths are in points of [px]. */
    fun mask(px: IntArray, w: Int, h: Int, cx: Float, eyesY: Float, chinY: Float, face: Float): FloatArray {
        val clothes = ArrayList<Int>(); val person = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w) {
            val p = px[y * w + x]; if ((p ushr 24) < 230) continue
            val dx = abs(x - cx) / face; val dy = (y - chinY) / face
            if (dy > .1f && dx > .5f) clothes += p
            else if (y < eyesY && dx < .7f || dy < -.12f && dx < .3f) person += p
        }
        val worn = thin(clothes); val own = thin(person, 80)
        val cloth = BooleanArray(w * h); val stack = ArrayDeque<Int>()
        if (worn.size >= 8 && own.size >= 8) for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x; val p = px[i]; val dx = abs(x - cx) / face; val dy = (y - chinY) / face
            if ((p ushr 24) < 40 || dy < -.45f || dx < .3f) continue
            val c = worn.minOf { gap(p, it) }; if (c >= 5000) continue
            val o = own.minOf { gap(p, it) }
            if (o > 6000 && c * 6L < o) { cloth[i] = true; if (dy > .1f && dx > .5f) stack += i }
        }
        val joined = BooleanArray(w * h); stack.forEach { joined[it] = true }
        while (stack.isNotEmpty()) {
            val i = stack.removeLast(); val x = i % w
            fun go(j: Int) { if (j in cloth.indices && cloth[j] && !joined[j]) { joined[j] = true; stack += j } }
            if (x > 0) go(i - 1); if (x < w - 1) go(i + 1); go(i - w); go(i + w)
        }
        val out = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x; if ((px[i] ushr 24) == 0) continue
            val dx = abs(x - cx) / face; val dy = (y - chinY) / face
            // far out and well below the chin nothing of the person should be left, whatever its colour
            val far = ramp(.42f, .54f, dx) * ramp(0f, .16f, dy)
            out[i] = if (joined[i]) maxOf(far, ramp(.3f, .38f, dx) * ramp(-.45f, -.35f, dy)) else far
        }
        return soften(out, w, h)
    }

    /** Closes pinholes, then softens the edge. */
    private fun soften(a: FloatArray, w: Int, h: Int): FloatArray {
        val grown = FloatArray(a.size); val out = FloatArray(a.size)
        fun around(src: FloatArray, x: Int, y: Int, f: (Float) -> Unit) { for (j in maxOf(0, y - 1)..minOf(h - 1, y + 1)) for (i in maxOf(0, x - 1)..minOf(w - 1, x + 1)) f(src[j * w + i]) }
        for (y in 0 until h) for (x in 0 until w) { var m = 0f; around(a, x, y) { if (it > m) m = it }; grown[y * w + x] = m }
        for (y in 0 until h) for (x in 0 until w) { var s = 0f; var n = 0; around(grown, x, y) { s += it; n++ }; out[y * w + x] = s / n }
        return out
    }
}
