package dev.seoyun.dayprint.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.today.TabArea
import dev.seoyun.dayprint.ui.today.TabBar
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted

enum class CalendarView { YEAR, MONTH, WEEK, THREE, DAY }

// 보기 전환 탭. 오늘 탭 필터 탭과 같은 TabArea/TabBar 로 그림
@Composable
fun ViewTabs(current: CalendarView, percent: Int, onSelect: (CalendarView) -> Unit, onPercent: (() -> Unit)? = null) {
    TabArea {
        TabBar(
            items = listOf("년", "월", "주", "3일", "일").zip(CalendarView.entries).map { (name, view) -> view to name },
            selected = { it == current },
            onSelect = onSelect,
            trailing = {
                Text(
                    "$percent%",
                    Modifier
                        .clickable(enabled = onPercent != null) { onPercent?.invoke() }
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                    color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                )
            },
        )
    }
}
