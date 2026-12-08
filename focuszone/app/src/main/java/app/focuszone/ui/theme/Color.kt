package app.focuszone.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val FocusBackground = Color(0xFF07090E)
val FocusBackgroundElevated = Color(0xFF0C1018)
val FocusSurface = Color(0xFF121722)
val FocusSurfaceHigh = Color(0xFF181E2C)
val FocusBorder: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
val FocusBorderStrong: Color @Composable get() = MaterialTheme.colorScheme.outline

val FocusBlue = Color(0xFF2F6BFF)
val FocusBlueBright = Color(0xFF6E9BFF)
val FocusBlueDeep = Color(0xFF0B2C86)
val FocusCyan = Color(0xFF5EE7FF)

val FocusText: Color @Composable get() = MaterialTheme.colorScheme.onSurface
val FocusTextMuted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val FocusTextFaint: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f)

val FocusGreen = Color(0xFF43E0A4)
val FocusAmber = Color(0xFFFFC46B)
val FocusRed = Color(0xFFFF5D6C)
val FocusRedDeep = Color(0xFF3A0E18)
