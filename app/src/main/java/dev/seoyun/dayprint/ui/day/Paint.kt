package dev.seoyun.dayprint.ui.day

import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.newId
import java.time.LocalDate

// 칠할 것: 할일이면 taskId, '기타'(식사·수면 등)면 categoryId
data class PaintTarget(val taskId: String?, val categoryId: String?)

val TimeBlock.target: PaintTarget get() = PaintTarget(taskId, categoryId)

// 끝이 비어 있으면(실행 중) 우선 10분으로
val TimeBlock.end: Int get() = endMin ?: (startMin + 10)

// 반복 할일의 시간은 블록이 아니라 할일에 있어서, 화면에서만 만든 블록을 씀
fun repeatBlockId(taskId: String, date: LocalDate) = "rep:$taskId:$date"

// [start, end) 를 칠한(target 이 null 이면 지운) 결과로 저장할 블록들
fun paint(blocks: List<TimeBlock>, date: LocalDate, kind: BlockKind, start: Int, end: Int, target: PaintTarget?): List<TimeBlock> {
    val changes = mutableListOf<TimeBlock>()
    var from = start
    var to = end

    // 같은 것이 붙어 있거나 겹치면 하나로 합침
    val same = if (target == null) emptyList() else blocks.filter { it.target == target && it.startMin <= end && it.end >= start }
    same.forEach {
        from = minOf(from, it.startMin)
        to = maxOf(to, it.end)
        changes += it.copy(deleted = true)
    }

    // 다른 블록은 덧칠한 만큼 잘라냄
    blocks.filter { it !in same && it.startMin < to && it.end > from }.forEach {
        val before = it.startMin < from
        val after = it.end > to
        when {
            before && after -> {
                changes += it.copy(endMin = from)
                changes += it.copy(id = newId(), startMin = to)
            }
            before -> changes += it.copy(endMin = from)
            after -> changes += it.copy(startMin = to)
            else -> changes += it.copy(deleted = true)
        }
    }

    if (target != null) {
        changes += TimeBlock(
            kind = kind, date = date, startMin = from, endMin = to,
            taskId = target.taskId, categoryId = target.categoryId,
        )
    }
    return changes
}
