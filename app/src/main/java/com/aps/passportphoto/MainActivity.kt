package com.aps.passportphoto

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aps.passportphoto.ui.*
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: EditorViewModel = viewModel()
            val dark = when (vm.theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark, vm.screen) {
                val clear = android.graphics.Color.TRANSPARENT
                val bar = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(bar, bar)
            }
            StudioTheme(dark) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { androidx.compose.runtime.CompositionLocalProvider(com.aps.passportphoto.ui.LocalFlip provides { d -> vm.pickTheme(if (d) 2 else 1) }) { App(vm) } } }
        }
    }
}

@Composable
private fun App(vm: EditorViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { u -> vm.load(u) } }
    // saved, because the phone may close this app while the camera is open
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) shot?.let { vm.load(Uri.parse(it), camera = true) }; shot = null }
    val onPick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val onCamera = { val u = Exporter.uri(ctx, Exporter.cameraFile(ctx)); shot = u.toString(); try { camera.launch(u) } catch (e: android.content.ActivityNotFoundException) { vm.message = "No camera app was found on this phone." } }
    var leave by rememberSaveable { mutableStateOf(false) }

    BackHandler(vm.screen != Screen.HOME) { when (vm.screen) { Screen.TOUCH -> vm.closeTouch(true); Screen.SAVE -> vm.screen = Screen.EDIT; else -> if (vm.canUndo) leave = true else vm.home() } }
    Box(Modifier.fillMaxSize()) {
        when (vm.screen) {
            Screen.HOME -> Home(vm, onCamera, onPick)
            Screen.EDIT -> Editor(vm, { if (vm.canUndo) leave = true else vm.home() }, onPick, onCamera)
            Screen.TOUCH -> TouchScreen(vm)
            Screen.SAVE -> SaveScreen(vm)
        }
        vm.busy?.let { t ->
            Surface(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.inverseSurface, shadowElevation = 6.dp) {
                Row(Modifier.padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    val p = vm.progress; val tint = MaterialTheme.colorScheme.inverseOnSurface
                    if (p != null) CircularProgressIndicator({ p }, Modifier.size(20.dp), tint, 2.5.dp, tint.copy(alpha = .25f)) else CircularProgressIndicator(Modifier.size(20.dp), tint, 2.5.dp)
                    Text(if (p != null) "$t, ${(p * 100).toInt()}%" else t, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        vm.message?.let { m ->
            LaunchedEffect(m) { delay(4200); if (vm.message == m) vm.message = null }
            Surface({ vm.message = null }, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp, 0.dp, 20.dp, 96.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.inverseSurface, shadowElevation = 6.dp) { Text(m, Modifier.padding(18.dp, 13.dp), style = MaterialTheme.typography.bodyMedium) }
        }
        if (leave) AlertDialog({ leave = false }, { TextButton({ leave = false; vm.home() }) { Text("Discard") } }, dismissButton = { TextButton({ leave = false }) { Text("Keep editing") } }, title = { Text("Discard this photo?") }, text = { Text("Your changes will be lost. Files you already saved are safe.") })
    }
}
