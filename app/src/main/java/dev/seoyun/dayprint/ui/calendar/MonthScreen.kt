package dev.seoyun.dayprint.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.edit.CalendarDialog
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.Header
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

private const val PAGES = 2400
private const val START_PAGE = PAGES / 2 // 이번 달
private const val MAX_LANES = 4
private val WeekHeight = 96.dp
private val SundayFirst = listOf("일", "월", "화", "수", "목", "금", "토")

@Composable
fun MonthScreen(
    viewModel: CalendarViewModel,
    header: TodayState,
    onOpen: (CalendarEvent, CalendarData) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val data by viewModel.data.collectAsState()
    val today = header.today
    val pager = rememberPagerState(initialPage = START_PAGE) { PAGES }
    val scope = rememberCoroutineScope()
    val thisMonth = YearMonth.from(today)
    val shown = thisMonth.plusMonths((pager.currentPage - START_PAGE).toLong())
    var jumping by remember { mutableStateOf(false) }
    var filtering by remember { mutableStateOf(false) }
    val hidden = viewModel.monthHidden

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        Header(header) { FilterButton(active = hidden.isNotEmpty()) { filtering = true } }
        ViewTabs(header.percent)

        // 연·월을 누르면 달력에서 바로 이동
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${shown.year}년 ${shown.monthValue}월 ▾",
                Modifier.clickable { jumping = true }.padding(vertical = 4.dp),
                fontSize = 14.sp, fontWeight = FontWeight.Bold,
            )
            Box(Modifier.weight(1f))
            if (shown != thisMonth) {
                Text(
                    "이번 달",
                    Modifier.clickable { scope.launch { pager.animateScrollToPage(START_PAGE) } }.padding(4.dp),
                    color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }

        HorizontalPager(pager, Modifier.weight(1f), verticalAlignment = Alignment.Top) { page ->
            val month = thisMonth.plusMonths((page - START_PAGE).toLong())
            MonthGrid(month, data, hidden, today) { onOpen(it, data) }
        }

        bottomBar()
    }

    if (filtering) FilterSheet(data, hidden, viewModel::hideInMonth) { filtering = false }

    if (jumping) {
        val first = shown.atDay(1)
        CalendarDialog(false, first, first, { jumping = false }) { date, _ ->
            val months = ChronoUnit.MONTHS.between(thisMonth, YearMonth.from(date)).toInt()
            scope.launch { pager.scrollToPage(START_PAGE + months) }
        }
    }
}

// 걸러 보는 중이면 보라색 + 작은 점
@Composable
private fun FilterButton(active: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(width = 28.dp, height = 22.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        LineIcon(IconPath.FILTER, if (active) Accent else Faint, size = 19.dp, strokeWidth = 1.7f)
        if (active) Box(Modifier.align(Alignment.TopEnd).padding(end = 2.dp).size(6.dp).background(Accent, CircleShape))
    }
}

// 년·주·3일·일은 아직 화면이 없음
@Composable
private fun ViewTabs(percent: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .drawBehind { drawRect(Line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("년", "월", "주", "3일", "일").forEach { name ->
            val selected = name == "월"
            Text(
                name,
                Modifier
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
        Text("$percent%", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    data: CalendarData,
    hidden: Set<String>,
    today: LocalDate,
    onOpen: (CalendarEvent) -> Unit,
) {
    val first = month.atDay(1)
    val gridStart = first.minusDays((first.dayOfWeek.value % 7).toLong()) // 일요일 시작
    val weeks = (ChronoUnit.DAYS.between(gridStart, month.atEndOfMonth()).toInt() / 7) + 1
    val events = remember(data, month, today, hidden) {
        data.events(gridStart, gridStart.plusDays(weeks * 7L - 1), today)
            .filter { (it.task.categoryId ?: NO_CATEGORY) !in hidden }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            .background(Surface, RoundedCornerShape(14.dp))
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        Row(Modifier.fillMaxWidth().line().padding(bottom = 5.dp)) {
            SundayFirst.forEachIndexed { i, name ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(name, color = if (i == 0) Bad else Muted, fontSize = 10.5.sp)
                }
            }
        }
        repeat(weeks) { week ->
            val start = gridStart.plusDays(week * 7L)
            Week(start, month, today, data, hidden, layoutWeek(events, start), isLast = week == weeks - 1, onOpen)
        }
    }
}

@Composable
private fun Week(
    start: LocalDate,
    month: YearMonth,
    today: LocalDate,
    data: CalendarData,
    hidden: Set<String>,
    placed: List<Pair<CalendarEvent, Int>>,
    isLast: Boolean,
    onOpen: (CalendarEvent) -> Unit,
) {
    val end = start.plusDays(6)
    BoxWithConstraints(Modifier.fillMaxWidth().height(WeekHeight).then(if (isLast) Modifier else Modifier.line())) {
        val cell = maxWidth / 7

        Row(Modifier.fillMaxSize()) {
            (0L..6L).forEach { offset ->
                val day = start.plusDays(offset)
                val inMonth = YearMonth.from(day) == month
                val overflow = placed.count { (event, lane) -> lane >= MAX_LANES && day >= event.start && day <= event.end }
                Box(Modifier.weight(1f).height(WeekHeight)) {
                    DayNumber(day, today, inMonth, if (inMonth && day < today) data.doneColors(day, hidden) else emptyList())
                    if (overflow > 0) {
                        Text(
                            "+$overflow", Modifier.align(Alignment.BottomCenter),
                            color = Muted, fontSize = 9.sp, lineHeight = 11.sp, fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }

        placed.filter { it.second < MAX_LANES }.forEach { (event, lane) ->
            val from = maxOf(event.start, start)
            val to = minOf(event.end, end)
            val column = ChronoUnit.DAYS.between(start, from).toInt()
            val span = ChronoUnit.DAYS.between(from, to).toInt() + 1
            EventBar(
                event,
                past = event.end < today,
                width = cell * span - 4.dp,
                cutLeft = event.start < start,
                cutRight = event.end > end,
                modifier = Modifier.offset(x = cell * column + 2.dp, y = 22.dp + 15.dp * lane),
            ) { onOpen(event) }
        }
    }
}

@Composable
private fun DayNumber(day: LocalDate, today: LocalDate, inMonth: Boolean, colors: List<String>) {
    Row(
        Modifier.padding(start = 3.dp, top = 2.dp).height(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val isToday = day == today
        Box(
            Modifier.size(17.dp).background(if (isToday) Accent else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                color = when {
                    isToday -> Color.White
                    !inMonth -> Muted.copy(alpha = 0.5f)
                    day.dayOfWeek.value == 7 -> Bad
                    else -> Ink
                },
                fontSize = 10.5.sp, lineHeight = 11.sp, fontFamily = FontFamily.Monospace,
            )
        }
        Heart(colors.map(::colorOf), size = 11.dp)
    }
}

@Composable
private fun EventBar(
    event: CalendarEvent,
    past: Boolean,
    width: Dp,
    cutLeft: Boolean,
    cutRight: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val color = colorOf(event.color)
    val range = event.start != event.end
    val shape = RoundedCornerShape(
        topStart = if (cutLeft) 0.dp else 3.dp, bottomStart = if (cutLeft) 0.dp else 3.dp,
        topEnd = if (cutRight) 0.dp else 3.dp, bottomEnd = if (cutRight) 0.dp else 3.dp,
    )
    Box(
        modifier
            .width(width)
            .height(13.dp)
            // 끝낸 일이 가장 흐리고, 지난 일정은 조금 흐리게
            .alpha(if (event.done) 0.4f else if (past) 0.6f else 1f)
            .clip(shape)
            .background(lerp(Surface, color, if (range) 0.22f else 0.12f))
            .drawBehind { if (!cutLeft) drawRect(color, size = Size(2.5.dp.toPx(), size.height)) }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            event.task.title,
            Modifier.padding(start = 4.dp),
            color = lerp(Ink, color, 0.75f),
            fontSize = 9.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium,
            textDecoration = if (event.done) TextDecoration.LineThrough else null,
            maxLines = 1, softWrap = false,
        )
    }
}

private fun Modifier.line() = drawBehind {
    drawRect(Line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
}
