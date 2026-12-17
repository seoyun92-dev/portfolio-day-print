package dev.seoyun.dayprint.ui.calendar

import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.theme.FontSizes
import dev.seoyun.dayprint.ui.common.ScreenFrame
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.LaunchedEffect
import dev.seoyun.dayprint.ui.theme.Sat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.withFrameNanos
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import kotlinx.coroutines.CoroutineScope
import kotlin.math.abs
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.coerceIn
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.ui.day.end
import dev.seoyun.dayprint.ui.edit.CalendarDialog
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

private const val PAGES = 5200
private const val THIS_PAGE = PAGES / 2 // 이번 주
// 시간 한 칸 높이. 두 손가락을 위아래로 벌리면 늘고 오므리면 줆 (주·3일 보기가 같이 씀)
internal var HourHeight by mutableStateOf(34.dp)
private val MinHour = 20.dp
private val MaxHour = 120.dp
// 상단 막대(기간·하루종일·따라오는 할일) 접기 (주·3일 보기가 같이 씀)
internal var barsFolded by mutableStateOf(false)
internal val Gutter = 20.dp
private val SundayFirst = listOf("일", "월", "화", "수", "목", "금", "토")

private fun sundayOf(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value % 7).toLong())

@Composable
fun WeekScreen(
    viewModel: CalendarViewModel,
    rows: List<TimeBlock>,
    header: TodayState,
    onDay: (LocalDate) -> Unit,
    onSelectView: (CalendarView) -> Unit,
    onSummary: (Period) -> Unit,
    onAddPlan: (LocalDate, Int, Int) -> Unit, // 빈 칸을 길게 눌러 새 할일 (날짜, 시작, 끝)
    onCopyPlan: (TimeBlock, LocalDate) -> Unit,
    sheetOpen: Boolean, // 할일 추가·수정 시트가 열려 있는지 (길게 눌러 잡은 칸 표시를 지우려고)
    bottomBar: @Composable () -> Unit,
) {
    val data by viewModel.data.collectAsState()
    val today = header.today
    val editor = rememberPlanEditor(viewModel, data, rows, today, sheetOpen, onAddPlan, onCopyPlan)
    val pager = rememberPagerState(
        initialPage = THIS_PAGE + ChronoUnit.WEEKS.between(sundayOf(today), sundayOf(viewModel.day)).toInt(),
    ) { PAGES }
    val scope = rememberCoroutineScope()
    val thisWeek = sundayOf(today)
    val shown = thisWeek.plusWeeks((pager.currentPage - THIS_PAGE).toLong())
    editor.firstDay = shown // 막대를 끌어 놓을 수 있는 날들
    editor.lastDay = shown.plusDays(6)
    var jumping by remember { mutableStateOf(false) }
    // 주를 넘기면 고른 블록은 풀림
    LaunchedEffect(pager.currentPage) { editor.selectedId = null }
    // 주를 넘기면 고른 날도 같은 요일로 따라감
    LaunchedEffect(pager.currentPage) {
        val diff = ChronoUnit.WEEKS.between(sundayOf(viewModel.day), shown)
        if (diff != 0L) viewModel.day = viewModel.day.plusWeeks(diff)
    }
    val go: (LocalDate) -> Unit = { date ->
        viewModel.day = date
        val weeks = ChronoUnit.WEEKS.between(thisWeek, sundayOf(date)).toInt()
        scope.launch { pager.scrollToPage((THIS_PAGE + weeks).coerceIn(0, PAGES - 1)) }
    }
    // 날짜는 한 번 누르면 고르기만, 고른 날을 다시 누르면 이동
    val tap: (LocalDate) -> Unit = { date -> if (date == viewModel.day) onDay(date) else go(date) }
    var filtering by remember { mutableStateOf(false) }
    val hidden = viewModel.hidden(CalendarView.WEEK)
    val now = nowMinute()
    // 주를 넘겨도 보던 시각이 유지되게 하나로 씀
    val startHour = (now / 60 - 6).coerceAtLeast(0)
    val scroll = rememberScrollState(with(LocalDensity.current) { (HourHeight * startHour).roundToPx() })

    ScreenFrame {
        val period = Period("주", shown, shown.plusDays(6), hidden)
        val percent = remember(data, period, today) { percentOfProgress(data.progressIn(period, today)) }
        CalendarHeader(header, data, viewModel.day, go, tabs = { ViewTabs(CalendarView.WEEK, percent, onSelectView) { onSummary(period) } }) { FilterButton(active = hidden.isNotEmpty()) { filtering = true } }
        val last = shown.plusDays(6)
        PeriodRow(
            "${shown.monthValue}월 ${shown.dayOfMonth}일 – ${last.monthValue}월 ${last.dayOfMonth}일",
            if (shown != thisWeek || viewModel.day != today) "이번 주" else null,
            onLabel = { jumping = true },
            onReset = { go(today) },
        )

        HorizontalPager(pager, Modifier.weight(1f), verticalAlignment = Alignment.Top) { page ->
            val start = thisWeek.plusWeeks((page - THIS_PAGE).toLong())
            val days = (0L..6L).map { start.plusDays(it) }
            // 오늘은 계획 | 실행 두 칸이라 넓게
            val weights = days.map { if (it == today) 2f else 1f }
            val bars = remember(data, start, today, hidden) { topBars(data, start, 7, today, hidden) }
            val painted = remember(data, rows, start, today, hidden) {
                days.map { day -> kindsOf(day, today).map { it to data.painted(rows, day, today, it, hidden) } }
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    .background(Surface, RoundedCornerShape(14.dp))
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            ) {
                // 요일·날짜. 누르면 고르고, 고른 날을 누르면 일 보기
                Row(Modifier.fillMaxWidth().padding(start = Gutter)) {
                    days.forEachIndexed { i, day ->
                        Column(
                            Modifier.weight(weights[i]).todayTint(day == today).clickable { tap(day) }.padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val color = when {
                                day == today -> Accent
                                i == 0 -> Bad
                                i == 6 -> Sat
                                else -> Ink
                            }
                            Row(
                                Modifier.height(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(SundayFirst[i], color = color, fontSize = FontSizes.Small, fontWeight = FontWeight.Bold)
                                DayMark(day.dayOfMonth, day == viewModel.day, day == today, color)
                            }
                            Row(Modifier.fillMaxWidth()) {
                                kindsOf(day, today).forEach {
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        Text(it.label, color = Muted, fontSize = FontSizes.Mini)
                                    }
                                }
                            }
                        }
                    }
                }

                Bars(bars, start, today, weights, data, editor = editor)
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))

                Row(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { editor.viewport = it.boundsInRoot() }.pinchHours(scroll, scope).verticalScroll(scroll)) {
                    Column(Modifier.width(Gutter)) {
                        val current = today in days
                        repeat(24) { hour ->
                            val isNow = current && now / 60 == hour
                            Text(
                                hour.toString().padStart(2, '0'),
                                Modifier.height(HourHeight).padding(top = 3.dp),
                                color = if (isNow) Accent else Muted,
                                fontSize = FontSizes.Mini, fontFamily = FontFamily.Monospace,
                                fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                    days.forEachIndexed { i, day ->
                        DayColumn(
                            painted[i],
                            nowMin = if (day == today) now else null,
                            modifier = Modifier.weight(weights[i]),
                            edit = editor.editFor(day),
                        )
                    }
                }
            }
        }

        editor.Tool() // 블록을 고르면 입력줄 자리의 도구 줄
        bottomBar()
    }

    if (filtering) {
        FilterSheet("주 보기에 표시", data, hidden, { viewModel.hide(CalendarView.WEEK, it) }) { filtering = false }
    }

    if (jumping) {
        CalendarDialog(false, shown, shown, { jumping = false }) { date, _ -> go(date) }
    }
}

internal fun Modifier.todayTint(today: Boolean) =
    if (today) background(lerp(Surface, Accent, 0.03f)) else this

// 상단 막대 (start 부터 days 일): 기간 → 하루종일 → 따라오는 할일 (카드 정렬과 같은 순서). 시간이 정해진 일정은 아래 시간표에 있음
internal fun topBars(data: CalendarData, start: LocalDate, days: Int, today: LocalDate, hidden: Set<String>): List<Pair<CalendarEvent, Int>> {
    val top = data.events(start, start.plusDays(days - 1L), today)
        .filter { barRank(data, it) != null && data.filterId(it.task.categoryId) !in hidden }
    return layoutWeek(top, start) { barRank(data, it) ?: 0 }
}

// 상단 막대에 올릴 일정의 순서. 0 기간, 1 하루종일(시간 없음), 2 따라오는 할일. 시간이 정해진 일정은 null (막대에 안 올림)
private fun barRank(data: CalendarData, event: CalendarEvent): Int? = when {
    event.task.dateType == DateType.RANGE -> 0
    event.task.dateType == DateType.FOLLOW -> 2
    data.isPeriod(event) -> 1
    event.task.dateType == DateType.DAY && !data.isTimed(event) -> 1
    else -> null
}

// 요일 아래 상단 막대 (월 보기와 같은 모양: 각지게)
@Composable
internal fun Bars(placed: List<Pair<CalendarEvent, Int>>, start: LocalDate, today: LocalDate, weights: List<Float>, data: CalendarData, days: Int = 7, editor: PlanEditor? = null) {
    if (placed.isEmpty()) return
    val end = start.plusDays(days - 1L)
    val lanes = placed.maxOf { it.second } + 1 // 막대가 많으면 줄이 늘어남 (월 보기처럼 다 보임)

    Row(
        Modifier.fillMaxWidth().height(18.dp).clickable { barsFolded = !barsFolded }.padding(start = Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(if (barsFolded) IconPath.DOWN else IconPath.UP, Muted, size = 14.dp, strokeWidth = 2.5f)
        // 접었을 때는 몇 개가 숨었는지
        if (barsFolded) {
            Text("${placed.map { it.first.task.id }.distinct().size}", Modifier.padding(start = 3.dp), color = Muted, fontSize = FontSizes.Mini)
        }
    }
    if (barsFolded) return
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = Gutter, bottom = 3.dp).height(15.dp * lanes)) {
        val unit = maxWidth / weights.sum()
        placed.forEach { (event, lane) ->
            val from = ChronoUnit.DAYS.between(start, maxOf(event.start, start)).toInt()
            val to = ChronoUnit.DAYS.between(start, minOf(event.end, end)).toInt()
            val x = unit * weights.take(from).sum()
            val width = unit * weights.subList(from, to + 1).sum()
            val color = colorOf(event.color)
            Box(
                Modifier
                    .offset(x = x + 1.dp, y = 15.dp * lane)
                    .width(width - 2.dp)
                    .height(13.dp)
                    .alpha(if (editor?.drag?.event?.task?.id == event.task.id) 0.3f else if (event.done) 0.4f else if (event.end < today) 0.6f else 1f)
                    .then(if (editor != null && editor.canDrag(event)) barDrag(editor, event) else Modifier)
                    .then(
                        // 월 보기와 같은 모양: 기간은 진한 배경, 하루종일은 옅은 배경, 따라오는 할일은 글자만
                        when (barRank(data, event)) {
                            0 -> Modifier.background(lerp(Surface, color, 0.22f))
                            1 -> Modifier.background(lerp(Surface, color, 0.12f))
                            else -> Modifier
                        },
                    ),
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
    }
}

// 블록이 세로로 이어지는 타임라인
@Composable
internal fun DayColumn(sides: List<Pair<BlockKind, List<Painted>>>, nowMin: Int?, modifier: Modifier, edit: DayEdit? = null) {
    Box(
        modifier
            .height(HourHeight * 24)
            .then(if (edit != null) Modifier.onGloballyPositioned { edit.onPlaced(Rect(it.positionInRoot(), it.size.toSize())) } else Modifier)
            .todayTint(nowMin != null)
            .drawBehind {
                val row = HourHeight.toPx()
                repeat(24) { drawLine(Line.copy(alpha = 0.7f), Offset(0f, row * (it + 1)), Offset(size.width, row * (it + 1)), 1.dp.toPx()) }
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            sides.forEach { (kind, blocks) ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 1.dp)
                        .then(if (edit != null) laneGestures(kind, blocks.map { it.block }, edit) else Modifier),
                ) {
                    blocks.forEach { Block(it, kind) }
                    // 길게 눌러 잡은 칸 (추가 시트가 열려 있는 동안)
                    val slot = if (kind == BlockKind.PLAN) edit?.pending else null
                    if (slot != null) PendingSlot(slot.first, slot.second)
                    // 막대를 끌고 있을 때 놓일 칸
                    val dropSlot = if (kind == BlockKind.PLAN) edit?.drop else null
                    if (dropSlot != null) PendingSlot(dropSlot.first, dropSlot.second, edit?.dropLabel ?: "")
                    // 고른 블록: 계획이면 끌어서 고침, 실행이면 테두리만
                    val picked = if (edit != null) blocks.firstOrNull { it.block.id == edit.selectedId }?.block else null
                    if (picked != null && edit != null) SelectedBlock(picked, kind == BlockKind.PLAN && edit.canEdit(picked), edit)
                }
            }
        }
        if (nowMin != null) {
            Box(Modifier.offset(y = HourHeight * (nowMin / 60f)).fillMaxWidth().height(2.dp).background(Accent))
        }
    }
}

// 연한 배경 + 진한 글자 (계획이 더 연함). 1시간 이상만 이름
@Composable
private fun Block(painted: Painted, kind: BlockKind) {
    val block = painted.block
    val length = block.end - block.startMin
    Box(
        Modifier
            .offset(y = HourHeight * (block.startMin / 60f))
            .fillMaxWidth()
            .height(maxOf(HourHeight * (length / 60f) - 2.dp, 3.dp))
            .clip(RoundedCornerShape(3.dp))
            .background(kind.fill(painted.color)),
    ) {
        if (length >= 60) {
            Text(
                painted.name,
                Modifier.padding(start = 3.dp, top = 2.dp),
                color = kind.ink(painted.color),
                fontSize = FontSizes.Mini, lineHeight = 11.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
            )
        }
    }
}

// 시간표를 두 손가락으로 위아래로 벌리면 시간 간격을 늘리고 오므리면 줄임. 두 손가락 사이를 기준으로 보던 자리가 유지됨
internal fun Modifier.pinchHours(scroll: ScrollState, scope: CoroutineScope): Modifier = pointerInput(scroll) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var prev = 0f
        var zooming = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val down = event.changes.filter { it.pressed }
            if (down.size >= 2) {
                zooming = true
                val span = abs(down[0].position.y - down[1].position.y)
                if (span > 48f) {
                    if (prev > 0f) {
                        val old = HourHeight
                        val next = (old * (span / prev)).coerceIn(MinHour, MaxHour)
                        if (next != old) {
                            val focal = (down[0].position.y + down[1].position.y) / 2f
                            val delta = (scroll.value + focal) * (next / old - 1f)
                            HourHeight = next
                            // 높이가 다시 배치된 뒤에 맞춰야 끝까지 갈 수 있음
                            scope.launch { withFrameNanos { }; scroll.scrollBy(delta) }
                        }
                    }
                    prev = span
                } else prev = 0f
            } else prev = 0f
            // 핀치가 시작되면 끝날 때까지 스크롤·넘기기·길게 누르기가 끼어들지 않게 함
            if (zooming) event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
    }
}
