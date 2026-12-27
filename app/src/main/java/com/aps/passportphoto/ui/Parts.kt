package com.aps.passportphoto.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One family of line icons, drawn on a 24 unit grid. */
object Ic {
    private fun of(name: String, vararg d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        d.forEach { addPath(addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) } }.build()
    val back = of("back", "M15 5l-7 7 7 7"); val next = of("next", "M9 5l7 7-7 7"); val down = of("down", "M6 9l6 6 6-6")
    val close = of("close", "M6 6l12 12M18 6L6 18"); val check = of("check", "M5 12.5l4.5 4.5L19 7.5")
    val warn = of("warn", "M12 4L2.8 19.5h18.4z", "M12 10v4M12 16.8v.1"); val undo = of("undo", "M8 5L4 9l4 4", "M4 9h10a5.5 5.5 0 0 1 0 11h-3")
    val redo = of("redo", "M16 5l4 4-4 4", "M20 9H10a5.5 5.5 0 0 0 0 11h3")
    val camera = of("camera", "M4 8h3.5L9 5.5h6L16.5 8H20a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1z", "M8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0")
    val gallery = of("gallery", "M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z", "M4 16l4.5-4.5 4 4L15 13l5 5", "M14.5 8.5v.1")
    val search = of("search", "M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0", "M16 16l4.5 4.5")
    val move = of("move", "M4 9V5a1 1 0 0 1 1-1h4M15 4h4a1 1 0 0 1 1 1v4M20 15v4a1 1 0 0 1-1 1h-4M9 20H5a1 1 0 0 1-1-1v-4", "M9.2 10.5a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0", "M7.5 17c.7-2 2.4-3 4.500-3s3.800 1 4.500 3")
    val backdrop = of("backdrop", "M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z", "M4 13L13 4M4 19.500L10 13.500M15 8.500L19.500 4")
    val light = of("light", "M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0", "M12 3v2M12 19v2M3 12h2M19 12h2M5.600 5.600l1.400 1.400M17 17l1.400 1.400M18.400 5.600L17 7M7 17l-1.400 1.400")
    val retouch = of("retouch", "M10 5l1.700 4.800L16.500 11.500l-4.800 1.700L10 18l-1.700-4.800L3.500 11.500l4.800-1.700z", "M18 3.500v4M16 5.500h4M18.500 16v3M17 17.500h3")
    val attire = of("attire", "M9 4L4 7v13h16V7l-5-3", "M9 4l3 4 3-4", "M12 8l-1.500 2.500L12 19l1.500-8.500z")
    val text = of("text", "M5 7V5h14v2M12 5v14M9.500 19h5"); val brush = of("brush", "M20 4c-5 2-8.500 5.500-10.500 9.500l2 2C15.500 13.500 18.500 9.500 20 4z", "M9 14.500c-2 0-3 1.200-3 3 0 1.200-.8 2-2 2.300 3 1 6.800.2 7.200-3")
    val share = of("share", "M12 15V4M8 7.500L12 4l4 3.500", "M6 12v7a1 1 0 0 0 1 1h10a1 1 0 0 0 1-1v-7"); val save = of("save", "M12 4v11M8 11.500l4 3.500 4-3.500", "M5 19.500h14")
    val print = of("print", "M7 9V4h10v5M7 17H4.500V10a1 1 0 0 1 1-1h13a1 1 0 0 1 1 1v7H17", "M7 14h10v6H7z"); val dark = of("dark", "M20 14.500A8.500 8.500 0 0 1 9.500 4a8.500 8.500 0 1 0 10.500 10.500z")
    val phone = of("phone", "M8 3h8a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z", "M11 18h2"); val minus = of("minus", "M6 12h12"); val plus = of("plus", "M6 12h12M12 6v12")
}

@Composable fun Icon(i: ImageVector, label: String? = null, size: Dp = 24.dp, tint: Color = LocalContentColor.current) = androidx.compose.material3.Icon(i, label, Modifier.size(size), tint)

/** Changes between light and dark; set once at the top of the app. */
val LocalFlip = androidx.compose.runtime.staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
fun ThemeBtn() {
    val dark = MaterialTheme.colorScheme.background.let { it.red + it.green + it.blue } < 1f; val flip = LocalFlip.current
    IconBtn(if (dark) Ic.light else Ic.dark, if (dark) "Use the light theme" else "Use the dark theme") { flip(!dark) }
}

@Composable
fun IconBtn(i: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick).alpha(if (enabled) 1f else .3f), Alignment.Center) { Icon(i, label) }

@Composable
fun BigButton(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(onClick, modifier.heightIn(min = 54.dp), enabled, RoundedCornerShape(6.dp), if (primary) c.primary else c.surface, if (primary) c.onPrimary else c.onSurface, border = if (primary) null else BorderStroke(1.dp, c.outline)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp).alpha(if (enabled) 1f else .45f), Arrangement.Center, Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, size = 21.dp); Spacer(Modifier.width(9.dp)) }
            Text(text, maxLines = 1, softWrap = false, fontSize = MaterialTheme.typography.labelLarge.fontSize * (androidx.compose.ui.platform.LocalDensity.current.fontScale.let { it.coerceAtMost(1.1f) / it }), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/** A pill that can be on or off. */
@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(modifier.heightIn(min = 42.dp).clip(RoundedCornerShape(6.dp)).background(if (on) c.primaryContainer else c.surfaceVariant).then(if (on) Modifier.border(1.5.dp, c.primary, RoundedCornerShape(6.dp)) else Modifier)
        .clickable(role = Role.Tab, onClick = onClick).semantics { selected = on }.padding(horizontal = 14.dp, vertical = 10.dp), Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (on) c.onPrimaryContainer else c.onSurface, maxLines = 1)
    }
}

@Composable
fun Segments(items: List<String>, at: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(c.surfaceVariant).padding(4.dp)) {
        items.forEachIndexed { i, t ->
            Box(Modifier.weight(1f).heightIn(min = 42.dp).clip(RoundedCornerShape(4.dp)).background(if (i == at) c.surfaceBright else Color.Transparent).clickable(role = Role.Tab) { onPick(i) }.semantics { selected = i == at }.padding(8.dp), Alignment.Center) {
                Text(t, style = MaterialTheme.typography.labelLarge, color = if (i == at) c.onSurface else c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A labelled slider. Tapping the value puts it back to where it started. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Dial(label: String, value: Float, range: ClosedFloatingPointRange<Float>, zero: Float, show: (Float) -> String, onEnd: () -> Unit = {}, onChange: (Float) -> Unit) {
    val c = MaterialTheme.colorScheme; val moved = kotlin.math.abs(value - zero) > .0005f
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text(show(value), Modifier.clip(RoundedCornerShape(4.dp)).clickable(moved, onClickLabel = "Reset $label") { onChange(zero); onEnd() }.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = if (moved) c.primary else c.onSurfaceVariant)
        }
        val ix = remember { MutableInteractionSource() }
        val colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary, inactiveTrackColor = c.outline)
        Slider(value.coerceIn(range), onChange, Modifier.fillMaxWidth().height(36.dp).semantics { contentDescription = label }, valueRange = range, onValueChangeFinished = onEnd, interactionSource = ix, colors = colors,
            thumb = { Box(Modifier.size(22.dp).background(c.surface, CircleShape).padding(2.dp).background(c.primary, CircleShape)) },
            track = { s ->
                // filled from the starting point, so "lighter" and "darker" read differently at a glance
                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    fun x(v: Float) = (v - range.start) / (range.endInclusive - range.start) * size.width
                    val y = size.height / 2; drawLine(c.outline, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), size.height, StrokeCap.Round)
                    drawLine(c.primary, androidx.compose.ui.geometry.Offset(x(zero.coerceIn(range)), y), androidx.compose.ui.geometry.Offset(x(s.value), y), size.height, StrokeCap.Round)
                }
            })
    }
}
fun percent(v: Float) = "${(v * 100).toInt()}%"
fun signed(v: Float) = (v * 100).toInt().let { if (it > 0) "+$it" else "$it" }

@Composable
fun Swatches(colors: List<Pair<String, Int>>, at: Int, onPick: (Int) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
    val c = MaterialTheme.colorScheme
    colors.forEach { (name, v) ->
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.RadioButton) { onPick(v) }.semantics { contentDescription = name; selected = v == at }.then(if (v == at) Modifier.border(2.5.dp, c.primary, CircleShape) else Modifier).padding(6.dp).background(Color(v), CircleShape).border(1.dp, c.outline, CircleShape))
    }
}

@Composable
fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Switch) { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    Switch(on, null, colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant, uncheckedBorderColor = MaterialTheme.colorScheme.outline, uncheckedThumbColor = LocalExtra.current.quiet))
}

/** Stops taps from reaching what is underneath. */
fun Modifier.swallow() = pointerInput(Unit) { detectTapGestures { } }
