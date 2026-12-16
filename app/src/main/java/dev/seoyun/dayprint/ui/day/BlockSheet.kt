package dev.seoyun.dayprint.ui.day

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.repeats
import dev.seoyun.dayprint.ui.common.KeepSheetStill
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.calendar.events
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.theme.Surface2
import dev.seoyun.dayprint.ui.today.Check
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

// 같은 것의 블록인지: 할일이면 할일로, '기타'면 카테고리로
fun TimeBlock.isFor(target: PaintTarget) =
    if (target.taskId != null) taskId == target.taskId else taskId == null && categoryId == target.categoryId

// 시트에서 체크할 할일. 반복 할일은 회차를 알 수 있을 때만
internal fun itemOf(data: CalendarData, todayState: TodayState, date: LocalDate, taskId: String): TaskItem? {
    if (date == todayState.today) {
        // 밀려서 따라온 회차까지 오늘 카드와 똑같이
        todayState.all.firstOrNull { it.task.id == taskId }?.let { return it }
    }
    val task = data.tasks.firstOrNull { it.id == taskId } ?: return null
    val occurrence = data.events(date, date, todayState.today).firstOrNull { it.task.id == taskId }?.occurrence
    if (task.repeats && occurrence == null) return null
    var subtasks = data.subtasks.filter { it.taskId == taskId }
    if (occurrence != null) subtasks = subtasks.map { it.copy(done = it.id in occurrence.checkedIds) }
    val category = data.categories.firstOrNull { it.id == task.categoryId }
    val group = data.groups.firstOrNull { it.id == category?.groupId }
    return TaskItem(task, category, group, subtasks, null, occurrence, data.groups.firstOrNull { it.id == group?.parentId })
}

// 블록 하나를 눌렀을 때: 그날 계획·실행 시간 비교, 할일·세부할일 체크
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockSheet(
    data: CalendarData,
    todayState: TodayState,
    date: LocalDate,
    target: PaintTarget,
    plan: List<TimeBlock>,
    done: List<TimeBlock>,
    onToggle: (TaskItem) -> Unit,
    onToggleSubtask: (TaskItem, Subtask) -> Unit,
    onClose: () -> Unit,
) {
    val task = data.tasks.firstOrNull { it.id == target.taskId }
    val category = data.allCategories.firstOrNull { it.id == (task?.categoryId ?: target.categoryId) }
    val group = data.allGroups.firstOrNull { it.id == category?.groupId }
    val color = colorOf(category?.color)
    val item = target.taskId?.let { itemOf(data, todayState, date, it) }
    val planned = plan.sumOf { it.end - it.startMin }
    val spent = done.sumOf { it.end - it.startMin }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.fillMaxWidth().nestedScroll(KeepSheetStill).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
            // 윗줄 그룹 › 카테고리, 아랫줄 하트 · 이름 · 체크
            val top = data.allGroups.firstOrNull { it.id == group?.parentId }
            val path = listOfNotNull(top?.name, group?.name, if (task != null) category?.name else null).joinToString(" › ")
            if (path.isNotEmpty()) Text(path, color = Muted, fontSize = 11.sp)
            Row(
                Modifier.padding(top = 2.dp, bottom = 14.dp).height(28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Heart(listOf(color))
                Text(
                    task?.title ?: category?.name ?: "미지정",
                    Modifier.weight(1f),
                    color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (item != null) Check(item.done, color, 15) { onToggle(item) }
            }

            Column(
                Modifier.fillMaxWidth().background(Surface2, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TimeLine("계획", plan, planned, Muted)
                TimeLine("실행", done, spent, Accent)
                if (planned > 0 && spent > 0) {
                    Box(Modifier.fillMaxWidth().padding(top = 2.dp).height(5.dp).background(lerp(Surface, Accent, 0.18f), RoundedCornerShape(3.dp))) {
                        Box(Modifier.fillMaxWidth(minOf(spent.toFloat() / planned, 1f)).height(5.dp).background(Accent, RoundedCornerShape(3.dp)))
                    }
                    Row(Modifier.fillMaxWidth()) {
                        val diff = spent - planned
                        Text(
                            when {
                                diff > 0 -> "계획보다 ${words(diff)} 더 함"
                                diff < 0 -> "계획보다 ${words(abs(diff))} 덜 함"
                                else -> "계획만큼 함"
                            },
                            Modifier.weight(1f), color = Muted, fontSize = 11.sp,
                        )
                        Text(
                            "${(spent * 100f / planned).roundToInt()}%",
                            color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }

            if (item != null && item.subtasks.isNotEmpty()) {
                val count = item.subtasks.count { it.done }
                Row(Modifier.padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("세부할일", Modifier.weight(1f), color = Muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("$count/${item.subtasks.size}", color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                }
                Box(Modifier.fillMaxWidth().height(4.dp).background(lerp(Surface, color, 0.18f), RoundedCornerShape(2.dp))) {
                    Box(Modifier.fillMaxWidth(count.toFloat() / item.subtasks.size).height(4.dp).background(color, RoundedCornerShape(2.dp)))
                }
                item.subtasks.forEach { subtask ->
                    Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Check(subtask.done, color, 15) { onToggleSubtask(item, subtask) }
                        Text(
                            subtask.title,
                            color = if (subtask.done) Muted else Ink,
                            textDecoration = if (subtask.done) TextDecoration.LineThrough else null,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
    }
}

// 계획 15:00 – 17:00  02h 00m (여러 번이면 시간대를 줄 바꿔 나열)
@Composable
private fun TimeLine(label: String, blocks: List<TimeBlock>, total: Int, totalColor: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(36.dp), color = Muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (blocks.isEmpty()) "–" else blocks.joinToString("\n") { "${clock(it.startMin)} – ${clock(it.end)}" },
            Modifier.weight(1f),
            color = Ink, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
        )
        if (total > 0) {
            Text(
                span(total),
                color = totalColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
            )
        }
    }
}

private fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

// 숫자를 세로로 맞춰 보는 곳: 언제나 두 자리 "02h 05m"
internal fun span(minutes: Int): String = "%02dh %02dm".format(minutes / 60, minutes % 60)

// 문장 속에서는 "2시간 5분"
private fun words(minutes: Int): String = listOfNotNull(
    (minutes / 60).takeIf { it > 0 }?.let { "${it}시간" },
    (minutes % 60).takeIf { it > 0 }?.let { "${it}분" },
).joinToString(" ")
