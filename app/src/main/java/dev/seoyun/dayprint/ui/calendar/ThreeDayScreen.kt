package dev.seoyun.dayprint.ui.calendar

import dev.seoyun.dayprint.ui.common.ScreenFrame
import androidx.compose.runtime.LaunchedEffect
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Sat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.ui.day.PaintTarget
import dev.seoyun.dayprint.ui.day.end
import dev.seoyun.dayprint.ui.day.target
import dev.seoyun.dayprint.ui.edit.CalendarDialog
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.DayNames
import dev.seoyun.dayprint.ui.today.Header
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayState
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

private const val PAGES = 40000
private const val TODAY_PAGE = PAGES / 2 // 어제·오늘·내일

@Composable
fun ThreeDayScreen(
    viewModel: CalendarViewModel,
    rows: List<TimeBlock>,
    header: TodayState,
    onDay: (LocalDate) -> Unit,
    onSelectView: (CalendarView) -> Unit,
    onToggle: (TaskItem) -> Unit,
    onToggleSubtask: (TaskItem, Subtask) -> Unit,
    onSummary: (Period) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val data by viewModel.data.collectAsState()
    val today = header.today
    val pager = rememberPagerState(
        initialPage = TODAY_PAGE + ChronoUnit.DAYS.between(today, viewModel.day).toInt(),
    ) { PAGES }
    val scope = rememberCoroutineScope()
    val center = today.plusDays((pager.currentPage - TODAY_PAGE).toLong())
    var jumping by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) { viewModel.day = center } // 가운데 날이 고른 날
    val go: (LocalDate) -> Unit = { date ->
        val days = ChronoUnit.DAYS.between(today, date).toInt()
        scope.launch { pager.scrollToPage((TODAY_PAGE + days).coerceIn(0, PAGES - 1)) }
    }
    // 날짜는 한 번 누르면 고르기만, 고른 날을 다시 누르면 이동
    val tap: (LocalDate) -> Unit = { date -> if (date == viewModel.day) onDay(date) else go(date) }
    var filtering by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<Opened?>(null) } // 시트를 연 블록
    val hidden = viewModel.hidden(CalendarView.THREE)
    val now = nowMinute()
    val startHour = (now / 60 - 6).coerceAtLeast(0)
    val scroll = rememberScrollState(with(LocalDensity.current) { (HourHeight * startHour).roundToPx() })

    ScreenFrame {
        val period = Period("3일", center.minusDays(1), center.plusDays(1), hidden)
        val percent = remember(data, period, today) { percentOfProgress(data.progressIn(period, today)) }
        CalendarHeader(header, data, viewModel.day, go, tabs = { ViewTabs(CalendarView.THREE, percent, onSelectView) { onSummary(period) } }) { FilterButton(active = hidden.isNotEmpty()) { filtering = true } }
        val first = center.minusDays(1)
        val last = center.plusDays(1)
        PeriodRow(
            "${first.monthValue}월 ${first.dayOfMonth}일 – ${last.monthValue}월 ${last.dayOfMonth}일",
            if (center != today) "오늘" else null,
            onLabel = { jumping = true },
            onReset = { go(today) },
        )

        HorizontalPager(pager, Modifier.weight(1f), verticalAlignment = Alignment.Top) { page ->
            val middle = today.plusDays((page - TODAY_PAGE).toLong())
            val days = (-1L..1L).map { middle.plusDays(it) }
            val weights = days.map { if (it == today) 2f else 1f }
            val bars = remember(data, middle, today, hidden) { topBars(data, days.first(), 3, today, hidden) }
            val painted = remember(data, rows, middle, today, hidden) {
                days.map { day -> kindsOf(day, today).map { it to data.painted(rows, day, today, it, hidden) } }
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    .background(Surface, RoundedCornerShape(14.dp))
                    .padding(horizontal = 4.dp, vertical = 6.dp), // 주 보기와 같게
            ) {
                Row(Modifier.fillMaxWidth().padding(start = Gutter)) {
                    days.forEachIndexed { i, day ->
                        Column(
                            Modifier.weight(weights[i]).todayTint(day == today).clickable { tap(day) }.padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val color = when {
                                day == today -> Accent
                                day.dayOfWeek.value == 7 -> Bad
                                day.dayOfWeek.value == 6 -> Sat
                                else -> Ink
                            }
                            Row(
                                Modifier.height(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(DayNames[day.dayOfWeek.value - 1], color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                DayMark(day.dayOfMonth, day == viewModel.day, day == today, color)
                            }
                            Row(Modifier.fillMaxWidth()) {
                                kindsOf(day, today).forEach {
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        Text(it.label, color = Muted, fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                // 상단 막대와 아래 시간표는 주 보기와 같은 부품 (기간 → 하루종일 → 따라오는 할일)
                Bars(bars, days.first(), today, weights, data, days.size)
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))

                Row(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
                    Column(Modifier.width(Gutter)) {
                        val current = today in days
                        repeat(24) { hour ->
                            val isNow = current && now / 60 == hour
                            Text(
                                hour.toString().padStart(2, '0'),
                                Modifier.height(HourHeight).padding(top = 3.dp),
                                color = if (isNow) Accent else Muted,
                                fontSize = 9.sp, fontFamily = FontFamily.Monospace,
                                fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                    days.forEachIndexed { i, day ->
                        DayColumn(
                            painted[i],
                            nowMin = if (day == today) now else null,
                            modifier = Modifier.weight(weights[i]),
                        ) { opened = Opened(day, it) }
                    }
                }
            }
        }

        bottomBar()
    }

    opened?.let { OpenedSheet(it, data, rows, header, onToggle, onToggleSubtask) { opened = null } }

    if (filtering) {
        FilterSheet("3일 보기에 표시", data, hidden, { viewModel.hide(CalendarView.THREE, it) }) { filtering = false }
    }

    if (jumping) {
        CalendarDialog(false, center, center, { jumping = false }) { date, _ -> go(date) }
    }
}
