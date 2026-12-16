package dev.seoyun.dayprint.ui.calendar

import dev.seoyun.dayprint.data.StatBucket
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.Category
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.Group
import dev.seoyun.dayprint.data.Occurrence
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.data.Task
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.matches
import dev.seoyun.dayprint.data.repeats
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class CalendarData(
    val groups: List<Group> = emptyList(),
    val categories: List<Category> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val occurrences: List<Occurrence> = emptyList(),
    val subtasks: List<Subtask> = emptyList(),
    val blocks: List<TimeBlock> = emptyList(),
    // 삭제한 것까지. 시간 기록을 그릴 때만 쓰고, 고르는 목록에는 위의 것을 씀
    val allGroups: List<Group> = emptyList(),
    val allCategories: List<Category> = emptyList(),
    val buckets: List<StatBucket> = emptyList(), // 통계 분류
)

// 달력에 그릴 막대 하나
data class CalendarEvent(
    val task: Task,
    val occurrence: Occurrence?, // 반복 할일이면 그 회차
    val color: String?,
    val start: LocalDate,
    val end: LocalDate,
) {
    val done: Boolean get() = if (occurrence != null) occurrence.doneAt != null else task.doneAt != null
}

// from ~ to 에 걸리는 막대들
fun CalendarData.events(from: LocalDate, to: LocalDate, today: LocalDate): List<CalendarEvent> {
    val colors = categories.associate { it.id to it.color }
    val occurrencesByTask = occurrences.groupBy { it.taskId }
    val days = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList()

    return tasks.flatMap { task ->
        fun event(start: LocalDate, end: LocalDate = start, occurrence: Occurrence? = null) =
            CalendarEvent(task, occurrence, colors[task.categoryId], start, end)

        if (task.repeats) {
            val saved = occurrencesByTask[task.id].orEmpty().associateBy { it.date }
            val first = task.repeatFrom ?: task.startDate
            val byRule = days.filter { first != null && it >= first && task.matches(it) }
                .map { saved[it] ?: Occurrence.of(task.id, it) }
                .filter { !it.skipped && it.movedTo == null }
                .map { event(it.date, occurrence = it) }
            // 날짜를 옮긴 회차는 옮긴 날에
            val moved = saved.values.filter { !it.skipped && it.movedTo != null }
                .map { event(it.movedTo!!, occurrence = it) }
            byRule + moved
        } else {
            val start = task.startDate
            when (task.dateType) {
                DateType.DAY -> listOfNotNull(start?.let { event(it) })
                DateType.RANGE -> listOfNotNull(start?.let { event(it, task.endDate ?: it) })
                // 따라오는 할일: 오늘에, 끝냈으면 끝낸 날에
                DateType.FOLLOW -> listOf(
                    event(task.doneAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() } ?: today),
                )
                DateType.KEEP -> emptyList()
            }
        }
    }.filter { it.end >= from && it.start <= to }
}

// 그날 실행한 카테고리 색 (하트)
fun CalendarData.doneColors(date: LocalDate, hidden: Set<String>): List<String> {
    val colors = allCategories.associate { it.id to it.color }
    val categoryByTask = tasks.associate { it.id to it.categoryId }
    return blocks.filter { it.kind == BlockKind.DONE && it.date == date }
        .map { it.categoryId ?: categoryByTask[it.taskId] }
        .filter { filterId(it) !in hidden }
        .mapNotNull { colors[it] }
        .distinct()
        .take(4)
}

// 한 주 안에서 겹치지 않게 줄을 정함. 먼저 시작하고 긴 것부터 위에
// rank 가 있으면 그 순서(작은 것이 위)가 먼저, 그 안에서 시작·긴 것 순
fun layoutWeek(events: List<CalendarEvent>, weekStart: LocalDate, rank: (CalendarEvent) -> Int = { 0 }): List<Pair<CalendarEvent, Int>> {
    val weekEnd = weekStart.plusDays(6)
    val lanes = mutableListOf<LocalDate>() // 줄마다 마지막으로 차 있는 날
    return events
        .filter { it.end >= weekStart && it.start <= weekEnd }
        .sortedWith(
            compareBy<CalendarEvent> { rank(it) }
                .thenBy { maxOf(it.start, weekStart) }
                .thenByDescending { it.end }
                .thenBy { it.task.repeatStartMin ?: Int.MAX_VALUE }
                .thenBy { it.task.title },
        )
        .map { event ->
            val start = maxOf(event.start, weekStart)
            var lane = lanes.indexOfFirst { it < start }
            if (lane < 0) {
                lane = lanes.size
                lanes.add(event.end)
            } else {
                lanes[lane] = event.end
            }
            event to lane
        }
}
