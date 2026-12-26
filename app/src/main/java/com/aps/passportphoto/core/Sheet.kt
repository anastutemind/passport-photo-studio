package com.aps.passportphoto.core

import kotlin.math.floor

data class Paper(val name: String, val w: Float, val h: Float) {
    companion object {
        val all = listOf(Paper("4 × 6 in", 101.6f, 152.4f), Paper("A4", 210f, 297f), Paper("5 × 7 in", 127f, 177.8f), Paper("A5", 148f, 210f), Paper("Letter", 215.9f, 279.4f))
    }
}

/** Positions of the photos on one page, in millimetres from its top left corner. */
data class Sheet(val w: Float, val h: Float, val cols: Int, val rows: Int, val cells: List<Pt>) {
    val capacity get() = cols * rows
}

object Sheets {
    /** Tries the page both ways up and keeps the one that holds more. Null when not even one photo fits. */
    fun plan(paper: Paper, photoW: Float, photoH: Float, margin: Float, gap: Float, copies: Int = 0): Sheet? {
        fun grid(w: Float, h: Float): Triple<Int, Int, Int> {
            val c = floor((w - 2 * margin + gap) / (photoW + gap) + 1e-3f).toInt().coerceAtLeast(0)
            val r = floor((h - 2 * margin + gap) / (photoH + gap) + 1e-3f).toInt().coerceAtLeast(0)
            return Triple(c, r, c * r)
        }
        val up = grid(paper.w, paper.h); val side = grid(paper.h, paper.w)
        val turned = side.third > up.third
        val (cols, rows, n) = if (turned) side else up
        if (n == 0) return null
        val w = if (turned) paper.h else paper.w; val h = if (turned) paper.w else paper.h
        val count = if (copies <= 0) n else copies.coerceAtMost(n)
        // the block is centred when full; with fewer copies it starts at the top so the rest of the paper can be reused
        val x0 = (w - (cols * photoW + (cols - 1) * gap)) / 2f
        val y0 = if (count == n) (h - (rows * photoH + (rows - 1) * gap)) / 2f else margin
        return Sheet(w, h, cols, rows, List(count) { Pt(x0 + it % cols * (photoW + gap), y0 + it / cols * (photoH + gap)) })
    }
}
