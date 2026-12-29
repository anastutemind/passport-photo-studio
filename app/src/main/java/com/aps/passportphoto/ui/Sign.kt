package com.aps.passportphoto.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aps.passportphoto.*
import com.aps.passportphoto.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The finished file itself, opened again, so what is shown is exactly what the form will get. */
class Finished(val image: ImageBitmap, val spec: OnlineSpec, val bytes: Int, val fits: Boolean)

/** Makes the file again a moment after anything in [keys] changes. */
@Composable
fun finished(spec: OnlineSpec, vararg keys: Any?, make: suspend () -> Pair<Output, Jpeg.Result>): Finished? {
    val f by produceState<Finished?>(null, spec, *keys) {
        delay(250); if (!spec.valid) { value = null; return@produceState }
        value = try { withContext(Dispatchers.Default) { val (o, r) = make(); Finished(android.graphics.BitmapFactory.decodeByteArray(o.bytes, 0, o.bytes.size).asImageBitmap(), spec, o.bytes.size, r.fits) } }
        catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { null }
    }
    return f
}

/** The four numbers a form gives: width, height, least and most KB. */
@Composable
fun FormNumbers(typed: List<String>, onChange: (List<String>) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    @Composable fun RowScope.num(i: Int, label: String) = OutlinedTextField(typed[i], { t -> onChange(typed.toMutableList().also { it[i] = t.filter(Char::isDigit).take(5) }) }, Modifier.weight(1f), singleLine = true,
        label = { Text(label, maxLines = 1) }, shape = RoundedCornerShape(6.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { num(0, "Width px"); num(1, "Height px") }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { num(2, "Min KB"); num(3, "Max KB") }
    val o = OnlineSpec.typed(typed)
    val wrong = when { o.maxKb in 1..o.minKb -> "Min KB has to be smaller than Max KB."; !o.valid -> "Width and height can be 50 to 4000 pixels."; else -> null }
    if (wrong != null) Text(wrong, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.bad)
}

/** The file on the mat, with its real numbers under it. */
@Composable
fun FilePreview(f: Finished?, label: String, height: androidx.compose.ui.unit.Dp) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(Modifier.fillMaxWidth().height(height).mat(rule = false) { Lies(Offset.Zero, size, size.width / 90f) }.padding(18.dp), Alignment.Center) {
        f?.let { Image(it.image, label, Modifier.aspectRatio(it.spec.w.toFloat() / it.spec.h, it.spec.w * 130 < it.spec.h * 300).shadow(2.dp), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds) }
    }
    Text(when { f == null -> " "; f.fits -> "${f.spec.w} × ${f.spec.h} px, ${kb(f.bytes)} KB"; else -> "That size can't fit in ${f.spec.maxKb} KB. Use fewer pixels." },
        style = MaterialTheme.typography.titleSmall, color = if (f?.fits == false) LocalExtra.current.bad else MaterialTheme.colorScheme.onSurface)
}
/** As a file manager shows it. */
fun kb(bytes: Int) = Math.round(bytes / 1024f).coerceAtLeast(1)

@Composable
fun SignScreen(vm: EditorViewModel, onCamera: () -> Unit, onPick: () -> Unit) {
    val c = MaterialTheme.colorScheme; val ctx = LocalContext.current; val s = vm.signed
    var typed by rememberSaveable { mutableStateOf(OnlineSpec.signature.typed()) }; val spec = OnlineSpec.typed(typed)
    val file = if (s == null) null else finished(spec, s, vm.ink) { vm.signature(spec) }
    val ready = vm.busy == null && file?.fits == true && file.spec == spec
    Column(Modifier.fillMaxSize().background(c.background)) {
        Bar("Signature", vm::closeSign)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp, 14.dp), Arrangement.spacedBy(16.dp)) {
            if (s == null) {
                Box(Modifier.fillMaxWidth().height(180.dp).mat(rule = false) { Lies(Offset.Zero, size, size.width / 90f) }, Alignment.Center) { Icon(Ic.sign, size = 72.dp, tint = c.onSurfaceVariant) }
                Text("Sign on plain white paper", style = MaterialTheme.typography.titleLarge)
                Text("Use a dark pen and take the photo from straight above. The paper is made white and the file gets the size your form asks for.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            } else {
                FilePreview(file, "Your signature", 170.dp)
                Segments(listOf("As written", "Black", "Blue"), vm.ink) { vm.pickInk(it) }
                Dial("Keep faint strokes", vm.inkStrength, 0f..1f, .5f, ::percent) { vm.keepFaint(it) }
                Column { Text("File for uploading", style = MaterialTheme.typography.titleMedium); Text("Filled in with common limits. Change them if your form says otherwise.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
                FormNumbers(typed) { typed = it }
            }
        }
        HorizontalDivider(color = c.outlineVariant)
        Column(Modifier.background(c.surface).navigationBarsPadding().imePadding().padding(16.dp, 12.dp), Arrangement.spacedBy(10.dp)) {
            if (s != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton("Save", Ic.save, Modifier.weight(1f), enabled = ready) { vm.run("Saving") { val (f, _) = vm.signature(spec); val at = withContext(Dispatchers.IO) { Exporter.save(ctx, f) }; vm.say("Saved to ${at.where}", at) } }
                BigButton("Share", Ic.share, Modifier.weight(1f), false, ready) { vm.run("Preparing") { val (f, _) = vm.signature(spec); Exporter.share(ctx, f) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton("Choose photo", Ic.gallery, Modifier.weight(1f), s == null, vm.busy == null, onPick)
                BigButton("Take photo", Ic.camera, Modifier.weight(1f), false, vm.busy == null, onCamera)
            }
        }
    }
}
