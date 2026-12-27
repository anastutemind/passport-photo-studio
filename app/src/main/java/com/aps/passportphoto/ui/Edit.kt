package com.aps.passportphoto.ui

import android.graphics.Color as AColor
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aps.passportphoto.*
import com.aps.passportphoto.R
import com.aps.passportphoto.core.*

private enum class Tool(val label: String) { MOVE("Position"), BACK("Background"), LIGHT("Light"), RETOUCH("Retouch"), WEAR("Clothes"), TEXT("Text") }
private fun icon(t: Tool) = when (t) { Tool.MOVE -> Ic.move; Tool.BACK -> Ic.backdrop; Tool.LIGHT -> Ic.light; Tool.RETOUCH -> Ic.retouch; Tool.WEAR -> Ic.attire; Tool.TEXT -> Ic.text }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(vm: EditorViewModel, onBack: () -> Unit, onPick: () -> Unit, onCamera: () -> Unit) {
    val c = MaterialTheme.colorScheme; val x = LocalExtra.current
    var tool by rememberSaveable { mutableStateOf(Tool.MOVE) }
    var docs by remember { mutableStateOf(false) }; var report by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(x.table)) {
        Row(Modifier.background(c.surface).statusBarsPadding().fillMaxWidth().padding(4.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ic.back, "Back", onClick = onBack)
            Row(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Change document") { docs = true }.padding(8.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f, false)) { Text(vm.doc.title.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(vm.doc.size, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant) }
                Icon(Ic.down, size = 18.dp, tint = c.onSurfaceVariant)
            }
            IconBtn(Ic.undo, "Undo", vm.canUndo) { vm.undo() }; IconBtn(Ic.redo, "Redo", vm.canRedo) { vm.redo() }
            Surface({ vm.screen = Screen.SAVE }, Modifier.padding(horizontal = 6.dp).height(42.dp), vm.source != null && vm.busy == null, RoundedCornerShape(6.dp), c.primary, c.onPrimary) { Box(Modifier.padding(horizontal = 18.dp), Alignment.Center) { Text("Done", style = MaterialTheme.typography.labelLarge) } }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Stage(vm, tool == Tool.MOVE, Modifier.fillMaxSize()) { report = true }
            Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) { ThemeBtn() }
        }
        Column(Modifier.background(c.surface).navigationBarsPadding()) {
            Column(Modifier.fillMaxWidth().height(218.dp).verticalScroll(rememberScrollState(), true).padding(18.dp, 14.dp), Arrangement.spacedBy(10.dp)) {
                when (tool) { Tool.MOVE -> MovePanel(vm); Tool.BACK -> BackPanel(vm); Tool.LIGHT -> LightPanel(vm); Tool.RETOUCH -> RetouchPanel(vm); Tool.WEAR -> WearPanel(vm); Tool.TEXT -> TextPanel(vm) }
            }
            HorizontalDivider(color = c.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(4.dp, 2.dp)) {
                Tool.entries.forEach { t ->
                    val on = t == tool; val tint = if (on) c.primary else c.onSurfaceVariant
                    Column(Modifier.weight(t.label.length.coerceAtLeast(6) + 2f).clip(RoundedCornerShape(6.dp)).clickable(role = Role.Tab) { tool = t; vm.endRun() }.semantics { selected = on }.padding(vertical = 9.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Icon(icon(t), size = 23.dp, tint = tint); Text(t.label, style = MaterialTheme.typography.labelSmall, fontSize = 13.sp / androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f), color = tint, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible) }
                }
            }
        }
    }
    if (docs) ModalBottomSheet({ docs = false }, containerColor = c.surface) {
        var q by remember { mutableStateOf("") }; SearchBox(q) { q = it }; Spacer(Modifier.height(8.dp))
        LazyColumn { items(if (q.isBlank()) Docs.all else Docs.search(q), { it.id }) { d -> DocRow(d, d == vm.doc) { vm.pickDoc(d); docs = false } } }
    }
    if (report) ModalBottomSheet({ report = false }, containerColor = c.surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 0.dp, 20.dp, 24.dp)) {
            Text("Photo check", style = MaterialTheme.typography.headlineSmall)
            Text("Measured against the size and head rules for this document. The office makes the final decision.", Modifier.padding(top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            vm.checks.forEach { k ->
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (k.mark == Mark.GOOD) Ic.check else Ic.warn, if (k.mark == Mark.GOOD) "Passed" else "Needs attention", 22.dp, tone(k.mark))
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(k.title, style = MaterialTheme.typography.titleSmall); Text(k.detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
                    k.fix?.let { f -> TextButton({ report = false; when (f) { Fix.FIT -> { tool = Tool.MOVE; vm.fit() }; Fix.BACKGROUND -> { tool = Tool.BACK; vm.change(null) { it.copy(background = vm.doc.background) }; vm.setCut(true) }; Fix.LIGHT -> tool = Tool.LIGHT; Fix.RETAKE -> onPick(); Fix.EDITS -> vm.removeEdits() } }) {
                        Text(when (f) { Fix.FIT -> "Fit"; Fix.BACKGROUND -> "Replace"; Fix.LIGHT -> "Adjust"; Fix.RETAKE -> "New photo"; Fix.EDITS -> "Remove" }) } }
                }
            }
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) { BigButton("Other photo", Ic.gallery, Modifier.weight(1f), false) { report = false; onPick() }; BigButton("Retake", Ic.camera, Modifier.weight(1f), false) { report = false; onCamera() } }
        }
    }
}
@Composable fun tone(m: Mark) = LocalExtra.current.let { when (m) { Mark.GOOD -> it.good; Mark.WARN -> it.warn; Mark.BAD -> it.bad } }

/** The photo on the table: drag, pinch and turn it directly, against the document's own head lines. */
@Composable
private fun Stage(vm: EditorViewModel, guides: Boolean, modifier: Modifier, onReport: () -> Unit) {
    val c = MaterialTheme.colorScheme; val img = vm.preview?.asImageBitmap(); val d = vm.doc
    var peek by remember { mutableStateOf(false) }
    // the photo lies on the mat, with room for the rule on its left and below it
    BoxWithConstraints(modifier.mat {
        val room = size.height - 28.dp.toPx() - 78.dp.toPx(); val h = minOf(room, (size.width - 88.dp.toPx()) / d.aspect); val w = h * d.aspect
        Lies(Offset((size.width - w) / 2, 16.dp.toPx() + (room - h) / 2), androidx.compose.ui.geometry.Size(w, h), h / d.h)
    }.padding(44.dp, 16.dp, 44.dp, 12.dp)) {
        val room = maxHeight - 78.dp; val h = minOf(room, maxWidth / d.aspect); val w = h * d.aspect
        Canvas(Modifier.align(Alignment.TopCenter).padding(top = (room - h) / 2).size(w, h).shadow(5.dp).background(Color.White).semantics { contentDescription = "Your photo. Drag to move, pinch to resize." }
            .pointerInput(d.id) {
                awaitEachGesture {
                    val first = awaitFirstDown(); var moved = false; var travel = Offset.Zero
                    do {
                        val e = awaitPointerEvent(); val pan = e.calculatePan(); val zoom = e.calculateZoom(); val turn = e.calculateRotation()
                        travel += pan
                        if (!moved && (travel.getDistance() > viewConfiguration.touchSlop || e.changes.size > 1)) moved = true
                        if (moved && (pan != Offset.Zero || zoom != 1f || turn != 0f)) {
                            val o = e.calculateCentroid().takeIf { it.isSpecified() } ?: first.position
                            vm.change("move") { Fit.gesture(it, o.x, o.y, pan.x, pan.y, zoom, turn, size.width.toFloat(), size.height.toFloat()) }
                            e.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (e.changes.any { it.pressed })
                    vm.endRun()
                }
            }) {
            img?.let { drawImage(it, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.High) }
            if (guides) {
                val top = d.crown * size.height; val k = size.height / d.h; val blue = Color(0xFF2E6BFF)
                // the chin may fall anywhere in this band and still meet the rule
                drawRect(blue.copy(alpha = .16f), Offset(0f, top + d.headMin * k), Size(size.width, (d.headMax - d.headMin) * k))
                for (y in listOf(top, top + d.headIdeal * k)) { drawLine(Color.White.copy(alpha = .8f), Offset(0f, y), Offset(size.width, y), 3.dp.toPx()); drawLine(blue, Offset(0f, y), Offset(size.width, y), 1.3.dp.toPx()) }
                drawLine(blue.copy(alpha = .55f), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
            }
        }
        val bad = vm.checks.count { it.mark == Mark.BAD }; val warn = vm.checks.count { it.mark == Mark.WARN }
        if (vm.checks.isNotEmpty()) Surface(onReport, Modifier.align(Alignment.BottomCenter).height(42.dp), shape = RoundedCornerShape(6.dp), color = c.surface, border = BorderStroke(1.dp, c.outline)) {
            val m = if (bad > 0) Mark.BAD else if (warn > 0) Mark.WARN else Mark.GOOD
            Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Icon(if (m == Mark.GOOD) Ic.check else Ic.warn, size = 18.dp, tint = tone(m))
                Text(when (m) { Mark.BAD -> "$bad to fix" + if (warn > 0) ", $warn to check" else ""; Mark.WARN -> if (warn == 1) "1 thing to check" else "$warn things to check"; Mark.GOOD -> "Meets the size rules" }, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
private fun Offset.isSpecified() = !x.isNaN() && !y.isNaN()

@Composable
private fun MovePanel(vm: EditorViewModel) {
    val e = vm.edit
    BigButton("Fit to document", Ic.move, Modifier.fillMaxWidth(), primary = false) { vm.fit() }
    Dial("Size", e.scale, .5f..maxOf(6f, e.scale), 1f, { "${(it * 100).toInt()}%" }, vm::endRun) { v -> vm.change("size") { Fit.gesture(it, .5f, .5f, 0f, 0f, v / it.scale, 0f, 1f, 1f) } }
    Dial("Tilt", e.rot, -20f..20f, 0f, { "%.1f°".format(it) }, vm::endRun) { v -> vm.change("tilt") { Fit.gesture(it, .5f, .5f, 0f, 0f, 1f, v - it.rot, 1f, 1f) } }
}

private val backs = listOf("White" to AColor.WHITE, "Light grey" to AColor.rgb(232, 233, 235), "Cream" to AColor.rgb(246, 240, 226), "Light blue" to AColor.rgb(196, 219, 240), "Blue" to AColor.rgb(48, 108, 190), "Red" to AColor.rgb(196, 38, 46))
@Composable
private fun BackPanel(vm: EditorViewModel) {
    val e = vm.edit
    Segments(listOf("Original", "Plain colour"), if (e.cut) 1 else 0) { vm.setCut(it == 1) }
    if (e.cut) {
        Swatches(backs, e.background) { v -> vm.change(null) { it.copy(background = v) } }
        Dial("Clean hair edges", e.edge, 0f..1f, .9f, ::percent, vm::endRun) { vm.setEdge(it) }
        BigButton("Fix edges by hand", Ic.brush, Modifier.fillMaxWidth(), false) { vm.openTouch() }
    } else Text("${vm.doc.title.replaceFirstChar { it.uppercase() }} needs a plain ${vm.doc.backgroundName.lowercase()} background. A real plain wall is safest, because some offices refuse edited photos.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LightPanel(vm: EditorViewModel) {
    val e = vm.edit
    Dial("Brightness", e.brightness, -1f..1f, 0f, ::signed, vm::endRun) { v -> vm.change("br") { it.copy(brightness = v) } }
    Dial("Contrast", e.contrast, -1f..1f, 0f, ::signed, vm::endRun) { v -> vm.change("co") { it.copy(contrast = v) } }
    Dial("Warmth", e.warmth, -1f..1f, 0f, ::signed, vm::endRun) { v -> vm.change("wa") { it.copy(warmth = v) } }
    Dial("Remove colour cast", e.whiteBalance, 0f..100f, 0f, { "${it.toInt()}%" }, vm::endRun) { v -> vm.change("wb") { it.copy(whiteBalance = v) } }
    Dial("Colour", e.saturation, -1f..1f, 0f, ::signed, vm::endRun) { v -> vm.change("sa") { it.copy(saturation = v) } }
    Dial("Sharpen", e.sharpen, 0f..100f, 0f, { "${it.toInt()}%" }, vm::endRun) { v -> vm.change("sh") { it.copy(sharpen = v) } }
}

@Composable
private fun Caution(vm: EditorViewModel, what: String) { if (vm.doc.strict) Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(Ic.warn, size = 18.dp, tint = LocalExtra.current.warn); Text("$what can get an official photo rejected.", Modifier.padding(start = 9.dp), style = MaterialTheme.typography.bodySmall) } }

private enum class Skin(val label: String) { SKIN("Skin"), LIPS("Lips"), EYES("Eyes"), BROWS("Brows"), BLUSH("Blush") }
private val lipColors = listOf("Berry" to AColor.rgb(176, 42, 66), "Rose" to AColor.rgb(196, 84, 100), "Red" to AColor.rgb(190, 26, 34), "Coral" to AColor.rgb(214, 96, 78), "Brown" to AColor.rgb(136, 68, 58), "Plum" to AColor.rgb(120, 36, 74))
private val blushColors = listOf("Pink" to AColor.rgb(226, 122, 122), "Peach" to AColor.rgb(232, 148, 110), "Rose" to AColor.rgb(206, 92, 112), "Bronze" to AColor.rgb(176, 104, 70))
@Composable
private fun RetouchPanel(vm: EditorViewModel) {
    val e = vm.edit; var at by rememberSaveable { mutableStateOf(Skin.SKIN) }; val pc = { v: Float -> "${v.toInt()}%" }
    @Composable fun amount(label: String, key: String, v: Float, f: (Edit, Float) -> Edit) = Dial(label, v, 0f..100f, 0f, pc, vm::endRun) { n -> vm.change(key) { f(it, n) } }
    @Composable fun nudge(key: String, n: Nudge, f: (Edit, Nudge) -> Edit) {
        var open by remember(key) { mutableStateOf(false) }
        TextButton({ open = !open }) { Text(if (open) "Hide placement" else "Adjust placement") }
        if (open) {
            val s = { v: Float -> "%+.1f".format(v * 100) }
            Dial("Left and right", n.x, -.15f..15f / 100, 0f, s, vm::endRun) { v -> vm.change("$key-x") { f(it, n.copy(x = v)) } }
            Dial("Up and down", n.y, -.15f..15f / 100, 0f, s, vm::endRun) { v -> vm.change("$key-y") { f(it, n.copy(y = v)) } }
            Dial("Width", n.w, .6f..1.5f, 1f, ::percent, vm::endRun) { v -> vm.change("$key-w") { f(it, n.copy(w = v)) } }
            Dial("Height", n.h, .6f..1.5f, 1f, ::percent, vm::endRun) { v -> vm.change("$key-h") { f(it, n.copy(h = v)) } }
        }
    }
    Caution(vm, "Retouching")
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Skin.entries.forEach { s -> Chip(s.label, s == at) { at = s } } }
    if (at != Skin.SKIN && vm.source?.face?.contours == null) { Text("Makeup needs a clear, front-facing face.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    when (at) {
        Skin.SKIN -> { amount("Smooth", "sm", e.smooth) { x, v -> x.copy(smooth = v) }; amount("Reduce blemishes", "bl", e.blemish) { x, v -> x.copy(blemish = v) }; amount("Brighten skin", "bs", e.brighten) { x, v -> x.copy(brighten = v) }
            if (vm.source?.face?.contours != null) { amount("Foundation", "fo", e.foundation) { x, v -> x.copy(foundation = v) }; amount("Reduce shine", "po", e.powder) { x, v -> x.copy(powder = v) } } }
        Skin.LIPS -> { amount("Lip colour", "li", e.lips) { x, v -> x.copy(lips = v) }; Swatches(lipColors, e.lipColor) { v -> vm.change(null) { it.copy(lipColor = v, lips = if (it.lips == 0f) 45f else it.lips) } }; nudge("lipn", e.lipsAt) { x, n -> x.copy(lipsAt = n) } }
        Skin.EYES -> { amount("Eyeliner", "el", e.liner) { x, v -> x.copy(liner = v) }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Upper lid", e.linerTop) { vm.change(null) { it.copy(linerTop = !it.linerTop) } }; Chip("Lower lid", e.linerBottom) { vm.change(null) { it.copy(linerBottom = !it.linerBottom) } } }
            amount("Lashes", "la", e.lashes) { x, v -> x.copy(lashes = v) }; nudge("eyen", e.eyesAt) { x, n -> x.copy(eyesAt = n) } }
        Skin.BROWS -> { amount("Fill brows", "bw", e.brows) { x, v -> x.copy(brows = v) }; nudge("brown", e.browsAt) { x, n -> x.copy(browsAt = n) } }
        Skin.BLUSH -> { amount("Blush", "bu", e.blush) { x, v -> x.copy(blush = v) }; Swatches(blushColors, e.blushColor) { v -> vm.change(null) { it.copy(blushColor = v, blush = if (it.blush == 0f) 40f else it.blush) } }; nudge("blushn", e.blushAt) { x, n -> x.copy(blushAt = n) } }
    }
}

@Composable
private fun WearPanel(vm: EditorViewModel) {
    val e = vm.edit; val c = MaterialTheme.colorScheme; val ctx = androidx.compose.ui.platform.LocalContext.current
    Caution(vm, "Added clothes")
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        Renderer.attires.forEachIndexed { i, a ->
            val pic by produceState<ImageBitmap?>(null, a.file) { value = a.file?.let { f -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { ctx.assets.open("attire/$f").use { s -> android.graphics.BitmapFactory.decodeStream(s, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() } }.getOrNull() } } }
            Column(Modifier.width(92.dp).clip(RoundedCornerShape(6.dp)).clickable(role = Role.RadioButton) { vm.change(null) { it.copy(attire = i, attireX = 0f, attireY = 0f, attireSize = 1f) } }.semantics { selected = i == e.attire }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFFB9C4D6)).then(if (i == e.attire) Modifier.border(2.5.dp, c.primary, RoundedCornerShape(6.dp)) else Modifier), Alignment.BottomCenter) { pic?.let { Image(it, null, Modifier.fillMaxWidth().padding(horizontal = 6.dp)) } ?: if (i == 0) Box(Modifier.fillMaxSize(), Alignment.Center) { Icon(Ic.close, tint = Color(0xFF33405A)) } else Unit }
                Text(a.name, Modifier.padding(vertical = 5.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
    if (e.attire > 0) {
        Text("Open necks work best. If your own collar shows, rub it out with the edge brush under Background.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        Dial("Size", e.attireSize, .6f..1.6f, 1f, ::percent, vm::endRun) { v -> vm.change("as") { it.copy(attireSize = v) } }
        Dial("Up and down", e.attireY, -.25f..25f / 100, 0f, ::signed, vm::endRun) { v -> vm.change("ay") { it.copy(attireY = v) } }
        Dial("Left and right", e.attireX, -.25f..25f / 100, 0f, ::signed, vm::endRun) { v -> vm.change("ax") { it.copy(attireX = v) } }
    }
}

@Composable
private fun TextPanel(vm: EditorViewModel) {
    val e = vm.edit; val hints = listOf("Name", "Date of birth", "Photo date")
    Toggle("Name or date strip", e.caption) { on -> vm.change(null) { it.copy(caption = on) }; if (vm.source?.face != null) vm.fit() }
    if (!e.caption) { Text("Some Indian exam forms ask for the name and photo date printed under the face.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    Caution(vm, "Printed text")
    e.lines.forEachIndexed { i, l -> OutlinedTextField(l.text, { t -> vm.change("line$i") { x -> x.copy(lines = x.lines.mapIndexed { k, o -> if (k == i) CaptionLine(t.isNotBlank(), t) else o }) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(hints[i]) }, shape = RoundedCornerShape(6.dp)) }
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Renderer.fonts.forEachIndexed { i, f -> Chip(f.first, i == e.captionFont) { vm.change(null) { it.copy(captionFont = i) } } } }
    Dial("Strip height", e.captionMm, 4f..15f, 8f, { "%.1f mm".format(it) }, vm::endRun) { v -> vm.change("ch") { it.copy(captionMm = v) } }
    Dial("Text size", e.captionSize, .5f..1.3f, 1f, ::percent, vm::endRun) { v -> vm.change("cs") { it.copy(captionSize = v) } }
    Toggle("Bold", e.captionBold) { v -> vm.change(null) { it.copy(captionBold = v) } }
    Toggle("Full width", e.captionFull) { v -> vm.change(null) { it.copy(captionFull = v) } }
    Toggle("Border", e.captionBorder) { v -> vm.change(null) { it.copy(captionBorder = v) } }
    Toggle("White text on black", e.captionBack == AColor.BLACK) { v -> vm.change(null) { it.copy(captionBack = if (v) AColor.BLACK else AColor.WHITE, captionInk = if (v) AColor.WHITE else AColor.BLACK) } }
}
