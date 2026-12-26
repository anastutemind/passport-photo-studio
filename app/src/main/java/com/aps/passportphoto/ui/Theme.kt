package com.aps.passportphoto.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aps.passportphoto.R

val Figtree = FontFamily(Font(R.font.figtree_regular, FontWeight.Normal), Font(R.font.figtree_medium, FontWeight.Medium), Font(R.font.figtree_semibold, FontWeight.SemiBold), Font(R.font.figtree_bold, FontWeight.Bold))

/** Colours with a meaning the standard scheme has no place for. */
class Extra(val good: Color, val warn: Color, val bad: Color, val table: Color, val line: Color, val quiet: Color)
val LocalExtra = staticCompositionLocalOf { Extra(Color.Green, Color.Yellow, Color.Red, Color.Gray, Color.Gray, Color.Gray) }

private val Light = lightColorScheme(
    primary = Color(0xFF1F4FD8), onPrimary = Color.White, primaryContainer = Color(0xFFE1E9FF), onPrimaryContainer = Color(0xFF12308A),
    background = Color(0xFFF6F7F9), onBackground = Color(0xFF111A2C), surface = Color.White, onSurface = Color(0xFF111A2C),
    surfaceVariant = Color(0xFFECEFF4), onSurfaceVariant = Color(0xFF566079), outline = Color(0xFFD5DAE4), outlineVariant = Color(0xFFE4E8EF),
    surfaceContainer = Color.White, surfaceContainerLow = Color.White, surfaceContainerHigh = Color(0xFFF0F2F6), error = Color(0xFFBE2C2C), inverseSurface = Color(0xFF1B2436), inverseOnSurface = Color(0xFFF1F4FA),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF8FAEFF), onPrimary = Color(0xFF0A1C52), primaryContainer = Color(0xFF223469), onPrimaryContainer = Color(0xFFDCE5FF),
    background = Color(0xFF0E1218), onBackground = Color(0xFFE9ECF3), surface = Color(0xFF171C25), onSurface = Color(0xFFE9ECF3),
    surfaceVariant = Color(0xFF232A36), onSurfaceVariant = Color(0xFFA3ADC0), outline = Color(0xFF353E4D), outlineVariant = Color(0xFF272F3C),
    surfaceContainer = Color(0xFF171C25), surfaceContainerLow = Color(0xFF171C25), surfaceContainerHigh = Color(0xFF202733), error = Color(0xFFFF9A92), inverseSurface = Color(0xFFE6EBF5), inverseOnSurface = Color(0xFF161E2E),
)
private fun s(size: Int, line: Int, w: FontWeight, track: Double = 0.0) = TextStyle(fontFamily = Figtree, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = track.sp)
private val Type = Typography(
    headlineLarge = s(32, 37, FontWeight.Bold, -.6), headlineMedium = s(26, 31, FontWeight.Bold, -.4), headlineSmall = s(22, 27, FontWeight.Bold, -.2),
    titleLarge = s(20, 25, FontWeight.SemiBold, -.1), titleMedium = s(17, 22, FontWeight.SemiBold), titleSmall = s(15, 20, FontWeight.SemiBold),
    bodyLarge = s(16, 23, FontWeight.Normal), bodyMedium = s(15, 21, FontWeight.Normal), bodySmall = s(13, 18, FontWeight.Normal),
    labelLarge = s(15, 20, FontWeight.SemiBold), labelMedium = s(13, 17, FontWeight.Medium), labelSmall = s(12, 15, FontWeight.Medium),
)

@Composable
fun StudioTheme(dark: Boolean, content: @Composable () -> Unit) {
    val e = if (dark) Extra(Color(0xFF6FD39B), Color(0xFFF2C063), Color(0xFFFF9A92), Color(0xFF07090D), Color(0xFF272F3C), Color(0xFF7D879B))
    else Extra(Color(0xFF17804A), Color(0xFF9A6200), Color(0xFFBE2C2C), Color(0xFFDDE2EA), Color(0xFFE4E8EF), Color(0xFF7A849A))
    CompositionLocalProvider(LocalExtra provides e) { MaterialTheme(if (dark) Dark else Light, typography = Type, content = content) }
}
