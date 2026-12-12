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
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted

enum class CalendarView { YEAR, MONTH, WEEK, THREE, DAY }

@Composable
fun ViewTabs(current: CalendarView, percent: Int, onSelect: (CalendarView) -> Unit, onPercent: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .drawBehind { drawRect(Line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("년", "월", "주", "3일", "일").zip(CalendarView.entries).forEach { (name, view) ->
            val selected = view == current
            Text(
                name,
                Modifier
                    .clickable { onSelect(view) }
                    .drawBehind {
                        if (selected) drawRect(Ink, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
                    }
                    .padding(vertical = 8.dp),
                color = if (selected) Ink else Muted,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
        Box(Modifier.weight(1f))
        Text(
            "$percent%",
            Modifier
                .clickable(enabled = onPercent != null) { onPercent?.invoke() }
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
            color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
        )
    }
}
