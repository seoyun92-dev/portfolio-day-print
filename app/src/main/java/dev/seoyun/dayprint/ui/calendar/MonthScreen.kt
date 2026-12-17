package dev.seoyun.dayprint.ui.calendar

import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.theme.FontSizes
import dev.seoyun.dayprint.ui.common.ScreenFrame
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.DateType
import androidx.compose.runtime.LaunchedEffect
import dev.seoyun.dayprint.ui.theme.Sat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.edit.CalendarDialog
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

private const val PAGES = 2400
private const val START_PAGE = PAGES / 2 // 이번 달
private val WeekHeight = 96.dp // 한 주의 최소 높이. 막대가 더 많이 쌓이는 주는 그만큼 늘어남
private val LaneTop = 22.dp // 날짜 숫자 아래부터 막대가 시작
private val LaneHeight = 15.dp
private val SundayFirst = listOf("일", "월", "화", "수", "목", "금", "토")

@Composable
fun MonthScreen(
    viewModel: CalendarViewModel,
    header: TodayState,
    onOpen: (CalendarEvent, CalendarData) -> Unit,
    onDay: (LocalDate) -> Unit,
    onSelectView: (CalendarView) -> Unit,
    onSummary: (Period) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val data by viewModel.data.collectAsState()
    val today = header.today
    val scope = rememberCoroutineScope()
    val thisMonth = YearMonth.from(today)
    val initial = START_PAGE + ChronoUnit.MONTHS.between(thisMonth, YearMonth.from(viewModel.day)).toInt()
    val pager = rememberPagerState(initialPage = initial) { PAGES }
    val shown = thisMonth.plusMonths((pager.currentPage - START_PAGE).toLong())
    var jumping by remember { mutableStateOf(false) }
    // 달을 넘기면 고른 날도 같은 날짜로 따라감
    LaunchedEffect(pager.currentPage) {
        val diff = ChronoUnit.MONTHS.between(YearMonth.from(viewModel.day), shown)
        if (diff != 0L) viewModel.day = viewModel.day.plusMonths(diff)
    }
    val go: (LocalDate) -> Unit = { date ->
        viewModel.day = date
        val months = ChronoUnit.MONTHS.between(thisMonth, YearMonth.from(date)).toInt()
        scope.launch { pager.scrollToPage(START_PAGE + months) }
    }
    // 날짜는 한 번 누르면 고르기만, 고른 날을 다시 누르면 이동
    val tap: (LocalDate) -> Unit = { date -> if (date == viewModel.day) onDay(date) else go(date) }
    var filtering by remember { mutableStateOf(false) }
    val hidden = viewModel.hidden(CalendarView.MONTH)

    ScreenFrame {
        val period = Period("월", shown.atDay(1), shown.atEndOfMonth(), hidden)
        val percent = remember(data, period, today) { percentOfProgress(data.progressIn(period, today)) }
        CalendarHeader(header, data, viewModel.day, go, tabs = { ViewTabs(CalendarView.MONTH, percent, onSelectView) { onSummary(period) } }) { FilterButton(active = hidden.isNotEmpty()) { filtering = true } }

        PeriodRow(
            "${shown.year}년 ${shown.monthValue}월",
            if (shown != thisMonth || viewModel.day != today) "이번 달" else null,
            onLabel = { jumping = true },
            onReset = { go(today) },
        )

        // 요일 줄은 달을 넘겨도 세로로 스크롤해도 월 줄 아래에 그대로 (달력 격자만 움직임)
        WeekdayRow()

        HorizontalPager(pager, Modifier.weight(1f), verticalAlignment = Alignment.Top) { page ->
            val month = thisMonth.plusMonths((page - START_PAGE).toLong())
            MonthGrid(month, data, hidden, today, viewModel.day, tap) { onOpen(it, data) }
        }

        bottomBar()
    }

    if (filtering) FilterSheet("월 보기에 표시", data, hidden, { viewModel.hide(CalendarView.MONTH, it) }) { filtering = false }

    if (jumping) {
        val first = shown.atDay(1)
        CalendarDialog(false, first, first, { jumping = false }) { date, _ -> go(date) }
    }
}

// 걸러 보는 중이면 보라색 + 작은 점
@Composable
fun FilterButton(active: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(width = 28.dp, height = 22.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        LineIcon(IconPath.FILTER, if (active) Accent else Faint, size = 19.dp, strokeWidth = 1.7f)
        if (active) Box(Modifier.align(Alignment.TopEnd).padding(end = 2.dp).size(6.dp).background(Accent, CircleShape))
    }
}

// 일~토 줄. 격자 카드의 윗부분(위쪽만 둥근 흰 바탕)이라 아래 격자와 한 카드로 이어져 보임
@Composable
private fun WeekdayRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(Surface, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .padding(start = 4.dp, end = 4.dp, top = 6.dp)
            .line()
            .padding(bottom = 5.dp),
    ) {
        SundayFirst.forEachIndexed { i, name ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(name, color = if (i == 0) Bad else if (i == 6) Sat else Muted, fontSize = FontSizes.Small)
            }
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    data: CalendarData,
    hidden: Set<String>,
    today: LocalDate,
    selected: LocalDate,
    onDay: (LocalDate) -> Unit,
    onOpen: (CalendarEvent) -> Unit,
) {
    val first = month.atDay(1)
    val gridStart = first.minusDays((first.dayOfWeek.value % 7).toLong()) // 일요일 시작
    val weeks = (ChronoUnit.DAYS.between(gridStart, month.atEndOfMonth()).toInt() / 7) + 1
    val events = remember(data, month, today, hidden) {
        data.events(gridStart, gridStart.plusDays(weeks * 7L - 1), today)
            .filter { data.filterId(it.task.categoryId) !in hidden }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            .background(Surface, RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
            .padding(start = 4.dp, end = 4.dp, bottom = 6.dp),
    ) {
        repeat(weeks) { week ->
            val start = gridStart.plusDays(week * 7L)
            Week(start, month, today, selected, data, hidden, layoutWeek(events, start), isLast = week == weeks - 1, onDay, onOpen)
        }
    }
}

@Composable
private fun Week(
    start: LocalDate,
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    data: CalendarData,
    hidden: Set<String>,
    placed: List<Pair<CalendarEvent, Int>>,
    isLast: Boolean,
    onDay: (LocalDate) -> Unit,
    onOpen: (CalendarEvent) -> Unit,
) {
    val end = start.plusDays(6)
    // 그날 할일을 다 보이게: 막대가 가장 많이 쌓인 줄에 맞춰 주의 높이가 늘어남
    val lanes = (placed.maxOfOrNull { it.second } ?: -1) + 1
    val weekHeight = maxOf(WeekHeight, LaneTop + LaneHeight * lanes + 6.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().height(weekHeight).then(if (isLast) Modifier else Modifier.line())) {
        val cell = maxWidth / 7

        Row(Modifier.fillMaxSize()) {
            (0L..6L).forEach { offset ->
                val day = start.plusDays(offset)
                val inMonth = YearMonth.from(day) == month
                // 날짜 칸을 누르면 그날 일 보기 (막대를 누르면 수정)
                Box(Modifier.weight(1f).fillMaxHeight().clickable { onDay(day) }) {
                    DayNumber(day, today, inMonth && day == selected, inMonth, if (inMonth && day < today) data.doneColors(day, hidden) else emptyList())
                }
            }
        }

        placed.forEach { (event, lane) ->
            val from = maxOf(event.start, start)
            val to = minOf(event.end, end)
            val column = ChronoUnit.DAYS.between(start, from).toInt()
            val span = ChronoUnit.DAYS.between(from, to).toInt() + 1
            EventBar(
                event,
                past = event.end < today,
                // 보는 달에 하루도 걸치지 않는 일정
                outside = YearMonth.from(event.end) < month || YearMonth.from(event.start) > month,
                width = cell * span - 4.dp,
                // 하루 할일은 시간을 안 정했으면 하루종일
                filled = data.isPeriod(event) || (event.task.dateType == DateType.DAY && !data.isTimed(event)),
                timed = data.isTimed(event),
                modifier = Modifier.offset(x = cell * column + 2.dp, y = LaneTop + LaneHeight * lane),
            ) { onOpen(event) }
        }
    }
}

@Composable
private fun DayNumber(day: LocalDate, today: LocalDate, isSelected: Boolean, inMonth: Boolean, colors: List<String>) {
    Row(
        Modifier.padding(start = 3.dp, top = 2.dp).height(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val isToday = day == today
        // 고른 날은 채운 동그라미, 고른 날이 아닌 오늘은 테두리만
        Box(
            Modifier.size(17.dp)
                .background(if (isSelected) Accent else Color.Transparent, CircleShape)
                .border(1.5.dp, if (isToday && !isSelected) Accent else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                color = when {
                    isSelected -> Color.White
                    isToday -> Accent
                    !inMonth -> Muted.copy(alpha = 0.5f)
                    day.dayOfWeek.value == 7 -> Bad
                    day.dayOfWeek.value == 6 -> Sat
                    else -> Ink
                },
                fontSize = FontSizes.Small, lineHeight = 11.sp, fontFamily = FontFamily.Monospace,
            )
        }
        Heart(colors.map(::colorOf), size = 11.dp)
    }
}

@Composable
private fun EventBar(
    event: CalendarEvent,
    past: Boolean,
    outside: Boolean,
    width: Dp,
    filled: Boolean,
    timed: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val color = colorOf(event.color)
    val range = event.start != event.end
    Box(
        modifier
            .width(width)
            .height(13.dp)
            // 다른 달 일정이 가장 흐리고, 다음이 끝낸 일, 지난 일정 순
            .alpha(if (outside) 0.3f else if (event.done) 0.4f else if (past) 0.6f else 1f)
            // 기간·하루종일(시간 없음)은 배경만, 시간이 있으면 왼쪽 띠만, 따라오는 할일은 글자만
            .then(
                when {
                    filled -> Modifier.background(lerp(Surface, color, if (range) 0.22f else 0.12f))
                    timed -> Modifier.drawBehind { drawRect(color, size = Size(2.5.dp.toPx(), size.height)) }
                    else -> Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            event.task.title,
            Modifier.padding(start = 4.dp),
            color = lerp(Ink, color, 0.75f),
            fontSize = FontSizes.Mini, lineHeight = 13.sp, fontWeight = FontWeight.Medium,
            textDecoration = if (event.done) TextDecoration.LineThrough else null,
            maxLines = 1, softWrap = false,
        )
    }
}

// 기간이거나 하루종일인 일정. 반복 할일은 그 회차에 실제 계획 블록이 있으면 하루종일이 아님 (규칙의 하루종일보다 회차 시간이 우선)
internal fun CalendarData.isPeriod(event: CalendarEvent): Boolean {
    val task = event.task
    val allDay = task.allDay && !(
        event.occurrence != null &&
            blocks.any { it.taskId == task.id && it.kind == BlockKind.PLAN && it.date == event.start && !it.deleted }
        )
    return allDay || task.dateType == DateType.RANGE || event.start != event.end
}

// 하루 안의 시간이 정해진 일정인지
internal fun CalendarData.isTimed(event: CalendarEvent): Boolean {
    val task = event.task
    if (isPeriod(event)) return false
    return task.repeatStartMin != null ||
        blocks.any { it.taskId == task.id && it.kind == BlockKind.PLAN && it.date == event.start && !it.deleted }
}

private fun Modifier.line() = drawBehind {
    drawRect(Line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
}
