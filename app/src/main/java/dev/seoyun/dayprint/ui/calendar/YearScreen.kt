package dev.seoyun.dayprint.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.theme.Surface2
import dev.seoyun.dayprint.ui.today.Header
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.launch

private const val PAGES = 200
private const val THIS_PAGE = PAGES / 2 // 올해
private val DayHeight = 22.dp
private val MonthHeight = 162.dp // 달 이름 + 6주

@Composable
fun YearScreen(
    viewModel: CalendarViewModel,
    header: TodayState,
    onDay: (LocalDate) -> Unit,
    onMonth: (YearMonth) -> Unit,
    onSelectView: (CalendarView) -> Unit,
    onSummary: (Period) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val data by viewModel.data.collectAsState()
    val today = header.today
    val pager = rememberPagerState(
        initialPage = (THIS_PAGE + viewModel.day.year - today.year).coerceIn(0, PAGES - 1),
    ) { PAGES }
    val scope = rememberCoroutineScope()
    val year = today.year + pager.currentPage - THIS_PAGE
    var jumping by remember { mutableStateOf(false) }
    // 해를 넘기면 고른 날도 같은 날짜로 따라감
    LaunchedEffect(pager.currentPage) {
        if (viewModel.day.year != year) viewModel.day = viewModel.day.withYear(year)
    }
    val go: (LocalDate) -> Unit = { date ->
        viewModel.day = date
        scope.launch { pager.scrollToPage((THIS_PAGE + date.year - today.year).coerceIn(0, PAGES - 1)) }
    }
    var filtering by remember { mutableStateOf(false) }
    val hidden = viewModel.hidden(CalendarView.YEAR)
    val colors = remember(data, hidden) { data.doneColorMap(hidden) }
    var picked by remember { mutableStateOf<Int?>(null) } // 고른 해는 1월부터 보이게
    // 날짜는 한 번 누르면 고르기만, 고른 날을 다시 누르면 이동
    val tap: (LocalDate) -> Unit = { date -> if (date == viewModel.day) onDay(date) else go(date) }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        CalendarHeader(header, data, viewModel.day, go) { FilterButton(active = hidden.isNotEmpty()) { filtering = true } }
        val period = Period("년", LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), hidden)
        val percent = remember(data, period, today) { percentOfProgress(data.progressIn(period, today)) }
        ViewTabs(CalendarView.YEAR, percent, onSelectView) { onSummary(period) }
        PeriodRow(
            "${year}년",
            if (year != today.year || viewModel.day != today) "올해" else null,
            onLabel = { jumping = true },
            onReset = { go(today) },
        )

        HorizontalPager(pager, Modifier.weight(1f), verticalAlignment = Alignment.Top) { page ->
            val shown = today.year + page - THIS_PAGE
            // 올해는 이번 달이 보이게 연다
            val start = if (shown == today.year) ((today.monthValue - 1) / 2 - 2).coerceAtLeast(0) else 0
            val scroll = rememberScrollState(with(LocalDensity.current) { (MonthHeight * start).roundToPx() })
            LaunchedEffect(picked) {
                if (picked == shown) {
                    scroll.scrollTo(0)
                    picked = null
                }
            }
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp)) {
                (1..12).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        pair.forEach { month ->
                            Month(YearMonth.of(shown, month), today, viewModel.day, colors, Modifier.weight(1f), onMonth, tap)
                        }
                    }
                }
            }
        }

        bottomBar()
    }

    if (filtering) {
        FilterSheet("년 보기에 표시", data, hidden, { viewModel.hide(CalendarView.YEAR, it) }) { filtering = false }
    }

    if (jumping) {
        YearDialog(year, today.year, { jumping = false }) { chosen ->
            jumping = false
            picked = chosen
            scope.launch { pager.scrollToPage((THIS_PAGE + chosen - today.year).coerceIn(0, PAGES - 1)) }
        }
    }
}

// 연도만 고르는 창. 한 번에 12년, 화살표로 넘김
@Composable
private fun YearDialog(shown: Int, thisYear: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    var first by remember { mutableStateOf(shown - Math.floorMod(shown - thisYear + 4, 12)) }
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.background(Surface, RoundedCornerShape(18.dp)).padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("‹", Modifier.clickable { first -= 12 }.padding(horizontal = 14.dp, vertical = 4.dp), color = Muted, fontSize = 20.sp)
                Text(
                    "$first – ${first + 11}", Modifier.weight(1f),
                    textAlign = TextAlign.Center, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
                Text("›", Modifier.clickable { first += 12 }.padding(horizontal = 14.dp, vertical = 4.dp), color = Muted, fontSize = 20.sp)
            }
            (first until first + 12).chunked(3).forEach { line ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    line.forEach { year ->
                        val selected = year == shown
                        Box(
                            Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                                .background(if (selected) Accent else Color.Transparent, RoundedCornerShape(10.dp))
                                .border(1.5.dp, if (year == thisYear && !selected) Accent else Color.Transparent, RoundedCornerShape(10.dp))
                                .clickable { onPick(year) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                year.toString(),
                                color = when {
                                    selected -> Color.White
                                    year == thisYear -> Accent
                                    else -> Ink
                                },
                                fontSize = 14.sp, fontFamily = FontFamily.Monospace,
                                fontWeight = if (selected || year == thisYear) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

// 날짜별로 그날 실행한 카테고리 색 (최대 4). 365일을 그리므로 한 번에 모아 둠
private fun CalendarData.doneColorMap(hidden: Set<String>): Map<LocalDate, List<String>> {
    val colorById = allCategories.associate { it.id to it.color }
    val categoryByTask = tasks.associate { it.id to it.categoryId }
    return blocks.filter { it.kind == BlockKind.DONE }
        .groupBy { it.date }
        .mapValues { (_, list) ->
            list.map { it.categoryId ?: categoryByTask[it.taskId] }
                .filter { filterId(it) !in hidden }
                .mapNotNull { colorById[it] }
                .distinct()
                .take(4)
        }
}

@Composable
private fun Month(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    colors: Map<LocalDate, List<String>>,
    modifier: Modifier,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    val blank = month.atDay(1).dayOfWeek.value % 7 // 일요일 시작
    Column(modifier.height(MonthHeight), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "${month.monthValue}월",
            Modifier.clickable { onMonth(month) }.padding(horizontal = 12.dp, vertical = 5.dp),
            color = if (month == YearMonth.from(today)) Accent else Ink,
            fontSize = 13.sp, fontWeight = FontWeight.Bold,
        )
        (List(blank) { null } + (1..month.lengthOfMonth()).toList()).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                (0..6).forEach { i ->
                    val number = week.getOrNull(i)
                    if (number == null) {
                        Box(Modifier.weight(1f).height(DayHeight))
                    } else {
                        val day = month.atDay(number)
                        Day(day, today, selected, colors[day].orEmpty(), Modifier.weight(1f).height(DayHeight).clickable { onDay(day) })
                    }
                }
            }
        }
    }
}

// 하트 안에 날짜 숫자. 고른 날은 보라 동그라미, 고른 날이 아닌 오늘은 테두리만
@Composable
private fun Day(day: LocalDate, today: LocalDate, selected: LocalDate, colors: List<String>, modifier: Modifier) {
    val isToday = day == today
    val isSelected = day == selected
    val filled = !isToday && !isSelected && colors.isNotEmpty() && day < today
    Box(modifier, contentAlignment = Alignment.Center) {
        if (isSelected) {
            Box(Modifier.size(19.dp).background(Accent, CircleShape))
        } else if (isToday) {
            Box(Modifier.size(19.dp).border(1.5.dp, Accent, CircleShape))
        } else {
            Heart(if (filled) colors.map(::colorOf) else listOf(Surface2), size = 20.dp)
        }
        Text(
            day.dayOfMonth.toString(),
            color = if (isSelected || filled) Color.White else if (isToday) Accent else Muted,
            fontSize = 8.5.sp, lineHeight = 9.sp, fontFamily = FontFamily.Monospace,
            fontWeight = if (isToday || isSelected || filled) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
