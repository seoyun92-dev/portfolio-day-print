package dev.seoyun.dayprint.ui.day

import dev.seoyun.dayprint.data.extraIds
import dev.seoyun.dayprint.data.repeats
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.calendar.events
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayState
import java.time.LocalDate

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
    return TaskItem(
        task, category, group, subtasks, null, occurrence, data.groups.firstOrNull { it.id == group?.parentId },
        extras = task.extraIds.mapNotNull { id -> data.categories.firstOrNull { it.id == id } }.filter { it.id != task.categoryId },
    )
}

// 숫자를 세로로 맞춰 보는 곳: 언제나 두 자리 "02h 05m"
internal fun span(minutes: Int): String = "%02dh %02dm".format(minutes / 60, minutes % 60)
