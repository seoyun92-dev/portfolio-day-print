package dev.seoyun.dayprint.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

// 형광펜 모양 한 곳: 검색 하이라이트(TaskCard)와 D-day 고르기(DdaySheet)가 같이 씀. 모두 글자 한 줄 높이에 대한 비율이라 글자 크기가 달라도 같게 보임
object MarkerStyle {
    const val HEIGHT = 0.5f // 띠 높이
    const val SLANT = 0.25f // 윗변이 오른쪽으로 밀리는 만큼 (높이의 절반 = 기울기 일정)
    const val OUT = 0.22f // 글자 양옆으로 나가는 만큼
    const val BOTTOM_INSET = 0.08f // 줄 아래 끝에서 띄우는 만큼
}

// 글자 줄(아래 끝 lineBottom, 높이 lineHeight)의 가로 left..right 뒤에 기울어진 띠를 그림
fun DrawScope.drawMarker(left: Float, right: Float, lineBottom: Float, lineHeight: Float, color: Color) {
    val bottom = lineBottom - lineHeight * MarkerStyle.BOTTOM_INSET
    val top = bottom - lineHeight * MarkerStyle.HEIGHT
    val slant = lineHeight * MarkerStyle.SLANT
    val out = lineHeight * MarkerStyle.OUT
    val path = Path().apply {
        moveTo(left - out + slant, top)
        lineTo(right + out, top)
        lineTo(right + out - slant, bottom)
        lineTo(left - out, bottom)
        close()
    }
    drawPath(path, color)
}
