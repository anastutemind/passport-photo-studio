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

    /** The best quality whose size is at most [maxKb]. Some portals count 1000 bytes to a KB, so that is the limit used. */
    fun within(maxKb: Int, minKb: Int, encode: (Int) -> ByteArray): Result {
        val top = encode(96)
        if (maxKb <= 0 || top.size <= maxKb * 1000) {
            if (minKb > 0 && top.size < minKb * 1024) { val b = encode(100); if (maxKb <= 0 || b.size <= maxKb * 1000) return Result(b, 100, b.size >= minKb * 1024) }
            return Result(top, 96, minKb <= 0 || top.size >= minKb * 1024)
        }
        var lo = 20; var hi = 95; var best: Pair<Int, ByteArray>? = null
        while (lo <= hi) { val q = (lo + hi) / 2; val b = encode(q); if (b.size <= maxKb * 1000) { best = q to b; lo = q + 1 } else hi = q - 1 }
        return best?.let { Result(it.second, it.first, it.second.size >= minKb * 1024) } ?: Result(encode(20), 20, false)
    }
}
