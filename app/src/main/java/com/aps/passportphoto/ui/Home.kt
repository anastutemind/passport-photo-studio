package com.aps.passportphoto.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aps.passportphoto.EditorViewModel
import com.aps.passportphoto.core.DocSpec
import com.aps.passportphoto.core.Docs

/** The document's frame at its true proportions, holding the plain head-and-shoulders figure used on ID forms. */
fun DrawScope.docFigure(d: DocSpec, at: Offset, h: Float, paper: Color, person: Color, edge: Color) {
    val w = h * d.aspect
    drawRect(paper, at, Size(w, h))
    clipRect(at.x, at.y, at.x + w, at.y + h) {
        // one unit is the figure's height; the head is 5 wide to 6.5 tall and the shoulders are 2.3 heads wide on every paper shape
        val u = minOf(w * 1.08f, h * .88f); val cx = at.x + w / 2; val base = at.y + h
        drawOval(person, Offset(cx - u * .205f, base - u * .965f), Size(u * .41f, u * .53f))
        drawPath(Path().apply {
            fun x(v: Float) = cx + v * u
            fun y(v: Float) = base - v * u
            moveTo(x(-.11f), y(.56f)); lineTo(x(-.11f), y(.43f))
            cubicTo(x(-.11f), y(.37f), x(-.15f), y(.35f), x(-.235f), y(.32f))
            cubicTo(x(-.39f), y(.265f), x(-.475f), y(.22f), x(-.49f), y(-.02f)); lineTo(x(.49f), y(-.02f))
            cubicTo(x(.475f), y(.22f), x(.39f), y(.265f), x(.235f), y(.32f))
            cubicTo(x(.15f), y(.35f), x(.11f), y(.37f), x(.11f), y(.43f)); lineTo(x(.11f), y(.56f)); close()
        }, person)
    }
    drawRect(edge, at, Size(w, h), style = Stroke(1.dp.toPx()))
}

@Composable
fun Home(vm: EditorViewModel, onCamera: () -> Unit, onPick: () -> Unit, onTheme: () -> Unit) {
    val c = MaterialTheme.colorScheme; val x = LocalExtra.current
    var q by rememberSaveable { mutableStateOf("") }
    val found = remember(q) { if (q.isBlank()) emptyList() else Docs.search(q) }
    val rest = remember { Docs.all - Docs.popular.toSet() }
    Column(Modifier.fillMaxSize().background(c.background)) {
        LazyColumn(Modifier.weight(1f), contentPadding = WindowInsets.statusBars.asPaddingValues()) {
            item {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Passport Photo Studio", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = c.onSurfaceVariant)
                    IconBtn(when (vm.theme) { 1 -> Ic.light; 2 -> Ic.dark; else -> Ic.phone }, "Theme", onClick = onTheme)
                }
                Sheet(vm.doc)
                SearchBox(q) { q = it }
            }
            if (q.isNotBlank()) {
                if (found.isEmpty()) item { Text("No document matches. Try a country, or a size such as 35 x 45.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
                items(found, { it.id }) { DocRow(it, it == vm.doc) { vm.pickDoc(it) } }
            } else {
                item { Head("Most used") }; items(Docs.popular, { it.id }) { DocRow(it, it == vm.doc) { vm.pickDoc(it) } }
                item { Head("More documents") }; items(rest, { it.id }) { DocRow(it, it == vm.doc) { vm.pickDoc(it) } }
                item { Text("Rules change. Check the office's own page before you apply. Your photo stays on this phone.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodySmall, color = x.quiet)
                    val web = androidx.compose.ui.platform.LocalUriHandler.current
                    TextButton({ runCatching { web.openUri("https://anastutemind.github.io/passport-photo-studio-privacy-policy.html") } }, Modifier.padding(start = 8.dp, bottom = 16.dp)) { Text("Privacy policy") } }
            }
        }
        HorizontalDivider(color = c.outlineVariant)
        Row(Modifier.background(c.surface).navigationBarsPadding().imePadding().padding(16.dp, 12.dp), Arrangement.spacedBy(10.dp)) {
            BigButton("Choose photo", Ic.gallery, Modifier.weight(1f), onClick = onPick)
            BigButton("Take photo", Ic.camera, Modifier.weight(1f), primary = false, onClick = onCamera)
        }
    }
}

@Composable private fun Head(t: String) = Text(t, Modifier.padding(start = 20.dp, top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The chosen document as a dimensioned drawing: what will come out, with the office's own numbers on it. */
@Composable
private fun Sheet(d: DocSpec) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(d.title.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.headlineMedium)
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(124.dp, 150.dp)) {
                val h = minOf(size.height, size.width / d.aspect); docFigure(d, Offset(0f, (size.height - h) / 2), h, Color(d.background), Color(0xFF9AA7BF), c.outline)
            }
            Column(Modifier.padding(start = 20.dp), Arrangement.spacedBy(9.dp)) {
                Fact("Photo", d.size); Fact("Head", "${com.aps.passportphoto.core.mm(d.headMin)} to ${com.aps.passportphoto.core.mm(d.headMax)} mm"); Fact("Background", d.backgroundName)
                d.online?.let { Fact("Online", "${it.w} × ${it.h} px" + if (it.maxKb in 1..999) ", up to ${it.maxKb} KB" else "") }
            }
        }
        d.note?.let { Text(it, Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
    }
}
@Composable private fun Fact(k: String, v: String) = Column { Text(k, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(v, style = MaterialTheme.typography.titleSmall) }

@Composable
fun SearchBox(q: String, onChange: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(14.dp)).background(c.surface).border(1.dp, c.outline, RoundedCornerShape(14.dp)).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.search, size = 20.dp, tint = c.onSurfaceVariant); Spacer(Modifier.width(10.dp))
        BasicTextField(q, onChange, Modifier.weight(1f), singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface), cursorBrush = SolidColor(c.primary)) { f -> Box { if (q.isEmpty()) Text("Search country or size", style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant); f() } }
        if (q.isNotEmpty()) IconBtn(Ic.close, "Clear search") { onChange("") }
    }
}

@Composable
fun DocRow(d: DocSpec, on: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(if (on) c.primaryContainer.copy(alpha = .55f) else Color.Transparent).clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }.padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(42.dp, 46.dp)) { val h = minOf(size.height, size.width / d.aspect) * (d.h / 55f).coerceIn(.72f, 1f); docFigure(d, Offset((size.width - h * d.aspect) / 2, (size.height - h) / 2), h, Color(d.background), Color(0xFF9AA7BF), c.outline) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(d.title.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall); Text(d.size, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
        if (on) Icon(Ic.check, "Selected", 22.dp, c.primary)
    }
}
