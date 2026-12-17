package dev.seoyun.dayprint.ui.today

import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime

private val TimeCol = 46.dp // 시간 열 너비. "하루종일"이 들어가는 만큼. 점과 선은 이 열의 가로 한가운데를 지남
private val CardGap = 6.dp // 시간 열과 카드 사이
// 시간 열은 목록 시작선(ListStart) 안쪽에 있어서, 글자를 열 한가운데에 두면 '화면 왼쪽 끝 ~ 카드 왼쪽 끝' 사이의 가운데보다 오른쪽으로 치우쳐 보임.
// 그 가운데((ListStart + TimeCol + CardGap) / 2)에 오도록 열 전체(글자·점·선)를 왼쪽으로 옮김
private val TimeShift = (ListStart - CardGap) / 2
private val DotRadius = 4.dp
private val RowGap = 18.dp // 카드 사이 간격. 점선이 보이도록 넉넉히
private val LabelTop = 8.dp // 시작 시간 글자의 위쪽 (카드 맨 위에서)
private val DotY = 28.dp // 시작 점의 가운데 높이. 글자 바로 아래. 끝 점은 카드 맨 아래에서 같은 만큼 위

// item 이 null 이면 카테고리만으로 칠한 블록 (cat)
private class Slot(val item: TaskItem?, val block: TimeBlock, val index: Int, val total: Int, val cat: CatBlock? = null)

private fun Slot.tone(): Color = item?.tone() ?: colorOf(cat?.category?.color)

// 시간이 있는 할일 (하루종일이거나 시간이 없으면 타임라인 줄에 못 올림)
private val TaskItem.timed: Boolean get() = !untimed

// 타임라인 색: 카테고리 색, 없으면 앱 색
private fun TaskItem.tone(): Color = if (category != null) colorOf(category.color) else Accent

private fun clockText(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

// 오늘 탭의 타임라인 보기. 시간 없는 하루종일·기간 일정은 맨 위, 시간이 있는 구간은 시간순으로 점·선으로 이어 가운데,
// 언젠가(따라오는 중 포함)는 맨 밑. 여러 구간인 할일은 구간마다 카드를 보여 주고 "1/2구간" 표시를 붙임.
// 지금 시간에 걸친 구간은 시간 글자·점·카드에 글로우. 카드 모양은 TaskCard(timeline = true)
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
    // 취소한 할일은 타임라인에 섞지 않고 맨 아래 '취소' 영역에 따로 보여 줌 (언젠가처럼 시간 열에 "취소" 글자)
    val all = remember(state.open, state.finished) { state.open + state.finished }
    val slots = remember(all, state.catBlocks) {
        (all.filter { it.timed }
            .flatMap { item -> item.segments.mapIndexed { i, block -> Slot(item, block, i + 1, item.segments.size) } } +
            state.catBlocks.map { Slot(null, it.block, 1, 1, it) })
            .sortedWith(compareBy({ it.block.startMin }, { it.block.endMin ?: Int.MAX_VALUE }))
    }
    // 기간 일정이 하루종일보다 위 (일반 목록과 같은 순서)
    val top = remember(all) { all.filter { !it.timed && it.task.dateType != DateType.FOLLOW }.sortedBy { if (it.task.dateType == DateType.RANGE) 0 else 1 } }
    val bottom = remember(state.someday, state.selectedTab, all) {
        val shown = all.filter { it.timed || it in top }.map { it.key }.toSet()
        state.someday.filter { it.task.dateType == DateType.FOLLOW && it.key !in shown && (state.selectedTab == null || it.group.within(state.selectedTab)) }
    }

    // 지금 시간 (보고 있는 날이 오늘일 때만)
    val now by produceState(LocalTime.now()) {
        while (true) {
            delay(30_000)
            value = LocalTime.now()
        }
    }
    val nowMin = if (state.today == today) now.hour * 60 + now.minute else null

    LaunchedEffect(focusKey, slots, top) {
        if (focusKey == null) return@LaunchedEffect
        val head = if (top.isNotEmpty()) 1 + top.size else 0
        val inTop = top.indexOfFirst { it.key == focusKey }
        val inSlots = slots.indexOfFirst { (it.item?.key ?: "cat:${it.block.id}") == focusKey }
        val index = when {
            inTop >= 0 -> 1 + inTop
            inSlots >= 0 -> head + inSlots
            else -> -1
        }
        if (index >= 0) {
            list.animateScrollToItem(index)
            onFocused()
        }
    }

    var editingCat by remember { mutableStateOf<CatBlock?>(null) }
    editingCat?.let { CatBlockSheet(it, viewModel) { editingCat = null } }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(start = ListStart, end = Pad, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(RowGap),
    ) {
        if (top.isNotEmpty()) {
            item { SectionTitle("하루종일·기간", top.size) }
            items(top, key = { "top:${it.key}" }) { item ->
                // 기간 일정은 날짜가 카드에 보이게, 하루종일은 시간 열의 글자로 충분
                LabelRow(if (item.task.dateType == DateType.RANGE) "기간" else "하루종일", item, today, viewModel, onEdit, showWhen = item.task.dateType == DateType.RANGE)
            }
        }
        itemsIndexed(slots, key = { _, slot -> "slot:${slot.item?.key ?: "cat"}:${slot.block.id}" }) { index, slot ->
            val next = slots.getOrNull(index + 1)
            val live = nowMin != null && slot.block.startMin <= nowMin && (slot.block.endMin?.let { nowMin < it } ?: true)
            TimelineRow(slot, next, live, today, viewModel, onEdit) { editingCat = it }
        }
        if (bottom.isNotEmpty()) {
            item { SectionTitle("언젠가", bottom.size) }
            items(bottom, key = { "later:${it.key}" }) { item ->
                LabelRow("언젠가", item, today, viewModel, onEdit, showWhen = item.task.dateType == DateType.FOLLOW)
            }
        }
        if (state.canceled.isNotEmpty()) {
            item { SectionTitle("취소", state.canceled.size) }
            items(state.canceled, key = { "canceled:${it.key}" }) { item ->
                LabelRow("취소", item, today, viewModel, onEdit, showWhen = false)
            }
        }
    }
}

// 시간 열에 글자만 있는 카드 (하루종일·기간·언젠가). 점과 선은 없음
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

// 카드 하나 + 왼쪽 시간 열. 시간 열의 한가운데 축에 위에서 아래로: 시작 시간 글자, 시작 점, (실선), 끝 점, 끝 시간 글자.
// 끝 글자 아래에서 다음 카드의 시작 글자 위까지는 점선(두 카드 색을 이어 줌). 글자는 선 위에 겹치지 않음
@Composable
private fun TimelineRow(
    slot: Slot,
    next: Slot?,
    live: Boolean,
    today: LocalDate,
    viewModel: TodayViewModel,
    onEdit: (TaskItem) -> Unit,
    onCat: (CatBlock) -> Unit,
) {
    val item = slot.item
    val color = slot.tone()
    val nextColor = next?.tone() ?: color
    val start = slot.block.startMin
    val end = slot.block.endMin
    val startColor = lerp(Ink, color, 0.72f) // 시작 시간: 카드 색 72% + 글자색 28%, 굵게 (PC 시안)
    val endColor = Muted // 종료 시간: 더 옅게, 보통 굵기

    Box(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val x = (TimeCol / 2 - TimeShift).toPx()
                val dot = DotRadius.toPx()
                val startY = DotY.toPx()
                val endY = if (end != null) size.height - DotY.toPx() else null
                // 실선: 같은 시간대 안
                if (endY != null && endY > startY) {
                    drawLine(lerp(Surface, color, 0.55f), Offset(x, startY), Offset(x, endY), strokeWidth = 2.dp.toPx())
                }
                // 점선: 다음 시간대로. 끝 글자 아래(끝이 없으면 점 아래)부터 다음 카드의 시작 글자 위까지
                if (next != null) {
                    val from = if (endY != null) size.height - 6.dp.toPx() else startY + dot + 3.dp.toPx()
                    val to = size.height + RowGap.toPx() + (LabelTop - 2.dp).toPx()
                    if (to > from) drawLine(
                        Brush.verticalGradient(listOf(lerp(Surface, color, 0.45f), lerp(Surface, nextColor, 0.45f)), startY = from, endY = to),
                        Offset(x, from), Offset(x, to),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
                    )
                }
                // 점. 지금 시간이면 둘레에 은은한 빛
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
                if (endY != null) dotAt(endY, hollow = true)
            },
    ) {
        Box(Modifier.padding(start = TimeCol + CardGap)) {
            if (item != null) {
                TaskCard(
                    item, today, { viewModel.toggleTask(item) }, { viewModel.toggleSubtask(item, it) }, { onEdit(item) },
                    showWhen = false, timeline = true,
                    segment = if (slot.total > 1) slot.index to slot.total else null,
                    glow = live,
                )
            } else if (slot.cat != null) {
                CatCard(slot.cat, live) { onCat(slot.cat) }
            }
        }
        Text(
            clockText(start),
            Modifier.align(Alignment.TopStart).offset(x = -TimeShift, y = LabelTop).width(TimeCol),
            color = startColor, fontSize = FontSizes.Small, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center, maxLines = 1,
        )
        if (end != null) {
            Text(
                clockText(end),
                Modifier.align(Alignment.BottomStart).offset(x = -TimeShift, y = -LabelTop).width(TimeCol),
                color = endColor, fontSize = FontSizes.Small, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center, maxLines = 1,
            )
        }
    }
}
