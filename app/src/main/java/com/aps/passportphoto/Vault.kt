package com.aps.passportphoto

import android.content.Context
import android.graphics.Bitmap
import java.io.DataInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * The photo being worked on, kept in the app's private cache so the work survives Android closing the app in the
 * background. Pictures are written point for point, which is quick and loses nothing. Emptied as soon as the user is done.
 */
class Vault(ctx: Context) {
    private val dir = File(ctx.cacheDir, "work")
    fun has(name: String) = File(dir, name).exists()
    fun clear() { dir.deleteRecursively() }

    fun save(name: String, b: Bitmap) {
        dir.mkdirs(); val tmp = File(dir, "$name.part")
        try {
            val px = ByteBuffer.allocateDirect(b.byteCount); b.copyPixelsToBuffer(px); px.flip()
            RandomAccessFile(tmp, "rw").use { f -> f.setLength(0); f.writeInt(b.width); f.writeInt(b.height); while (px.hasRemaining()) f.channel.write(px) }
            if (!tmp.renameTo(File(dir, name))) tmp.delete()
        } catch (e: java.io.IOException) { tmp.delete() }   // a full phone only means the work can't be picked up later
    }

    /** Null when the file is missing or was cut short. */
    fun load(name: String): Bitmap? {
        val f = File(dir, name); if (!f.exists() || f.length() < 8) return null
        return runCatching {
            val (w, h) = DataInputStream(f.inputStream()).use { it.readInt() to it.readInt() }
            if (w !in 1..8000 || h !in 1..8000 || f.length() != 8L + w.toLong() * h * 4) return null
            RandomAccessFile(f, "r").use { r -> Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(r.channel.map(FileChannel.MapMode.READ_ONLY, 8, w.toLong() * h * 4)) } }
        }.getOrNull()
    }
}
