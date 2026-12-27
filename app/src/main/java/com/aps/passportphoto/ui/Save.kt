package com.aps.passportphoto.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aps.passportphoto.*
import com.aps.passportphoto.Brush
import com.aps.passportphoto.core.*

@Composable
private fun Bar(title: String, onBack: () -> Unit, end: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
    IconBtn(Ic.back, "Back", onClick = onBack); Text(title, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleMedium); end(); ThemeBtn()
}

@Composable
fun SaveScreen(vm: EditorViewModel) {
    val c = MaterialTheme.colorScheme; val ctx = LocalContext.current; val d = vm.doc; var tab by rememberSaveable { mutableStateOf(0) }
    val o = vm.sheet; val plan = vm.plan()
    var pw by rememberSaveable(d.id) { mutableStateOf((d.online?.w ?: (d.w / 25.4f * 300).toInt()).toString()) }; var ph by rememberSaveable(d.id) { mutableStateOf((d.online?.h ?: (d.h / 25.4f * 300).toInt()).toString()) }; var kb by rememberSaveable(d.id) { mutableStateOf((d.online?.maxKb ?: 0).takeIf { it > 0 }?.toString() ?: "") }
    val spec = OnlineSpec(pw.toIntOrNull()?.takeIf { it in 50..4000 } ?: 0, ph.toIntOrNull()?.takeIf { it in 50..4000 } ?: 0, 0, kb.toIntOrNull() ?: 0); val valid = spec.w > 0 && spec.h > 0
    fun keep(label: String, make: suspend () -> Output) = vm.run(label) { val f = make(); val where = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Exporter.save(ctx, f) }; vm.message = "Saved to $where" }
    fun send(make: suspend () -> Output) = vm.run("Preparing") { val f = make(); Exporter.share(ctx, f) }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Bar("Save or print", { vm.screen = Screen.EDIT })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp, 14.dp), Arrangement.spacedBy(16.dp)) {
            Segments(listOf("Print", "Online form"), tab) { tab = it }
            if (tab == 0) {
                Box(Modifier.fillMaxWidth().height(312.dp).mat { plan?.let { p -> val pad = 20.dp.toPx(); val rule = 14.dp.toPx(); val k = minOf((size.width - (pad + rule) * 2) / p.w, (size.height - pad * 2 - rule * 1.5f) / p.h)
                    Lies(Offset((size.width - p.w * k) / 2, pad / 2 + (size.height - pad - rule * 1.5f - p.h * k) / 2), androidx.compose.ui.geometry.Size(p.w * k, p.h * k), k) } }, Alignment.TopStart) {
                    if (plan != null) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) { val k = minOf((maxWidth - 68.dp) / plan.w, (maxHeight - 61.dp) / plan.h); val pw2 = k * plan.w; val ph2 = k * plan.h
                        Canvas(Modifier.padding(start = (maxWidth - pw2) / 2, top = 10.dp + (maxHeight - 41.dp - ph2) / 2).size(pw2, ph2).shadow(4.dp)) { vm.preview?.let { p -> drawIntoCanvas { Exporter.drawSheet(it.nativeCanvas, plan, p, d, size.width / plan.w, o.cutLines) } } } }
                    else Text("This photo is larger than the paper. Choose a bigger paper.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Paper.all.forEach { p -> Chip(p.name, p == o.paper) { vm.updateSheet(o.copy(paper = p, copies = 0)) } } }
                if (plan != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    val n = plan.cells.size
                    Column(Modifier.weight(1f)) { Text("Copies", style = MaterialTheme.typography.titleSmall); Text("${plan.capacity} fit on this paper", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
                    IconBtn(Ic.minus, "Fewer", n > 1) { vm.updateSheet(o.copy(copies = n - 1)) }; Text("$n", style = MaterialTheme.typography.titleLarge); IconBtn(Ic.plus, "More", n < plan.capacity) { vm.updateSheet(o.copy(copies = (n + 1).let { if (it == plan.capacity) 0 else it })) }
                }
                Dial("Space between photos", o.gap, 0f..8f, 2f, { "%.1f mm".format(it) }) { vm.updateSheet(o.copy(gap = it)) }
                Dial("Page margin", o.margin, 0f..15f, 3f, { "%.1f mm".format(it) }) { vm.updateSheet(o.copy(margin = it)) }
                Toggle("Cutting lines", o.cutLines) { vm.updateSheet(o.copy(cutLines = it)) }
                Text("Print at 100% or actual size. Turn off \"fit to page\", or the photos come out the wrong size.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            } else {
                Box(Modifier.fillMaxWidth().height(230.dp).mat(rule = false) { Lies(Offset.Zero, size, size.width / 90f) }.padding(18.dp), Alignment.Center) { vm.preview?.let { Image(it.asImageBitmap(), "Your photo", Modifier.shadow(2.dp)) } }
                Column { Text("File for uploading", style = MaterialTheme.typography.titleMedium); Text(if (d.online != null) "Filled in with common limits for this document. Change them if your form says otherwise." else "Enter what your form asks for.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    @Composable fun num(label: String, v: String, f: (String) -> Unit) = OutlinedTextField(v, { f(it.filter(Char::isDigit).take(5)) }, Modifier.weight(1f), singleLine = true, label = { Text(label, maxLines = 1) }, shape = RoundedCornerShape(6.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    num("Width px", pw) { pw = it }; num("Height px", ph) { ph = it }; num("Max KB", kb) { kb = it }
                }
                if (valid && !vm.edit.cut && kotlin.math.abs(spec.w.toFloat() / spec.h - d.aspect) > .03f) Text("This shape is different from the photo, so empty strips may show at the sides. Use a plain background to avoid that.", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.warn)
                HorizontalDivider(color = c.outlineVariant)
                Column { Text("Full-quality photo", style = MaterialTheme.typography.titleMedium); Text("One photo at ${d.size}, for a print shop.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { BigButton("Save", Ic.save, Modifier.weight(1f), false, vm.busy == null) { keep("Saving") { vm.single() } }; BigButton("Share", Ic.share, Modifier.weight(1f), false, vm.busy == null) { send { vm.single() } } }
            }
        }
        HorizontalDivider(color = c.outlineVariant)
        Column(Modifier.background(c.surface).navigationBarsPadding().imePadding().padding(16.dp, 12.dp), Arrangement.spacedBy(10.dp)) {
            val ready = vm.busy == null
            if (tab == 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("Save PDF", Ic.save, Modifier.weight(1f), false, ready && plan != null) { plan?.let { p -> keep("Saving") { vm.sheetPdf(p) } } }
                    BigButton("Save JPG", Ic.save, Modifier.weight(1f), false, ready && plan != null) { plan?.let { p -> keep("Saving") { vm.sheetJpg(p) } } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("Print", Ic.print, Modifier.weight(1f), enabled = ready && plan != null) { plan?.let { p -> vm.run("Preparing to print") { Exporter.print(ctx, vm.sheetPdf(p), p) } } }
                    BigButton("Share", Ic.share, Modifier.weight(1f), false, ready && plan != null) { plan?.let { p -> send { vm.sheetPdf(p) } } }
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton("Save for upload", Ic.save, Modifier.weight(1f), enabled = valid && vm.busy == null) {
                    vm.run("Saving") { val (f, r) = vm.online(spec)
                        if (!r.fits) vm.message = "That size can't fit in ${spec.maxKb} KB. Use fewer pixels." else { val where = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Exporter.save(ctx, f) }; vm.message = "Saved ${spec.w} × ${spec.h}, ${(f.bytes.size + 999) / 1000} KB, to $where" } } }
                BigButton("Share", Ic.share, primary = false, enabled = valid && ready) { send { val (f, r) = vm.online(spec); if (!r.fits) error("limit"); f } }
            }
        }
    }
}

@Composable
fun TouchScreen(vm: EditorViewModel) {
    val t = vm.touch ?: return; val c = MaterialTheme.colorScheme
    var brush by rememberSaveable { mutableStateOf(Brush.ERASE) }; var wide by rememberSaveable { mutableStateOf(.05f) }; var soft by rememberSaveable { mutableStateOf(.5f) }; var above by rememberSaveable { mutableStateOf(true) }; var back by rememberSaveable { mutableStateOf(0) }
    var zoom by remember { mutableStateOf(1f) }; var pan by remember { mutableStateOf(Offset.Zero) }; var ring by remember { mutableStateOf<Offset?>(null) }
    val img = remember(t) { t.image.asImageBitmap() }
    Column(Modifier.fillMaxSize().background(c.background)) {
        Bar("Fix edges", { vm.closeTouch(true) }) { IconBtn(Ic.undo, "Undo", t.canUndo) { t.undo() }; TextButton({ t.reset() }) { Text("Reset") }; TextButton({ vm.closeTouch(true) }) { Text("Apply") } }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(LocalExtra.current.table)) {
            val lift = 72.dp
            Canvas(Modifier.fillMaxSize().clipToBounds().pointerInput(t, brush, wide, soft, above) {
                awaitEachGesture {
                    val s0 = minOf(this.size.width / t.w.toFloat(), this.size.height / t.h.toFloat()); val up = if (above) lift.toPx() else 0f
                    fun at(p: Offset): Offset { val s = s0 * zoom; return Offset((p.x - this.size.width / 2f - pan.x) / s + t.w / 2f, (p.y - up - this.size.height / 2f - pan.y) / s + t.h / 2f) }
                    val d = awaitFirstDown(); var last = at(d.position); var painting = false; var many = false; ring = d.position - Offset(0f, up)
                    do {
                        val e = awaitPointerEvent(); val down = e.changes.filter { it.pressed }
                        if (down.size > 1) { if (painting) { painting = false }; many = true; ring = null
                            val z = e.calculateZoom(); val o = e.calculateCentroid(); val mid = Offset(this.size.width / 2f, this.size.height / 2f); val nz = (zoom * z).coerceIn(1f, 12f); val k = nz / zoom
                            pan = (pan - (o - mid)) * k + (o - mid) + e.calculatePan(); zoom = nz; if (zoom == 1f) pan = Offset.Zero
                        } else if (!many && down.size == 1) { val p = down[0].position; val q = at(p)
                            if (painting || (p - d.position).getDistance() > 3f) { if (!painting) { t.begin(); painting = true }; t.stroke(last.x, last.y, q.x, q.y, brush, (wide * minOf(t.w, t.h)).coerceAtLeast(2f) / zoom, soft); last = q }
                            ring = p - Offset(0f, up) }
                        e.changes.forEach { it.consume() }
                    } while (e.changes.any { it.pressed })
                    ring = null
                }
            }) {
                t.version
                val s = minOf(this.size.width / t.w, this.size.height / t.h) * zoom
                val colour = when (back) { 1 -> Color.White; 2 -> Color.Black; else -> null }
                withTransform({ translate(this@Canvas.size.width / 2 + pan.x - t.w * s / 2, this@Canvas.size.height / 2 + pan.y - t.h * s / 2); scale(s, s, Offset.Zero) }) {
                    val whole = androidx.compose.ui.geometry.Size(t.w.toFloat(), t.h.toFloat()); drawRect(colour ?: Color(0xFFDADFE7), size = whole)
                    if (colour == null) { val g = t.w / 24f; var y = 0; while (y * g < t.h) { var x = y % 2; while (x * g < t.w) { drawRect(Color(0xFFBBC3CF), Offset(x * g, y * g), androidx.compose.ui.geometry.Size(minOf(g, t.w - x * g), minOf(g, t.h - y * g))); x += 2 }; y++ } }
                    drawImage(img)
                }
                ring?.let { r -> val rad = (wide * minOf(t.w, t.h)).coerceAtLeast(2f) * s / zoom; drawCircle(Color.White, rad, r, style = Stroke(3.dp.toPx())); drawCircle(Color(0xFF1F4FD8), rad, r, style = Stroke(1.5.dp.toPx())) }
            }
        }
        Column(Modifier.background(c.surface).navigationBarsPadding().padding(18.dp, 12.dp), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Brush.entries.forEach { b -> Chip(b.label, b == brush) { brush = b } } }
            Text("${brush.help} Use two fingers to zoom.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Dial("Brush size", wide, .008f..15f / 100, .05f, { "${(it * 100).toInt().coerceAtLeast(1)}%" }) { wide = it }
            Dial("Softness", soft, 0f..1f, .5f, ::percent) { soft = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Brush above finger", above) { above = !above }; Chip(listOf("On squares", "On white", "On black")[back], false) { back = (back + 1) % 3 } }
        }
    }
}
