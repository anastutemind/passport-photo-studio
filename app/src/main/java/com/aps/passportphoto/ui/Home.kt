package com.aps.passportphoto.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onGloballyPositioned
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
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
        // a plain account mark: a head and one arch for the shoulders, in the same proportions on every paper shape
        val u = minOf(w * 1.04f, h * .9f); val cx = at.x + w / 2; val base = at.y + h
        drawOval(person, Offset(cx - u * .215f, base - u * .95f), Size(u * .43f, u * .5f))
        drawPath(Path().apply {
            val foot = base + u * .02f; val rise = base - u * .24f; val top = base - u * .385f
            moveTo(cx - u * .46f, foot)
            cubicTo(cx - u * .46f, rise, cx - u * .27f, top, cx, top)
            cubicTo(cx + u * .27f, top, cx + u * .46f, rise, cx + u * .46f, foot); close()
        }, person)
    }
    drawRect(edge, at, Size(w, h), style = Stroke(1.dp.toPx()))
}

@Composable
fun Home(vm: EditorViewModel, onCamera: () -> Unit, onPick: () -> Unit) {
    val c = MaterialTheme.colorScheme; val x = LocalExtra.current
    var q by rememberSaveable { mutableStateOf("") }
    val found = remember(q) { if (q.isBlank()) emptyList() else Docs.search(q) }
    val rest = remember { Docs.all - Docs.popular.toSet() }
    Column(Modifier.fillMaxSize().background(c.background)) {
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        Box(Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize(), list) {
            item {
                Sheet(vm.doc) {
                    Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Passport Photo Studio", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = c.onSurfaceVariant)
                        ThemeBtn()
                    }
                }
                SearchBox(q) { q = it }
            }
            if (q.isNotBlank()) {
                if (found.isEmpty()) item { Text("No document matches. Try a country, or a size such as 35 x 45.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
                items(found, { it.id }) { DocRow(it, it == vm.doc) { vm.pickDoc(it) } }
            } else {
                item { Head("Most used") }; items(Docs.popular, { it.id }) { DocRow(it, it == vm.doc) { vm.pickDoc(it) } }
                item { Head("For online forms"); SignRow { vm.openSign() } }
                item { Head("More documents") }; items(rest, { it.id }) { DocRow(it, it == vm.doc) { vm.pickDoc(it) } }
                item { Text("Rules change. Check the office's own page before you apply. Your photo stays on this phone.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodySmall, color = x.quiet)
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("Same as phone", "Light", "Dark").forEachIndexed { i, n ->
                            TextButton({ vm.pickTheme(i) }) { Text(n, color = if (vm.theme == i) c.primary else c.onSurfaceVariant, textDecoration = if (vm.theme == i) androidx.compose.ui.text.style.TextDecoration.Underline else null) }
                        }
                    }
                    val web = androidx.compose.ui.platform.LocalUriHandler.current
                    TextButton({ runCatching { web.openUri("https://anastutemind.github.io/passport-photo-studio-privacy-policy.html") } }, Modifier.padding(start = 8.dp, bottom = 16.dp)) { Text("Privacy policy") } }
            }
        }
        // the list must not run into the clock and battery
        val moved by remember { androidx.compose.runtime.derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 60 } }
        if (moved) Box(Modifier.fillMaxWidth().background(c.background).statusBarsPadding())
        }
        HorizontalDivider(color = c.outlineVariant)
        Row(Modifier.background(c.surface).navigationBarsPadding().imePadding().padding(16.dp, 12.dp), Arrangement.spacedBy(10.dp)) {
            BigButton("Choose photo", Ic.gallery, Modifier.weight(1f), onClick = onPick)
            BigButton("Take photo", Ic.camera, Modifier.weight(1f), primary = false, onClick = onCamera)
        }
    }
}

@Composable private fun Head(t: String) = Text(t, Modifier.padding(start = 20.dp, top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The chosen document on the cutting mat, as large as the printed photo will be whenever the screen has room. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Sheet(d: DocSpec, bar: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme; val life = screenPerMm(); val density = androidx.compose.ui.platform.LocalDensity.current
    val tall = with(density) { 330.dp.toPx() }
    val left = 56.dp; val perMm = minOf(life, tall / d.h); val w = with(density) { (d.w * perMm).toDp() }; val h = with(density) { (d.h * perMm).toDp() }
    var top by remember { mutableStateOf(0f) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().mat { Lies(Offset(left.toPx(), top), androidx.compose.ui.geometry.Size(d.w * perMm, d.h * perMm), perMm) }) {
        val beside = maxWidth - left - w - 36.dp >= 96.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale
        Column(Modifier.statusBarsPadding()) {
            bar()
            Text(d.title.replaceFirstChar { it.uppercase() }, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.headlineMedium)
            Text(if (perMm >= life * .985f) "Shown at the size it will print" else "Shown at ${(perMm / life * 100).toInt()}% of the size it will print", Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 16.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            Row(Modifier.padding(start = left, bottom = 34.dp)) {
                Canvas(Modifier.size(w, h).onGloballyPositioned { p -> top = p.parentLayoutCoordinates?.parentLayoutCoordinates?.parentLayoutCoordinates?.localPositionOf(p, Offset.Zero)?.y ?: 0f }.shadow(5.dp).semantics { contentDescription = "Example photo, ${d.size}" }) { docFigure(d, Offset.Zero, size.height, Color(d.background), Color(0xFF9AA7BF), c.outline) }
                if (beside) Column(Modifier.weight(1f).padding(start = 16.dp, end = 20.dp)) { Facts(d) }
            }
        }
    }
    Column(Modifier.padding(horizontal = 20.dp)) {
        if (!beside(d, perMm, density, left)) androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Facts(d) }
        d.note?.let { Text(it, Modifier.padding(top = 14.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
        Spacer(Modifier.height(16.dp))
    }
}
@Composable private fun beside(d: DocSpec, perMm: Float, density: androidx.compose.ui.unit.Density, left: androidx.compose.ui.unit.Dp) =
    androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - left - with(density) { (d.w * perMm).toDp() } - 36.dp >= 96.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale
@Composable private fun Facts(d: DocSpec) {
    Fact("Photo", d.size); Fact("Head", "${com.aps.passportphoto.core.mm(d.headMin)} to ${com.aps.passportphoto.core.mm(d.headMax)} mm"); Fact("Background", d.backgroundName)
    d.online?.let { Fact("Online", "${it.w} × ${it.h} px" + if (it.maxKb in 1..999) (if (it.minKb > 0) ", ${it.minKb} to ${it.maxKb} KB" else ", up to ${it.maxKb} KB") else "") }
}
@Composable private fun Fact(k: String, v: String) = Column(Modifier.padding(bottom = 8.dp)) { Text(k, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(v, style = MaterialTheme.typography.titleSmall) }

@Composable
fun SearchBox(q: String, onChange: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(6.dp)).background(c.surface).border(1.dp, c.outline, RoundedCornerShape(6.dp)).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.search, size = 20.dp, tint = c.onSurfaceVariant); Spacer(Modifier.width(10.dp))
        BasicTextField(q, onChange, Modifier.weight(1f), singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface), cursorBrush = SolidColor(c.primary)) { f -> Box { if (q.isEmpty()) Text("Search country or size", style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant); f() } }
        if (q.isNotEmpty()) IconBtn(Ic.close, "Clear search") { onChange("") }
    }
}

/** A signature is asked for next to the photo by most exam and bank forms. */
@Composable
private fun SignRow(onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp, 46.dp), Alignment.Center) { Box(Modifier.size(42.dp, 26.dp).background(Color.White).border(1.dp, c.outline), Alignment.Center) { Icon(Ic.sign, size = 22.dp, tint = Color(0xFF33405A)) } }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text("Signature", style = MaterialTheme.typography.titleSmall); Text("White paper, exact size", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
        Icon(Ic.next, size = 20.dp, tint = c.onSurfaceVariant)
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
