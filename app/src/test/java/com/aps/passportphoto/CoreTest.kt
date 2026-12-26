package com.aps.passportphoto

import com.aps.passportphoto.core.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class CoreTest {
    /** A face whose head is [head] pixels tall, leaning by [lean] degrees. */
    private fun face(cx: Float = 700f, cy: Float = 600f, head: Float = 400f, lean: Double = 0.0): Face {
        val r = Math.toRadians(lean); fun p(x: Float, y: Float) = Pt((cx + x * cos(r) - y * sin(r)).toFloat(), (cy + x * sin(r) + y * cos(r)).toFloat())
        return Face(emptyList(), p(-70f, 0f), p(70f, 0f), p(0f, head * .5f), p(0f, -head * .5f), 300f)
    }

    @Test fun `every document has a head that fits its photo`() = Docs.all.forEach { d ->
        assertTrue(d.id, d.headMin < d.headMax); assertTrue(d.id, d.crown * d.h + d.headMax < d.h)
    }
    @Test fun `ids are unique and an unknown id falls back`() { assertEquals(Docs.all.size, Docs.all.map { it.id }.toSet().size); assertEquals(Docs.all[0], Docs.byId("nope")) }
    @Test fun `search takes words in any order and x or times`() {
        assertEquals("in-pan", Docs.search("pan india").single().id); assertTrue(Docs.search("35x45").any { it.id == "uk" }); assertTrue(Docs.search("zzz").isEmpty()); assertEquals("cn", Docs.search("china").single().id)
    }

    @Test fun `fitting centres, levels and sizes the head for every document, also when it leans`() {
        for (d in Docs.all) for (lean in listOf(-18.0, 0.0, 12.0)) {
            val f = face(lean = lean); val e = Fit.toDocument(f, d, Edit(), 1500, 2000)
            assertEquals(d.id, d.headIdeal, Fit.headMm(f, d, e, 1500, 2000), .1f)
            val crown = Fit.map(f.crown, e, 1500, 2000, d.w, d.h); val chin = Fit.map(f.chin, e, 1500, 2000, d.w, d.h)
            assertEquals(d.id, d.w / 2, crown.x, .1f); assertEquals(d.id, d.w / 2, chin.x, .1f); assertEquals(d.id, d.crown * d.h, crown.y, .1f)
        }
    }
    @Test fun `a name strip never covers the chin`() {
        val d = Docs.byId("in-passport"); val e = Fit.toDocument(face(), d, Edit(caption = true, captionMm = 12f), 1500, 2000)
        assertTrue(Fit.map(face().chin, e, 1500, 2000, d.w, d.h).y < d.h - 12f)
    }
    @Test fun `changing the frame shape keeps head size and centre`() {
        val a = Docs.byId("in-pan"); val b = a.copy(w = a.h); val f = face(); val e = Fit.toDocument(f, a, Edit(), 1500, 2000); val g = Fit.reframe(e, a, b, 1500, 2000)
        assertEquals(Fit.headMm(f, a, e, 1500, 2000), Fit.headMm(f, b, g, 1500, 2000), .05f)
        assertEquals(b.w / 2, Fit.map(f.chin, g, 1500, 2000, b.w, b.h).x, .05f); assertEquals(Fit.map(f.chin, e, 1500, 2000, a.w, a.h).y, Fit.map(f.chin, g, 1500, 2000, b.w, b.h).y, .05f)
    }
    @Test fun `pinching keeps the point under the fingers still`() {
        val e = Edit(scale = 1.4f, offX = .1f, offY = -.05f, rot = 4f); val w = 350f; val h = 450f; val img = Pt(610f, 820f)
        val at = Fit.map(img, e, 1500, 2000, w, h); val g = Fit.gesture(e, at.x, at.y, 0f, 0f, 1.7f, 9f, w, h); val now = Fit.map(img, g, 1500, 2000, w, h)
        assertEquals(at.x, now.x, .1f); assertEquals(at.y, now.y, .1f)
    }
    @Test fun `gaps are found only when the photo leaves the frame`() {
        val d = Docs.byId("uk"); assertFalse(Fit.leavesGap(Edit(), 1500, 2000, d)); assertTrue(Fit.leavesGap(Edit(scale = .8f), 1500, 2000, d)); assertTrue(Fit.leavesGap(Edit(rot = 10f), 1500, 2000, d)); assertFalse(Fit.leavesGap(Edit(rot = 5f, scale = 1.4f), 1500, 2000, d))
    }

    @Test fun `a 4x6 sheet turns sideways to hold eight passport photos`() {
        val s = Sheets.plan(Paper.all[0], 35f, 45f, 2f, 1f)!!; assertEquals(8, s.capacity); assertTrue(s.w > s.h)
    }
    @Test fun `photos never overlap or leave the page`() {
        for (p in Paper.all) for (d in Docs.all) { val s = Sheets.plan(p, d.w, d.h, 4f, 2f) ?: continue
            s.cells.forEach { assertTrue(it.x >= 3.9f && it.y >= 3.9f && it.x + d.w <= s.w - 3.9f && it.y + d.h <= s.h - 3.9f) }
            for (i in s.cells.indices) for (j in 0 until i) { val a = s.cells[i]; val b = s.cells[j]; assertTrue(kotlin.math.abs(a.x - b.x) >= d.w || kotlin.math.abs(a.y - b.y) >= d.h) } }
    }
    @Test fun `no sheet when the photo is larger than the paper, and copies are limited`() {
        assertNull(Sheets.plan(Paper("tiny", 30f, 30f), 35f, 45f, 0f, 0f)); assertEquals(3, Sheets.plan(Paper.all[1], 35f, 45f, 4f, 2f, 3)!!.cells.size)
        val s = Sheets.plan(Paper.all[0], 35f, 45f, 4f, 2f, 999)!!; assertEquals(s.capacity, s.cells.size)
    }

    @Test fun `print size is written into a jpeg with or without a header`() {
        val bare = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + ByteArray(30) { 7 }
        val a = Jpeg.withDpi(bare, 600); assertEquals(bare.size + 18, a.size); assertEquals(1, a[13].toInt()); assertEquals(600, ((a[14].toInt() and 255) shl 8) or (a[15].toInt() and 255))
        val b = Jpeg.withDpi(a, 300); assertEquals(a.size, b.size); assertEquals(300, ((b[16].toInt() and 255) shl 8) or (b[17].toInt() and 255)); assertEquals(a.drop(18), b.drop(18))
        val junk = ByteArray(40); assertSame(junk, Jpeg.withDpi(junk, 300))
    }
    @Test fun `file size stays under the limit with the best quality that fits`() {
        val make = { q: Int -> ByteArray(q * 1000) }
        assertEquals(50, Jpeg.within(50, 0, make).quality); assertEquals(96, Jpeg.within(0, 0, make).quality); assertFalse(Jpeg.within(10, 0, make).fits); assertTrue(Jpeg.within(100, 97, make).fits)
    }

    @Test fun `one slider drag undoes in one step`() {
        val h = History(); var e = Edit(); fun set(k: String?, n: Edit) { h.record(e, k); e = n }
        set("b", e.copy(brightness = .1f)); set("b", e.copy(brightness = .2f)); h.endRun(); set("b", e.copy(brightness = .5f)); set(null, e.copy(cut = true))
        e = h.undo(e); assertFalse(e.cut); e = h.undo(e); assertEquals(.2f, e.brightness); e = h.undo(e); assertEquals(Edit(), e); assertFalse(h.canUndo)
        e = h.redo(e); assertEquals(.2f, e.brightness)
    }

    private val calm = Light(150f, .05f, 3f, -1)
    @Test fun `a well fitted neutral photo passes every check`() {
        val d = Docs.byId("in-passport"); val f = face(head = 900f, cy = 900f).copy(eyesOpen = .95f, smile = .1f); val e = Fit.toDocument(f, d, Edit(cut = true), 1500, 2000)
        assertEquals(emptyList<Check>(), Checks.run(f, d, e, calm, 1500, 2000).filter { it.mark != Mark.GOOD })
    }
    @Test fun `problems are found and the worst come first`() {
        val d = Docs.byId("in-passport"); val f = face(head = 900f, cy = 900f).copy(others = listOf(Pt(500f, 900f)), eyesOpen = .1f, smile = .9f, yaw = 30f)
        val r = Checks.run(f, d, Edit(scale = .6f, attire = 1, smooth = 40f), Light(40f, .5f, 60f, 0), 1500, 2000)
        assertEquals(Mark.BAD, r.first().mark); assertEquals(r.map { it.mark.ordinal }, r.map { it.mark.ordinal }.sortedDescending())
        for (t in listOf("More than one face", "Eyes look closed", "Smiling", "Not facing the camera", "Background isn't plain", "Empty corner")) assertTrue(t, r.any { it.title == t })
        assertTrue(r.any { it.title.contains("clothes") && it.title.contains("skin smoothing") }); assertEquals("No face found", Checks.run(null, d, Edit(), null, 10, 10).single().title)
    }
    @Test fun `a face outside the finished photo is not counted`() { val d = Docs.byId("in-passport"); val f = face().copy(others = listOf(Pt(700f, 1900f))); assertTrue(Checks.run(f, d, Fit.toDocument(f, d, Edit(), 1500, 2000), calm, 1500, 2000).none { it.title == "More than one face" }) }
    @Test fun `edits are not questioned for a job form`() { val f = face(); assertTrue(Checks.run(f, Docs.byId("in-form"), Edit(attire = 1), calm, 1500, 2000).none { it.title.startsWith("Edited") }) }

    @Test fun `a high collar is taken away but hair and skin stay`() {
        val w = 100; val h = 130; val face = 50f; val skin = 0xFFC99A7C.toInt(); val hair = 0xFF2A211D.toInt(); val blue = 0xFF1F6FA8.toInt()
        // face in the middle, long hair on the right, a blue collar up to the mouth on the left and blue shoulders
        val px = IntArray(w * h) { i -> val x = i % w; val y = i / w
            when { y < 25 -> hair; x in 25..75 && y < 100 -> skin; x > 75 && y < 104 -> hair; x < 25 && y in 80..99 || y >= 100 -> blue; else -> 0 } }
        val m = com.aps.passportphoto.core.OwnClothes.mask(px, w, h, 50f, 45f, 95f, face)
        fun at(x: Int, y: Int) = m[y * w + x]
        assertTrue("collar above the chin", at(8, 90) > .9f)
        assertTrue("shoulder", at(8, 120) > .9f && at(92, 120) > .9f)
        assertTrue("hair beside the jaw", at(85, 85) < .1f)
        assertTrue("cheek and chin", at(50, 80) == 0f && at(35, 85) < .1f)
        // a dark jacket under a dark beard or long hair must never eat into the face
        val dark = com.aps.passportphoto.core.OwnClothes.mask(IntArray(px.size) { if (px[it] == blue) 0xFF25201F.toInt() else px[it] }, w, h, 50f, 45f, 95f, face)
        for (y in 0..90) for (x in 0 until w) assertTrue("kept at $x,$y", dark[y * w + x] < .1f)
    }
}
