package dev.seoyun.dayprint.ui.today

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.seoyun.dayprint.data.AppDatabase
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.Category
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.Group
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.data.Task
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.now
import dev.seoyun.dayprint.data.seedSampleIfEmpty
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TaskItem(
    val task: Task,
    val category: Category?,
    val group: Group?,
    val subtasks: List<Subtask>,
    val plan: TimeBlock?, // 오늘 계획 블록 (여러 개면 가장 이른 것)
) {
    val done: Boolean get() = task.doneAt != null
    val progress: Float
        get() = when {
            done -> 1f
            subtasks.isEmpty() -> 0f
            else -> subtasks.count { it.done }.toFloat() / subtasks.size
        }
}

data class TodayState(
    val today: LocalDate = LocalDate.now(),
    val tabs: List<Group> = emptyList(),
    val selectedTab: String? = null, // null 이면 전체
    val week: List<Pair<LocalDate, List<String>>> = emptyList(), // 날짜, 그날 실행한 카테고리 색
    val dday: Pair<Long, String>? = null, // 남은 날, 이름
    val percent: Int = 0,
    val open: List<TaskItem> = emptyList(),
    val finished: List<TaskItem> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)
    private val today = MutableStateFlow(LocalDate.now())
    private val tab = MutableStateFlow<String?>(null)

    private val data = today.flatMapLatest { date ->
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        combine(
            db.categoryDao().observeGroups(),
            db.categoryDao().observeCategories(),
            db.taskDao().observeTasks(),
            db.taskDao().observeSubtasks(),
            db.timeBlockDao().observeBetween(monday, monday.plusDays(6)),
        ) { groups, categories, tasks, subtasks, blocks ->
            build(date, monday, groups, categories, tasks, subtasks, blocks)
        }
    }

    val state = combine(data, tab) { state, selected ->
        fun List<TaskItem>.filtered() =
            if (selected == null) this else filter { (it.group?.parentId ?: it.group?.id) == selected }
        val open = state.open.filtered()
        val finished = state.finished.filtered()
        val all = open + finished
        state.copy(
            selectedTab = selected,
            open = open,
            finished = finished,
            percent = if (all.isEmpty()) 0 else (all.sumOf { it.progress.toDouble() } / all.size * 100).roundToInt(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayState())

    init {
        viewModelScope.launch { db.seedSampleIfEmpty(LocalDate.now()) }
    }

    private fun build(
        date: LocalDate,
        monday: LocalDate,
        groups: List<Group>,
        categories: List<Category>,
        tasks: List<Task>,
        subtasks: List<Subtask>,
        blocks: List<TimeBlock>,
    ): TodayState {
        val categoryById = categories.associateBy { it.id }
        val groupById = groups.associateBy { it.id }
        val categoryIdByTask = tasks.associate { it.id to it.categoryId }

        val items = tasks.filter { it.isOn(date) }.map { task ->
            val category = categoryById[task.categoryId]
            TaskItem(
                task = task,
                category = category,
                group = groupById[category?.groupId],
                subtasks = subtasks.filter { it.taskId == task.id },
                plan = blocks.filter { it.kind == BlockKind.PLAN && it.date == date && it.taskId == task.id }
                    .minByOrNull { it.startMin },
            )
        }.sortedWith(
            // 하루종일 → 시간순 → 시간 없음 → 따라오는 할일
            compareBy<TaskItem> {
                when {
                    it.task.dateType == DateType.FOLLOW -> 3
                    it.task.allDay -> 0
                    it.plan != null -> 1
                    else -> 2
                }
            }.thenBy { it.plan?.startMin ?: 0 },
        )

        val week = (0L..6L).map { offset ->
            val day = monday.plusDays(offset)
            val colors = blocks.filter { it.kind == BlockKind.DONE && it.date == day }
                .mapNotNull { categoryById[it.categoryId ?: categoryIdByTask[it.taskId]]?.color }
                .distinct()
                .take(4)
            day to colors
        }

        val pinned = tasks.firstOrNull { it.isDday && it.isPinned && it.doneAt == null }
        val target = pinned?.endDate ?: pinned?.startDate

        return TodayState(
            today = date,
            tabs = groups.filter { it.parentId == null },
            week = week,
            dday = if (pinned != null && target != null) ChronoUnit.DAYS.between(date, target) to pinned.title else null,
            open = items.filter { !it.done },
            finished = items.filter { it.done },
        )
    }

    private fun Task.isOn(date: LocalDate): Boolean = when (dateType) {
        DateType.DAY -> startDate == date
        DateType.RANGE -> startDate != null && endDate != null && date >= startDate && date <= endDate
        // 끝낼 때까지 따라오고, 끝낸 날까지만 보임
        DateType.FOLLOW -> doneAt == null || Instant.ofEpochMilli(doneAt).atZone(ZoneId.systemDefault()).toLocalDate() == date
        DateType.KEEP -> false
    }

    fun refreshDate() {
        today.value = LocalDate.now()
    }

    fun selectTab(groupId: String?) {
        tab.value = groupId
    }

    fun toggleTask(item: TaskItem) = viewModelScope.launch {
        val finish = !item.done
        db.taskDao().saveTask(item.task.copy(doneAt = if (finish) now() else null, updatedAt = now()))
        item.subtasks.forEach { db.taskDao().saveSubtask(it.copy(done = finish, updatedAt = now())) }
    }

    // 세부할일을 모두 체크하면 할일도 완료 (할일 대시보드와 같은 동작)
    fun toggleSubtask(item: TaskItem, subtask: Subtask) = viewModelScope.launch {
        val changed = subtask.copy(done = !subtask.done, updatedAt = now())
        db.taskDao().saveSubtask(changed)
        val allDone = item.subtasks.all { if (it.id == changed.id) changed.done else it.done }
        if (allDone != item.done) {
            db.taskDao().saveTask(item.task.copy(doneAt = if (allDone) now() else null, updatedAt = now()))
        }
    }

    fun addTask(title: String) = viewModelScope.launch {
        if (title.isBlank()) return@launch
        db.taskDao().saveTask(Task(title = title.trim(), dateType = DateType.DAY, startDate = today.value))
    }
}
