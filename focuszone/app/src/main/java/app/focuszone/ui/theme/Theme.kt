package app.focuszone.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.focuszone.core.ThemeMode

private val DarkColors = darkColorScheme(
    primary = FocusBlue,
    onPrimary = Color.White,
    primaryContainer = FocusBlueDeep,
    onPrimaryContainer = Color(0xFFF3F6FF),
    secondary = FocusCyan,
    onSecondary = Color(0xFF00151A),
    background = FocusBackground,
    onBackground = Color(0xFFF3F6FF),
    surface = FocusSurface,
    onSurface = Color(0xFFF3F6FF),
    surfaceVariant = FocusSurfaceHigh,
    onSurfaceVariant = Color(0xFF929CB2),
    outline = Color(0x33FFFFFF),
    outlineVariant = Color(0x1FFFFFFF),
    error = FocusRed,
    onError = Color.White,
    tertiary = FocusGreen,
    onTertiary = Color(0xFF002116),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0A1B4D),
    secondary = Color(0xFF00687A),
    onSecondary = Color.White,
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF101422),
    surface = Color.White,
    onSurface = Color(0xFF101422),
    surfaceVariant = Color(0xFFEDF0F7),
    onSurfaceVariant = Color(0xFF4B5468),
    outline = Color(0x33000000),
    outlineVariant = Color(0x1A000000),
    error = Color(0xFFC4162A),
    onError = Color.White,
    tertiary = Color(0xFF007A55),
    onTertiary = Color.White,
)

@Composable
fun FocusZoneTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = FocusTypography,
        content = content,
    )
}
