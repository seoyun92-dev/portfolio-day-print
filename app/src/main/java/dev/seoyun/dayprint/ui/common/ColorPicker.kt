package dev.seoyun.dayprint.ui.common

import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.today.colorOf

private fun hsvOf(hex: String) = FloatArray(3).also { android.graphics.Color.colorToHSV(colorOf(hex).toArgb(), it) }

private fun hexOf(h: Float, s: Float, v: Float) =
    "#%06X".format(0xFFFFFF and android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))

// 색 고르기: 진하기·밝기 판, 색상 막대, 색 코드
@Composable
fun ColorPicker(color: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    // 색상 값은 따로 들고 있음: 검정·흰색에서 색상이 0 으로 돌아가지 않게
    var hue by remember { mutableFloatStateOf(hsvOf(color)[0]) }
    var sat by remember { mutableFloatStateOf(hsvOf(color)[1]) }
    var bright by remember { mutableFloatStateOf(hsvOf(color)[2]) }
    var typed by remember { mutableStateOf<String?>(null) } // 색 코드를 적는 중
    val change by rememberUpdatedState(onChange)

    Column(modifier) {
        // 진하기(가로)·밝기(세로) 판
        val pure = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .picking { x, y ->
                    sat = x
                    bright = 1f - y
                    change(hexOf(hue, sat, bright))
                    typed = null
                },
        ) {
            val radius = CornerRadius(12.dp.toPx())
            drawRoundRect(Brush.horizontalGradient(listOf(Color.White, pure)), cornerRadius = radius)
            drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), cornerRadius = radius)
            knob(Offset(sat * size.width, (1f - bright) * size.height), colorOf(color), 9.dp.toPx())
        }

        // 색상 막대
        Canvas(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(28.dp)
                .picking { x, _ ->
                    hue = x * 359.9f
                    change(hexOf(hue, sat, bright))
                    typed = null
                },
        ) {
            val bar = 16.dp.toPx()
            drawRoundRect(
                Brush.horizontalGradient(
                    listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                ),
                topLeft = Offset(0f, (size.height - bar) / 2),
                size = Size(size.width, bar),
                cornerRadius = CornerRadius(bar / 2),
            )
            knob(Offset(hue / 360f * size.width, size.height / 2), pure, 10.dp.toPx())
        }

        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .drawBehind {
                    val line = 1.dp.toPx()
                    drawRect(Line, Offset(0f, size.height - line), Size(size.width, line))
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("색 코드", Modifier.width(72.dp), color = Muted, fontSize = FontSizes.Body)
            BasicTextField(
                value = typed ?: color.uppercase(),
                onValueChange = { value ->
                    val text = value.take(7)
                    val full = if (text.startsWith("#")) text else "#$text"
                    if (Regex("#[0-9a-fA-F]{6}").matches(full)) {
                        val hsv = hsvOf(full)
                        hue = hsv[0]
                        sat = hsv[1]
                        bright = hsv[2]
                        typed = null
                        change(full.uppercase())
                    } else {
                        typed = text
                    }
                },
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = FontSizes.Title, fontFamily = FontFamily.Monospace),
                cursorBrush = SolidColor(Accent),
            )
        }
    }
}

// 누르거나 끄는 위치를 0~1 로. 시트가 같이 끌려가지 않게 여기서 다 받음
private fun Modifier.picking(onPick: (Float, Float) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        var change = awaitFirstDown()
        while (change.pressed) {
            change.consume()
            onPick((change.position.x / size.width).coerceIn(0f, 1f), (change.position.y / size.height).coerceIn(0f, 1f))
            val id = change.id
            change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: break
        }
        change.consume()
    }
}

private fun DrawScope.knob(center: Offset, color: Color, radius: Float) {
    drawCircle(Color.Black.copy(alpha = 0.35f), radius + 1.dp.toPx(), center)
    drawCircle(Color.White, radius, center)
    drawCircle(color, radius - 2.dp.toPx(), center)
}
