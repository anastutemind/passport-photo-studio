package com.aps.passportphoto.core

import kotlin.math.abs
import kotlin.math.hypot

enum class Mark { GOOD, WARN, BAD }
data class Check(val mark: Mark, val title: String, val detail: String, val fix: Fix? = null)
enum class Fix { FIT, BACKGROUND, LIGHT, RETAKE, EDITS }

/** Light measured on the photo itself, 0..255. */
data class Light(val face: Float, val leftRight: Float, val backgroundSpread: Float, val background: Int)

/** Checks the photo against the document's own rules, in plain words. */
object Checks {
    fun run(face: Face?, doc: DocSpec, e: Edit, light: Light?, imgW: Int, imgH: Int): List<Check> {
        if (face == null) return listOf(Check(Mark.BAD, "No face found", "Use a clear photo that faces the camera.", Fix.RETAKE))
        val out = ArrayList<Check>()
        // a face on a wall poster or a T-shirt matters only if it ends up inside the finished photo
        if (face.others.any { val q = Fit.map(it, e, imgW, imgH, doc.w, doc.h); q.x in 0f..doc.w && q.y in 0f..doc.h }) out += Check(Mark.BAD, "More than one face", "Only one person can be in the photo.", Fix.RETAKE)

        val head = Fit.headMm(face, doc, e, imgW, imgH); val range = "${mm(doc.headMin)} to ${mm(doc.headMax)} mm"
        out += when {
            head < doc.headMin - .5f -> Check(Mark.BAD, "Head is too small", "It's ${head.toInt()} mm tall and should be $range.", Fix.FIT)
            head > doc.headMax + .5f -> Check(Mark.BAD, "Head is too large", "It's ${head.toInt()} mm tall and should be $range.", Fix.FIT)
            else -> Check(Mark.GOOD, "Head size", "${head.toInt()} mm, inside $range.")
        }
        val crown = Fit.map(face.crown, e, imgW, imgH, 1f * doc.w, doc.h); val chin = Fit.map(face.chin, e, imgW, imgH, doc.w, doc.h)
        val eyes = Fit.map(face.eyes, e, imgW, imgH, doc.w, doc.h)
        val off = (eyes.x + chin.x) / 2f - doc.w / 2f; val lean = face.tilt + e.rot
        val floor = if (e.caption) doc.h - e.captionMm else doc.h
        out += when {
            crown.y < 0f || chin.y > floor -> Check(Mark.BAD, "Part of the head is cut off", "Keep the whole head inside the photo.", Fix.FIT)
            abs(off) > doc.w * .06f -> Check(Mark.WARN, "Face isn't centred", "Move it ${if (off > 0) "left" else "right"} a little.", Fix.FIT)
            abs(lean) > 4f -> Check(Mark.WARN, "Head is tilted", "Turn the photo until the eyes are level.", Fix.FIT)
            else -> Check(Mark.GOOD, "Position", "Centred and level.")
        }
        if (!e.cut && Fit.leavesGap(e, imgW, imgH, doc)) out += Check(Mark.BAD, "Empty corner", "The photo doesn't fill the frame. Zoom in or remove the background.", Fix.FIT)
        out += if (abs(face.yaw) > 12f || abs(face.pitch) > 15f) Check(Mark.WARN, "Not facing the camera", "Look straight at the lens and retake it.", Fix.RETAKE)
        else Check(Mark.GOOD, "Facing the camera", "Looking straight ahead.")
        face.eyesOpen?.let { out += if (it < .45f) Check(Mark.BAD, "Eyes look closed", "Both eyes should be open and clear of hair.", Fix.RETAKE) else Check(Mark.GOOD, "Eyes open", "Both eyes are visible.") }
        face.smile?.let { if (it > .7f) out += Check(Mark.WARN, "Smiling", "Most offices want a neutral face with the mouth closed.", Fix.RETAKE) else out += Check(Mark.GOOD, "Expression", "Neutral.") }

        // how many real pixels the camera caught for each millimetre of the print
        val perMm = face.head / head.coerceAtLeast(1f); val dpi = perMm * 25.4f
        out += when {
            dpi < 150 -> Check(Mark.BAD, "Photo isn't sharp enough", "The face is too small in the original. Stand closer or use a larger photo.", Fix.RETAKE)
            dpi < 260 -> Check(Mark.WARN, "Photo is a little soft", "It will print, but a closer photo would be sharper.", Fix.RETAKE)
            else -> Check(Mark.GOOD, "Sharpness", "Enough detail to print clearly.")
        }
        if (light != null) {
            out += when {
                light.face < 70 -> Check(Mark.WARN, "Face is dark", "Raise the brightness, or retake it facing a window.", Fix.LIGHT)
                light.leftRight > .35f -> Check(Mark.WARN, "Shadow on one side", "Face the light so both cheeks are equally bright.", Fix.RETAKE)
                else -> Check(Mark.GOOD, "Lighting", "Even across the face.")
            }
            val shade = if (e.cut) e.background else light.background
            out += when {
                !e.cut && light.backgroundSpread > 22 -> Check(Mark.BAD, "Background isn't plain", "This document needs ${doc.backgroundName.lowercase()}.", Fix.BACKGROUND)
                hypot(hypot(ch(shade, 16) - ch(doc.background, 16), ch(shade, 8) - ch(doc.background, 8)), ch(shade, 0) - ch(doc.background, 0)) > 60f ->
                    Check(Mark.WARN, "Background colour", "This document needs ${doc.backgroundName.lowercase()}.", Fix.BACKGROUND)
                else -> Check(Mark.GOOD, "Background", "Plain and ${if (doc.backgroundName == "White") "light" else "right for this document"}.")
            }
        }
        if (doc.strict) {
            val used = listOfNotNull("clothes".takeIf { e.attire > 0 }, "makeup".takeIf { e.makeup }, "skin smoothing".takeIf { e.smooth > 0 || e.blemish > 0 || e.brighten > 0 })
            if (used.isNotEmpty()) out += Check(Mark.WARN, "Edited with ${used.joinToString(" and ")}", "Offices can reject a photo that has been altered. Remove this for an official document.", Fix.EDITS)
            if (e.caption) out += Check(Mark.WARN, "Name or date on the photo", "Most passport and visa offices want nothing printed on it.", Fix.EDITS)
        }
        return out.sortedBy { -it.mark.ordinal }
    }
    private fun ch(c: Int, shift: Int) = ((c shr shift) and 0xFF).toFloat()
}
