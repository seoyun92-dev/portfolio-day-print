package dev.seoyun.dayprint.ui.day

import dev.seoyun.dayprint.ui.calendar.PeriodRow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.BackHandler
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.Category
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.calendar.CalendarEvent
import dev.seoyun.dayprint.ui.calendar.CalendarView
import dev.seoyun.dayprint.ui.calendar.ViewTabs
import dev.seoyun.dayprint.ui.calendar.doneColors
import dev.seoyun.dayprint.ui.calendar.events
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconAction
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
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PAGES = 40000
private const val TODAY_PAGE = PAGES / 2
private val RowHeight = 30.dp // 한 시간
private val HourWidth = 24.dp
private val TabHeight = 28.dp // 계획·실행 탭
private val PaletteInset = 39.dp // 팔레트 위아래 여백: 카드 안쪽 6 + 탭 + 탭 아래 5

// 블록에 보여 줄 이름과 색
private data class Look(val name: String, val color: Color)

private fun CalendarData.look(target: PaintTarget): Look {
    val task = tasks.firstOrNull { it.id == target.taskId }
    val category = allCategories.firstOrNull { it.id == (task?.categoryId ?: target.categoryId) }
    return Look(task?.title ?: category?.name ?: "미지정", colorOf(category?.color))
}

// 그날 그 쪽에 보이는 블록들
internal fun blocksOf(rows: List<TimeBlock>, data: CalendarData, date: LocalDate, today: LocalDate, kind: BlockKind): List<TimeBlock> {
    val saved = rows.filter { it.date == date && it.kind == kind && !it.deleted }
    if (kind != BlockKind.PLAN) return saved
    val ids = rows.map { it.id }.toSet()
    val repeating = data.events(date, date, today).mapNotNull { event ->
        val start = event.task.repeatStartMin ?: return@mapNotNull null
        val id = repeatBlockId(event.task.id, date)
        if (id in ids) return@mapNotNull null
        TimeBlock(
            id = id, kind = BlockKind.PLAN, date = date, startMin = start,
            endMin = event.task.repeatEndMin ?: minOf(start + 60, 24 * 60), taskId = event.task.id,
        )
    }
    return saved + repeating
}

@Composable
fun DayScreen(
    viewModel: DayViewModel,
    data: CalendarData,
    todayState: TodayState,
    initialDate: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onSelectView: (CalendarView) -> Unit,
    onSummary: (LocalDate) -> Unit,
    onToggle: (TaskItem) -> Unit,
    onToggleSubtask: (TaskItem, Subtask) -> Unit,
    quickAdd: @Composable () -> Unit, // 칠하지 않을 때 아래에 두는 입력줄
    bottomBar: @Composable () -> Unit,
) {
    val rows by viewModel.rows.collectAsState()
    val today = todayState.today
    val pager = rememberPagerState(
        initialPage = TODAY_PAGE + ChronoUnit.DAYS.between(today, initialDate).toInt(),
    ) { PAGES }
    val scope = rememberCoroutineScope()
    val date = today.plusDays((pager.currentPage - TODAY_PAGE).toLong())
    var jumping by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<PaintTarget?>(null) } // 시트를 연 블록

    // 팔레트를 열었거나 칠할 것·지우개를 고른 상태
    val painting = viewModel.paletteOpen || viewModel.target != null || viewModel.erasing
    BackHandler(enabled = painting) { viewModel.closePaint() }

    LaunchedEffect(date) {
        onDateChange(date)
        viewModel.showDate(date)
    }

    // 머리말은 보고 있는 날 기준
    val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val dayEvents = data.events(date, date, today)
    val percent = if (date == today) todayState.percent else percentOf(dayEvents, data)
    val header = todayState.copy(
        today = date,
        week = (0L..6L).map { monday.plusDays(it) to data.doneColors(monday.plusDays(it), emptySet()) },
    )

    val go: (LocalDate) -> Unit = { picked ->
        scope.launch { pager.scrollToPage(TODAY_PAGE + ChronoUnit.DAYS.between(today, picked).toInt()) }
    }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Header(header, onDateClick = { jumping = true }, realToday = today, onDay = go)
        ViewTabs(CalendarView.DAY, percent, onSelectView) { onSummary(date) }
        PeriodRow(
            "${date.monthValue}월 ${date.dayOfMonth}일",
            if (date != today) "오늘" else null,
            onLabel = { jumping = true },
            onReset = { go(today) },
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                val pageDate = today.plusDays((page - TODAY_PAGE).toLong())
                Timetable(viewModel, data, rows, pageDate, today) { opened = it }
            }
            if (viewModel.paletteOpen) {
                Palette(viewModel, data, date, today)
            }
            if (!painting) {
                // 팔레트 여는 버튼. 팔레트가 나오는 쪽(실행 왼쪽, 계획 오른쪽)에 둠
                val left = viewModel.side == BlockKind.DONE
                Box(
                    Modifier
                        .align(if (left) Alignment.BottomStart else Alignment.BottomEnd)
                        .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                        .size(40.dp)
                        .background(lerp(Surface, Accent, 0.12f), RoundedCornerShape(12.dp))
                        .clickable { viewModel.paletteOpen = true },
                    contentAlignment = Alignment.Center,
                ) {
                    LineIcon(IconPath.BRUSH, Accent, size = 20.dp)
                }
            }
        }

        if (painting) Tool(viewModel, data) else quickAdd()
        bottomBar()
    }

    opened?.let { target ->
        fun of(kind: BlockKind) = blocksOf(rows, data, date, today, kind).filter { it.isFor(target) }.sortedBy { it.startMin }
        BlockSheet(
            data, todayState, date, target, of(BlockKind.PLAN), of(BlockKind.DONE),
            onToggle, onToggleSubtask, onClose = { opened = null },
        )
    }

    if (jumping) {
        CalendarDialog(false, date, date, { jumping = false }) { picked, _ ->
            scope.launch { pager.scrollToPage(TODAY_PAGE + ChronoUnit.DAYS.between(today, picked).toInt()) }
        }
    }
}

private fun percentOf(events: List<CalendarEvent>, data: CalendarData): Int {
    if (events.isEmpty()) return 0
    val sum = events.sumOf { event ->
        val subtasks = data.subtasks.filter { it.taskId == event.task.id }
        val checked = event.occurrence?.checkedIds
        when {
            event.done -> 1.0
            subtasks.isEmpty() -> 0.0
            else -> subtasks.count { if (checked != null) it.id in checked else it.done }.toDouble() / subtasks.size
        }
    }
    return (sum / events.size * 100).roundToInt()
}

@Composable
private fun Timetable(
    viewModel: DayViewModel,
    data: CalendarData,
    rows: List<TimeBlock>,
    date: LocalDate,
    today: LocalDate,
    onOpen: (PaintTarget) -> Unit,
) {
    val now by produceState(LocalTime.now()) {
        while (true) {
            delay(20_000)
            value = LocalTime.now()
        }
    }
    val nowMin = if (date == today) now.hour * 60 + now.minute else null
    // 열면 지금(다른 날은 아침 8시) 근처
    val startHour = if (date == today) (LocalTime.now().hour - 4).coerceAtLeast(0) else 8
    val scroll = rememberScrollState(with(LocalDensity.current) { (RowHeight * startHour).roundToPx() })
    val side = viewModel.side

    val plan = blocksOf(rows, data, date, today, BlockKind.PLAN)
    val done = blocksOf(rows, data, date, today, BlockKind.DONE)

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .background(Surface, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        @Composable
        fun androidx.compose.foundation.layout.RowScope.Tab(kind: BlockKind, name: String) {
            val selected = side == kind
            Box(
                Modifier
                    .weight(if (selected) 2.5f else 1f)
                    .background(if (selected) Accent else Color.Transparent, RoundedCornerShape(8.dp))
                    .clickable { viewModel.show(kind) }
                    .height(TabHeight),
                contentAlignment = Alignment.Center,
            ) {
                Text(name, color = if (selected) Color.White else Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        // 시간 숫자는 항상 넓은 칸 바로 왼쪽
        Row(Modifier.fillMaxWidth().padding(bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (side == BlockKind.PLAN) Box(Modifier.width(HourWidth))
            Tab(BlockKind.PLAN, "계획")
            if (side == BlockKind.DONE) Box(Modifier.width(HourWidth))
            Tab(BlockKind.DONE, "실행")
        }

        Row(
            // 끝에 여백: 마지막 시간 줄이 칠하기 버튼 위로 올라오게
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(bottom = 52.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            @Composable
            fun androidx.compose.foundation.layout.RowScope.Lane(kind: BlockKind, blocks: List<TimeBlock>) {
                val wide = side == kind
                TimeColumn(
                    modifier = Modifier.weight(if (wide) 2.5f else 1f),
                    data = data,
                    kind = kind,
                    blocks = blocks,
                    wide = wide,
                    anchor = if (wide) viewModel.anchor else null,
                    nowMin = nowMin,
                    onTap = { cell ->
                        val block = blocks.firstOrNull { it.startMin < cell + 10 && it.end > cell }
                        when {
                            !wide -> viewModel.show(kind)
                            // 칠할 것을 안 골랐으면 누르기만 해도 열림
                            block != null && viewModel.target == null && !viewModel.erasing -> onOpen(block.target)
                            else -> viewModel.tap(cell, date, blocks)
                        }
                    },
                    onHold = { cell ->
                        val block = blocks.firstOrNull { it.startMin < cell + 10 && it.end > cell }
                        if (block != null) {
                            viewModel.clearAnchor()
                            onOpen(block.target)
                        }
                    },
                )
            }
            if (side == BlockKind.PLAN) Hours(nowMin)
            Lane(BlockKind.PLAN, plan)
            if (side == BlockKind.DONE) Hours(nowMin)
            Lane(BlockKind.DONE, done)
        }
    }
}

@Composable
private fun Hours(nowMin: Int?) {
    Column(Modifier.width(HourWidth)) {
        repeat(24) { hour ->
            val current = nowMin != null && nowMin / 60 == hour
            Text(
                hour.toString(),
                Modifier.height(RowHeight).padding(top = 5.dp),
                color = if (current) Accent else Muted,
                fontSize = 10.sp, fontFamily = FontFamily.Monospace,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

// 0~24시 한 줄. 가로 한 줄이 1시간, 10분씩 6칸
@Composable
private fun TimeColumn(
    modifier: Modifier,
    data: CalendarData,
    kind: BlockKind,
    blocks: List<TimeBlock>,
    wide: Boolean,
    anchor: Int?,
    nowMin: Int?,
    onTap: (Int) -> Unit,
    onHold: (Int) -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    val looks = blocks.map { it to data.look(it.target) }

    // 칠한 색: 실행은 진하게, 계획은 연하게. 좁은 쪽은 더 연하게
    fun fill(color: Color) = when {
        !wide -> lerp(Surface, color, 0.45f)
        kind == BlockKind.PLAN -> lerp(Surface, color, 0.38f)
        else -> color
    }

    BoxWithConstraints(
        modifier
            .height(RowHeight * 24)
            .pointerInput(Unit) {
                fun cellAt(position: Offset): Int {
                    val hour = (position.y / RowHeight.toPx()).toInt().coerceIn(0, 23)
                    val tens = (position.x / (size.width / 6f)).toInt().coerceIn(0, 5)
                    return hour * 60 + tens * 10
                }
                detectTapGestures(onLongPress = { hold(cellAt(it)) }, onTap = { tap(cellAt(it)) })
            }
            .drawBehind {
                val row = RowHeight.toPx()
                val cell = size.width / 6f
                val inset = 3.dp.toPx()
                val radius = CornerRadius(4.dp.toPx())
                val dots = PathEffect.dashPathEffect(floatArrayOf(2f, 5f))

                repeat(24) { hour ->
                    val top = hour * row
                    drawLine(Line, Offset(0f, top + row), Offset(size.width, top + row), 1.dp.toPx())
                    if (wide) {
                        for (i in 1..5) {
                            drawLine(Line, Offset(cell * i, top + inset), Offset(cell * i, top + row - inset), 1.dp.toPx(), pathEffect = dots)
                        }
                    }
                }

                // 블록은 시간 줄마다 잘라서 그림. 처음과 끝만 둥글게
                looks.forEach { (block, look) ->
                    var from = block.startMin
                    while (from < block.end) {
                        val hour = from / 60
                        val to = minOf(block.end, (hour + 1) * 60)
                        val left = (from - hour * 60) / 60f * size.width
                        val right = (to - hour * 60) / 60f * size.width
                        val first = if (from == block.startMin) radius else CornerRadius.Zero
                        val last = if (to == block.end) radius else CornerRadius.Zero
                        val path = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = left, top = hour * row + inset, right = right, bottom = (hour + 1) * row - inset,
                                    topLeftCornerRadius = first, topRightCornerRadius = last,
                                    bottomRightCornerRadius = last, bottomLeftCornerRadius = first,
                                ),
                            )
                        }
                        drawPath(path, fill(look.color))
                        from = to
                    }
                }

                if (anchor != null) {
                    val top = anchor / 60 * row
                    drawRoundRect(
                        Accent, Offset(anchor % 60 / 60f * size.width, top + inset), Size(cell, row - inset * 2),
                        radius, style = Stroke(2.dp.toPx()),
                    )
                }

                if (nowMin != null) {
                    val top = nowMin / 60 * row
                    val x = nowMin % 60 / 60f * size.width
                    drawLine(Accent.copy(alpha = if (wide) 1f else 0.6f), Offset(x, top), Offset(x, top + row), 2.dp.toPx())
                }
            },
    ) {
        // 이름은 넓은 쪽에서, 20분 이상일 때 첫 줄에만
        if (wide) {
            looks.forEach { (block, look) ->
                val hour = block.startMin / 60
                var length = minOf(block.end, (hour + 1) * 60) - block.startMin
                var startMin = block.startMin
                // 첫 줄이 너무 짧으면 다음 줄에
                if (length < 20 && block.end - (hour + 1) * 60 >= 20) {
                    startMin = (hour + 1) * 60
                    length = minOf(block.end - startMin, 60)
                }
                if (length >= 20) {
                    Text(
                        look.name,
                        Modifier
                            .offset(x = maxWidth * (startMin % 60) / 60, y = RowHeight * (startMin / 60) + 7.dp)
                            .width(maxWidth * length / 60)
                            .padding(horizontal = 4.dp),
                        color = if (kind == BlockKind.DONE) Color.White else Ink,
                        fontSize = 10.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// 지금 칠할 것 · 되돌리기 · 지우개
@Composable
private fun Tool(viewModel: DayViewModel, data: CalendarData) {
    val target = viewModel.target
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp)
            .height(42.dp)
            .drawBehind { drawRect(Accent, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clickable { viewModel.paletteOpen = !viewModel.paletteOpen },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            when {
                viewModel.erasing -> Text("지울 칸을 눌러 주세요", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                target == null -> Text("칠할 것 고르기", color = Muted, fontSize = 14.sp)
                else -> {
                    val look = data.look(target)
                    Heart(listOf(look.color))
                    Text(look.name, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(pathOf(data, target), color = Muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Box(
            Modifier.size(38.dp).clickable(enabled = viewModel.canUndo) { viewModel.undo() },
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(IconPath.UNDO, if (viewModel.canUndo) Muted else Line, size = 18.dp)
        }
        Box(
            Modifier
                .size(34.dp)
                .background(if (viewModel.erasing) Accent else Color.Transparent, RoundedCornerShape(8.dp))
                .clickable { viewModel.toggleEraser() },
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(IconPath.ERASER, if (viewModel.erasing) Color.White else Muted, size = 18.dp)
        }
        Box(Modifier.size(34.dp).clickable { viewModel.closePaint() }, contentAlignment = Alignment.CenterEnd) {
            LineIcon(IconPath.CLOSE, Muted, size = 16.dp)
        }
    }
}

private fun pathOf(data: CalendarData, target: PaintTarget): String {
    val categoryId = data.tasks.firstOrNull { it.id == target.taskId }?.categoryId ?: target.categoryId
    val category = data.allCategories.firstOrNull { it.id == categoryId } ?: return ""
    val group = data.allGroups.firstOrNull { it.id == category.groupId } ?: return category.name
    val top = data.allGroups.firstOrNull { it.id == group.parentId }
    val groups = listOfNotNull(top?.name, group.name).joinToString(" › ")
    return if (target.taskId == null) groups else "$groups › ${category.name}"
}

// 좁은 칸 위에만 덮는 팔레트. 실행 탭이면 왼쪽, 계획 탭이면 오른쪽
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Palette(viewModel: DayViewModel, data: CalendarData, date: LocalDate, today: LocalDate) {
    val left = viewModel.side == BlockKind.DONE
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Category?>(null) }
    var removing by remember { mutableStateOf<Category?>(null) }
    var held by remember { mutableStateOf<PaintTarget?>(null) } // 길게 눌러 말풍선을 띄운 것

    val todays = data.events(date, date, today).distinctBy { it.task.id }
    val todayIds = todays.map { it.task.id }.toSet()
    val someday = data.tasks.filter {
        (it.dateType == DateType.KEEP || it.dateType == DateType.FOLLOW) && it.doneAt == null && it.id !in todayIds
    }
    val routineGroups = data.groups.filter { it.isRoutine }.map { it.id }.toSet()
    val routines = data.categories.filter { it.groupId in routineGroups }

    // 안쪽(넓은 칸 쪽) 위아래 모서리만 둥글게. 흰 카드 위라 그림자로 구분
    val shape =
        if (left) RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp) else RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)

    Column(
        Modifier
            .align(if (left) Alignment.CenterStart else Alignment.CenterEnd)
            .fillMaxHeight()
            // 계획·실행 탭은 보이게 두고, 아래도 같은 만큼 비움
            .padding(vertical = PaletteInset)
            // 너비는 화면 끝부터 좁은 세로줄 끝까지
            .layout { measurable, constraints ->
                val edge = 16.dp.roundToPx() + 8.dp.roundToPx() // 카드 바깥 + 안쪽 여백
                val lanes = constraints.maxWidth - edge * 2 - HourWidth.roundToPx() - 6.dp.roundToPx() * 2
                val width = edge + (lanes / 3.5f).roundToInt() // 좁은 칸 1 : 넓은 칸 2.5
                val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                layout(width, placeable.height) { placeable.place(0, 0) }
            }
            .shadow(10.dp, shape)
            .background(Surface, shape)
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
    ) {
        PaletteTitle("오늘")
        todays.forEach { event ->
            val target = PaintTarget(event.task.id, null)
            val look = data.look(target)
            PaletteItem(
                look, viewModel.target == target, event.done,
                held = held == target,
                onHold = { held = target },
                bubble = { if (held == target) Bubble(look.name, left, { held = null }) },
            ) { viewModel.pick(target) }
        }
        if (someday.isNotEmpty()) PaletteTitle("언젠가")
        someday.forEach { task ->
            val target = PaintTarget(task.id, null)
            val look = data.look(target)
            PaletteItem(
                look, viewModel.target == target, false,
                held = held == target,
                onHold = { held = target },
                bubble = { if (held == target) Bubble(look.name, left, { held = null }) },
            ) { viewModel.pick(target) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PaletteTitle("기타") }
            Box(Modifier.size(24.dp).clickable { adding = true }, contentAlignment = Alignment.Center) {
                LineIcon(IconPath.PLUS, Accent, size = 13.dp, strokeWidth = 2.4f)
            }
        }
        routines.forEach { category ->
            val target = PaintTarget(null, category.id)
            val look = data.look(target)
            PaletteItem(
                look, viewModel.target == target, false,
                held = held == target,
                onHold = { held = target },
                bubble = {
                    if (held == target) {
                        Bubble(look.name, left, { held = null }) {
                            BubbleAction(IconPath.PENCIL, "수정") {
                                editing = category
                                held = null
                            }
                            BubbleAction(IconPath.TRASH, "삭제") {
                                removing = category
                                held = null
                            }
                        }
                    }
                },
            ) { viewModel.pick(target) }
        }
    }

    if (adding) {
        // 아직 안 쓴 색을 먼저 골라 둠
        val used = routines.map { it.color }.toSet()
        RoutineDialog("기타 추가", "", RoutineColors.firstOrNull { it !in used } ?: RoutineColors.first(), { adding = false }) { name, color ->
            viewModel.addRoutine(name, color, data.groups, data.categories)
            adding = false
        }
    }
    removing?.let { category ->
        AlertDialog(
            onDismissRequest = { removing = null },
            containerColor = Surface,
            title = { Text("'${category.name}' 삭제", fontSize = 16.sp) },
            text = { Text("할일은 남고 '카테고리 없음'이 돼요. 지난 시간 기록은 그대로 남아요.", fontSize = 13.sp) },
            confirmButton = {
                IconAction(IconPath.TRASH, Bad, "삭제") {
                    viewModel.removeRoutine(category)
                    removing = null
                }
            },
            dismissButton = { IconAction(IconPath.CLOSE, Muted, "취소") { removing = null } },
        )
    }
    editing?.let { category ->
        RoutineDialog("기타 수정", category.name, category.color, { editing = null }) { name, color ->
            viewModel.editRoutine(category, name, color)
            editing = null
        }
    }
}

// 길게 눌렀을 때 옆에 뜨는 말풍선. 팔레트가 왼쪽이면 오른쪽에
@Composable
private fun Bubble(name: String, onRight: Boolean, onDismiss: () -> Unit, actions: @Composable () -> Unit = {}) {
    val gap = with(LocalDensity.current) { 2.dp.roundToPx() }
    val position = remember(onRight, gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset(
                    if (onRight) anchorBounds.right + gap else anchorBounds.left - gap - popupContentSize.width,
                    anchorBounds.center.y - popupContentSize.height / 2,
                )
        }
    }
    LaunchedEffect(Unit) {
        delay(4000)
        onDismiss()
    }
    Popup(position, onDismissRequest = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onRight) Arrow(pointLeft = true)
            Row(
                Modifier.background(Ink, RoundedCornerShape(7.dp)).padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(name, Modifier.widthIn(max = 180.dp), color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                actions()
            }
            if (!onRight) Arrow(pointLeft = false)
        }
    }
}

@Composable
private fun Arrow(pointLeft: Boolean) {
    Box(
        Modifier.size(width = 4.dp, height = 8.dp).drawBehind {
            val tip = if (pointLeft) 0f else size.width
            val base = size.width - tip
            val path = Path().apply {
                moveTo(tip, size.height / 2)
                lineTo(base, 0f)
                lineTo(base, size.height)
                close()
            }
            drawPath(path, Ink)
        },
    )
}

@Composable
private fun BubbleAction(path: String, label: String, onClick: () -> Unit) {
    IconAction(path, Color(0xFFC9B8FF), label, size = 14.dp, touch = 24.dp, onClick = onClick)
}

// 이름과 색 정하기
@Composable
private fun RoutineDialog(title: String, initialName: String, initialColor: String, onClose: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableStateOf(initialColor) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Surface,
        title = { Text(title, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BasicTextField(
                    name, { name = it },
                    Modifier.fillMaxWidth().drawBehind {
                        drawRect(Accent, Offset(0f, size.height - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx()))
                    }.padding(vertical = 8.dp),
                    singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                    cursorBrush = SolidColor(Accent),
                    decorationBox = { field ->
                        Box {
                            if (name.isEmpty()) Text("예: 식사, 수면", color = Faint, fontSize = 15.sp)
                            field()
                        }
                    },
                )
                RoutineColors.chunked(6).forEach { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        line.forEach { hex ->
                            val selected = hex.equals(color, ignoreCase = true)
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .background(if (selected) Bg else Color.Transparent, RoundedCornerShape(8.dp))
                                    .drawBehind {
                                        if (selected) drawRect(Accent, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
                                    }
                                    .clickable { color = hex },
                                contentAlignment = Alignment.Center,
                            ) {
                                Heart(listOf(colorOf(hex)), size = 18.dp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            IconAction(IconPath.CHECK, if (name.isBlank()) Faint else Accent, "저장", enabled = name.isNotBlank()) { onSave(name, color) }
        },
        dismissButton = { IconAction(IconPath.CLOSE, Muted, "취소", onClick = onClose) },
    )
}

@Composable
private fun PaletteTitle(text: String) {
    Text(text, Modifier.padding(top = 6.dp, bottom = 3.dp), color = Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaletteItem(
    look: Look,
    selected: Boolean,
    done: Boolean,
    held: Boolean, // 말풍선이 떠 있는 줄
    onHold: () -> Unit,
    bubble: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (held) Bg else Color.Transparent, RoundedCornerShape(6.dp))
            .combinedClickable(onClick = onClick, onLongClick = onHold)
            .drawBehind {
                if (selected) drawRect(Accent, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
            }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Heart(listOf(look.color), size = 10.dp)
        Text(
            look.name,
            color = if (done) Muted else Ink,
            textDecoration = if (done) TextDecoration.LineThrough else null,
            fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        bubble()
    }
}
