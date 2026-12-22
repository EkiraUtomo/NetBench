package dev.zumhub.netbench.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NetDark = darkColorScheme(
    primary = Color(0xFF8B7CFF),
    onPrimary = Color(0xFF1B1240),
    primaryContainer = Color(0xFF4A3D8F),
    onPrimaryContainer = Color(0xFFE4DFFF),
    secondary = Color(0xFF4FD8EB),
    onSecondary = Color(0xFF00363D),
    secondaryContainer = Color(0xFF114A52),
    onSecondaryContainer = Color(0xFFB8F1FA),
    tertiary = Color(0xFFFFB454),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF6B4310),
    onTertiaryContainer = Color(0xFFFFDDB0),
    error = Color(0xFFFF5470),
    onError = Color(0xFF5C0018),
    errorContainer = Color(0xFF7A1F33),
    onErrorContainer = Color(0xFFFFD9DF),
    background = Color(0xFF0E0B16),
    onBackground = Color(0xFFE8E3F5),
    surface = Color(0xFF171325),
    onSurface = Color(0xFFE8E3F5),
    surfaceVariant = Color(0xFF241E38),
    onSurfaceVariant = Color(0xFFB7AFD0),
    outline = Color(0xFF4A4362),
    outlineVariant = Color(0xFF322B48),
    scrim = Color(0xFF000000)
)

private val NetLight = lightColorScheme(
    primary = Color(0xFF5B4BC4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4DFFF),
    onPrimaryContainer = Color(0xFF1B1240),
    secondary = Color(0xFF007A8C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB8F1FA),
    onSecondaryContainer = Color(0xFF00363D),
    tertiary = Color(0xFF9A6200),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDDB0),
    onTertiaryContainer = Color(0xFF4A2800),
    error = Color(0xFFC2264A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFD9DF),
    onErrorContainer = Color(0xFF5C0018),
    background = Color(0xFFF6F3FF),
    onBackground = Color(0xFF1C1828),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1828),
    surfaceVariant = Color(0xFFEAE4F8),
    onSurfaceVariant = Color(0xFF4A4362),
    outline = Color(0xFF7A7294),
    outlineVariant = Color(0xFFCBC3E0),
    scrim = Color(0xFF000000)
)

private val NetShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp)
)

@Composable
fun NetBenchTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) NetDark else NetLight,
        shapes = NetShapes,
        content = content
    )
}
