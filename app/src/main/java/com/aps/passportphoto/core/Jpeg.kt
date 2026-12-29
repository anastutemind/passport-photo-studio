package com.aps.passportphoto.core

/** JPEG bytes that carry their print size and stay inside a form's file limit. */
object Jpeg {
    class Result(val bytes: ByteArray, val quality: Int, val fits: Boolean)

    /**
     * Writes the dots per inch into the file header. Android leaves it out, so a 35 x 45 mm photo opened
     * in a print program would come out at a random size without this.
     */
    fun withDpi(jpg: ByteArray, dpi: Int): ByteArray {
        fun u(i: Int) = jpg[i].toInt() and 0xFF
        if (jpg.size < 20 || u(0) != 0xFF || u(1) != 0xD8) return jpg
        val density = byteArrayOf(1, (dpi shr 8).toByte(), dpi.toByte(), (dpi shr 8).toByte(), dpi.toByte())
        if (u(2) == 0xFF && u(3) == 0xE0 && String(jpg, 6, 4, Charsets.US_ASCII) == "JFIF")
            return jpg.copyOf().also { density.copyInto(it, 13) }
        val app0 = byteArrayOf(0xFF.toByte(), 0xE0.toByte(), 0, 16, 'J'.code.toByte(), 'F'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 0, 1, 1) + density + byteArrayOf(0, 0)
        return jpg.copyOfRange(0, 2) + app0 + jpg.copyOfRange(2, jpg.size)
    }

    /**
     * The best quality whose size is at most [maxKb], filled up to [minKb] when the picture is too simple to reach it.
     * Some portals count 1000 bytes to a KB and others 1024, so the stricter one is used at each end.
     */
    fun within(maxKb: Int, minKb: Int, encode: (Int) -> ByteArray): Result {
        val most = if (maxKb > 0) maxKb * 1000 else Int.MAX_VALUE; val least = (minKb * 1024).coerceAtMost(most)
        fun done(b: ByteArray, q: Int) = Result(pad(b, least), q, b.size <= most)
        val top = encode(96)
        if (top.size <= most) {
            if (top.size < least) { val b = encode(100); if (b.size <= most) return done(b, 100) }
            return done(top, 96)
        }
        var lo = 20; var hi = 95; var best: Pair<Int, ByteArray>? = null
        while (lo <= hi) { val q = (lo + hi) / 2; val b = encode(q); if (b.size <= most) { best = q to b; lo = q + 1 } else hi = q - 1 }
        return best?.let { done(it.second, it.first) } ?: Result(encode(20), 20, false)
    }

    /** Makes the file [size] bytes long with empty comments, which every reader skips. The picture is untouched. */
    fun pad(jpg: ByteArray, size: Int): ByteArray {
        var left = size - jpg.size
        if (left <= 0 || jpg.size < 4 || jpg[0] != 0xFF.toByte() || jpg[1] != 0xD8.toByte()) return jpg
        // comments go after the header block that says how large the picture prints
        val at = if (jpg[2] == 0xFF.toByte() && jpg[3] == 0xE0.toByte() && jpg.size > 6) (4 + ((jpg[4].toInt() and 0xFF) shl 8) + (jpg[5].toInt() and 0xFF)).coerceAtMost(jpg.size) else 2
        val fill = java.io.ByteArrayOutputStream()
        while (left > 0) {
            // a comment takes at least 4 bytes, so the last one is never left with fewer
            var n = left.coerceIn(4, 65537); if (left - n in 1..3) n -= 4
            val len = n - 2; fill.write(0xFF); fill.write(0xFE); fill.write(len shr 8); fill.write(len and 0xFF); repeat(n - 4) { fill.write(' '.code) }; left -= n
        }
        return jpg.copyOfRange(0, at) + fill.toByteArray() + jpg.copyOfRange(at, jpg.size)
    }
}
