package dev.seoyun.dayprint.ui.today

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.Flow
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.seoyun.dayprint.data.extraIds
import dev.seoyun.dayprint.data.AppDatabase
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.Category
import androidx.room.withTransaction
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.Group
import dev.seoyun.dayprint.data.Occurrence
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.data.Task
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.matches
import dev.seoyun.dayprint.data.nextDate
import dev.seoyun.dayprint.data.repeats
import dev.seoyun.dayprint.data.now
import dev.seoyun.dayprint.data.seedSampleIfEmpty
import dev.seoyun.dayprint.ui.day.repeatBlockId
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

// 카드에 #태그로 붙는 보조 카테고리 또는 그룹. 색이 없으면 중립색
data class Tag(val id: String, val name: String, val color: String?, val isGroup: Boolean = false)

// 태그로 붙은 보조 카테고리·그룹 (주 카테고리·주 그룹은 뺌). id 는 겹치지 않아서 같은 목록에 섞어 저장함
fun Task.tags(categories: List<Category>, groups: List<Group>): List<Tag> = extraIds.mapNotNull { id ->
    categories.firstOrNull { it.id == id }?.takeIf { it.id != categoryId }?.let { Tag(it.id, it.name, it.color) }
        ?: groups.firstOrNull { it.id == id }?.takeIf { it.id != groupId }?.let { Tag(it.id, it.name, it.color, isGroup = true) }
}

data class TaskItem(
    val task: Task,
    val category: Category?,
    val group: Group?,
    val subtasks: List<Subtask>,
    val plan: TimeBlock?, // 오늘 계획 블록 (여러 개면 가장 이른 것)
    val occurrence: Occurrence? = null, // 반복 할일이면 이 카드의 회차
    val topGroup: Group? = null, // group 이 2차 그룹이면 그 위의 1차 그룹
    val planCount: Int = 1, // 그날 계획 구간 수 (색칠하다 쪼개지면 2 이상)
    val planEnd: Int? = null, // 구간이 여러 개일 때 마지막 구간의 끝 (하나라도 끝이 없으면 null)
    val plans: List<TimeBlock> = emptyList(), // 그날 계획 구간들 (이른 순). 타임라인 보기에서 구간마다 카드를 그림
    val extras: List<Tag> = emptyList(), // 태그처럼 붙인 보조 카테고리·그룹
) {
    // 타임라인에 그릴 구간들. 구간이 여럿이면 전부, 아니면 plan 하나(반복 규칙의 시간도 포함), 시간이 없으면 빈 목록
    val segments: List<TimeBlock> get() = if (plans.size > 1) plans else listOfNotNull(plan)

    // 시간이 없는 카드. 반복 할일은 규칙의 하루종일보다 그 회차에 실제로 칠한 시간이 우선
    val untimed: Boolean get() = plan == null || (task.allDay && occurrence == null)

    val done: Boolean get() = if (occurrence != null) occurrence.doneAt != null else task.doneAt != null
    // 하지 않기로 한 것 (끝낸 것처럼 목록에서 빠지되 카드에는 취소로 남음)
    val canceled: Boolean get() = done && (occurrence?.canceled ?: task.canceled)
    val key: String get() = occurrence?.id ?: task.id
    // 이 회차를 하기로 한 날
    val dueDate: LocalDate? get() = occurrence?.let { it.movedTo ?: it.date }
    val progress: Float
        get() = when {
            done -> 1f
            subtasks.isEmpty() -> 0f
            else -> subtasks.count { it.done }.toFloat() / subtasks.size
        }
}

// 탭으로 고른 그룹(1차면 그 아래 2차까지)에 속하는지
fun Group?.within(tab: String) = this != null && (id == tab || parentId == tab)

// 진행률: 세부할일을 체크한 만큼도 침
// 취소한 것은 진행률에서 뺌
fun percentOfItems(all: List<TaskItem>): Int {
    val items = all.filter { !it.canceled }
    return if (items.isEmpty()) 0 else (items.sumOf { it.progress.toDouble() } / items.size * 100).roundToInt()
}

// 구간이 둘 이상일 때 마지막 구간의 끝. 끝이 없는(실행 중) 구간이 있으면 null
fun lastEndOf(plans: List<TimeBlock>): Int? =
    if (plans.size < 2 || plans.any { it.endMin == null }) null else plans.maxOf { it.endMin ?: 0 }

// 디데이 목록의 한 줄. 반복 할일이면 다음 회차 기준
data class DdayItem(
    val task: Task,
    val date: LocalDate,
    val days: Long,
    val subtasks: List<Subtask>,
    val occurrence: Occurrence?,
    val category: Category?,
)

// 할일 없이 카테고리만으로 칠한 블록 (식사·수면 등). 타임라인에 카드로 보임
data class CatBlock(val block: TimeBlock, val category: Category?)

data class TodayState(
    val today: LocalDate = LocalDate.now(),
    val tabs: List<Group> = emptyList(),
    val selectedTab: String? = null, // null 이면 전체. 1차나 2차 그룹 id
    val subTabs: List<Group> = emptyList(), // 2차 그룹
    val week: List<Pair<LocalDate, List<String>>> = emptyList(), // 날짜, 그날 실행한 카테고리 색
    val dday: Pair<Long, String>? = null, // 남은 날, 이름
    val ddays: List<DdayItem> = emptyList(), // 안 끝낸 디데이, 가까운 순
    val percent: Int = 0,
    val open: List<TaskItem> = emptyList(),
    val finished: List<TaskItem> = emptyList(),
    val canceled: List<TaskItem> = emptyList(), // 하지 않기로 한 것 (끝낸 게 아니라 따로 모음)
    val all: List<TaskItem> = emptyList(), // 필터와 상관없이 전부 (하루 요약)
    val someday: List<TaskItem> = emptyList(), // 날짜 없는 할일 (언젠가 화면)
    val catBlocks: List<CatBlock> = emptyList(), // 카테고리만으로 칠한 블록 (시작 시간 순). 계획·실행 둘 다
    val doneTaskBlocks: List<TimeBlock> = emptyList(), // 할일로 칠한 실행 블록 (시작 시간 순). 타임라인 실행 쪽에 보임
)

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)
    private val today = MutableStateFlow(LocalDate.now())
    private val tab = MutableStateFlow<String?>(null)

    var day by mutableStateOf<LocalDate?>(null) // 오늘 탭에서 보고 있는 날. null 이면 오늘
    var focusId by mutableStateOf<String?>(null) // 복사한 할일. 오늘 탭이 열리면 그 카드로 스크롤
    var timeline by mutableStateOf(false) // 타임라인 보기. 월 보기에서 날짜를 눌러 오면 켜짐 (앱을 닫으면 일반 목록으로)

    private val data = today.flatMapLatest { dataOf(it, it) }

    val state = combine(data, tab, ::applyTab)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayState())

    // 오늘 탭에서 날짜를 넘길 때의 그날 내용
    fun stateOf(date: LocalDate) = combine(today.flatMapLatest { dataOf(date, it) }, tab, ::applyTab)

    private fun dataOf(date: LocalDate, real: LocalDate): Flow<TodayState> {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return combine(
            db.categoryDao().observeGroups(),
            combine(db.categoryDao().observeCategories(), db.categoryDao().observeAllCategories()) { live, all -> live to all },
            combine(db.taskDao().observeTasks(), db.occurrenceDao().observe()) { tasks, occurrences -> tasks to occurrences },
            db.taskDao().observeSubtasks(),
            db.timeBlockDao().observeRows(monday, monday.plusDays(6)),
        ) { groups, (categories, allCategories), (tasks, occurrences), subtasks, blocks ->
            build(date, real, monday, groups, categories, allCategories, tasks, occurrences, subtasks, blocks)
        }
    }

    private fun applyTab(state: TodayState, selected: String?): TodayState {
        fun List<TaskItem>.filtered() =
            if (selected == null) this else filter { it.group.within(selected) }
        val open = state.open.filtered()
        val finished = state.finished.filtered()
        val canceled = state.canceled.filtered()
        val all = open + finished
        return state.copy(
            selectedTab = selected,
            open = open,
            finished = finished,
            canceled = canceled,
            catBlocks = if (selected == null) state.catBlocks else emptyList(), // 카테고리만 칠한 블록은 전체 탭에서만
            doneTaskBlocks = if (selected == null) state.doneTaskBlocks else state.doneTaskBlocks.filter { b -> all.any { it.task.id == b.taskId } },
            percent = percentOfItems(all),
        )
    }

    init {
        viewModelScope.launch { db.seedSampleIfEmpty() }
    }

    private fun build(
        date: LocalDate,
        real: LocalDate, // 진짜 오늘
        monday: LocalDate,
        groups: List<Group>,
        categories: List<Category>,
        allCategories: List<Category>, // 삭제한 것까지 (지난 기록의 색)
        tasks: List<Task>,
        occurrences: List<Occurrence>,
        subtasks: List<Subtask>,
        blocks: List<TimeBlock>,
    ): TodayState {
        val rowIds = blocks.map { it.id }.toSet()
        val live = blocks.filter { !it.deleted }
        val categoryById = categories.associateBy { it.id }
        val groupById = groups.associateBy { it.id }
        val recordedById = allCategories.associateBy { it.id }
        val categoryIdByTask = tasks.associate { it.id to it.categoryId }

        val occurrencesByTask = occurrences.groupBy { it.taskId }

        fun item(task: Task, occurrence: Occurrence?): TaskItem {
            val category = categoryById[task.categoryId]
            var own = subtasks.filter { it.taskId == task.id }
            val plans = live.filter { it.kind == BlockKind.PLAN && it.date == date && it.taskId == task.id }.sortedBy { it.startMin }
            var plan = plans.firstOrNull()
            if (occurrence != null) {
                // 세부할일 체크는 회차마다 따로
                own = own.map { it.copy(done = it.id in occurrence.checkedIds) }
                // 반복 할일의 시간은 할일에 있음 (화면 표시용, 저장하지 않음)
                // 일 보기에서 칠했거나 지운 게 있으면 그쪽이 우선
                if (plan == null && repeatBlockId(task.id, date) !in rowIds) plan = task.repeatStartMin?.let {
                    TimeBlock(kind = BlockKind.PLAN, date = date, startMin = it, endMin = task.repeatEndMin, taskId = task.id)
                }
            }
            // 카테고리가 있으면 그 그룹, 없으면 할일에 직접 담은 그룹
            val group = groupById[category?.groupId ?: task.groupId]
            return TaskItem(
                task, category, group, own, plan, occurrence, groupById[group?.parentId],
                planCount = plans.size.coerceAtLeast(1), planEnd = lastEndOf(plans), plans = plans,
                extras = task.tags(categories, groups),
            )
        }

        val (repeating, single) = tasks.partition { it.repeats }
        val items = (
            single.filter { it.isOn(date, real) }.map { item(it, null) } +
                repeating.flatMap { task ->
                    val saved = occurrencesByTask[task.id].orEmpty()
                    // 밀린 회차가 따라오는 건 오늘만. 다른 날은 그날 회차만
                    val shown = if (date == real) dueOccurrences(task, saved, date) else occurrencesOn(task, saved, date)
                    shown.map { item(task, it) }
                }
            ).sortedWith(
            // 기간(시간 없음) → 하루종일(시간 없음) → 시간순 → 따라오는 할일
            compareBy<TaskItem> {
                val untimed = it.untimed
                when {
                    it.task.dateType == DateType.FOLLOW -> 3
                    untimed && it.task.dateType == DateType.RANGE -> 0
                    untimed -> 1
                    else -> 2
                }
            }.thenBy { it.plan?.startMin ?: 0 },
        )

        val week = (0L..6L).map { offset ->
            val day = monday.plusDays(offset)
            val colors = live.filter { it.kind == BlockKind.DONE && it.date == day }
                .mapNotNull { recordedById[it.categoryId ?: categoryIdByTask[it.taskId]]?.color }
                .distinct()
                .take(4)
            day to colors
        }

        val ddays = tasks.filter { it.isDday }.mapNotNull { task ->
            var own = subtasks.filter { it.taskId == task.id }
            var occurrence: Occurrence? = null
            val target = if (task.repeats) {
                val saved = occurrencesByTask[task.id].orEmpty().associateBy { it.date }
                // 이미 끝냈거나 지운 회차는 건너뜀
                var next = task.nextDate(date)
                while (next != null && saved[next]?.let { it.doneAt != null || it.skipped } == true) {
                    next = task.nextDate(next.plusDays(1))
                }
                next?.let { day ->
                    val found = saved[day] ?: Occurrence.of(task.id, day)
                    occurrence = found
                    own = own.map { it.copy(done = it.id in found.checkedIds) }
                    found.movedTo ?: day
                }
            } else {
                if (task.doneAt != null) null else task.endDate ?: task.startDate
            }
            target?.let { DdayItem(task, it, ChronoUnit.DAYS.between(date, it), own, occurrence, categoryById[task.categoryId]) }
        }.sortedBy { it.days }
        val pinned = ddays.firstOrNull { it.task.isPinned }

        // 카테고리만으로 칠한 블록. 타임라인이 계획·실행을 나란히 보여 주므로 둘 다 넘김 (실행된 계획을 흐리게 하는 건 화면에서)
        val catBlocks = live.filter { it.date == date && it.taskId == null && it.categoryId != null && it.endMin != null }
            .sortedBy { it.startMin }.map { CatBlock(it, recordedById[it.categoryId]) }
        // 할일로 칠한 실행 블록
        val doneTaskBlocks = live.filter { it.date == date && it.kind == BlockKind.DONE && it.taskId != null }.sortedBy { it.startMin }

        return TodayState(
            today = date,
            tabs = groups.filter { it.parentId == null },
            subTabs = groups.filter { it.parentId != null },
            week = week,
            dday = pinned?.let { it.days to it.task.title },
            ddays = ddays,
            open = items.filter { !it.done },
            finished = items.filter { it.done && !it.canceled },
            canceled = items.filter { it.canceled },
            all = items,
            someday = single.filter { it.dateType == DateType.FOLLOW || it.dateType == DateType.KEEP }.map { item(it, null) },
            catBlocks = catBlocks,
            doneTaskBlocks = doneTaskBlocks,
        )
    }

    // 오늘 보여 줄 회차: 안 한 것은 할 때까지 따라오고, 끝낸 것은 끝낸 날까지
    private fun dueOccurrences(task: Task, saved: List<Occurrence>, today: LocalDate): List<Occurrence> {
        val from = task.repeatFrom ?: task.startDate ?: return emptyList()
        val byDate = saved.associateBy { it.date }
        val byRule = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= today }.filter { task.matches(it) }
        // 날짜를 옮긴 회차는 원래 날짜가 앞으로의 날이어도 오늘 올 수 있음
        val moved = saved.filter { it.movedTo != null }.map { it.date }
        return (byRule.toList() + moved).distinct().sorted()
            .map { byDate[it] ?: Occurrence.of(task.id, it) }
            .filter { occurrence ->
                val doneAt = occurrence.doneAt
                when {
                    occurrence.skipped -> false
                    doneAt != null -> Instant.ofEpochMilli(doneAt).atZone(ZoneId.systemDefault()).toLocalDate() == today
                    else -> (occurrence.movedTo ?: occurrence.date) <= today
                }
            }
    }

    private fun occurrencesOn(task: Task, saved: List<Occurrence>, date: LocalDate): List<Occurrence> {
        val from = task.repeatFrom ?: task.startDate ?: return emptyList()
        val byDate = saved.associateBy { it.date }
        val own = if (date >= from && task.matches(date)) listOf(byDate[date] ?: Occurrence.of(task.id, date)) else emptyList()
        return (own + saved.filter { it.movedTo == date })
            .distinctBy { it.id }
            .filter { !it.skipped && (it.movedTo ?: it.date) == date }
    }

    private fun Task.isOn(date: LocalDate, real: LocalDate): Boolean = when (dateType) {
        DateType.DAY -> startDate == date
        DateType.RANGE -> startDate != null && endDate != null && date >= startDate && date <= endDate
        // 끝낼 때까지 따라오고, 끝낸 날까지만 보임
        DateType.FOLLOW ->
            if (doneAt == null) date == real
            else Instant.ofEpochMilli(doneAt).atZone(ZoneId.systemDefault()).toLocalDate() == date
        DateType.KEEP -> false
    }

    fun refreshDate() {
        today.value = LocalDate.now()
    }

    fun selectTab(groupId: String?) {
        tab.value = groupId
    }

    // 핀은 하나만. 꽂힌 것을 다시 누르면 뺌
    fun togglePin(item: DdayItem) = viewModelScope.launch {
        val pin = !item.task.isPinned
        state.value.ddays.forEach {
            val pinned = pin && it.task.id == item.task.id
            if (it.task.isPinned != pinned) db.taskDao().saveTask(it.task.copy(isPinned = pinned, updatedAt = now()))
        }
    }

    fun toggleTask(item: TaskItem) = viewModelScope.launch { setDone(item, !item.done) }

    // 하지 않기로 함(cancel = true) / 해제. doneAt 도 채워 끝낸 것처럼 따라오지 않게 하고, canceled 로 취소 표시를 남김
    fun bulkCancel(items: List<TaskItem>, cancel: Boolean) = viewModelScope.launch {
        db.withTransaction {
            items.filter { it.canceled != cancel }.forEach { item ->
                val doneAt = if (cancel) now() else null
                val occurrence = item.occurrence
                if (occurrence != null) {
                    db.occurrenceDao().save(occurrence.copy(doneAt = doneAt, canceled = cancel, updatedAt = now()))
                } else {
                    db.taskDao().saveTask(item.task.copy(doneAt = doneAt, canceled = cancel, updatedAt = now()))
                }
            }
        }
    }

    // 내일로 미루기. 끝낸 것은 빼고, 이미 밀린 것은 오늘 기준 내일, 앞으로의 날짜는 그 다음 날
    fun bulkPostpone(items: List<TaskItem>) {
        val real = LocalDate.now()
        items.filter { !it.done }
            .groupBy { maxOf(it.dueDate ?: it.task.startDate ?: real, real).plusDays(1) }
            .forEach { (date, list) -> bulkMove(list, date) }
    }

    // 반복 할일은 그 회차에, 아니면 할일(과 세부할일)에 완료를 저장
    private suspend fun setDone(item: TaskItem, finish: Boolean) {
        item.occurrence?.let { occurrence ->
            val checked = if (finish) item.subtasks.joinToString(",") { it.id } else ""
            db.occurrenceDao().save(
                occurrence.copy(doneAt = if (finish) now() else null, canceled = false, doneSubtasks = checked, updatedAt = now()),
            )
            return
        }
        db.taskDao().saveTask(item.task.copy(doneAt = if (finish) now() else null, canceled = false, updatedAt = now()))
        item.subtasks.forEach { db.taskDao().saveSubtask(it.copy(done = finish, updatedAt = now())) }
    }

    // ---- 일괄 편집 (카드를 여러 개 고른 뒤). 그룹·카테고리는 할일(반복이면 규칙 전체)에, 날짜·완료·삭제는 고른 그 카드(회차)에만 ----

    fun bulkCategory(items: List<TaskItem>, categoryId: String?, groupId: String?) = viewModelScope.launch {
        db.withTransaction {
            items.map { it.task }.distinctBy { it.id }.forEach {
                db.taskDao().saveTask(it.copy(categoryId = categoryId, groupId = groupId.takeIf { categoryId == null }, updatedAt = now()))
            }
        }
    }

    fun bulkDone(items: List<TaskItem>, finish: Boolean) = viewModelScope.launch {
        db.withTransaction { items.filter { it.done != finish }.forEach { setDone(it, finish) } }
    }

    // 반복 할일은 그 회차를 옮기고(그날 칠한 계획 블록도 같이), 하루·기간 할일은 날짜를 옮김(기간은 길이 그대로). 언젠가 할일은 그날 하루 할일이 됨
    fun bulkMove(items: List<TaskItem>, date: LocalDate) = viewModelScope.launch {
        db.withTransaction {
            items.forEach { item ->
                val task = item.task
                val occurrence = item.occurrence
                if (occurrence != null) {
                    val from = item.dueDate ?: occurrence.date
                    db.occurrenceDao().save(occurrence.copy(movedTo = date.takeIf { it != occurrence.date }, updatedAt = now()))
                    db.timeBlockDao().plansOn(task.id, from).forEach { db.timeBlockDao().save(it.copy(date = date, updatedAt = now())) }
                } else {
                    val start = task.startDate
                    val moved = when (task.dateType) {
                        DateType.RANGE -> task.copy(
                            startDate = date,
                            endDate = date.plusDays(ChronoUnit.DAYS.between(start ?: date, task.endDate ?: start ?: date)),
                            updatedAt = now(),
                        )
                        DateType.DAY -> task.copy(startDate = date, updatedAt = now())
                        else -> task.copy(dateType = DateType.DAY, startDate = date, endDate = null, followSince = null, updatedAt = now())
                    }
                    db.taskDao().saveTask(moved)
                    if (task.dateType == DateType.DAY && start != null) {
                        db.timeBlockDao().plansOn(task.id, start).forEach { db.timeBlockDao().save(it.copy(date = date, updatedAt = now())) }
                    }
                }
            }
        }
    }

    // whole 이 false 면 반복 할일은 고른 회차만 건너뜀(규칙은 남음). true 면 반복 할일도 규칙째 삭제. 반복이 아닌 할일은 어느 쪽이든 삭제
    fun bulkDelete(items: List<TaskItem>, whole: Boolean) = viewModelScope.launch {
        db.withTransaction {
            items.forEach { item ->
                val task = item.task
                val occurrence = item.occurrence
                if (occurrence != null && !whole) {
                    db.occurrenceDao().save(occurrence.copy(skipped = true, updatedAt = now()))
                    // 지운 회차에 칠한 계획 블록이 남지 않게
                    db.timeBlockDao().plansOn(task.id, item.dueDate ?: occurrence.date).forEach {
                        db.timeBlockDao().save(it.copy(deleted = true, updatedAt = now()))
                    }
                } else {
                    db.taskDao().saveTask(task.copy(deleted = true, updatedAt = now()))
                    item.subtasks.forEach { db.taskDao().saveSubtask(it.copy(deleted = true, updatedAt = now())) }
                    db.timeBlockDao().plansOf(task.id).forEach { db.timeBlockDao().save(it.copy(deleted = true, updatedAt = now())) }
                }
            }
        }
    }

    // 세부할일을 모두 체크하면 할일도 완료 (할일 대시보드와 같은 동작)
    fun toggleSubtask(item: TaskItem, subtask: Subtask) = viewModelScope.launch {
        val changed = subtask.copy(done = !subtask.done, updatedAt = now())
        val allDone = item.subtasks.all { if (it.id == changed.id) changed.done else it.done }
        item.occurrence?.let { occurrence ->
            val checked = item.subtasks.filter { if (it.id == changed.id) changed.done else it.done }
            db.occurrenceDao().save(
                occurrence.copy(
                    doneAt = if (allDone) occurrence.doneAt ?: now() else null,
                    canceled = allDone && occurrence.canceled,
                    doneSubtasks = checked.joinToString(",") { it.id },
                    updatedAt = now(),
                ),
            )
            return@launch
        }
        db.taskDao().saveSubtask(changed)
        if (allDone != item.done) {
            db.taskDao().saveTask(item.task.copy(doneAt = if (allDone) now() else null, canceled = false, updatedAt = now()))
        }
    }

    // 카테고리만으로 칠한 블록의 제목 (빈 칸이면 제목 없음)
    fun setBlockTitle(block: TimeBlock, title: String) = viewModelScope.launch {
        db.timeBlockDao().save(block.copy(title = title.trim(), updatedAt = now()))
    }

    fun deleteBlock(block: TimeBlock) = viewModelScope.launch {
        db.timeBlockDao().save(block.copy(deleted = true, updatedAt = now()))
    }

    // 뽑아 온 하루 할일을 다시 모아둔 할일로 (그날 칠한 계획 블록은 지움)
    fun sendBack(item: TaskItem) = viewModelScope.launch {
        db.withTransaction {
            val task = db.taskDao().taskById(item.task.id) ?: return@withTransaction
            val start = task.startDate
            if (task.dateType == DateType.DAY && start != null) {
                db.timeBlockDao().plansOn(task.id, start).forEach { db.timeBlockDao().save(it.copy(deleted = true, updatedAt = now())) }
            }
            db.taskDao().saveTask(task.copy(dateType = DateType.KEEP, startDate = null, endDate = null, followSince = null, updatedAt = now()))
        }
    }

    // 언젠가 화면에서 바로 적은 것은 모아둔 할일
    fun addSomeday(title: String) = viewModelScope.launch {
        if (title.isBlank()) return@launch
        db.taskDao().saveTask(Task(title = title.trim(), dateType = DateType.KEEP))
    }

    fun addTask(title: String, date: LocalDate, categoryId: String? = null, groupId: String? = null, onAdded: (String) -> Unit = {}) = viewModelScope.launch {
        if (title.isBlank()) return@launch
        val task = Task(title = title.trim(), dateType = DateType.DAY, startDate = date, categoryId = categoryId, groupId = groupId.takeIf { categoryId == null })
        db.taskDao().saveTask(task)
        onAdded(task.id)
    }
}
