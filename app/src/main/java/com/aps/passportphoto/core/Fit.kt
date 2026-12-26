package com.aps.passportphoto.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class Pt(val x: Float, val y: Float)

/** Outlines of the features in photo pixels, interleaved x,y. */
class Contours(
    val face: FloatArray, val upperLipTop: FloatArray, val upperLipBottom: FloatArray,
    val lowerLipTop: FloatArray, val lowerLipBottom: FloatArray, val leftEye: FloatArray, val rightEye: FloatArray,
    val leftBrowTop: FloatArray, val leftBrowBottom: FloatArray, val rightBrowTop: FloatArray, val rightBrowBottom: FloatArray,
)

/** What was found in the photo. All positions are in photo pixels; [others] are the middles of any other faces. */
data class Face(
    val others: List<Pt>, val left: Pt, val right: Pt, val chin: Pt, val crown: Pt, val width: Float,
    val yaw: Float = 0f, val pitch: Float = 0f, val eyesOpen: Float? = null, val smile: Float? = null,
    val contours: Contours? = null,
) {
    val eyes get() = Pt((left.x + right.x) / 2f, (left.y + right.y) / 2f)
    /** How far the head leans, in degrees. Eyes are ordered left to right, so this can never turn a photo over. */
    val tilt get() = Math.toDegrees(atan2((right.y - left.y).toDouble(), (right.x - left.x).toDouble())).toFloat()
    val head get() = hypot(crown.x - chin.x, crown.y - chin.y)
}

object Fit {
    fun cover(imgW: Int, imgH: Int, w: Float, h: Float) = max(w / imgW, h / imgH)

    /** Where a photo pixel lands in a frame of [w] x [h]. */
    fun map(p: Pt, e: Edit, imgW: Int, imgH: Int, w: Float, h: Float): Pt {
        val s = cover(imgW, imgH, w, h) * e.scale; val r = Math.toRadians(e.rot.toDouble())
        val dx = (p.x - imgW / 2f) * s; val dy = (p.y - imgH / 2f) * s
        return Pt((dx * cos(r) - dy * sin(r)).toFloat() + w / 2f + e.offX * w, (dx * sin(r) + dy * cos(r)).toFloat() + h / 2f + e.offY * h)
    }

    /** Levels the head, sizes it to the document's rule and centres it. Correct for tilted heads too. */
    fun toDocument(face: Face, doc: DocSpec, e: Edit, imgW: Int, imgH: Int): Edit {
        val h = 1000f; val w = h * doc.aspect
        val rot = (-face.tilt).coerceIn(-30f, 30f)
        // a caption covers the bottom, so the head is fitted into what is left when it would be hidden
        val free = if (e.caption) 1f - e.captionMm / doc.h else 1f
        val target = (doc.headIdeal / doc.h).coerceAtMost(free - doc.crown * .7f - .02f)
        val s = target * h / face.head.coerceAtLeast(1f)
        val scale = s / cover(imgW, imgH, w, h)
        val level = e.copy(scale = scale, rot = rot, offX = 0f, offY = 0f)
        val crown = map(face.crown, level, imgW, imgH, w, h); val chin = map(face.chin, level, imgW, imgH, w, h)
        val eyes = map(face.eyes, level, imgW, imgH, w, h)
        val top = if (free < 1f) doc.crown * .7f else doc.crown
        return level.copy(offX = (w / 2f - (eyes.x + chin.x) / 2f) / w, offY = (top * h - minOf(crown.y, chin.y)) / h)
    }

    /** Drag, pinch and turn with two fingers, about the point between them. Distances in frame fractions of [w] x [h]. */
    fun gesture(e: Edit, cx: Float, cy: Float, panX: Float, panY: Float, zoom: Float, turn: Float, w: Float, h: Float): Edit {
        val scale = (e.scale * zoom).coerceIn(.3f, 12f); val z = scale / e.scale
        val rot = (e.rot + turn).coerceIn(-45f, 45f); val r = Math.toRadians((rot - e.rot).toDouble())
        val dx = (w / 2f + e.offX * w - cx) * z; val dy = (h / 2f + e.offY * h - cy) * z
        val nx = cx + (dx * cos(r) - dy * sin(r)).toFloat() + panX; val ny = cy + (dx * sin(r) + dy * cos(r)).toFloat() + panY
        return e.copy(scale = scale, rot = rot, offX = ((nx - w / 2f) / w).coerceIn(-3f, 3f), offY = ((ny - h / 2f) / h).coerceIn(-3f, 3f))
    }

    /** The same picture in a frame of another shape: head size and place stay, only the sides change. */
    fun reframe(e: Edit, from: DocSpec, to: DocSpec, imgW: Int, imgH: Int): Edit {
        val k = from.h / to.h
        return e.copy(scale = cover(imgW, imgH, from.w, from.h) * e.scale / k / cover(imgW, imgH, to.w, to.h), offX = e.offX * (from.w / k) / to.w)
    }

    /** Head height in the finished photo, in millimetres. */
    fun headMm(face: Face, doc: DocSpec, e: Edit, imgW: Int, imgH: Int): Float {
        val a = map(face.crown, e, imgW, imgH, doc.w, doc.h); val b = map(face.chin, e, imgW, imgH, doc.w, doc.h)
        return hypot(a.x - b.x, a.y - b.y)
    }

    /** True when the photo (not a cut-out) leaves an empty corner in the frame. */
    fun leavesGap(e: Edit, imgW: Int, imgH: Int, doc: DocSpec): Boolean {
        val s = cover(imgW, imgH, doc.w, doc.h) * e.scale; val r = Math.toRadians(-e.rot.toDouble())
        return listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f).any { (fx, fy) ->
            val dx = fx * doc.w - doc.w / 2f - e.offX * doc.w; val dy = fy * doc.h - doc.h / 2f - e.offY * doc.h
            abs(dx * cos(r) - dy * sin(r)) / s > imgW / 2f + 1.5f || abs(dx * sin(r) + dy * cos(r)) / s > imgH / 2f + 1.5f
        }
    }
}
