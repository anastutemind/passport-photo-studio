package com.aps.passportphoto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import com.aps.passportphoto.core.Contours
import com.aps.passportphoto.core.Face
import com.aps.passportphoto.core.Pt
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import com.google.mlkit.vision.face.Face as MlFace

/** Finds the face and separates the person from the background. Everything runs on the phone. */
object Analyzer {
    private suspend fun detect(b: Bitmap, build: FaceDetectorOptions.Builder.() -> Unit): List<MlFace> {
        val d = FaceDetection.getClient(FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).apply(build).build())
        return try { d.process(InputImage.fromBitmap(b, 0)).await() } finally { d.close() }
    }

    suspend fun face(b: Bitmap): Face? {
        val all = detect(b) { setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL); setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL); setMinFaceSize(.05f) }
        val f = all.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() } ?: return null
        // people far behind the main person are ignored
        val others = all.filter { it !== f && it.boundingBox.width() > f.boundingBox.width() * .3f }.map { Pt(it.boundingBox.exactCenterX(), it.boundingBox.exactCenterY()) }
        // outlines are precise only when the face is large, so they are read from a close crop
        val box = f.boundingBox; val pad = (box.width() * .6f).toInt()
        val x = (box.left - pad).coerceIn(0, b.width - 1); val y = (box.top - pad).coerceIn(0, b.height - 1)
        val w = (box.right + pad).coerceAtMost(b.width) - x; val h = (box.bottom + pad).coerceAtMost(b.height) - y
        val crop = Bitmap.createBitmap(b, x, y, w.coerceAtLeast(1), h.coerceAtLeast(1))
        val k = if (crop.width < 480) 480f / crop.width else 1f
        val big = if (k > 1f) Bitmap.createScaledBitmap(crop, (crop.width * k).toInt(), (crop.height * k).toInt(), true) else crop
        val c = runCatching { detect(big) { setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL) } }.getOrDefault(emptyList()).maxByOrNull { it.boundingBox.width() }
        fun pts(type: Int): FloatArray { val p: List<PointF> = c?.getContour(type)?.points ?: return FloatArray(0); return FloatArray(p.size * 2) { i -> if (i % 2 == 0) p[i / 2].x / k + x else p[i / 2].y / k + y } }
        val outline = pts(FaceContour.FACE)
        val contours = if (outline.size >= 6) Contours(outline, pts(FaceContour.UPPER_LIP_TOP), pts(FaceContour.UPPER_LIP_BOTTOM), pts(FaceContour.LOWER_LIP_TOP), pts(FaceContour.LOWER_LIP_BOTTOM),
            pts(FaceContour.LEFT_EYE), pts(FaceContour.RIGHT_EYE), pts(FaceContour.LEFT_EYEBROW_TOP), pts(FaceContour.LEFT_EYEBROW_BOTTOM), pts(FaceContour.RIGHT_EYEBROW_TOP), pts(FaceContour.RIGHT_EYEBROW_BOTTOM)) else null

        fun mark(type: Int) = f.getLandmark(type)?.position?.let { Pt(it.x, it.y) }
        val a = mark(FaceLandmark.LEFT_EYE) ?: Pt(box.left + box.width() * .32f, box.top + box.height() * .4f)
        val e = mark(FaceLandmark.RIGHT_EYE) ?: Pt(box.left + box.width() * .68f, box.top + box.height() * .4f)
        val left = if (a.x <= e.x) a else e; val right = if (a.x <= e.x) e else a
        val mid = Pt((left.x + right.x) / 2, (left.y + right.y) / 2)
        val len = hypot(right.x - left.x, right.y - left.y).coerceAtLeast(1f)
        val down = Pt(-(right.y - left.y) / len, (right.x - left.x) / len)   // unit vector from the eyes towards the chin
        val reach = if (outline.isNotEmpty()) (outline.indices step 2).maxOf { (outline[it] - mid.x) * down.x + (outline[it + 1] - mid.y) * down.y } else (box.bottom - mid.y)
        return Face(others, left, right, Pt(mid.x + down.x * reach, mid.y + down.y * reach), Pt(mid.x - down.x * reach * 1.08f, mid.y - down.y * reach * 1.08f),
            box.width().toFloat(), f.headEulerAngleY, f.headEulerAngleX,
            listOfNotNull(f.leftEyeOpenProbability, f.rightEyeOpenProbability).minOrNull(), f.smilingProbability, contours)
    }

    /** Reads the true top of the head from the cut-out. Tall hair is limited, because offices measure the head and not the hairstyle. */
    fun crown(face: Face, cut: Bitmap): Face {
        val mid = face.eyes; val dx = face.chin.x - mid.x; val dy = face.chin.y - mid.y; val d = hypot(dx, dy).coerceAtLeast(1f)
        val ux = dx / d; val uy = dy / d; var top = d * .85f; var t = d * .85f
        while (t < d * 1.32f) {
            var hit = 0; var n = 0; var o = -.2f
            while (o <= .2f) { val x = (mid.x - ux * t - uy * o * face.width).toInt(); val y = (mid.y - uy * t + ux * o * face.width).toInt(); n++
                if (x in 0 until cut.width && y in 0 until cut.height && (cut.getPixel(x, y) ushr 24) > 128) hit++; o += .05f }
            if (hit * 3 < n) break
            top = t; t += d * .01f
        }
        return face.copy(crown = Pt(mid.x - ux * top, mid.y - uy * top))
    }

    /** The person on a transparent background, or null. Second value is false when the simpler method had to be used. */
    suspend fun cutout(ctx: Context, b: Bitmap, face: Face?, progress: (Float) -> Unit): Pair<Bitmap?, Boolean> {
        // The model sees a small picture, so it is shown only the head and shoulders. Hair comes out finer and
        // objects further away can't be mistaken for the person.
        val r = face?.let { f -> val h = f.head
            android.graphics.Rect((f.eyes.x - h * 1.6f).toInt().coerceAtLeast(0), (minOf(f.crown.y, f.chin.y) - h * .8f).toInt().coerceAtLeast(0), (f.eyes.x + h * 1.6f).toInt().coerceAtMost(b.width), (maxOf(f.crown.y, f.chin.y) + h * 1.6f).toInt().coerceAtMost(b.height)) }
        if (r != null && r.width() > 40 && r.height() > 40 && r.width().toLong() * r.height() < b.width.toLong() * b.height * 7 / 10) {
            val part = withContext(Dispatchers.Default) { MattingModel.cutout(ctx, Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height()), progress) }
            if (part != null) return withContext(Dispatchers.Default) {
                val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
                val px = IntArray(r.width() * r.height()); part.getPixels(px, 0, r.width(), 0, 0, r.width(), r.height()); part.recycle()
                out.setPixels(px, 0, r.width(), r.left, r.top, r.width(), r.height()); out } to true
        }
        withContext(Dispatchers.Default) { MattingModel.cutout(ctx, b, progress) }?.let { return it to true }
        val s = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
        val f = try { s.process(InputImage.fromBitmap(b, 0)).await().foregroundBitmap } finally { s.close() }
        return f?.let { withContext(Dispatchers.Default) { ImageUtils.alphaFrom(b, it) } } to false
    }
}
