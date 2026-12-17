package dev.seoyun.dayprint.ui.today

import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.ui.common.ModalSheet
import dev.seoyun.dayprint.ui.edit.CalendarDialog
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.theme.Surface2
import java.time.LocalDate

fun periodText(range: Pair<LocalDate, LocalDate>): String {
    fun LocalDate.text() = "$year.%02d.%02d".format(monthValue, dayOfMonth)
    return if (range.first == range.second) range.first.text() else "${range.first.text()} ~ ${range.second.text()}"
}

// 오늘 탭 기간 필터: 빠른 필터(오늘·이번 주·이번 달·올해) + 시작일~종료일 직접 선택. 아래에서 올라오는 시트
@Composable
fun PeriodFilterSheet(
    current: Pair<LocalDate, LocalDate>?,
    today: LocalDate,
    onPick: (Pair<LocalDate, LocalDate>?) -> Unit,
    onClose: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    val weekStart = today.minusDays((today.dayOfWeek.value % 7).toLong()) // 주는 일요일부터 (모아보기 주 구분과 같게)
    val monthStart = today.withDayOfMonth(1)
    val yearStart = today.withDayOfYear(1)
    val quick = listOf(
        "오늘" to (today to today),
        "이번 주" to (weekStart to weekStart.plusDays(6)),
        "이번 달" to (monthStart to monthStart.plusMonths(1).minusDays(1)),
        "올해" to (yearStart to yearStart.plusYears(1).minusDays(1)),
    )
    if (picking) {
        CalendarDialog(true, current?.first ?: today, current?.second ?: today, { picking = false }) { start, end ->
            picking = false
            onPick(start to end)
        }
    }
    ModalSheet("기간", onClose) {
        Text("빠른 필터", Modifier.padding(top = 4.dp, bottom = 8.dp), color = Muted, fontSize = FontSizes.Caption)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quick.forEach { (label, range) ->
                val on = current == range
                Box(
                    Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(if (on) lerp(Surface, Accent, 0.12f) else Surface2)
                        .clickable { onPick(range) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (on) Accent else Ink, fontSize = FontSizes.Body, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
        Text("기간 선택", Modifier.padding(top = 18.dp, bottom = 8.dp), color = Muted, fontSize = FontSizes.Caption)
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Surface2)
                .clickable { picking = true }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val custom = current != null && quick.none { it.second == current }
            Text(
                if (custom) periodText(current!!) else "시작일 ~ 종료일 고르기",
                color = if (custom) Accent else Muted, fontSize = FontSizes.Body, fontWeight = if (custom) FontWeight.Bold else FontWeight.Medium,
            )
        }
        if (current != null) {
            Text(
                "필터 풀기", Modifier.padding(top = 18.dp, bottom = 6.dp).clickable { onPick(null) },
                color = Bad, fontSize = FontSizes.Body, fontWeight = FontWeight.Medium,
            )
        }
    }
}
