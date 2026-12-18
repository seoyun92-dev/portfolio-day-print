package dev.seoyun.dayprint.ui.today

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.FontSizes
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val TimeCol = 46.dp // (언젠가·취소 줄) 시간 열 너비
private val CardGap = 6.dp // 시간 열과 카드 사이
// 시간 열은 목록 시작선(ListStart) 안쪽에 있어서, 글자를 열 한가운데에 두면 '화면 왼쪽 끝 ~ 카드 왼쪽 끝' 사이의 가운데보다 오른쪽으로 치우쳐 보임.
// 그 가운데((ListStart + TimeCol + CardGap) / 2)에 오도록 열 전체를 왼쪽으로 옮김
private val TimeShift = (ListStart - CardGap) / 2
private val DotRadius = 4.dp
private val RowGap = 18.dp // (언젠가·취소 줄) 카드 사이 간격

// 계획·실행 나란히 보기: 가운데에 시간 숫자만 있는 보라색 축이 있고, 왼쪽이 계획, 오른쪽이 실행.
// 카드마다 자기 시간 줄(시작 글자·점·선·끝 점·끝 글자)이 가운데 축 쪽에 붙음
private val AxisW = 20.dp // 카드 옆 시간 줄 열 너비 (양쪽 같음). 시간 글자는 평소엔 숨겨서 점·선만 들어갈 만큼
private val HourW = 26.dp // 가운데 시간 숫자 열 너비
private val LaneGap = 6.dp // 카드 영역과 시간 줄 열 사이
private val NarrowW = 56.dp // 안 고른 쪽 카드 영역 너비 (리본이 보일 만큼만. 고른 쪽이 나머지를 다 씀)
private val HourGap = 16.dp // 이웃한 정시 숫자 사이 기본 간격 (숫자가 안 겹칠 만큼만). 카드가 모자라게 붙는 곳만 더 늘어남
private val CardTopOff = 21.dp // 카드 맨 위는 시작 시각 높이보다 이만큼 위 (시작 글자가 카드 위쪽과 맞음)
private val AxisPad = 10.dp // 시간 줄 열 위·아래 여유 (점 반지름 + 번짐)
private val CardGapV = 8.dp // 같은 쪽 위아래 카드 사이 최소 간격
private val CatLayoutH = 52.dp // 눈금 계산에서 카테고리 카드 높이로 보는 값 (44dp 카드가 점 아래로 31dp 내려오는 것까지 포함)
private val CatMinH = 44.dp // 카테고리 카드는 자기 크기가 없어 시간 줄 길이에 맞춰 그림 (최소 높이)
private val CatPad = 6.dp // 카테고리 카드가 시간 줄 위·아래 점 바깥으로 나오는 길이
private val CatExtra = 8.dp // 카테고리 카드 아래로 다음 카드와의 간격을 더 둠
private val MinLine = 16.dp // 시간이 짧아도 시작 점과 끝 점 사이는 이만큼
private val LabelGap = 28.dp // 앞 카드 끝 점과 뒤 카드 시작 점 사이 최소 간격 (점선이 보일 만큼)
private val ConnPad = 8.dp // 끝 점·시작 점에서 점선이 시작·끝나기까지
private val AllDayGap = 8.dp // 하루종일 카드끼리 간격
private val AllDayBelow = 12.dp // 하루종일 카드 아래 ~ 시간 맞춤 영역
private const val DimAlpha = 0.55f // 실행에서 한 계획은 취소 카드처럼 흐리게

// item 이 null 이면 카테고리만으로 칠한 블록 (cat)
private class Slot(val item: TaskItem?, val block: TimeBlock, val index: Int, val total: Int, val cat: CatBlock? = null)

private fun Slot.tone(): Color = item?.tone() ?: colorOf(cat?.category?.color)

// 계획 쪽 또는 실행 쪽에 놓이는 카드 하나. dim: 계획인데 실행에서 같은 것을 한 뒤라 흐리게 보임
private class Cell(val lane: BlockKind, val slot: Slot, val dim: Boolean) {
    val start: Int get() = slot.block.startMin
    val hasEnd: Boolean get() = slot.block.endMin != null
    // 끝이 없는(실행 중) 블록은 우선 10분. 시간 맞추기에는 최소 1분
    val end: Int get() = max(slot.block.endMin ?: (slot.block.startMin + 10), slot.block.startMin + 1)
    // 칠하고 돌아온 카드를 찾는 키 (할일 key, 카테고리 블록은 "cat:블록id")
    val focusKey: String get() = slot.item?.key ?: "cat:${slot.block.id}"
    val key: String get() = "${lane.name}:$focusKey:${slot.block.id}"
}

// 시간이 있는 할일 (하루종일이거나 시간이 없으면 타임라인 줄에 못 올림)
private val TaskItem.timed: Boolean get() = !untimed

// 타임라인 색: 카테고리 색, 없으면 앱 색
private fun TaskItem.tone(): Color = if (category != null) colorOf(category.color) else Accent

private fun clockText(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

private fun overlaps(a: TimeBlock, b: TimeBlock) =
    b.startMin < (a.endMin ?: (a.startMin + 10)) && (b.endMin ?: (b.startMin + 10)) > a.startMin

// 위 토글과 아래 영역이 같은 너비를 쓰도록 한 곳에서 계산: [계획 카드 영역, 실행 카드 영역, 넓은 쪽 카드 너비] (px).
// frac: 1 이면 계획이 넓고 0 이면 실행이 넓음 (토글을 누르면 그 사이로 움직임)
private fun laneRegions(width: Int, hr: Int, aw: Int, lg: Int, narrowPx: Int, frac: Float): IntArray {
    val tot = max(0, width - hr - 2 * aw - 2 * lg)
    val narrow = min(narrowPx, tot / 2)
    val wide = tot - narrow
    val plan = (narrow + (wide - narrow) * frac).roundToInt()
    return intArrayOf(plan, tot - plan, wide)
}

// 오늘 탭의 타임라인 보기. 시간 있는 구간은 가운데 시간 축을 두고 왼쪽에 계획, 오른쪽에 실행을 나란히(같은 시간은 같은 높이에).
// 하루종일·기간 일정은 맨 위에 양쪽 똑같이, 언젠가(따라오는 중 포함)·시간 없는 취소는 맨 밑.
// 위 토글로 계획·실행 중 한쪽을 넓게 보고 다른 쪽은 같은 크기 카드를 잘라서 보여 줌. 계획은 실행에서 같은 것을 했으면 취소 카드처럼 흐리게.
// 여러 구간인 할일은 구간마다 카드를 보여 주고 "1/2구간" 표시를 붙임. 지금 시간에 걸친 구간은 글로우. 카드 모양은 TaskCard(timeline = true)
@Composable
fun TimelineList(
    state: TodayState,
    today: LocalDate,
    viewModel: TodayViewModel,
    onEdit: (TaskItem) -> Unit,
    list: LazyListState,
    focusKey: String? = null, // 칠하고 돌아온 카드 (할일 key, 카테고리 블록은 "cat:블록id"). 목록에 나타나면 그 카드로 스크롤
    onFocused: () -> Unit = {},
) {
    val all = remember(state.open, state.finished) { state.open + state.finished }
    var sideName by rememberSaveable { mutableStateOf(BlockKind.PLAN.name) }
    val side = BlockKind.valueOf(sideName)
    val frac by animateFloatAsState(if (side == BlockKind.PLAN) 1f else 0f, tween(250), label = "lane")

    val cells = remember(all, state.catBlocks, state.doneTaskBlocks, state.canceled, state.someday) {
        val byTask = (all + state.canceled + state.someday).distinctBy { it.task.id }.associateBy { it.task.id }
        val doneCats = state.catBlocks.filter { it.block.kind == BlockKind.DONE }
        // 취소한 계획도 계획 쪽에 둠 (카드가 스스로 취소 모양이라 따로 흐리게 하지 않음). 실행 쪽에는 없음
        val plan = (all + state.canceled).filter { it.timed }.flatMap { item ->
            item.segments.mapIndexed { i, block ->
                val executed = !item.canceled && state.doneTaskBlocks.any { it.taskId == item.task.id && overlaps(block, it) }
                Cell(BlockKind.PLAN, Slot(item, block, i + 1, item.segments.size), executed)
            }
        } + state.catBlocks.filter { it.block.kind == BlockKind.PLAN }.map { c ->
            val executed = doneCats.any { it.block.categoryId == c.block.categoryId && overlaps(c.block, it.block) }
            Cell(BlockKind.PLAN, Slot(null, c.block, 1, 1, c), executed)
        }
        val done = state.doneTaskBlocks.mapNotNull { b -> byTask[b.taskId]?.let { Cell(BlockKind.DONE, Slot(it, b, 1, 1), false) } } +
            doneCats.map { Cell(BlockKind.DONE, Slot(null, it.block, 1, 1, it), false) }
        (plan + done).sortedWith(compareBy({ it.start }, { it.end }))
    }
    // 기간 일정이 하루종일보다 위 (일반 목록과 같은 순서)
    val top = remember(all) { all.filter { !it.timed && it.task.dateType != DateType.FOLLOW }.sortedBy { if (it.task.dateType == DateType.RANGE) 0 else 1 } }
    val bottom = remember(state.someday, state.selectedTab, all) {
        val shown = all.filter { it.timed || it in top }.map { it.key }.toSet()
        state.someday.filter { it.task.dateType == DateType.FOLLOW && it.key !in shown && (state.selectedTab == null || it.group.within(state.selectedTab)) }
    }
    val canceledLater = remember(state.canceled) { state.canceled.filter { !it.timed } } // 시간 있는 취소는 계획 쪽에 보임

    // 지금 시간 (보고 있는 날이 오늘일 때만)
    val now by produceState(LocalTime.now()) {
        while (true) {
            delay(30_000)
            value = LocalTime.now()
        }
    }
    val nowMin = if (state.today == today) now.hour * 60 + now.minute else null

    // 칠하고 돌아온 카드로 스크롤: 비교 영역은 목록의 첫 항목이고, 카드는 그 영역 안 위치(ys)만큼 더 내려감
    val ys = remember { HashMap<String, Int>() }
    LaunchedEffect(focusKey, cells, top) {
        if (focusKey == null) return@LaunchedEffect
        if (cells.none { it.focusKey == focusKey } && top.none { it.key == focusKey }) return@LaunchedEffect
        repeat(6) {
            withFrameNanos { }
            val y = ys[focusKey]
            if (y != null) {
                list.animateScrollToItem(0, y)
                onFocused()
                return@LaunchedEffect
            }
        }
    }

    var editingCat by remember { mutableStateOf<CatBlock?>(null) }
    editingCat?.let { CatBlockSheet(it, viewModel) { editingCat = null } }

    Column(Modifier.fillMaxSize()) {
        SideToggle(side, frac) { sideName = it.name }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = list,
            contentPadding = PaddingValues(start = ListStart, end = Pad, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(RowGap),
        ) {
            if (cells.isNotEmpty() || top.isNotEmpty()) {
                item(key = "compare") {
                    CompareTimeline(cells, top, { frac }, nowMin, today, viewModel, onEdit, { editingCat = it }, { sideName = it.name }, ys)
                }
            }
            if (bottom.isNotEmpty()) {
                item { SectionTitle("언젠가", bottom.size) }
                items(bottom, key = { "later:${it.key}" }) { item ->
                    LabelRow("언젠가", item, today, viewModel, onEdit, showWhen = item.task.dateType == DateType.FOLLOW)
                }
            }
            if (canceledLater.isNotEmpty()) {
                item { SectionTitle("취소", canceledLater.size) }
                items(canceledLater, key = { "canceled:${it.key}" }) { item ->
                    LabelRow("취소", item, today, viewModel, onEdit, showWhen = false)
                }
            }
        }
    }
}

// 위쪽 계획·실행 토글: 일 보기처럼 고른 쪽이 넓음. 아래 영역의 [카드 영역 + 시간 줄 열] 너비와 똑같고, 가운데는 시간 숫자 열 너비만큼 비움
@Composable
private fun SideToggle(side: BlockKind, frac: Float, onSide: (BlockKind) -> Unit) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = ListStart, end = Pad, top = 8.dp)) {
        val (planW, doneW) = with(density) {
            val reg = laneRegions(constraints.maxWidth, HourW.roundToPx(), AxisW.roundToPx(), LaneGap.roundToPx(), NarrowW.roundToPx(), frac)
            val extra = LaneGap.roundToPx() + AxisW.roundToPx()
            (reg[0] + extra).toDp() to (reg[1] + extra).toDp()
        }
        Row {
            SideTab(BlockKind.PLAN, IconPath.CLOCK, side == BlockKind.PLAN, planW, onSide)
            Spacer(Modifier.width(HourW))
            SideTab(BlockKind.DONE, IconPath.CHECK_CIRCLE, side == BlockKind.DONE, doneW, onSide)
        }
    }
}

@Composable
private fun SideTab(kind: BlockKind, icon: String, selected: Boolean, width: androidx.compose.ui.unit.Dp, onSide: (BlockKind) -> Unit) {
    Box(
        Modifier
            .width(width)
            .height(30.dp)
            .background(if (selected) lerp(Surface, Accent, 0.1f) else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable { onSide(kind) },
        contentAlignment = Alignment.Center,
    ) {
        val tone = if (selected) Accent else Muted
        Row(verticalAlignment = Alignment.CenterVertically) {
            LineIcon(icon, tone, size = 16.dp)
            Spacer(Modifier.width(5.dp))
            Text(if (kind == BlockKind.PLAN) "계획" else "실행", color = tone, fontSize = FontSizes.Caption, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

// 계획·실행 카드를 시간에 맞춰 나란히 놓는 영역 (맨 위에는 하루종일·기간 카드를 양쪽에 똑같이).
// 카드는 자기 높이대로 그리고, 같은 시간은 두 쪽이 같은 높이에 옴. 시간 눈금은 시간에 비례하지 않음:
// 카드가 시작·끝나는 시각의 정시에만 숫자가 있고, 정시끼리는 HourGap 만 띄움 (수면처럼 긴 블록도 안 길어짐, 계획·실행 차이만 보임).
// 같은 쪽에서 위 카드와 아래 카드가 모자라게 붙으면 그 사이 눈금 간격들을 고르게 늘림.
// 앞 카드 끝 시각과 뒤 카드 시작 시각이 같으면 그 시각에 끝 위치와 시작 위치를 떼어 놓아 둘의 시간 글자가 따로 보임
@Composable
private fun CompareTimeline(
    cells: List<Cell>,
    top: List<TaskItem>,
    frac: () -> Float,
    nowMin: Int?,
    today: LocalDate,
    viewModel: TodayViewModel,
    onEdit: (TaskItem) -> Unit,
    onCat: (CatBlock) -> Unit,
    onSide: (BlockKind) -> Unit, // 안 고른 쪽 카드를 누르면 그쪽 탭으로
    ys: MutableMap<String, Int>,
) {
    var selected by remember { mutableStateOf<String?>(null) } // 시간 글자를 보여 줄 카드 (카드를 누르면 선택, 빈 곳을 누르면 해제)
    fun live(c: Cell) = nowMin != null && c.start <= nowMin && (c.slot.block.endMin?.let { nowMin < it } ?: true)
    val n = cells.size
    // 같은 쪽의 다음 카드 (점선으로 이어 줄 카드). 다음 카드가 이 카드가 끝난 뒤에 시작할 때만
    val next = remember(cells) {
        val map = HashMap<String, Cell>()
        for (lane in listOf(BlockKind.PLAN, BlockKind.DONE)) {
            val mine = cells.filter { it.lane == lane }
            for (i in 0 until mine.size - 1) if (mine[i].hasEnd && mine[i + 1].start >= mine[i].end) map[mine[i].key] = mine[i + 1]
        }
        map
    }
    // 눈금이 있는 정시 (카드가 시작·끝나는 시각의 시)
    val chipHours = remember(cells) {
        val set = sortedSetOf<Int>()
        for (c in cells) {
            set.add(c.start / 60)
            if (c.hasEnd) set.add(c.end / 60)
        }
        set.toList()
    }
    // 눈금 시각 (정시들 + 카드 시작·끝 시각), 오름차순
    val nodes = remember(cells, chipHours) {
        val set = sortedSetOf<Int>()
        for (h in chipHours) set.add(h * 60)
        for (c in cells) {
            set.add(c.start)
            if (c.hasEnd) set.add(c.end)
        }
        set.toIntArray()
    }

    Layout(
        content = {
            // 순서가 아래 measure 와 같아야 함: 하루종일(계획쪽), 하루종일(실행쪽), 카드, 시간 줄, 점선, 가운데 배경, 시간 숫자
            top.forEach { item -> key("topP:${item.key}") { TopCard(item, today, viewModel, onEdit) } }
            top.forEach { item -> key("topD:${item.key}") { TopCard(item, today, viewModel, onEdit) } }
            cells.forEach { c -> key(c.key) { CellCard(c, live(c), today, viewModel, onEdit) {
                // 안 고른 쪽 카드의 리본을 누르면 그 카드 시간을 보이고 탭도 그쪽으로. 고른 쪽 카드는 누를 때마다 보였다 숨었다
                val activeLane = if (frac() > 0.5f) BlockKind.PLAN else BlockKind.DONE
                if (c.lane != activeLane) {
                    selected = c.key
                    onSide(c.lane)
                } else {
                    selected = if (selected == c.key) null else c.key
                }
            } } }
            cells.forEach { c -> key("axis:${c.key}") { CellAxis(c, live(c), selected == c.key) } }
            cells.forEach { c -> key("conn:${c.key}") { Connector(c.slot.tone(), next[c.key]?.slot?.tone()) } }
            Box(Modifier.background(Color(0xFF7A50D8).copy(alpha = 0.12f)))
            for (h in chipHours) key("hour:$h") {
                Text("%02d".format(h), color = Muted, fontSize = FontSizes.Small, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
            }
        },
        modifier = Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { selected = null },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val selKey = selected
        val hr = HourW.roundToPx()
        val aw = AxisW.roundToPx()
        val lg = LaneGap.roundToPx()
        val reg = laneRegions(width, hr, aw, lg, NarrowW.roundToPx(), frac())
        val planR = reg[0]
        val doneR = reg[1]
        val wide = reg[2]
        val planAxisX = planR + lg
        val hrX = planAxisX + aw
        val doneAxisX = hrX + hr
        val doneX = doneAxisX + aw + lg
        // 카드는 항상 넓은 쪽 너비로 만들고, 자기 쪽 영역 너비만큼만 보이게 잘림 (minWidth = 보이는 너비, maxWidth = 카드 너비. clipFull 참고)
        fun cardC(lane: BlockKind) = Constraints(minWidth = min(if (lane == BlockKind.PLAN) planR else doneR, wide), maxWidth = wide)

        var mi = 0
        val topPlan = top.map { measurables[mi++].measure(cardC(BlockKind.PLAN)) }
        val topDone = top.map { measurables[mi++].measure(cardC(BlockKind.DONE)) }
        // 카테고리 카드는 시간 줄 길이가 정해진 뒤에 측정함 (여기서는 CatLayoutH 로 계산)
        val cardIdx = mi
        mi += n
        val isCat = BooleanArray(n) { cells[it].slot.cat != null }
        val cards = arrayOfNulls<androidx.compose.ui.layout.Placeable>(n)
        for (i in 0 until n) if (!isCat[i]) cards[i] = measurables[cardIdx + i].measure(cardC(cells[i].lane))
        val cardH = IntArray(n) { if (isCat[it]) CatLayoutH.roundToPx() else cards[it]!!.height }
        val axisIdx = mi
        mi += n
        val connIdx = mi
        mi += n
        val bgIdx = mi++
        val hourIdx = mi

        // 하루종일·기간: 맨 위에 쌓음
        val allDayGap = AllDayGap.roundToPx()
        var allY = 0
        val topYs = IntArray(top.size)
        top.indices.forEach { i ->
            topYs[i] = allY
            allY += max(topPlan[i].height, topDone[i].height) + allDayGap
            ys[top[i].key] = topYs[i]
        }
        val timedTop = if (top.isEmpty()) 0 else allY - allDayGap + AllDayBelow.roundToPx()

        // 시간 눈금: 카드가 시작·끝나는 시각과 그 시각의 정시에만 눈금(노드)이 있음. 이웃한 정시 사이는 기본 HourGap (그 사이 시각은 시간 비례로 나눔).
        // 카드가 모자라게 붙으면 그 사이 눈금 간격(gapAfter)을 고르게 늘림. 앞 카드 끝과 뒤 카드 시작이 같은 시각이면 jump 로 끝 위치와 시작 위치를 떼어 놓음.
        // ps[k] = k 시각에 시작하는 카드의 높이, pe[k] = k 시각에 끝나는 카드의 높이 (jump 만큼 차이)
        val nn = nodes.size
        val minLine = MinLine.toPx()
        val labelGap = LabelGap.toPx()
        val catExtra = CatExtra.toPx()
        val cardGapV = CardGapV.toPx()
        val gapAfter = FloatArray(nn)
        val jump = FloatArray(nn)
        run {
            val hourGap = HourGap.toPx()
            var prevChip = -1
            for (k in 0 until nn) {
                if (nodes[k] % 60 != 0) continue
                if (prevChip >= 0) for (q in prevChip until k) gapAfter[q] = hourGap * (nodes[q + 1] - nodes[q]) / (nodes[k] - nodes[prevChip])
                prevChip = k
            }
            if (prevChip >= 0) for (q in prevChip until nn - 1) gapAfter[q] = hourGap * (nodes[q + 1] - nodes[q]) / 60f // 마지막 정시 아래
        }
        val sIdx = IntArray(n) { nodes.indexOf(cells[it].start) }
        val eIdx = IntArray(n) { if (cells[it].hasEnd) nodes.indexOf(cells[it].end) else sIdx[it] }
        val ps = FloatArray(nn)
        val pe = FloatArray(nn)
        fun solve() {
            var p = 0f
            for (k in 0 until nn) {
                pe[k] = p
                ps[k] = p + jump[k]
                p = ps[k] + gapAfter[k]
            }
        }
        // from 시각 ~ to 시각 사이 눈금 간격들에 v 를 고르게 나눠 늘림 (같은 시각이면 그 시각의 jump)
        fun spread(from: Int, to: Int, v: Float) {
            if (to <= from) {
                jump[to] += v
            } else {
                val d = v / (to - from)
                for (k in from until to) gapAfter[k] += d
            }
        }
        fun lineEnd(i: Int): Float {
            val y = ps[sIdx[i]]
            return if (!cells[i].hasEnd) y else max(pe[eIdx[i]], y + minLine)
        }
        // 앞 카드 끝 시각과 뒤 카드 시작 시각이 같은 곳은 처음부터 끝 글자와 시작 글자 사이를 띄움
        for (lane in listOf(BlockKind.PLAN, BlockKind.DONE)) {
            var a = -1
            for (i in cells.indices) {
                if (cells[i].lane != lane) continue
                if (a >= 0 && cells[a].hasEnd && cells[a].end == cells[i].start) jump[sIdx[i]] = max(jump[sIdx[i]], labelGap + (if (isCat[a]) catExtra else 0f))
                a = i
            }
        }
        solve()
        var guard = 0
        var changed = true
        while (changed && guard++ < 400) {
            changed = false
            // 시작 점과 끝 점 사이는 기본적으로 카드 길이만큼 (리본 가운데 ↔ 아래쪽 같은 높이). 시간이 짧아 모자라면 그 구간 눈금 간격을 늘림
            for (i in cells.indices) {
                if (!cells[i].hasEnd || sIdx[i] >= eIdx[i]) continue
                val lenNeed = cardH[i] - 2 * CardTopOff.toPx() - (pe[eIdx[i]] - ps[sIdx[i]])
                if (lenNeed > 0.5f) {
                    spread(sIdx[i], eIdx[i], lenNeed)
                    solve()
                    changed = true
                }
            }
            for (lane in listOf(BlockKind.PLAN, BlockKind.DONE)) {
                var a = -1
                for (i in cells.indices) { // cells 는 시작 시각 순
                    if (cells[i].lane != lane) continue
                    if (a >= 0) {
                        if (cells[a].hasEnd && cells[a].end <= cells[i].start) { // 끝 글자와 시작 글자가 안 겹치게 (먼저: 이 간격이 카드 높이 간격에도 들어감)
                            val labNeed = labelGap + (if (isCat[a]) catExtra else 0f) - (ps[sIdx[i]] - lineEnd(a))
                            if (labNeed > 0.5f) {
                                val endDecides = pe[eIdx[a]] >= ps[sIdx[a]] + minLine
                                spread(if (endDecides) eIdx[a] else sIdx[a], sIdx[i], labNeed)
                                solve()
                                changed = true
                            }
                        }
                        val stepNeed = cardH[a] + cardGapV - (ps[sIdx[i]] - ps[sIdx[a]]) // 위 카드 높이만큼 아래로
                        // 같은 쪽에서 시작 시각이 똑같은 카드 둘은 간격으로 못 떼어 놓음 (벌려도 같이 밀려 영원히 안 끝나고 높이만 커짐) → 건너뜀
                        if (stepNeed > 0.5f && sIdx[a] != sIdx[i]) {
                            spread(sIdx[a], sIdx[i], stepNeed)
                            solve()
                            changed = true
                        }
                    }
                    a = i
                }
            }
        }
        // 맨 위 카드가 하루종일 카드 바로 아래에서 시작하게
        val y0 = if (n > 0) timedTop + CardTopOff.toPx() - ps[sIdx[0]] else 0f

        // 카드마다 높이·시간 줄 크기 확정
        val pad = AxisPad.roundToPx()
        val connPad = ConnPad.toPx()
        val cy = IntArray(n) { (y0 + ps[sIdx[it]]).roundToInt() }
        val ye = IntArray(n)
        val nextIdx = IntArray(n) { -1 }
        for (lane in listOf(BlockKind.PLAN, BlockKind.DONE)) {
            val mine = cells.indices.filter { cells[it].lane == lane }
            mine.forEachIndexed { k, i ->
                var e = y0 + lineEnd(i)
                val j = mine.getOrNull(k + 1)
                // 같은 쪽에서 다음 카드가 이 카드가 끝나기 전에 시작하면(겹침) 끝 줄을 다음 카드 시작 글자 위에서 자름
                if (j != null && cells[j].start < cells[i].end) e = max(cy[i].toFloat(), min(e, y0 + ps[sIdx[j]] - labelGap))
                ye[i] = e.roundToInt()
                if (j != null && cells[i].hasEnd && cells[j].start >= cells[i].end) nextIdx[i] = j
            }
        }
        // 카테고리 카드: 시작 점~끝 점 줄의 가운데에 카드 가운데를 맞추고, 높이는 줄 길이 + 위아래 여유
        val catTop = IntArray(n)
        for (i in 0 until n) {
            if (!isCat[i]) continue
            val hh = max(CatMinH.roundToPx(), ye[i] - cy[i] + 2 * CatPad.roundToPx())
            catTop[i] = ((cy[i] + ye[i]) / 2f - hh / 2f).roundToInt()
            cards[i] = measurables[cardIdx + i].measure(Constraints(minWidth = min(if (cells[i].lane == BlockKind.PLAN) planR else doneR, wide), maxWidth = wide, minHeight = hh, maxHeight = hh))
        }
        val axes = (0 until n).map { i ->
            measurables[axisIdx + i].measure(Constraints.fixed(aw, pad + max(0, ye[i] - cy[i]) + pad))
        }
        val connY = IntArray(n)
        val conns = (0 until n).map { i ->
            val j = nextIdx[i]
            if (j < 0) {
                measurables[connIdx + i].measure(Constraints.fixed(aw, 0))
            } else {
                val from = ye[i] + connPad.roundToInt()
                val to = cy[j] - connPad.roundToInt()
                connY[i] = from
                measurables[connIdx + i].measure(Constraints.fixed(aw, max(0, to - from).let { if (it > 2.dp.roundToPx()) it else 0 }))
            }
        }

        // 전체 높이
        var total = timedTop
        if (top.isNotEmpty()) total = allY - allDayGap
        for (i in 0 until n) {
            total = max(total, (if (isCat[i]) catTop[i] else cy[i] - CardTopOff.roundToPx()) + cards[i]!!.height)
            total = max(total, cy[i] - pad + axes[i].height)
            total = max(total, connY[i] + conns[i].height)
        }
        val hourMeas = chipHours.indices.map { measurables[hourIdx + it].measure(Constraints()) }
        val hourY = IntArray(chipHours.size) { (y0 + ps[nodes.indexOf(chipHours[it] * 60)]).roundToInt() }
        for (k in chipHours.indices) total = max(total, hourY[k] + hourMeas[k].height / 2)
        val totalH = total + 8.dp.roundToPx()
        val bg = measurables[bgIdx].measure(Constraints.fixed(hr, totalH))

        layout(width, totalH) {
            top.indices.forEach { i ->
                topPlan[i].place(0, topYs[i])
                topDone[i].place(doneX, topYs[i])
            }
            bg.place(hrX, 0)
            for (i in 0 until n) {
                val c = cells[i]
                val cardTop = if (isCat[i]) catTop[i] else cy[i] - CardTopOff.roundToPx()
                if (c.lane == BlockKind.PLAN) {
                    cards[i]!!.place(0, cardTop)
                    axes[i].place(planAxisX, cy[i] - pad, if (c.key == selKey) 2f else 0f)
                    conns[i].place(planAxisX, connY[i])
                } else {
                    cards[i]!!.place(doneX, cardTop)
                    axes[i].place(doneAxisX, cy[i] - pad, if (c.key == selKey) 2f else 0f)
                    conns[i].place(doneAxisX, connY[i])
                }
                // 같은 카드가 둘일 수 있어(계획·실행) 계획 쪽을 먼저 찾게 이미 있으면 덮어쓰지 않음
                if (ys[c.focusKey] == null || c.lane == BlockKind.PLAN) ys[c.focusKey] = cardTop
            }
            for (k in chipHours.indices) {
                val p = hourMeas[k]
                p.place(hrX + (hr - p.width) / 2, hourY[k] - p.height / 2)
            }
        }
    }
}

// 흐리게: alpha() 는 카드를 따로 버퍼에 그려서 왼쪽으로 걸친 리본이 잘림. 각 그림에 투명도를 곱하면 안 잘림 (TaskCard 와 같은 방식)
private fun Modifier.dim(): Modifier = graphicsLayer {
    alpha = DimAlpha
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

// 카드를 넓은 쪽 너비로 만들고, 자기 쪽 영역 너비(들어온 minWidth)만큼만 보이게 오른쪽을 자름. 카드 높이는 그대로
private fun Modifier.clipFull(): Modifier = this
    .drawWithContent {
        // 오른쪽만 자름. 왼쪽으로 걸친 리본(8dp)과 위아래로 번지는 글로우는 안 잘리게 12dp 여유
        val m = 12.dp.toPx()
        clipRect(left = -m, top = -m, right = size.width, bottom = size.height + m) { this@drawWithContent.drawContent() }
    }
    .layout { measurable, constraints ->
        val p = measurable.measure(Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth, minHeight = constraints.minHeight, maxHeight = constraints.maxHeight))
        layout(constraints.minWidth, p.height) { p.place(0, 0) }
    }

// 하루종일·기간 카드 (계획·실행 양쪽에 똑같이 하나씩). 시간 글자·점·선 없음
@Composable
private fun TopCard(item: TaskItem, today: LocalDate, viewModel: TodayViewModel, onEdit: (TaskItem) -> Unit) {
    Box(Modifier.clipFull()) {
        TaskCard(
            item, today, { viewModel.toggleTask(item) }, { viewModel.toggleSubtask(item, it) }, { onEdit(item) },
            showWhen = item.task.dateType == DateType.RANGE, timeline = true,
        )
    }
}

@Composable
private fun CellCard(
    c: Cell,
    live: Boolean,
    today: LocalDate,
    viewModel: TodayViewModel,
    onEdit: (TaskItem) -> Unit,
    onSelect: () -> Unit, // 카드를 누르면 이 카드의 시간 글자를 보여 줌
) {
    val slot = c.slot
    Box(Modifier.clipFull().then(if (c.dim) Modifier.dim() else Modifier), propagateMinConstraints = slot.cat != null) { // 카테고리 카드는 정해 준 높이를 채움
        val item = slot.item
        if (item != null) {
            TaskCard(
                item, today, { viewModel.toggleTask(item) }, { viewModel.toggleSubtask(item, it) }, { onEdit(item) },
                showWhen = false, timeline = true,
                segment = if (slot.total > 1) slot.index to slot.total else null,
                glow = live,
                onTap = onSelect,
            )
        } else if (slot.cat != null) {
            CatCard(slot.cat, live) { onSelect() }
        }
    }
}

// 카드 하나의 시간 줄: 위에서 아래로 시작 글자, 시작 점, 실선, 끝 점, 끝 글자. 가로 한가운데가 축. 지금 시간이면 점 둘레에 빛
@Composable
private fun CellAxis(c: Cell, live: Boolean, showTimes: Boolean) {
    val color = c.slot.tone()
    Box(
        Modifier
            .fillMaxSize()
            .then(if (c.dim) Modifier.dim() else Modifier)
            .drawBehind {
                val x = size.width / 2
                val dot = DotRadius.toPx()
                val startY = AxisPad.toPx()
                val endY = size.height - AxisPad.toPx()
                if (c.hasEnd && endY > startY) {
                    drawLine(lerp(Surface, color, 0.55f), Offset(x, startY), Offset(x, endY), strokeWidth = 2.dp.toPx())
                }
                fun dotAt(y: Float, hollow: Boolean) {
                    if (live) {
                        // 점 둘레로 번지는 빛: 가운데는 진하고 바깥으로 갈수록 투명
                        val reach = dot * 4.2f
                        drawCircle(
                            Brush.radialGradient(
                                0f to color.copy(alpha = 0.5f), 0.4f to color.copy(alpha = 0.22f), 1f to Color.Transparent,
                                center = Offset(x, y), radius = reach,
                            ),
                            reach, Offset(x, y),
                        )
                    }
                    if (hollow) {
                        // 종료 점: 속이 빈 링 (바깥 지름은 시작 점과 같게)
                        drawCircle(Surface, dot, Offset(x, y))
                        drawCircle(color, dot - 1.dp.toPx(), Offset(x, y), style = Stroke(2.dp.toPx()))
                    } else {
                        drawCircle(color, dot, Offset(x, y))
                    }
                }
                dotAt(startY, hollow = false)
                if (c.hasEnd) dotAt(endY, hollow = true)
            },
    ) {
        // 시간 글자는 선택한 카드만. 점 위·아래에 배경을 깔아 카드·가운데 축 위로 겹쳐 보임 (폭 40dp 라 열 밖으로 조금 나옴)
        if (showTimes) {
            val off = DotRadius + 3.dp + 16.dp - AxisPad // 글자 칸 아래(위)가 점에서 3dp 떨어지게
            AxisLabel(clockText(c.start), lerp(Ink, color, 0.72f), color, FontWeight.Bold, Modifier.align(Alignment.TopCenter).offset(y = -off)) // 시작: 카드 색 72% + 글자색 28%, 굵게
            if (c.hasEnd) AxisLabel(clockText(c.end), Muted, lerp(Surface, Muted, 0.25f), FontWeight.Medium, Modifier.align(Alignment.BottomCenter).offset(y = off)) // 종료: 더 옅게
        }
    }
}

@Composable
private fun AxisLabel(text: String, color: Color, borderColor: Color, weight: FontWeight, modifier: Modifier) {
    val shape = RoundedCornerShape(50)
    Box(modifier.requiredWidth(40.dp).height(16.dp).background(Surface, shape).border(1.dp, borderColor, shape), contentAlignment = Alignment.Center) {
        Text(text, color = color, fontSize = FontSizes.Small, fontWeight = weight, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center, maxLines = 1)
    }
}

// 끝 글자 아래에서 다음 카드의 시작 글자 위까지 이어 주는 점선 (두 카드 색 사이로 번짐). 다음 카드가 없으면 빈 칸
@Composable
private fun Connector(color: Color, nextColor: Color?) {
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                if (nextColor == null || size.height <= 0f) return@drawBehind
                val x = size.width / 2
                drawLine(
                    Brush.verticalGradient(listOf(lerp(Surface, color, 0.45f), lerp(Surface, nextColor, 0.45f)), startY = 0f, endY = size.height),
                    Offset(x, 0f), Offset(x, size.height),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
                )
            },
    )
}

// 시간 열에 글자만 있는 카드 (언젠가·취소). 점과 선은 없음
@Composable
private fun LabelRow(
    label: String,
    item: TaskItem,
    today: LocalDate,
    viewModel: TodayViewModel,
    onEdit: (TaskItem) -> Unit,
    showWhen: Boolean,
) {
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.padding(start = TimeCol + CardGap)) {
            TaskCard(item, today, { viewModel.toggleTask(item) }, { viewModel.toggleSubtask(item, it) }, { onEdit(item) }, showWhen = showWhen, timeline = true)
        }
        Text(
            label,
            Modifier.align(Alignment.CenterStart).offset(x = -TimeShift).width(TimeCol), // 카드 높이의 세로 가운데
            color = lerp(Ink, item.tone(), 0.72f), fontSize = FontSizes.Small, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, // PC 시안: 카드 색 72% + 글자색 28%
        )
    }
}
