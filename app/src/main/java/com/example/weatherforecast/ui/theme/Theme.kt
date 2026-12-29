package com.example.weatherforecast.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 只有浅色主题：不读取系统深色设置，也不使用动态取色，
 * 以保证深蓝主色在任何设备上表现一致。
 */
private val LightColorScheme = lightColorScheme(
    primary = DeepBlue,
    onPrimary = Color.White,
    primaryContainer = DeepBlueContainer,
    onPrimaryContainer = OnDeepBlueContainer,
    secondary = Slate,
    onSecondary = Color.White,
    background = Cloud,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = DeepBlueContainer,
    onSurfaceVariant = Muted,
    surfaceContainerHigh = DeepBlueContainer,
    outline = Outline,
    outlineVariant = Outline,
    error = Color(0xFFB3261E),
    onError = Color.White
)

@Composable
fun WeatherForecastTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        content = content
    )
}
