package dev.seoyun.dayprint.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// 우선 밝은 화면만. 배경 화면 색을 따라가는 기능(dynamic color)은 보라 콘셉트를 위해 끔
private val Colors = lightColorScheme(
    primary = Accent,
    background = Bg,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    onSurfaceVariant = Muted,
    // 날짜·시간 고르기 창 배경
    surfaceContainer = Surface,
    surfaceContainerHigh = Surface,
    surfaceContainerHighest = Surface2,
)

@Composable
fun DayprintTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Typography, content = content)
}
