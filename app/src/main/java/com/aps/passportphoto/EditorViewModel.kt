package com.aps.passportphoto

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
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

enum class Screen { HOME, EDIT, SAVE, TOUCH }
data class SheetOptions(val paper: Paper = Paper.all[0], val copies: Int = 0, val gap: Float = 2f, val margin: Float = 3f, val cutLines: Boolean = true)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class EditorViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("studio", Context.MODE_PRIVATE)
    private val renderer = Renderer(app)
    private val history = History()

    var screen by mutableStateOf(Screen.HOME)
    var doc by mutableStateOf(Docs.byId(prefs.getString("doc", null))); private set
    var source by mutableStateOf<Source?>(null); private set
    var edit by mutableStateOf(fresh()); private set
    var preview by mutableStateOf<Bitmap?>(null); private set
    var checks by mutableStateOf<List<Check>>(emptyList()); private set
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    var busy by mutableStateOf<String?>(null); private set
    var progress by mutableStateOf<Float?>(null); private set
    var message by mutableStateOf<String?>(null)
    var touch by mutableStateOf<TouchUp?>(null); private set
    /** 0 follows the phone, 1 light, 2 dark. */
    var theme by mutableStateOf(prefs.getInt("theme", 0)); private set
    var sheet by mutableStateOf(SheetOptions(paper = Paper.all.getOrElse(prefs.getInt("paper", 0)) { Paper.all[0] })); private set

    private val dirty = Channel<Boolean>(Channel.CONFLATED)
    private var work: Job? = null; private var edgeJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) { Exporter.tidy(app, 60 * 60 * 1000L) }
        // draws the newest state only: a quick small picture while something moves, a sharp one when it rests
        viewModelScope.launch {
            for (x in dirty) {
                draw(560); delay(90)
                if (dirty.isEmpty) draw(1200)
            }
        }
    }
    private suspend fun draw(h: Int) {
        val s = source ?: return; val e = edit; val d = doc; var light: Light? = null
        val b = try { withContext(Dispatchers.Default) { renderer.photo(s, e, d, h) { light = it } } } catch (x: OutOfMemoryError) { return }
        if (source !== s) return
        preview = b; checks = Checks.run(s.face, d, e, light, s.w, s.h)
    }
    private fun fresh() = Edit(background = doc.background, lines = listOf(CaptionLine(true, ""), CaptionLine(false, ""), CaptionLine(false, "")))
    private fun redraw() { canUndo = history.canUndo; canRedo = history.canRedo; dirty.trySend(true) }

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
                history.clear(); preview = null; source = Source(b, face)
                edit = fresh().let { e -> face?.let { Fit.toDocument(it, doc, e, b.width, b.height) } ?: e }
                screen = Screen.EDIT; redraw()
                if (face == null) { message = "No face found. You can still place the photo by hand."; return@launch }
                // a background that is already plain is left as it was taken
                var light: Light? = null
                withContext(Dispatchers.Default) { renderer.photo(source!!, edit, doc, 560) { light = it } }
                val plain = Checks.run(face, doc, edit, light, b.width, b.height).none { it.fix == Fix.BACKGROUND || it.title == "Empty corner" }
                if (!plain || MattingModel.isModelCached(app)) separate(use = !plain)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { message = "This photo couldn't be opened. Try another one."
            } finally { busy = null; progress = null }
        }
    }

    /** Cuts the person out. [use] says whether the plain background is switched on. */
    private suspend fun separate(use: Boolean) {
        val s = source ?: return; val app = getApplication<Application>()
        // nobody has to wait for this when the background is already plain: it only prepares the option and the true head height
        busy = if (!use) null else if (MattingModel.isModelCached(app)) "Separating the background" else "Getting the background tool (26 MB, one time)"
        val (cut, best) = try { Analyzer.cutout(app, s.photo, s.face) { if (use) progress = it.takeIf { p -> p < 1f }; if (use && it >= 1f) busy = "Separating the background" } } catch (e: CancellationException) { throw e } catch (e: Exception) { null to false }
        progress = null
        if (cut == null) { if (use) message = "The background couldn't be removed. Connect to the internet once and try again."; return }
        val strength = edit.edge
        val clean = withContext(Dispatchers.Default) { ImageUtils.estimateForeground(cut, strength) }
        val face = s.face?.let { withContext(Dispatchers.Default) { Analyzer.crown(it, cut) } }
        // the head is fitted again only if the user has not moved it meanwhile
        val was = s.face?.let { Fit.toDocument(it, doc, edit, s.w, s.h) }; val untouched = was != null && was.scale == edit.scale && was.offX == edit.offX && was.offY == edit.offY && was.rot == edit.rot
        source = s.with(face = face, cutRaw = cut, cut = clean)
        edit = edit.copy(cut = edit.cut || use).let { if (untouched && face != null) Fit.toDocument(face, doc, it, s.w, s.h) else it }
        if (use && !best) message = "Used the basic method. Hair edges will be cleaner once the phone has been online."
        redraw()
    }

    fun setCut(on: Boolean) {
        val s = source ?: return
        if (on && s.cut == null) { work?.cancel(); work = viewModelScope.launch { try { history.record(edit, null); separate(true) } finally { busy = null; progress = null } }; return }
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
            source = s.with(cutRaw = raw, cut = clean); busy = null; redraw()
        }
    }

    fun home() { work?.cancel(); source = null; preview = null; checks = emptyList(); history.clear(); edit = fresh(); screen = Screen.HOME; busy = null; canUndo = false; canRedo = false }

    // ------------------------------------------------------------------ saving
    fun updateSheet(o: SheetOptions) { sheet = o; prefs.edit().putInt("paper", Paper.all.indexOf(o.paper)).apply() }
    fun plan() = Sheets.plan(sheet.paper, doc.w, doc.h, sheet.margin, sheet.gap, sheet.copies)
    /** Print quality: 600 dots per inch, which is what photo printers use. */
    private fun printPhoto() = renderer.photo(source!!, edit, doc, (doc.h / 25.4f * 600).roundToInt())

    suspend fun single(): Output = withContext(Dispatchers.Default) { Output(Exporter.name(doc, "photo", "jpg"), "image/jpeg", Jpeg.withDpi(Exporter.jpeg(printPhoto(), 96), 600)) }
    suspend fun sheetJpg(s: Sheet): Output = withContext(Dispatchers.Default) { Output(Exporter.name(doc, "sheet", "jpg"), "image/jpeg", Jpeg.withDpi(Exporter.jpeg(Exporter.sheetBitmap(s, printPhoto(), doc, 300, sheet.cutLines), 95), 300)) }
    suspend fun sheetPdf(s: Sheet): Output = withContext(Dispatchers.Default) { Output(Exporter.name(doc, "sheet", "pdf"), "application/pdf", Exporter.sheetPdf(s, printPhoto(), doc, sheet.cutLines)) }
    /** A file for an online form: exact pixels, and as good as the size limit allows. A square form keeps the head whole by widening the frame. */
    suspend fun online(o: OnlineSpec): Pair<Output, Jpeg.Result> = withContext(Dispatchers.Default) {
        val s = source!!; val d = doc.copy(w = doc.h * o.w / o.h); val e = Fit.reframe(edit, doc, d, s.w, s.h)
        val big = renderer.photo(s, e, d, (o.h * 2).coerceIn(o.h, 2400)); val b = Bitmap.createScaledBitmap(big, o.w, o.h, true)
        val r = Jpeg.within(o.maxKb, o.minKb) { Exporter.jpeg(b, it) }
        Output(Exporter.name(doc, "online", "jpg"), "image/jpeg", Jpeg.withDpi(r.bytes, 300)) to r
    }
    fun run(label: String, block: suspend () -> Unit) = viewModelScope.launch {
        busy = label
        try { block() } catch (e: CancellationException) { throw e } catch (e: Throwable) { message = "That didn't work. Check that the phone has free space and try again." } finally { busy = null }
    }
}
