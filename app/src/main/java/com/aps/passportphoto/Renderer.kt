package com.aps.passportphoto

import android.content.Context
import android.graphics.*
import com.aps.passportphoto.core.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A photo and what was worked out from it. The cut-outs are the same size as [photo]. */
class Source(val photo: Bitmap, val face: Face?, val cutRaw: Bitmap? = null, val cut: Bitmap? = null) {
    val w get() = photo.width
    val h get() = photo.height
    fun with(face: Face? = this.face, cutRaw: Bitmap? = this.cutRaw, cut: Bitmap? = this.cut) = Source(photo, face, cutRaw, cut)
}

/** The neck opening of each clothing picture, as fractions of its width: how wide it is and where its middle sits. */
class Attire(val name: String, val file: String?, val gap: Float = .25f, val centre: Float = .5f)

class Renderer(private val ctx: Context) {
    companion object {
        val attires = listOf(
            Attire("None", null), Attire("Charcoal suit", "charcoal.png", .25f, .5f), Attire("Navy suit", "navy.png", .252f, .501f),
            Attire("Shirt and tie", "stock_tie1.png", .22f, .493f), Attire("Shirt, navy tie", "stock_tie2.png", .324f, .495f), Attire("White shirt", "white.png", .246f, .495f),
        )
        val fonts = listOf("Arial" to "Arimo-Regular.ttf", "Impact" to "Anton-Regular.ttf", "Times" to "Tinos-Regular.ttf", "Serif" to "PTSerif-Regular.ttf", "Narrow" to "Oswald-Regular.ttf")
    }
    private val pictures = HashMap<String, Bitmap?>(); private val faces = HashMap<String, Typeface>()
    fun attire(i: Int): Bitmap? = attires.getOrNull(i)?.file?.let { f -> synchronized(pictures) { pictures.getOrPut(f) { runCatching { ctx.assets.open("attire/$f").use(BitmapFactory::decodeStream) }.getOrNull() } } }
    private fun typeface(i: Int, bold: Boolean): Typeface {
        val f = fonts.getOrElse(i) { fonts[0] }.second
        val base = synchronized(faces) { faces.getOrPut(f) { runCatching { Typeface.createFromAsset(ctx.assets, "fonts/$f") }.getOrDefault(Typeface.DEFAULT) } }
        return if (bold) Typeface.create(base, Typeface.BOLD) else base
    }

    fun matrix(src: Source, e: Edit, w: Float, h: Float) = Matrix().apply {
        val s = Fit.cover(src.w, src.h, w, h) * e.scale
        postTranslate(-src.w / 2f, -src.h / 2f); postScale(s, s); postRotate(e.rot); postTranslate(w / 2f + e.offX * w, h / 2f + e.offY * h)
    }

    /** One finished photo, [h] pixels tall. [light] receives what the checks need, measured before any caption is drawn. */
    fun photo(src: Source, e: Edit, doc: DocSpec, h: Int, light: ((Light) -> Unit)? = null): Bitmap {
        val w = max(1, (h * doc.aspect).roundToInt())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(out)
        val cut = src.cut.takeIf { e.cut }; val m = matrix(src, e, w.toFloat(), h.toFloat())
        // light and retouching work on the person alone, so the chosen background keeps its exact colour
        val person = if (cut != null) Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) else out
        val pc = if (cut != null) Canvas(person) else c.also { it.drawColor(Color.WHITE) }
        pc.drawBitmap(cut ?: src.photo, m, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { if (e.lit) colorFilter = ColorMatrixColorFilter(lightMatrix(e)) })
        ImageUtils.autoWhiteBalance(person, e.whiteBalance)
        ImageUtils.applySkinEffects(person, e.smooth, e.blemish, e.brighten)
        ImageUtils.applySharpen(person, e.sharpen)
        src.face?.contours?.let { if (e.makeup) { skinMakeup(person, m, it, e); makeup(pc, m, it, e) } }
        if (cut != null && e.attire > 0) hideOwnClothes(pc, person, src, e, w, h)
        if (cut != null) { c.drawColor(e.background); c.drawBitmap(person, 0f, 0f, null); person.recycle() }
        light?.invoke(measure(out, src, e))
        attire(e.attire)?.let { clothes(c, it, attires[e.attire], src, e, w, h) }
        if (e.caption) caption(c, e, doc, w, h)
        return out
    }

    private fun lightMatrix(e: Edit): ColorMatrix {
        val cm = ImageUtils.colorMatrix(1f + e.brightness * .5f, 1f + e.contrast * .5f, 1f + e.saturation)
        if (e.warmth != 0f) { val k = e.warmth * .14f; cm.postConcat(ColorMatrix(floatArrayOf(1 + k, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1 - k, 0f, 0f, 0f, 0f, 0f, 1f, 0f))) }
        return cm
    }

    private fun measure(b: Bitmap, src: Source, e: Edit): Light {
        val w = b.width; val h = b.height
        fun luma(p: Int) = ((p shr 16) and 0xFF) * .3f + ((p shr 8) and 0xFF) * .59f + (p and 0xFF) * .11f
        var left = 0f; var right = 0f; var nl = 0; var nr = 0
        src.face?.let { f ->
            val eyes = Fit.map(f.eyes, e, src.w, src.h, w.toFloat(), h.toFloat()); val chin = Fit.map(f.chin, e, src.w, src.h, w.toFloat(), h.toFloat())
            val d = abs(chin.y - eyes.y).coerceAtLeast(4f); val step = max(1, (d / 24).toInt())
            var y = eyes.y + d * .2f
            while (y < eyes.y + d * .62f) { var o = d * .14f
                while (o < d * .5f) {
                    val lx = (eyes.x - o).toInt(); val rx = (eyes.x + o).toInt(); val yy = y.toInt()
                    if (yy in 0 until h) { if (lx in 0 until w) { left += luma(b.getPixel(lx, yy)); nl++ }; if (rx in 0 until w) { right += luma(b.getPixel(rx, yy)); nr++ } }
                    o += step }
                y += step }
        }
        val l = if (nl > 0) left / nl else 128f; val r = if (nr > 0) right / nr else 128f
        // the two upper corners are background in any head-and-shoulders photo
        var n = 0; var sum = 0f; var sq = 0f; var cr = 0L; var cg = 0L; var cb = 0L; val sx = max(1, w / 60)
        for (y in 2 until (h * .32f).toInt() step sx) for (x in 2 until (w * .13f).toInt() step sx) for (xx in intArrayOf(x, w - 1 - x)) {
            val p = b.getPixel(xx, y); val v = luma(p); n++; sum += v; sq += v * v; cr += (p shr 16) and 0xFF; cg += (p shr 8) and 0xFF; cb += p and 0xFF
        }
        val k = max(1, n); val mean = sum / k
        return Light((l + r) / 2f, abs(l - r) / max(1f, max(l, r)), kotlin.math.sqrt(max(0f, sq / k - mean * mean)), Color.rgb((cr / k).toInt(), (cg / k).toInt(), (cb / k).toInt()))
    }

    /** The person's own collar or shoulders may be higher than the new clothes, so they are taken away beside the neck. */
    private fun hideOwnClothes(c: Canvas, person: Bitmap, src: Source, e: Edit, w: Int, h: Int) {
        val f = src.face ?: return; val fw = w.toFloat(); val fh = h.toFloat(); val face = f.width * Fit.cover(src.w, src.h, fw, fh) * e.scale
        val chin = Fit.map(f.chin, e, src.w, src.h, fw, fh); val eyes = Fit.map(f.eyes, e, src.w, src.h, fw, fh)
        val k = min(1f, 200f / w); val sw = max(1, (w * k).roundToInt()); val sh = max(1, (h * k).roundToInt())
        val small = Bitmap.createScaledBitmap(person, sw, sh, true); val px = IntArray(sw * sh); small.getPixels(px, 0, sw, 0, 0, sw, sh)
        if (small !== person) small.recycle()
        val away = OwnClothes.mask(px, sw, sh, (chin.x + eyes.x) / 2 * k, eyes.y * k, chin.y * k, face * k)
        val mask = Bitmap.createBitmap(IntArray(px.size) { (away[it] * 255).roundToInt() shl 24 }, sw, sh, Bitmap.Config.ARGB_8888)
        c.drawBitmap(mask, null, RectF(0f, 0f, fw, fh), Paint(Paint.FILTER_BITMAP_FLAG).apply { blendMode = BlendMode.DST_OUT }); mask.recycle()
    }

    /** Puts the collar at the person's neck and sizes it from the face, then applies the user's own adjustment. */
    private fun clothes(c: Canvas, pic: Bitmap, a: Attire, src: Source, e: Edit, w: Int, h: Int) {
        val f = src.face; val fw = w.toFloat(); val fh = h.toFloat()
        val width: Float; val x: Float; val y: Float
        if (f != null) {
            val s = Fit.cover(src.w, src.h, fw, fh) * e.scale; val face = f.width * s
            val chin = Fit.map(f.chin, e, src.w, src.h, fw, fh); val eyes = Fit.map(f.eyes, e, src.w, src.h, fw, fh)
            width = face * .84f / a.gap; x = (chin.x + eyes.x) / 2f; y = chin.y - face * .02f
        } else { width = fw * 1.05f; x = fw / 2f; y = fh * .6f }
        val ww = width * e.attireSize; val left = x + e.attireX * fw - ww * a.centre; val top = y + e.attireY * fh
        c.drawBitmap(pic, null, RectF(left, top, left + ww, top + ww * pic.height / pic.width), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    private fun caption(c: Canvas, e: Edit, doc: DocSpec, w: Int, h: Int) {
        val lines = e.lines.filter { it.on && it.text.isNotBlank() }; if (lines.isEmpty()) return
        val sh = h * e.captionMm / doc.h; val top = h - sh; val pad = sh * .1f; val lh = (sh - 2 * pad) / lines.size
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = e.captionInk; textAlign = Paint.Align.CENTER; typeface = typeface(e.captionFont, e.captionBold) }
        p.textSize = min(lh * .86f, sh * .5f) * e.captionSize
        var longest = lines.maxOf { p.measureText(it.text) }
        if (longest > w * .94f) { p.textSize *= w * .94f / longest; longest = lines.maxOf { p.measureText(it.text) } }
        val bw = if (e.captionFull) w.toFloat() else (longest + p.textSize).coerceAtMost(w.toFloat())
        val r = RectF((w - bw) / 2f, top, (w + bw) / 2f, h.toFloat())
        c.drawRect(r, Paint().apply { color = e.captionBack })
        if (e.captionBorder) { val t = max(1f, h * .3f / doc.h); r.inset(t / 2, t / 2); c.drawRect(r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = t; color = e.captionInk }) }
        lines.forEachIndexed { i, l -> c.drawText(l.text, w / 2f, top + pad + lh * (i + .5f) - (p.descent() + p.ascent()) / 2f, p) }
    }

    // ------------------------------------------------------------------ makeup
    private fun FloatArray.on(m: Matrix) = copyOf().also { if (it.isNotEmpty()) m.mapPoints(it) }
    private fun bounds(a: FloatArray): RectF { val r = RectF(a[0], a[1], a[0], a[1]); for (i in a.indices step 2) r.union(a[i], a[i + 1]); return r }
    private fun centre(a: FloatArray): PointF { var x = 0f; var y = 0f; for (i in a.indices step 2) { x += a[i]; y += a[i + 1] }; val n = max(1, a.size / 2); return PointF(x / n, y / n) }
    private fun FloatArray.nudged(o: PointF, n: Nudge, face: Float) = FloatArray(size) { i -> if (i % 2 == 0) o.x + (this[i] - o.x) * n.w + n.x * face else o.y + (this[i] - o.y) * n.h + n.y * face }
    private fun shape(a: FloatArray, back: FloatArray? = null) = Path().apply {
        if (a.size < 4) return@apply
        moveTo(a[0], a[1]); for (i in 2 until a.size step 2) lineTo(a[i], a[i + 1])
        back?.let { var j = it.size - 2; while (j >= 0) { lineTo(it[j], it[j + 1]); j -= 2 } }
        close()
    }
    private fun soft(r: Float) = BlurMaskFilter(max(.5f, r), BlurMaskFilter.Blur.NORMAL)

    private fun skinMakeup(b: Bitmap, m: Matrix, d: Contours, e: Edit) {
        if (e.foundation <= 0 && e.powder <= 0 || d.face.size < 6) return
        val f = d.face.on(m); val r = bounds(f); val cx = r.centerX(); val cy = r.centerY()
        // the detected outline stops at the brow line, so it is stretched up to the hairline
        val g = FloatArray(f.size) { i -> if (i % 2 == 0) cx + (f[i] - cx) * 1.08f else cy + (f[i] - cy) * (if (f[i] < cy) 1.3f else 1.03f) }
        val mask = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        Canvas(mask).drawPath(shape(g), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; maskFilter = soft(r.width() * .06f) })
        val px = IntArray(b.width * b.height); mask.getPixels(px, 0, b.width, 0, 0, b.width, b.height); mask.recycle()
        ImageUtils.applyFaceSkin(b, px, e.foundation, e.powder)
    }

    private fun makeup(c: Canvas, m: Matrix, d: Contours, e: Edit) {
        if (d.face.size < 6) return
        val face = bounds(d.face.on(m)).width().coerceAtLeast(1f); val blur = face * .012f
        val le = d.leftEye.on(m); val re = d.rightEye.on(m)
        if (e.blush > 0 && le.isNotEmpty() && re.isNotEmpty()) {
            val a = centre(le); val b = centre(re); val r = face * .17f; val strength = (e.blush / 100f * 150).toInt()
            for ((p, side) in listOf(a to -1f, b to 1f).let { if (a.x <= b.x) it else listOf(a to 1f, b to -1f) }) {
                c.save(); c.translate(p.x + side * face * .05f + e.blushAt.x * face, p.y + face * .32f + e.blushAt.y * face); c.scale(e.blushAt.w, e.blushAt.h)
                c.drawCircle(0f, 0f, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.SOFT_LIGHT; shader = RadialGradient(0f, 0f, r, tint(e.blushColor, strength), tint(e.blushColor, 0), Shader.TileMode.CLAMP) }); c.restore()
            }
        }
        if (e.brows > 0) for ((t, b) in listOf(d.leftBrowTop to d.leftBrowBottom, d.rightBrowTop to d.rightBrowBottom)) {
            val mt = t.on(m); val mb = b.on(m); if (mt.size < 4 || mb.size < 4) continue; val o = centre(mt + mb)
            c.drawPath(shape(mt.nudged(o, e.browsAt, face), mb.nudged(o, e.browsAt, face)), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint(Color.rgb(74, 52, 40), (e.brows / 100f * 150).toInt()); blendMode = BlendMode.MULTIPLY; maskFilter = soft(blur) })
        }
        if (e.lips > 0) {
            val parts = listOf(d.upperLipTop, d.upperLipBottom, d.lowerLipTop, d.lowerLipBottom).map { it.on(m) }
            if (parts.all { it.size >= 4 }) {
                val o = centre(parts[0] + parts[1] + parts[2] + parts[3]); val n = parts.map { it.nudged(o, e.lipsAt, face) }
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint(e.lipColor, (e.lips / 100f * 170).toInt()); blendMode = BlendMode.MULTIPLY; maskFilter = soft(blur * .7f) }
                c.drawPath(shape(n[0], n[1]), p); c.drawPath(shape(n[2], n[3]), p)
            }
        }
        if (e.liner > 0 || e.lashes > 0) for (eye0 in listOf(le, re)) {
            if (eye0.size < 12) continue; val eye = eye0.nudged(centre(eye0), e.eyesAt, face)
            if (e.liner > 0) { if (e.linerTop) liner(c, eye, face, true, e.liner); if (e.linerBottom) liner(c, eye, face, false, e.liner) }
            if (e.lashes > 0) lashes(c, eye, face, e.lashes, centre(d.face.on(m)).x)
        }
    }
    private fun tint(color: Int, a: Int) = (a.coerceIn(0, 255) shl 24) or (color and 0xFFFFFF)
    /** The upper or lower lid, left to right. */
    private fun lid(eye: FloatArray, upper: Boolean): List<PointF> { val cy = centre(eye).y; return (eye.indices step 2).map { PointF(eye[it], eye[it + 1]) }.filter { (it.y <= cy) == upper }.sortedBy { it.x } }
    private fun liner(c: Canvas, eye: FloatArray, face: Float, upper: Boolean, amount: Float) {
        val p = lid(eye, upper); if (p.size < 2) return
        c.drawPath(Path().apply { moveTo(p[0].x, p[0].y); for (q in p.drop(1)) lineTo(q.x, q.y) }, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((amount / 100f * 235).toInt().coerceIn(0, 255), 18, 14, 12); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            strokeWidth = face * if (upper) .012f else .008f; maskFilter = soft(face * .004f) })
    }
    private fun lashes(c: Canvas, eye: FloatArray, face: Float, amount: Float, middle: Float) {
        val top = lid(eye, true); if (top.size < 2) return
        val x0 = top.first().x; val x1 = top.last().x; val width = (x1 - x0).coerceAtLeast(1f); val outer = if ((x0 + x1) / 2 < middle) -1f else 1f
        val n = (width / (face * .014f)).toInt().coerceIn(8, 26)
        for (i in 0 until n) {
            val u = (i + .5f) / n; val x = x0 + u * width; val k = top.indexOfLast { it.x <= x }.coerceIn(0, top.size - 2)
            val a = top[k]; val b = top[k + 1]; val y = a.y + (b.y - a.y) * ((x - a.x) / (b.x - a.x).coerceAtLeast(.01f)).coerceIn(0f, 1f)
            val out = if (outer > 0) u else 1 - u; val len = face * (.014f + .026f * out)
            c.drawPath(Path().apply { moveTo(x, y); quadTo(x + outer * len * .15f, y - len * .7f, x + outer * len * (.25f + .5f * out), y - len) }, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((amount / 100f * 200).toInt().coerceIn(0, 255), 12, 9, 9); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = max(.7f, face * .0032f) })
        }
    }
}
