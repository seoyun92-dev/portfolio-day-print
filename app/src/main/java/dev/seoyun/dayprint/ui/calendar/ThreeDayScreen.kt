package dev.seoyun.dayprint.ui.calendar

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
private val HourHeight = 27.dp
private val Gutter = 22.dp
private val Gap = 6.dp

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

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        CalendarHeader(header, data, viewModel.day, go) { FilterButton(active = hidden.isNotEmpty()) { filtering = true } }
        val period = Period("3일", center.minusDays(1), center.plusDays(1), hidden)
        val percent = remember(data, period, today) { percentOfProgress(data.progressIn(period, today)) }
        ViewTabs(CalendarView.THREE, percent, onSelectView) { onSummary(period) }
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
            val painted = remember(data, rows, middle, today, hidden) {
                days.map { day -> kindsOf(day, today).map { it to data.painted(rows, day, today, it, hidden) } }
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    .background(Surface, RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = Gutter), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    days.forEachIndexed { i, day ->
                        Column(
                            Modifier.weight(weights[i]).clickable { tap(day) }.padding(vertical = 3.dp),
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
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(DayNames[day.dayOfWeek.value - 1], color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                DayMark(day.dayOfMonth, day == viewModel.day, day == today, color)
                            }
                            Row(Modifier.fillMaxWidth()) {
                                kindsOf(day, today).forEach {
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        Text(it.label, color = Muted, fontSize = 10.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))

                Row(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
                    horizontalArrangement = Arrangement.spacedBy(Gap),
                ) {
                    // 시간 숫자 뒤의 간격까지 합쳐 머리의 들여쓰기와 같게
                    Column(Modifier.width(Gutter - Gap)) {
                        val current = today in days
                        repeat(24) { hour ->
                            val isNow = current && now / 60 == hour
                            Text(
                                hour.toString().padStart(2, '0'),
                                Modifier.height(HourHeight).padding(top = 6.dp),
                                color = if (isNow) Accent else Muted,
                                fontSize = 9.5.sp, fontFamily = FontFamily.Monospace,
                                fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                    days.forEachIndexed { i, day ->
                        Row(
                            Modifier
                                .weight(weights[i])
                                // 날짜 사이 구분선은 칸 간격 가운데에
                                .drawBehind {
                                    if (i > 0) {
                                        val x = -(Gap / 2).toPx()
                                        drawLine(Line, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                                    }
                                },
                            horizontalArrangement = Arrangement.spacedBy(Gap),
                        ) {
                            painted[i].forEach { (kind, blocks) ->
                                Strip(kind, blocks, if (day == today) now else null, Modifier.weight(1f)) { opened = Opened(day, it) }
                            }
                        }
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

// 일 보기처럼 한 줄이 1시간. 이름 없이 색만
@Composable
private fun Strip(kind: BlockKind, blocks: List<Painted>, nowMin: Int?, modifier: Modifier, onOpen: (PaintTarget) -> Unit) {
    val open by rememberUpdatedState(onOpen)
    Box(
        modifier
            .height(HourHeight * 24)
            .pointerInput(blocks) {
                detectTapGestures { position ->
                    val hour = (position.y / HourHeight.toPx()).toInt().coerceIn(0, 23)
                    val minute = hour * 60 + (position.x / size.width * 60).toInt().coerceIn(0, 59)
                    blocks.at(minute)?.let { open(it.block.target) }
                }
            }
            .drawBehind {
                val row = HourHeight.toPx()
                val inset = 4.dp.toPx()
                val radius = CornerRadius(3.dp.toPx())
                val gap = 1.dp.toPx()
                repeat(24) { drawLine(Line, Offset(0f, row * (it + 1)), Offset(size.width, row * (it + 1)), 1.dp.toPx()) }

                // 시간 줄마다 잘라서 그림. 처음과 끝만 둥글게
                blocks.forEach { painted ->
                    val block = painted.block
                    val color = kind.fill(painted.color)
                    var from = block.startMin
                    while (from < block.end) {
                        val hour = from / 60
                        val to = minOf(block.end, (hour + 1) * 60)
                        val first = if (from == block.startMin) radius else CornerRadius.Zero
                        val last = if (to == block.end) radius else CornerRadius.Zero
                        val path = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = (from - hour * 60) / 60f * size.width + if (from == block.startMin) gap else 0f,
                                    top = hour * row + inset,
                                    right = (to - hour * 60) / 60f * size.width - if (to == block.end) gap else 0f,
                                    bottom = (hour + 1) * row - inset,
                                    topLeftCornerRadius = first, topRightCornerRadius = last,
                                    bottomRightCornerRadius = last, bottomLeftCornerRadius = first,
                                ),
                            )
                        }
                        drawPath(path, color)
                        from = to
                    }
                }

                if (nowMin != null) {
                    val top = nowMin / 60 * row
                    val x = nowMin % 60 / 60f * size.width
                    drawLine(Accent, Offset(x, top), Offset(x, top + row), 2.dp.toPx())
                }
            },
    )
}
