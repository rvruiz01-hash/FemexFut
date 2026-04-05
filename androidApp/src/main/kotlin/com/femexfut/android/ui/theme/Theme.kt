package com.femexfut.android.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Green900 = Color(0xFF1B5E20)
val Green800 = Color(0xFF2E7D32)
val Green700 = Color(0xFF388E3C)
val Green600 = Color(0xFF43A047)
val Green500 = Color(0xFF4CAF50)
val Green400 = Color(0xFF66BB6A)
val Green100 = Color(0xFFC8E6C9)
val Green50 = Color(0xFFE8F5E9)

private val LightColorScheme = lightColorScheme(
    primary = Green800,
    onPrimary = Color.White,
    primaryContainer = Green100,
    onPrimaryContainer = Green900,
    secondary = Green600,
    onSecondary = Color.White,
    secondaryContainer = Green50,
    background = Color(0xFFF5F5F5),
    surface = Color.White,
    onBackground = Color(0xFF212121),
    onSurface = Color(0xFF212121),
    error = Color(0xFFB00020),
    onError = Color.White,
)

@Composable
fun FemexFutTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography(),
        content = content
    )
}
