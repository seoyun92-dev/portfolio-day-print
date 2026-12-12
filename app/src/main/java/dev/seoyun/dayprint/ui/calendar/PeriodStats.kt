package dev.seoyun.dayprint.ui.calendar

import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.ui.day.repeatBlockId
import java.time.LocalDate
import kotlin.math.roundToInt

// 캘린더 보기의 통계 범위: 화면에 보이는 기간 + 그 보기의 필터
data class Period(val name: String, val from: LocalDate, val to: LocalDate, val hidden: Set<String>) {
    // 아직 안 온 날은 빼고 셈. 통째로 앞날이면 전부
    fun end(today: LocalDate) = if (from > today) to else minOf(to, today)
}

// 할일마다 (끝냈는지, 채운 몫). 반복 할일은 회차마다 하나
fun CalendarData.progressIn(period: Period, today: LocalDate): List<Pair<Boolean, Float>> {
    val byTask = subtasks.groupBy { it.taskId }
    return events(period.from, period.end(today), today)
        .filter { (it.task.categoryId ?: NO_CATEGORY) !in period.hidden }
        .map { event ->
            val own = byTask[event.task.id].orEmpty()
            val checked = event.occurrence?.checkedIds
            val part = when {
                event.done -> 1f
                own.isEmpty() -> 0f
                else -> own.count { if (checked != null) it.id in checked else it.done }.toFloat() / own.size
            }
            event.done to part
        }
}

fun percentOfProgress(values: List<Pair<Boolean, Float>>) =
    if (values.isEmpty()) 0 else (values.sumOf { it.second.toDouble() } / values.size * 100).roundToInt()

// 기간 안의 계획 또는 실행 블록. 반복 할일의 정해진 시간도 계획에 포함
fun CalendarData.blocksIn(rows: List<TimeBlock>, period: Period, today: LocalDate, kind: BlockKind): List<TimeBlock> {
    val end = period.end(today)
    val saved = rows.filter { it.date >= period.from && it.date <= end && it.kind == kind && !it.deleted }
    val repeating = if (kind != BlockKind.PLAN) emptyList() else {
        val ids = rows.map { it.id }.toSet()
        events(period.from, end, today).mapNotNull { event ->
            val start = event.task.repeatStartMin ?: return@mapNotNull null
            val id = repeatBlockId(event.task.id, event.start)
            if (id in ids) return@mapNotNull null
            TimeBlock(
                id = id, kind = BlockKind.PLAN, date = event.start, startMin = start,
                endMin = event.task.repeatEndMin ?: minOf(start + 60, 24 * 60), taskId = event.task.id,
            )
        }
    }
    val categoryByTask = tasks.associate { it.id to it.categoryId }
    return (saved + repeating).filter { (categoryByTask[it.taskId] ?: it.categoryId ?: NO_CATEGORY) !in period.hidden }
}
