package com.aps.passportphoto.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme

/** Where a photo or a sheet of paper lies on the mat, and how many pixels stand for one of its millimetres. */
class Lies(val at: Offset, val size: Size, val perMm: Float)

/** Pixels in a real millimetre of this screen. Some phones report a wrong density, so an unlikely one is ignored. */
@Composable
fun screenPerMm(): Float {
    val m = LocalContext.current.resources.displayMetrics
    return remember(m.xdpi, m.densityDpi) { (if (m.xdpi / m.densityDpi in .75f..1.35f) m.xdpi else m.densityDpi.toFloat()) / 25.4f }
}

/**
 * A cutting mat behind whatever is being measured: squares of 5 mm lined up with its corner, and
 * a millimetre rule along its left and lower edges, all in the scale the thing itself is drawn in.
 */
@Composable
fun Modifier.mat(rule: Boolean = true, lies: DrawScope.() -> Lies?): Modifier {
    val x = LocalExtra.current; val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val measure = rememberTextMeasurer(); val label = MaterialTheme.typography.labelSmall.copy(color = ink, fontSize = 11.sp, lineHeight = 12.sp)
    return clipToBounds().drawBehind {
        drawRect(x.mat)
        val l = lies() ?: return@drawBehind
        // squares of 5 mm, or of 10 and more when they would crowd together
        var step = 5; while (step * l.perMm < 9.dp.toPx()) step *= 2
        fun lines(from: Float, end: Float, draw: (Float, Boolean) -> Unit) { var i = -((from / (step * l.perMm)).toInt()); while (from + i * step * l.perMm < end) { draw(from + i * step * l.perMm, i % 2 == 0); i++ } }
        lines(l.at.x, size.width) { p, strong -> drawLine(x.matLine.copy(alpha = x.matLine.alpha * if (strong) 1f else .5f), Offset(p, 0f), Offset(p, size.height), 1.dp.toPx()) }
        lines(l.at.y, size.height) { p, strong -> drawLine(x.matLine.copy(alpha = x.matLine.alpha * if (strong) 1f else .5f), Offset(0f, p), Offset(size.width, p), 1.dp.toPx()) }
        if (!rule) return@drawBehind
        val fine = if (l.perMm > 3.5.dp.toPx()) 1 else if (l.perMm > 1.2.dp.toPx()) 5 else 10; val gap = 3.dp.toPx()
        val every = if (l.perMm * 10 > 22.dp.toPx()) 10 else if (l.perMm * 20 > 22.dp.toPx()) 20 else 50
        fun side(length: Float, draw: (Int, Float) -> Unit) { var m = 0; while (m <= length / l.perMm + .01f) { draw(m, (if (m % 10 == 0) 9.dp else if (m % 5 == 0) 6.dp else 3.5.dp).toPx()); m += fine } }
        side(l.size.width) { m, t -> val p = l.at.x + m * l.perMm; val y = l.at.y + l.size.height + gap; drawLine(ink, Offset(p, y), Offset(p, y + t), 1.dp.toPx())
            if (m % every == 0) { val n = measure.measure("$m", label); drawText(n, topLeft = Offset(p - n.size.width / 2f, y + 10.dp.toPx())) } }
        side(l.size.height) { m, t -> val p = l.at.y + l.size.height - m * l.perMm; val q = l.at.x - gap; drawLine(ink, Offset(q, p), Offset(q - t, p), 1.dp.toPx())
            if (m % every == 0 && m > 0) { val n = measure.measure("$m", label); drawText(n, topLeft = Offset(q - 12.dp.toPx() - n.size.width, p - n.size.height / 2f)) } }
    }
}
