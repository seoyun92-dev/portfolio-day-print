package dev.seoyun.dayprint.ui.calendar

import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.mark
import dev.seoyun.dayprint.ui.common.CategoryMark
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.repeats
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.day.blocksOf
import dev.seoyun.dayprint.ui.day.end
import dev.seoyun.dayprint.ui.edit.CalendarDialog
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

// 한 날의 시간표에서 블록을 고르고 고칠 때 필요한 것
class DayEdit(
    val others: List<TimeBlock>,          // 그날 모든 계획 블록 (겹치지 않게 하려고)
    val selectedId: String?,
    val pending: Pair<Int, Int>?,         // 길게 눌러 잡은 칸 (추가 시트가 열려 있는 동안 점선으로 보임)
    val drop: Pair<Int, Int>?,            // 상단 막대를 끌고 있을 때 놓일 칸
    val dropLabel: String?,
    val onPlaced: (Rect) -> Unit,         // 이 날 열의 화면 위치 (끌어 놓을 곳을 찾으려고)
    val canEdit: (TimeBlock) -> Boolean,  // 옮기기·늘리기가 되는 블록인지
    val planned: Boolean,                 // 계획을 만들 수 있는 날 (오늘부터)
    val onSelect: (String?) -> Unit,
    val onAdd: (Int, Int) -> Unit,        // 빈 칸을 길게 눌러 새 할일 (시작, 끝)
    val onChange: (TimeBlock, Int, Int) -> Unit,
)

// 주·3일 보기의 블록 선택과 아래 도구 줄. 계획만 고칠 수 있고 실행은 고르기만(복사만 됨)
@Stable
class PlanEditor(private val viewModel: CalendarViewModel) {
    var selectedId by mutableStateOf<String?>(null)
    var pending by mutableStateOf<Triple<LocalDate, Int, Int>?>(null) // 날짜, 시작, 끝
    private var copying by mutableStateOf(false)

    // 상단 막대(하루종일·따라오는 할일)를 끌어 시간표에 놓는 중
    data class Drag(val event: CalendarEvent, val at: Offset) // at: 손가락의 화면 위치
    var drag by mutableStateOf<Drag?>(null)
        private set
    private val columns = mutableMapOf<LocalDate, Rect>() // 날짜별 열의 화면 위치 (스크롤된 전체 높이)
    var viewport: Rect? = null                            // 시간표가 보이는 화면 영역
    var firstDay: LocalDate = LocalDate.now()             // 지금 보이는 날들
    var lastDay: LocalDate = LocalDate.now()

    private lateinit var data: CalendarData
    private var rows: List<TimeBlock> = emptyList()
    private var today: LocalDate = LocalDate.now()
    private var onAdd: (LocalDate, Int, Int) -> Unit = { _, _, _ -> }
    private var onCopy: (TimeBlock, LocalDate) -> Unit = { _, _ -> }

    fun update(
        data: CalendarData, rows: List<TimeBlock>, today: LocalDate,
        onAdd: (LocalDate, Int, Int) -> Unit, onCopy: (TimeBlock, LocalDate) -> Unit,
    ) {
        this.data = data
        this.rows = rows
        this.today = today
        this.onAdd = onAdd
        this.onCopy = onCopy
    }

    private val selected: TimeBlock?
        get() = selectedId?.let { id -> rows.firstOrNull { it.id == id && !it.deleted } }

    // 반복 할일의 계획은 규칙에 있어서 여기서는 고치지 않음
    private fun editable(block: TimeBlock): Boolean =
        block.kind == BlockKind.PLAN && block.date >= today && !block.id.startsWith("rep:") &&
            data.tasks.firstOrNull { it.id == block.taskId }?.repeats != true

    fun editFor(day: LocalDate): DayEdit = DayEdit(
        others = blocksOf(rows, data, day, today, BlockKind.PLAN),
        selectedId = selected?.id,
        pending = pending?.takeIf { it.first == day }?.let { it.second to it.third },
        drop = drag?.let { slotAt(it.at) }?.takeIf { it.first == day }?.let { it.second to it.third },
        dropLabel = drag?.event?.task?.title,
        onPlaced = { columns[day] = it },
        canEdit = { editable(it) },
        planned = day >= today,
        onSelect = { id -> selectedId = id?.takeIf { s -> rows.any { it.id == s && !it.deleted } } },
        onAdd = { start, end ->
            pending = Triple(day, start, end)
            onAdd(day, start, end)
        },
        onChange = { block, start, end -> viewModel.savePlan(block.copy(startMin = start, endMin = end)) },
    )

    // 선택한 블록을 가까운 빈 시간에 1시간으로 하나 더 (같은 할일의 다른 시간대)
    private fun split() {
        val block = selected ?: return
        if (!editable(block)) return
        val others = blocksOf(rows, data, block.date, today, BlockKind.PLAN)
        val start = nearestFree(others, block.end, 60) ?: return
        val created = TimeBlock(
            kind = BlockKind.PLAN, date = block.date, startMin = start, endMin = start + 60,
            taskId = block.taskId, categoryId = block.categoryId,
        )
        viewModel.savePlan(created)
        selectedId = created.id
    }

    // around 에 가장 가까운, 다른 블록과 겹치지 않는 length 분 자리의 시작 (없으면 null)
    private fun nearestFree(others: List<TimeBlock>, around: Int, length: Int): Int? =
        (0..(1440 - length) step 10)
            .filter { t -> others.none { it.startMin < t + length && it.end > t } }
            .minByOrNull { abs(it - around) }

    // 막대를 끌 수 있는지: 시간 없는 하루 할일·따라오는 할일·반복 할일의 회차
    fun canDrag(event: CalendarEvent): Boolean {
        val task = event.task
        if (task.repeats) return event.occurrence != null
        return task.dateType == DateType.FOLLOW || (task.dateType == DateType.DAY && event.start == event.end)
    }

    fun startDrag(event: CalendarEvent, at: Offset) {
        drag = Drag(event, at)
    }

    fun dragTo(at: Offset) {
        drag = drag?.copy(at = at)
    }

    fun cancelDrag() {
        drag = null
    }

    // 손가락 아래의 날과 시간. 가까운 빈 1시간으로 밀어 넣음 (시간표 밖이거나 지난 날이면 null)
    private fun slotAt(at: Offset): Triple<LocalDate, Int, Int>? {
        val view = viewport ?: return null
        if (!view.contains(at)) return null
        val entry = columns.entries.firstOrNull { it.key >= firstDay && it.key <= lastDay && at.x >= it.value.left && at.x < it.value.right } ?: return null
        val day = entry.key
        if (day < today) return null
        // 오늘 열은 왼쪽 절반이 계획, 오른쪽 절반이 실행. 실행 칸에는 놓을 수 없음
        if (day == today && at.x >= entry.value.left + entry.value.width / 2f) return null
        val minute = ((at.y - entry.value.top) / entry.value.height * 24f * 60f).toInt().coerceIn(0, 1439)
        val others = blocksOf(rows, data, day, today, BlockKind.PLAN)
        val start = nearestFree(others, minute / 10 * 10, 60) ?: return null
        return Triple(day, start, start + 60)
    }

    // 놓기: 할일을 그날 하루 할일로 하고 시간을 정함
    fun drop() {
        val current = drag ?: return
        drag = null
        val slot = slotAt(current.at) ?: return
        viewModel.placeTask(current.event, slot.first, slot.second, slot.third)
    }

    // 이 시간대만 지움. 할일은 그대로
    private fun delete() {
        val block = selected ?: return
        if (!editable(block)) return
        viewModel.savePlan(block.copy(deleted = true))
        selectedId = null
    }

    // 블록을 고르면 입력줄 자리에 나오는 도구 줄. 아이콘만: 나누기, 복사, 삭제, 닫기
    @Composable
    fun Tool() {
        val block = selected ?: return
        val canEdit = editable(block)
        val task = data.tasks.firstOrNull { it.id == block.taskId }
        val category = data.allCategories.firstOrNull { it.id == (task?.categoryId ?: block.categoryId) }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp)
                .height(42.dp)
                .drawBehind { drawRect(Accent, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                CategoryMark(category?.mark.orEmpty(), colorOf(category?.color))
                Text(
                    task?.title ?: category?.name ?: "미지정",
                    Modifier.weight(1f, fill = false),
                    color = Ink, fontSize = FontSizes.Title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(clockText(block.startMin) + " – " + clockText(block.end), color = Muted, fontSize = FontSizes.Caption, maxLines = 1)
            }
            ToolIcon(IconPath.SPLIT, canEdit) { split() }
            ToolIcon(IconPath.COPY, block.taskId != null) { copying = true }
            ToolIcon(IconPath.TRASH, canEdit, Bad) { delete() }
            ToolIcon(IconPath.CLOSE, true) { selectedId = null }
        }
        if (copying) {
            CalendarDialog(false, block.date, block.date, { copying = false }) { picked, _ ->
                copying = false
                onCopy(block, picked)
            }
        }
    }
}

@Composable
internal fun rememberPlanEditor(
    viewModel: CalendarViewModel,
    data: CalendarData,
    rows: List<TimeBlock>,
    today: LocalDate,
    sheetOpen: Boolean, // 할일 추가·수정 시트가 열려 있는지. 닫히면 잡아 둔 칸 표시를 지움
    onAdd: (LocalDate, Int, Int) -> Unit,
    onCopy: (TimeBlock, LocalDate) -> Unit,
): PlanEditor {
    val editor = remember(viewModel) { PlanEditor(viewModel) }
    editor.update(data, rows, today, onAdd, onCopy)
    LaunchedEffect(sheetOpen) { if (!sheetOpen) editor.pending = null }
    return editor
}

private fun clockText(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

@Composable
private fun ToolIcon(path: String, enabled: Boolean, color: Color = Muted, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(path, if (enabled) color else Line, size = 20.dp)
    }
}

// 누르면 블록 고르기 (빈 곳이면 해제), 계획 쪽은 빈 칸을 길게 누르면 새 할일
@Composable
internal fun laneGestures(kind: BlockKind, blocks: List<TimeBlock>, edit: DayEdit): Modifier {
    val current by rememberUpdatedState(edit)
    val list by rememberUpdatedState(blocks)
    return Modifier.pointerInput(kind, HourHeight) {
        val row = HourHeight.toPx()
        fun minuteAt(y: Float) = (y / row * 60f).toInt().coerceIn(0, 1439)
        // 짧은 블록은 누르기 어려워서 가까운 것까지
        fun hit(minute: Int): TimeBlock? =
            list.firstOrNull { it.startMin <= minute && minute < it.end }
                ?: list.filter { minute >= it.startMin - 8 && minute < it.end + 8 }
                    .minByOrNull { abs(minute - (it.startMin + it.end) / 2) }
        detectTapGestures(
            onTap = { p -> current.onSelect(hit(minuteAt(p.y))?.id) },
            onLongPress = { p ->
                if (kind == BlockKind.PLAN && current.planned) {
                    val minute = minuteAt(p.y)
                    if (current.others.none { it.startMin <= minute && minute < it.end }) {
                        val start = minute / 10 * 10
                        val next = current.others.filter { it.startMin >= start }.minOfOrNull { it.startMin } ?: 1440
                        val end = minOf(start + 60, next)
                        if (end - start >= 10) current.onAdd(start, end)
                    }
                }
            },
        )
    }
}

// 끈 만큼을 10분 단위 분으로 알려 줌
@Composable
private fun dragMinutes(onDrag: (Int) -> Unit, onDone: () -> Unit): Modifier {
    val move by rememberUpdatedState(onDrag)
    val done by rememberUpdatedState(onDone)
    return Modifier.pointerInput(HourHeight) {
        val row = HourHeight.toPx()
        var total = 0f
        detectDragGestures(
            onDragStart = { total = 0f },
            onDrag = { change, amount ->
                change.consume()
                total += amount.y
                move((total / row * 6f).roundToInt() * 10)
            },
            onDragEnd = { done() },
            onDragCancel = { done() },
        )
    }
}

// 고른 블록: 테두리, (계획이면) 몸통을 끌어 옮기고 위·아래 동그라미를 끌어 시작·종료 조절. 다른 블록과 겹치지 않는 범위까지만
@Composable
internal fun SelectedBlock(block: TimeBlock, editable: Boolean, edit: DayEdit) {
    var shown by remember(block.id, block.startMin, block.end) { mutableStateOf<Pair<Int, Int>?>(null) }
    val start = shown?.first ?: block.startMin
    val end = shown?.second ?: block.end
    val low = edit.others.filter { it.id != block.id && it.end <= block.startMin }.maxOfOrNull { it.end } ?: 0
    val high = edit.others.filter { it.id != block.id && it.startMin >= block.end }.minOfOrNull { it.startMin } ?: 1440
    val length = block.end - block.startMin

    fun commit() {
        val now = shown
        if (now != null && (now.first != block.startMin || now.second != block.end)) {
            edit.onChange(block, now.first, now.second)
        } else {
            shown = null
        }
    }

    val move = dragMinutes(
        onDrag = { d ->
            val s = (block.startMin + d).coerceIn(low, maxOf(low, high - length))
            shown = s to s + length
        },
        onDone = { commit() },
    )
    val top = dragMinutes(
        onDrag = { d -> shown = (block.startMin + d).coerceIn(low, maxOf(low, block.end - 10)) to block.end },
        onDone = { commit() },
    )
    val bottom = dragMinutes(
        onDrag = { d -> shown = block.startMin to (block.end + d).coerceIn(block.startMin + 10, maxOf(block.startMin + 10, high)) },
        onDone = { commit() },
    )

    Box(
        Modifier
            .offset(y = HourHeight * (start / 60f))
            .fillMaxWidth()
            .height(maxOf(HourHeight * ((end - start) / 60f) - 2.dp, 3.dp))
            .background(Accent.copy(alpha = 0.16f), RoundedCornerShape(3.dp))
            .border(1.5.dp, Accent, RoundedCornerShape(3.dp))
            .then(if (editable) move else Modifier),
    ) {
        if (editable) {
            Handle(Modifier.align(Alignment.TopStart).offset(x = (-8).dp, y = (-12).dp).then(top))
            Handle(Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 12.dp).then(bottom))
        }
    }
}

// 길게 눌러 잡은 칸: 점선 보라 칸과 시작 시각
@Composable
internal fun PendingSlot(start: Int, end: Int, label: String = "") {
    Box(
        Modifier
            .offset(y = HourHeight * (start / 60f))
            .fillMaxWidth()
            .height(maxOf(HourHeight * ((end - start) / 60f) - 2.dp, 3.dp))
            .background(Accent.copy(alpha = 0.10f), RoundedCornerShape(3.dp))
            .drawBehind {
                drawRoundRect(
                    Accent,
                    cornerRadius = CornerRadius(3.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            },
    ) {
        Text(
            if (label.isEmpty()) clockText(start) else clockText(start) + " " + label,
            Modifier.padding(start = 3.dp, top = 1.dp),
            color = Accent, fontSize = FontSizes.Mini, fontWeight = FontWeight.Bold, maxLines = 1,
        )
    }
}

// 상단 막대를 길게 눌러 끌면 시간표에 놓을 수 있음
@Composable
internal fun barDrag(editor: PlanEditor, event: CalendarEvent): Modifier {
    var origin by remember { mutableStateOf(Offset.Zero) }
    return Modifier
        .onGloballyPositioned { origin = it.positionInRoot() }
        .pointerInput(event.task.id, event.start) {
            detectDragGesturesAfterLongPress(
                onDragStart = { p -> editor.startDrag(event, origin + p) },
                onDrag = { change, _ ->
                    change.consume()
                    editor.dragTo(origin + change.position)
                },
                onDragEnd = { editor.drop() },
                onDragCancel = { editor.cancelDrag() },
            )
        }
}

@Composable
private fun Handle(modifier: Modifier) {
    Box(modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(11.dp).background(Surface, CircleShape).border(1.5.dp, Accent, CircleShape))
    }
}
