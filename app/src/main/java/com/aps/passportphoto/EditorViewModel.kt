package com.aps.passportphoto

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.aps.passportphoto.core.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class Screen { HOME, EDIT, SAVE, TOUCH, SIGN }
/** A line shown for a moment at the bottom, with a way to open the file it is about. */
class Note(val text: String, val file: Saved? = null)
data class SheetOptions(val paper: Paper = Paper.all[0], val copies: Int = 0, val gap: Float = 2f, val margin: Float = 3f, val cutLines: Boolean = true)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class EditorViewModel(app: Application, private val kept: SavedStateHandle) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("studio", Context.MODE_PRIVATE)
    private val renderer = Renderer(app)
    private val history = History()
    private val vault = Vault(app)
    /** One at a time and in order, so an old photo can't be written after it was thrown away. */
    private val disk = Dispatchers.IO.limitedParallelism(1)

    private var shown by mutableStateOf(Screen.HOME)
    var screen: Screen get() = shown; set(v) { shown = v; kept["screen"] = v.name }
    /** True when the work came back after Android had closed the app: there is nothing to undo, yet something to lose. */
    private var returned by mutableStateOf(false)
    val unsaved get() = canUndo || returned
    var doc by mutableStateOf(Docs.byId(prefs.getString("doc", null))); private set
    var source by mutableStateOf<Source?>(null); private set
    var edit by mutableStateOf(fresh()); private set
    var preview by mutableStateOf<Bitmap?>(null); private set
    var checks by mutableStateOf<List<Check>>(emptyList()); private set
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    var busy by mutableStateOf<String?>(null); private set
    var progress by mutableStateOf<Float?>(null); private set
    var message by mutableStateOf<Note?>(null)
    fun say(text: String, file: Saved? = null) { message = Note(text, file) }
    var touch by mutableStateOf<TouchUp?>(null); private set
    /** 0 follows the phone, 1 light, 2 dark. */
    var theme by mutableStateOf(prefs.getInt("theme", 0)); private set
    var sheet by mutableStateOf(SheetOptions(paper = Paper.all.getOrElse(prefs.getInt("paper", 0)) { Paper.all[0] })); private set

    private val dirty = Channel<Boolean>(Channel.CONFLATED)
    private var work: Job? = null; private var edgeJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) { Exporter.tidy(app, 60 * 60 * 1000L) }
        val was = kept.get<String>("screen")?.let { n -> Screen.entries.find { it.name == n } }
        val e = runCatching { kept.get<Edit>("edit") }.getOrNull()
        if (e != null && was != null && was != Screen.HOME) resume(e, if (was == Screen.SAVE || was == Screen.SIGN) Screen.SAVE else Screen.EDIT)
        else { screen = Screen.HOME; kept.remove<Edit>("edit"); store { vault.clear() } }
        // draws the newest state only: a quick small picture while something moves, a sharp one when it rests
        viewModelScope.launch {
            for (x in dirty) {
                draw(560); delay(90)
                if (dirty.isEmpty) draw(1200)
            }
        }
    }
    private fun store(f: () -> Unit) = viewModelScope.launch(disk) { f() }

    /** Picks the work up where it was before Android closed the app. */
    private fun resume(e: Edit, at: Screen) {
        work = viewModelScope.launch {
            try {
                busy = "Opening your photo again"
                val (b, raw) = withContext(disk) { vault.load("photo") to vault.load("cut") }
                if (b == null) { kept.remove<Edit>("edit"); store { vault.clear() }; return@launch }
                var face = try { Analyzer.face(b) } catch (x: CancellationException) { throw x } catch (x: Exception) { null }
                val clean = raw?.let { withContext(Dispatchers.Default) { ImageUtils.estimateForeground(it, e.edge) } }
                if (raw != null) face = face?.let { withContext(Dispatchers.Default) { Analyzer.crown(it, raw) } }
                source = Source(b, face, raw, clean); edit = if (raw == null) e.copy(cut = false) else e; returned = true
                // a signature photo may have arrived from the camera in the meantime
                if (shown == Screen.SIGN) from = at else screen = at
                redraw()
            } catch (x: CancellationException) { throw x } catch (x: Throwable) { store { vault.clear() } } finally { busy = null }
        }
    }
    private suspend fun draw(h: Int) {
        val s = source ?: return; val e = edit; val d = doc; var light: Light? = null
        val b = try { withContext(Dispatchers.Default) { renderer.photo(s, e, d, h) { light = it } } } catch (x: OutOfMemoryError) { return }
        if (source !== s) return
        preview = b; checks = Checks.run(s.face, d, e, light, s.w, s.h)
    }
    private fun fresh() = Edit(background = doc.background, lines = listOf(CaptionLine(true, ""), CaptionLine(false, ""), CaptionLine(false, "")))
    private fun redraw() { kept["edit"] = edit; canUndo = history.canUndo; canRedo = history.canRedo; dirty.trySend(true) }

    fun pickTheme(t: Int) { theme = t; prefs.edit().putInt("theme", t).apply() }

    /** Every change goes through here. Changes with the same [key] in a row, such as one slider drag, undo together. */
    fun change(key: String?, f: (Edit) -> Edit) { val e = f(edit); if (e == edit) return; history.record(edit, key); edit = e; redraw() }
    fun endRun() = history.endRun()
    fun undo() { edit = history.undo(edit); redraw() }
    fun redo() { edit = history.redo(edit); redraw() }

    fun pickDoc(d: DocSpec) {
        val s = source; val old = doc; doc = d; prefs.edit().putString("doc", d.id).apply()
        if (s == null) { edit = fresh(); return }
        change(null) { e -> val b = e.copy(background = if (e.background == old.background) d.background else e.background)
            s.face?.let { Fit.toDocument(it, d, b, s.w, s.h) } ?: Fit.reframe(b, old, d, s.w, s.h) }
        redraw()
    }

    fun load(uri: Uri, camera: Boolean = false) {
        work?.cancel(); edgeJob?.cancel()
        work = viewModelScope.launch {
            val app = getApplication<Application>()
            try {
                busy = "Opening photo"; progress = null
                val b = withContext(Dispatchers.IO) { ImageUtils.decodeBitmap(app, uri, 2600) }
                if (camera) withContext(Dispatchers.IO) { Exporter.tidy(app) }
                busy = "Finding the face"
                val face = try { Analyzer.face(b) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                history.clear(); returned = false; preview = null; source = Source(b, face); store { vault.clear(); vault.save("photo", b) }
                edit = fresh().let { e -> face?.let { Fit.toDocument(it, doc, e, b.width, b.height) } ?: e }
                screen = Screen.EDIT; redraw()
                if (face == null) { say("No face found. You can still place the photo by hand."); return@launch }
                // a background that is already plain is left as it was taken
                var light: Light? = null
                withContext(Dispatchers.Default) { renderer.photo(source!!, edit, doc, 560) { light = it } }
                val plain = Checks.run(face, doc, edit, light, b.width, b.height).none { it.fix == Fix.BACKGROUND || it.title == "Empty corner" }
                if (!plain || MattingModel.isModelCached(app)) separate(use = !plain)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { say("This photo couldn't be opened. Try another one.")
            } finally { busy = null; progress = null }
        }
    }

    /** Cuts the person out. [use] says whether the plain background is switched on. */
    private suspend fun separate(use: Boolean, undoable: Boolean = false) {
        val s = source ?: return; val app = getApplication<Application>()
        // nobody has to wait for this when the background is already plain: it only prepares the option and the true head height
        busy = if (!use) null else if (MattingModel.isModelCached(app)) "Separating the background" else "Getting the background tool (26 MB, one time)"
        val (cut, best) = try { Analyzer.cutout(app, s.photo, s.face) { if (use) progress = it.takeIf { p -> p < 1f }; if (use && it >= 1f) busy = "Separating the background" } } catch (e: CancellationException) { throw e } catch (e: Exception) { null to false }
        progress = null
        if (cut == null) { if (use) say("The background couldn't be removed. Connect to the internet once and try again."); return }
        val strength = edit.edge
        val clean = withContext(Dispatchers.Default) { ImageUtils.estimateForeground(cut, strength) }
        val face = s.face?.let { withContext(Dispatchers.Default) { Analyzer.crown(it, cut) } }
        // the head is fitted again only if the user has not moved it meanwhile
        val was = s.face?.let { Fit.toDocument(it, doc, edit, s.w, s.h) }; val untouched = was != null && was.scale == edit.scale && was.offX == edit.offX && was.offY == edit.offY && was.rot == edit.rot
        if (undoable) history.record(edit, null)
        source = s.with(face = face, cutRaw = cut, cut = clean); store { vault.save("cut", cut) }
        edit = edit.copy(cut = edit.cut || use).let { if (untouched && face != null) Fit.toDocument(face, doc, it, s.w, s.h) else it }
        if (use && !best) say("Used the basic method. Hair edges will be cleaner once the phone has been online.")
        redraw()
    }

    fun setCut(on: Boolean) {
        val s = source ?: return
        if (on && s.cut == null) { work?.cancel(); work = viewModelScope.launch { try { separate(true, undoable = true) } finally { busy = null; progress = null } }; return }
        change(null) { it.copy(cut = on) }
    }
    fun setEdge(v: Float) {
        change("edge") { it.copy(edge = v) }
        edgeJob?.cancel(); edgeJob = viewModelScope.launch {
            delay(120); val raw = source?.cutRaw ?: return@launch
            val c = withContext(Dispatchers.Default) { ImageUtils.estimateForeground(raw, v) }
            source?.takeIf { it.cutRaw === raw }?.let { source = it.with(cut = c); redraw() }
        }
    }
    fun fit() { val s = source ?: return; val f = s.face; if (f == null) change(null) { it.copy(scale = 1f, offX = 0f, offY = 0f, rot = 0f) } else change(null) { Fit.toDocument(f, doc, it, s.w, s.h) } }
    /** The strip hides the bottom of the photo, so the head is placed again in the same step. */
    fun setCaption(on: Boolean) { val s = source ?: return; change(null) { e -> e.copy(caption = on).let { n -> s.face?.let { Fit.toDocument(it, doc, n, s.w, s.h) } ?: n } } }
    fun removeEdits() = change(null) { fresh().copy(scale = it.scale, offX = it.offX, offY = it.offY, rot = it.rot, cut = it.cut, background = it.background, edge = it.edge,
        brightness = it.brightness, contrast = it.contrast, warmth = it.warmth, saturation = it.saturation, whiteBalance = it.whiteBalance, sharpen = it.sharpen, lines = it.lines) }

    fun openTouch() {
        val s = source ?: return; val cut = s.cutRaw ?: return
        viewModelScope.launch { busy = "Opening the brush"; touch = withContext(Dispatchers.Default) { TouchUp(s.photo, cut) }; busy = null; screen = Screen.TOUCH }
    }
    fun closeTouch(keep: Boolean) {
        val t = touch ?: return; val s = source ?: return; screen = Screen.EDIT; touch = null
        if (keep) viewModelScope.launch {
            busy = "Applying"
            val v = edit.edge
            val (raw, clean) = withContext(Dispatchers.Default) { val r = t.finish(s.photo); r to ImageUtils.estimateForeground(r, v) }
            source = s.with(cutRaw = raw, cut = clean); returned = true; store { vault.save("cut", raw) }; busy = null; redraw()
        }
    }

    fun home() { work?.cancel(); kept.remove<Edit>("edit"); store { vault.clear() }; returned = false; source = null; preview = null; checks = emptyList(); history.clear(); edit = fresh(); screen = Screen.HOME; busy = null; canUndo = false; canRedo = false }

    // ------------------------------------------------------------------ saving
    fun updateSheet(o: SheetOptions) { sheet = o; prefs.edit().putInt("paper", Paper.all.indexOf(o.paper)).apply() }
    fun plan() = Sheets.plan(sheet.paper, doc.w, doc.h, sheet.margin, sheet.gap, sheet.copies)
    /** Print quality: 600 dots per inch, which is what photo printers use. */
    private fun printPhoto() = renderer.photo(source!!, edit, doc, (doc.h / 25.4f * 600).roundToInt())

    suspend fun single(): Output = withContext(Dispatchers.Default) { Output(Exporter.name(doc, "photo", "jpg"), "image/jpeg", Jpeg.withDpi(Exporter.jpeg(printPhoto(), 96), 600)) }
    suspend fun sheetJpg(s: Sheet): Output = withContext(Dispatchers.Default) { Output(Exporter.name(doc, "sheet", "jpg"), "image/jpeg", Jpeg.withDpi(Exporter.jpeg(Exporter.sheetBitmap(s, printPhoto(), doc, 300, sheet.cutLines), 95), 300)) }
    suspend fun sheetPdf(s: Sheet): Output = withContext(Dispatchers.Default) { Output(Exporter.name(doc, "sheet", "pdf"), "application/pdf", Exporter.sheetPdf(s, printPhoto(), doc, sheet.cutLines)) }
    /** The photo at an online form's exact shape. A square form keeps the head whole by widening the frame. */
    private fun shaped(o: OnlineSpec): Bitmap {
        val s = source!!; val d = doc.shaped(o); val e = Fit.reframe(edit, doc, d, s.w, s.h)
        val big = renderer.photo(s, e, d, (o.h * 2).coerceIn(o.h, 2400).coerceAtLeast(o.h)); return Bitmap.createScaledBitmap(big, o.w, o.h, true)
    }
    /** True when the photo is too narrow for the form's shape, so white would show beside it. */
    fun gaps(o: OnlineSpec): Boolean { val s = source ?: return false; val d = doc.shaped(o); return o.valid && !edit.cut && Fit.leavesGap(Fit.reframe(edit, doc, d, s.w, s.h), s.w, s.h, d) }
    /** A file for an online form: exact pixels, and as good as the size limits allow. */
    suspend fun online(o: OnlineSpec): Pair<Output, Jpeg.Result> = withContext(Dispatchers.Default) { form(shaped(o), o, Exporter.name(doc, "online", "jpg")) }
    private fun form(b: Bitmap, o: OnlineSpec, name: String): Pair<Output, Jpeg.Result> {
        val r = Jpeg.within(o.maxKb, o.minKb) { Jpeg.withDpi(Exporter.jpeg(b, it), 300) }; return Output(name, "image/jpeg", r.bytes) to r
    }

    // ------------------------------------------------------------------ signature
    /** The photo the signature is on, small enough to work on quickly. */
    private var paper: Bitmap? = null
    private var signJob: Job? = null; private var from = Screen.HOME
    var signed by mutableStateOf<Lifted?>(null); private set
    var ink by mutableStateOf(0); private set
    var inkStrength by mutableStateOf(.5f); private set

    fun openSign() { from = if (shown == Screen.SAVE) Screen.SAVE else Screen.HOME; screen = Screen.SIGN }
    fun closeSign() { signJob?.cancel(); busy = null; paper = null; signed = null; ink = 0; inkStrength = .5f; screen = from }
    fun pickInk(i: Int) { ink = i }
    fun loadSign(uri: Uri, camera: Boolean = false) {
        if (shown != Screen.SIGN) openSign()
        signJob?.cancel(); signJob = viewModelScope.launch {
            val app = getApplication<Application>()
            try {
                busy = "Reading the signature"
                val b = withContext(Dispatchers.IO) { ImageUtils.decodeBitmap(app, uri, 1600).also { if (camera) Exporter.tidy(app) } }
                paper = b; signed = lift(b)
                if (signed == null) say("No signature found. Sign on plain paper with a dark pen, and keep the edges of the paper out of the photo.")
            } catch (e: CancellationException) { throw e } catch (e: Exception) { say("This photo couldn't be opened. Try another one.") } finally { busy = null }
        }
    }
    private suspend fun lift(b: Bitmap) = withContext(Dispatchers.Default) { val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); Signature.lift(px, b.width, b.height, inkStrength) }
    fun keepFaint(v: Float) { inkStrength = v; val b = paper ?: return; signJob?.cancel(); signJob = viewModelScope.launch { delay(120); signed = lift(b) } }

    suspend fun signature(o: OnlineSpec): Pair<Output, Jpeg.Result> = withContext(Dispatchers.Default) {
        val l = signed!!; val p = paper!!; val own = IntArray(l.w * l.h); p.getPixels(own, 0, l.w, l.left, l.top, l.w, l.h)
        val colour = when (ink) { 1 -> rgb(12, 12, 16); 2 -> rgb(18, 46, 140); else -> 0 }
        val pic = Bitmap.createBitmap(IntArray(own.size) { ((l.ink[it] * 255).roundToInt() shl 24) or ((if (colour == 0) own[it] else colour) and 0xFFFFFF) }, l.w, l.h, Bitmap.Config.ARGB_8888)
        // drawn large first and then made smaller in halves, so thin strokes stay whole
        var k = 1; while (o.w * k < l.w && k < 8 && o.w * k * 2 <= 4000 && o.h * k * 2 <= 4000) k *= 2
        val w = o.w * k; val h = o.h * k; var b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); c.drawColor(WHITE)
        val s = minOf(w * .92f / l.w, h * .86f / l.h); val dw = l.w * s; val dh = l.h * s
        c.drawBitmap(pic, null, android.graphics.RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        while (k > 1) { k /= 2; b = Bitmap.createScaledBitmap(b, o.w * k, o.h * k, true) }
        form(b, o, Exporter.name("Signature", "jpg"))
    }
    fun run(label: String, block: suspend () -> Unit) = viewModelScope.launch {
        busy = label
        try { block() } catch (e: CancellationException) { throw e } catch (e: Throwable) { say("That didn't work. Check that the phone has free space and try again.") } finally { busy = null }
    }
}
