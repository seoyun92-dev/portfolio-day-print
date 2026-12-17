package dev.seoyun.dayprint.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// 시안의 선 아이콘 (24 x 24 기준 SVG 경로)
object IconPath {
    const val PENCIL = "M21.17 6.81a2.83 2.83 0 0 0-4-4L3.84 16.17a2 2 0 0 0-.5.83l-1.32 4.35a.5.5 0 0 0 .62.62l4.35-1.32a2 2 0 0 0 .83-.5z M15 5l4 4"
    const val COPY = "M10 8h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2z M4 16a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2"
    const val PLUS = "M12 5v14 M5 12h14"
    const val ENTER = "M20 4v7a4 4 0 0 1-4 4H4 M9 10l-5 5 5 5"
    const val SEARCH = "M11 3a8 8 0 1 0 0 16a8 8 0 1 0 0-16 M21 21l-4.3-4.3"
    const val FOLDER = "M4 20h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.93a2 2 0 0 1-1.66-.9l-.82-1.2A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13c0 1.1.9 2 2 2z"
    const val MENU = "M3 6h18 M3 12h18 M3 18h18"
    const val CHECK = "M5 12.5l4.5 4.5L19 7"
    const val LEFT = "M15 6l-6 6 6 6"
    const val RIGHT = "M9 6l6 6-6 6"
    const val CLOSE = "M6 6l12 12 M18 6L6 18"
    const val FILTER = "M22 3H2l8 9.46V19l4 2v-8.54z"
    // 타임라인: 왼쪽 세로선 위의 점 셋과 오른쪽 줄 셋
    const val TIMELINE = "M5 4v16 M5 7h.01 M5 12h.01 M5 17h.01 M10 7h10 M10 12h10 M10 17h7"
    const val MINUS = "M6 12h12"
    const val SPLIT = "M5 4.5h14a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-3a1 1 0 0 1 1-1z M5 14.5h14a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-3a1 1 0 0 1 1-1z"
    const val TRASH = "M3 6h18 M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6 M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2 M10 11v6 M14 11v6"
    const val UNDO = "M9 14L4 9l5-5 M4 9h10.5a5.5 5.5 0 0 1 0 11H11"
    const val ERASER = "M7 21h13 M5 11l9-9 7 7-10 10H8l-4-4a2 2 0 0 1 0-3z M9 7l7 7"
    const val CLOCK = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18 M12 7v5l3 2" // 계획
    const val CHECK_CIRCLE = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18 M8 12.5l3 3 5-6" // 실행
    const val BRUSH = "M18.37 2.63 14 7l-1.59-1.59a2 2 0 0 0-2.82 0L8 7l9 9 1.59-1.59a2 2 0 0 0 0-2.82L17 10l4.37-4.37a2.12 2.12 0 1 0-3-3z M9 8c-2 3-4 3.5-7 4l8 10c2-1 6-5 6-7 M14.5 17.5 4.5 15"
    const val PIN = "M12 17v5 M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z"
    const val STACK = "M5 10h14a1 1 0 0 1 1 1v7a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-7a1 1 0 0 1 1-1z M7 7h10 M9 4h6" // 카드 더미 (언젠가에서 뽑기)
    const val UP = "M6 15l6-6 6 6"
    const val DOWN = "M6 9l6 6 6-6"
    const val TODAY = "M6.5 2h11a4.5 4.5 0 0 1 4.5 4.5v11a4.5 4.5 0 0 1-4.5 4.5h-11a4.5 4.5 0 0 1-4.5-4.5v-11a4.5 4.5 0 0 1 4.5-4.5z"
    const val CALENDAR = "M5.5 4.5h13a2.5 2.5 0 0 1 2.5 2.5v11.5a2.5 2.5 0 0 1-2.5 2.5h-13a2.5 2.5 0 0 1-2.5-2.5V7a2.5 2.5 0 0 1 2.5-2.5z M8 2.5v4 M16 2.5v4 M3 10h18"
    const val INBOX = "M22 12h-6l-2 3h-4l-2-3H2 M5.45 5.11L2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"
    const val GEAR = "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6"
    const val SYNC = "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8 M21 3v5h-5 M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16 M8 16H3v5"
    const val HEART = "M2 9.5a5.5 5.5 0 0 1 9.591-3.676 .56 .56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5"
}

@Composable
fun LineIcon(path: String, color: Color, size: Dp = 20.dp, strokeWidth: Float = 2f, modifier: Modifier = Modifier) {
    val shape = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            drawPath(shape, color, style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// 카테고리 표시: 아이콘이 있으면 그 글자(이모티콘), 없으면 색 하트. 크기는 하트와 같게
@Composable
fun CategoryMark(icon: String, color: Color, size: Dp = 13.dp) = CategoryMark(icon, listOf(color), size)

@Composable
fun CategoryMark(icon: String, colors: List<Color>, size: Dp = 13.dp) {
    if (icon.isEmpty()) {
        Heart(colors, size)
    } else {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Text(
                icon, Modifier.wrapContentWidth(unbounded = true),
                fontSize = with(LocalDensity.current) { (size * 0.92f).toSp() }, maxLines = 1, softWrap = false,
            )
        }
    }
}

// 사분면 하트: 1→2→3→4 사분면 순서, 색이 적으면 앞 색부터 반복
@Composable
fun Heart(colors: List<Color>, size: Dp = 13.dp) {
    if (colors.isEmpty()) return
    val shape = remember { PathParser().parsePathString(IconPath.HEART).toPath() }
    val quadrants = listOf(Offset(12f, 0f), Offset(0f, 0f), Offset(0f, 12f), Offset(12f, 12f))
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            // 한 색이면 통째로 칠함. 네 조각으로 나눠 칠하면 경계선이 희미하게 보임
            if (colors.all { it == colors[0] }) {
                drawPath(shape, colors[0])
            } else {
                clipPath(shape) {
                    quadrants.forEachIndexed { i, start ->
                        drawRect(colors[i % colors.size], topLeft = start, size = Size(12f, 12f))
                    }
                }
            }
        }
    }
}
