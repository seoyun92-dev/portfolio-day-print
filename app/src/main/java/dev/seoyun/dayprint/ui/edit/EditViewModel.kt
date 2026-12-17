package dev.seoyun.dayprint.ui.edit

import dev.seoyun.dayprint.ui.day.repeatBlockId
import java.time.temporal.ChronoUnit
import dev.seoyun.dayprint.ui.today.TaskItem
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import dev.seoyun.dayprint.data.AppDatabase
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.mark
import dev.seoyun.dayprint.data.Occurrence
import dev.seoyun.dayprint.data.RepeatUnit
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.data.Task
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.monthDayBit
import dev.seoyun.dayprint.data.newId
import dev.seoyun.dayprint.data.now
import dev.seoyun.dayprint.data.repeats
import dev.seoyun.dayprint.data.weekdayBit
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// 고르는 목록의 한 줄. choice 가 없으면 그룹 줄 (path 의 마지막이 그 그룹), 있으면 그 그룹 아래 카테고리
data class PickItem(val path: List<Pair<String, String>>, val choice: CategoryChoice?, val color: String? = null) // color: 그룹 줄의 그룹 색

data class CategoryChoice(
    val id: String,
    val label: String, // 전체 경로
    val color: String,
    val name: String,
    val groups: List<Pair<String, String>>, // 1차부터 (id, 이름)
    val icon: String = "", // 하트 대신 보일 아이콘 (칠하기를 쓰는 카테고리만)
)

// 시트에서 고치는 중인 값. 저장을 눌러야 DB에 반영된다
data class TaskDraft(
    val original: Task?, // null 이면 새 할일
    val today: LocalDate,
    val title: String,
    val categoryId: String?,
    val dateType: DateType,
    val date: LocalDate, // 하루: 그날, 기간: 시작일
    val endDate: LocalDate,
    val allDay: Boolean,
    val startMin: Int?,
    val endMin: Int?,
    val isDday: Boolean,
    val memo: String,
    val subtasks: List<Subtask>,
    val groupId: String? = null, // 카테고리 없이 그룹까지만 고른 값 (카테고리를 고르면 쓰지 않음)
    val extraCategoryIds: List<String> = emptyList(), // 태그처럼 붙인 보조 카테고리 (주 카테고리는 제외)
    val done: Boolean = false,
    val removed: List<Subtask> = emptyList(),
    val originalSubtasks: List<Subtask> = emptyList(),
    val block: TimeBlock? = null, // 원래 있던 계획 블록 (여러 개면 가장 이른 것)
    val blocks: List<TimeBlock> = emptyList(), // 그날(반복 할일은 그 회차 날) 계획 블록 전부. 2개 이상이면 시트에서 시간을 못 고침
    val startMin0: Int? = null, // 시트를 열 때 보여 준 시간. 이것과 다를 때만 시간을 바꾼 것으로 봄
    val endMin0: Int? = null,
    val allDay0: Boolean? = null, // 시트를 열 때 보여 준 하루종일. 반복 회차는 규칙이 아니라 그 회차에 보이는 시간이 없을 때 켜짐
    val repeatUnit: RepeatUnit = RepeatUnit.NONE,
    val repeatDays: Int = 0,
    val lunar: Boolean = false,
    val repeatUntil: LocalDate? = null,
    val occurrence: Occurrence? = null, // 반복 할일을 고칠 때, 눌렀던 회차
    val occurrenceDate: LocalDate? = null, // 그 회차를 하기로 한 날 (이번만 변경)
) {
    val repeating: Boolean get() = dateType == DateType.DAY && repeatUnit != RepeatUnit.NONE
    val someday: Boolean get() = dateType == DateType.FOLLOW || dateType == DateType.KEEP
    // 색칠하다 쪼개진 계획: 시트는 시간을 건드리지 않음 (바꾸려면 일 보기에서 칠한 구간을 바꿈)
    val splitPlan: Boolean get() = blocks.size > 1
}

class EditViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)

    var draft by mutableStateOf<TaskDraft?>(null)
        private set
    private var afterCopy: ((String, LocalDate) -> Unit)? = null // 복사해 저장되면 새 할일 id와 날짜를 알려 줌

    val categories = combine(
        db.categoryDao().observeGroups(),
        db.categoryDao().observeCategories(),
    ) { groups, categories ->
        // 서랍과 같은 순서: 1차 그룹 안에서 2차 그룹 먼저, 그다음 바로 딸린 카테고리
        fun choices(path: List<Pair<String, String>>) = categories.filter { it.groupId == path.last().first }
            .map { CategoryChoice(it.id, (path.map { group -> group.second } + it.name).joinToString(" › "), it.color, it.name, path, it.mark) }
        groups.filter { it.parentId == null }.flatMap { group ->
            val top = group.id to group.name
            groups.filter { it.parentId == group.id }.flatMap { choices(listOf(top, it.id to it.name)) } +
                choices(listOf(top))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 그룹 줄까지 포함한 목록 (카테고리가 없는 그룹도 고를 수 있게). 순서는 위와 같음
    val pickItems = combine(
        db.categoryDao().observeGroups(),
        db.categoryDao().observeCategories(),
    ) { groups, categories ->
        fun own(path: List<Pair<String, String>>) = categories.filter { it.groupId == path.last().first }
            .map { PickItem(path, CategoryChoice(it.id, (path.map { group -> group.second } + it.name).joinToString(" › "), it.color, it.name, path, it.mark)) }
        groups.filter { it.parentId == null }.flatMap { group ->
            val top = listOf(group.id to group.name)
            listOf(PickItem(top, null, group.color)) +
                groups.filter { it.parentId == group.id }.flatMap { sub ->
                    val path = top + (sub.id to sub.name)
                    listOf(PickItem(path, null, sub.color)) + own(path)
                } + own(top)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun openNew(
        title: String,
        today: LocalDate,
        dateType: DateType = DateType.DAY,
        date: LocalDate = today,
        categoryId: String? = null,
        isDday: Boolean = false,
        groupId: String? = null,
    ) {
        draft = TaskDraft(
            original = null, today = today, title = title, categoryId = categoryId,
            dateType = dateType, date = date, endDate = date, allDay = false,
            startMin = null, endMin = null, isDday = isDday, memo = "", subtasks = emptyList(),
            groupId = groupId,
        )
    }

    // 시간표의 빈 칸을 길게 눌렀을 때: 그날 그 시간으로 채운 '할일 추가' 화면
    fun openNewAt(today: LocalDate, date: LocalDate, startMin: Int, endMin: Int) {
        openNew("", today, date = date)
        draft = draft?.copy(startMin = startMin, endMin = endMin)
    }

    fun openEdit(task: Task, subtasks: List<Subtask>, occurrence: Occurrence?, today: LocalDate) = viewModelScope.launch {
        val date = task.startDate ?: today
        // 계획 시간: 하루 할일은 그날, 기간·따라오는 할일은 오늘 것
        val anchor = if (task.dateType == DateType.DAY) date else today
        // 반복 할일은 그 회차 날에 칠한 블록이 있으면 그것, 지웠으면 시간 없음, 아니면 반복 규칙의 시간 (카드·일 보기와 같은 우선순위)
        val occDate = occurrence?.let { it.movedTo ?: it.date }
        val blocks = if (task.repeats) {
            occDate?.let { db.timeBlockDao().plansOn(task.id, it) }.orEmpty()
        } else {
            db.timeBlockDao().plansOn(task.id, anchor)
        }
        val block = blocks.firstOrNull()
        val erased = task.repeats && occDate != null && block == null &&
            db.timeBlockDao().byId(repeatBlockId(task.id, occDate))?.deleted == true
        val shownStart = when {
            block != null -> block.startMin
            task.repeats && !erased -> task.repeatStartMin
            else -> null
        }
        val shownEnd = when {
            block != null -> block.endMin
            task.repeats && !erased -> task.repeatEndMin
            else -> null
        }
        // 반복 회차의 하루종일은 규칙 값이 아니라 그 회차의 상태: 보이는 시간이 없으면 하루종일 (카드·캘린더와 같은 기준)
        val shownAllDay = if (task.repeats && occurrence != null) shownStart == null else task.allDay
        draft = TaskDraft(
            original = task, today = today, title = task.title, categoryId = task.categoryId, groupId = task.groupId,
            extraCategoryIds = task.extraCategoryIds.split(",").filter { it.isNotBlank() },
            dateType = task.dateType, date = date, endDate = task.endDate ?: date, allDay = shownAllDay,
            startMin = shownStart,
            endMin = shownEnd, isDday = task.isDday, memo = task.memo,
            subtasks = subtasks, originalSubtasks = subtasks, block = block, blocks = blocks,
            startMin0 = shownStart, endMin0 = shownEnd, allDay0 = shownAllDay,
            repeatUnit = task.repeatUnit, repeatDays = task.repeatDays, lunar = task.lunar, repeatUntil = task.repeatUntil,
            occurrence = occurrence, occurrenceDate = occurrence?.let { it.movedTo ?: it.date },
            done = if (occurrence != null) occurrence.doneAt != null else task.doneAt != null,
        )
    }

    fun update(change: (TaskDraft) -> TaskDraft) {
        draft = draft?.let { old ->
            val new = change(old)
            // 세부할일의 체크가 바뀌면 완료 여부도 맞춤 (모두 체크 = 완료)
            val marks = new.subtasks.marks()
            if (marks.isNotEmpty() && marks != old.subtasks.marks()) new.copy(done = marks.all { it.second }) else new
        }
    }

    private fun List<Subtask>.marks() = filter { it.title.isNotBlank() }.map { it.id to it.done }

    // 할일을 체크하면 세부할일도 모두 따라감 (오늘 화면과 같은 동작)
    fun toggleDone() = update { d ->
        d.copy(done = !d.done, subtasks = d.subtasks.map { it.copy(done = !d.done) })
    }

    // 화면에서 바로 포커스를 줄 수 있게 새 ID를 돌려준다
    // after 가 있으면 그 줄 바로 아래에, 없으면 맨 뒤에
    fun addSubtask(after: String? = null): String {
        val id = newId()
        update { d ->
            val at = d.subtasks.indexOfFirst { it.id == after }.let { if (it < 0) d.subtasks.size else it + 1 }
            d.copy(subtasks = d.subtasks.toMutableList().apply { add(at, Subtask(id = id, taskId = "", title = "")) })
        }
        return id
    }

    // 매주·매월은 시작일의 요일·날짜가 골라진 채로 시작
    fun setRepeat(unit: RepeatUnit) = update {
        if (it.repeatUnit == unit) {
            it
        } else {
            val days = when (unit) {
                RepeatUnit.WEEKLY -> weekdayBit(it.date)
                RepeatUnit.MONTHLY -> monthDayBit(it.date.dayOfMonth)
                else -> 0
            }
            it.copy(repeatUnit = unit, repeatDays = days)
        }
    }

    fun removeSubtask(subtask: Subtask) = update {
        it.copy(subtasks = it.subtasks.filter { s -> s.id != subtask.id }, removed = it.removed + subtask)
    }

    fun close() {
        draft = null
        afterCopy = null
    }

    fun save() {
        val d = draft ?: return
        if (d.title.isBlank()) return
        draft = null // 두 번 눌러도 한 번만 저장
        val copied = afterCopy
        afterCopy = null
        viewModelScope.launch {
            db.withTransaction {
                val base = d.original ?: Task(title = d.title.trim(), dateType = d.dateType)
                val kept = d.subtasks.filter { it.title.isNotBlank() }

                val before = if (d.occurrence != null) d.occurrence.doneAt else base.doneAt
                val doneAt = if (d.done) before ?: now() else null
                val repeating = d.repeating
                // 규칙이 그대로면 챙기기 시작한 날 유지, 바뀌면 오늘(또는 앞으로의 기준일)부터
                val sameRule = base.repeatUnit == d.repeatUnit && base.repeatDays == d.repeatDays &&
                    base.lunar == d.lunar && base.startDate == d.date
                // 반복 규칙(주기·요일·음력·기준일)을 만들거나 고치는 저장인지. 규칙 시간은 이때만 바뀜
                val ruleChanged = d.original == null || !base.repeats || base.repeatUnit != d.repeatUnit ||
                    base.repeatDays != d.repeatDays || base.lunar != d.lunar || base.startDate != d.date
                // 시간을 직접 바꿨을 때만 allDay 와 계획 블록을 건드림 (칠한 시간이 다른 날에 있거나 쪼개져 있어도 보존).
                // 반복 할일은 지금처럼 할일의 시간을 그대로 저장
                val timeTouched = d.original == null || base.repeats != repeating ||
                    d.startMin != d.startMin0 || d.endMin != d.endMin0 || d.allDay != (d.allDay0 ?: base.allDay)

                val task = base.copy(
                    title = d.title.trim(),
                    categoryId = d.categoryId,
                    groupId = d.groupId.takeIf { d.categoryId == null },
                    extraCategoryIds = d.extraCategoryIds.filter { it != d.categoryId && (d.categoryId != null || it != d.groupId) }.joinToString(","),
                    memo = d.memo.trim(),
                    dateType = d.dateType,
                    startDate = if (d.someday) null else d.date,
                    endDate = if (d.dateType == DateType.RANGE) d.endDate else null,
                    followSince = if (d.dateType == DateType.FOLLOW) base.followSince ?: d.today else null,
                    // 이미 있는 반복 설정에서 시간만 바꾸는 건 그 회차의 시간이라 할일(규칙)의 allDay 는 그대로
                    allDay = when {
                        d.someday -> false
                        repeating && base.repeats && !ruleChanged -> base.allDay
                        timeTouched -> d.allDay || d.startMin == null
                        else -> base.allDay
                    },
                    isDday = !d.someday && d.isDday,
                    isPinned = !d.someday && d.isDday && base.isPinned,
                    doneAt = if (repeating) null else doneAt, // 반복은 회차에 저장
                    canceled = !repeating && doneAt != null && base.canceled,
                    repeatUnit = if (repeating) d.repeatUnit else RepeatUnit.NONE,
                    repeatDays = if (repeating) d.repeatDays else 0,
                    lunar = repeating && d.repeatUnit == RepeatUnit.YEARLY && d.lunar,
                    repeatFrom = when {
                        !repeating -> null
                        sameRule && base.repeatFrom != null -> base.repeatFrom
                        else -> maxOf(d.date, d.today)
                    },
                    repeatUntil = if (repeating) d.repeatUntil else null,
                    // 시간을 안 바꿨으면 반복 규칙의 시간도 그대로 (그 회차에 칠한 시간이 규칙에 덮어쓰이지 않게)
                    // 반복 설정을 만들거나 고칠 때만 바꿈. 그 뒤 회차 시간은 회차별 계획 블록에 저장
                    repeatStartMin = when {
                        !repeating -> null
                        ruleChanged && timeTouched -> if (!d.allDay) d.startMin else null
                        else -> base.repeatStartMin
                    },
                    repeatEndMin = when {
                        !repeating -> null
                        ruleChanged && timeTouched -> if (!d.allDay) d.endMin else null
                        else -> base.repeatEndMin
                    },
                    updatedAt = now(),
                )
                db.taskDao().saveTask(task)

                kept.forEachIndexed { index, subtask ->
                    db.taskDao().saveSubtask(
                        subtask.copy(
                            taskId = task.id, title = subtask.title.trim(), position = index,
                            done = !repeating && subtask.done, updatedAt = now(),
                        ),
                    )
                }
                // 지운 것 + 제목을 비운 기존 세부할일
                val emptied = d.subtasks.filter { s -> s.title.isBlank() && d.originalSubtasks.any { it.id == s.id } }
                (d.removed.filter { it.taskId.isNotEmpty() } + emptied).forEach {
                    db.taskDao().saveSubtask(it.copy(deleted = true, updatedAt = now()))
                }

                if (repeating && !sameRule) {
                    // 옛 규칙의 안 끝낸 회차 기록은 버림
                    db.occurrenceDao().of(task.id).filter { it.doneAt == null }
                        .forEach { db.occurrenceDao().save(it.copy(deleted = true, updatedAt = now())) }
                }
                val occurrence = d.occurrence
                if (repeating && sameRule && occurrence != null) {
                    db.occurrenceDao().save(
                        occurrence.copy(
                            movedTo = d.occurrenceDate?.takeIf { it != occurrence.date },
                            doneAt = doneAt,
                            canceled = doneAt != null && occurrence.canceled,
                            doneSubtasks = kept.filter { it.done }.joinToString(",") { it.id },
                            updatedAt = now(),
                        ),
                    )
                }

                val start = d.startMin
                val targetDate = if (d.dateType == DateType.DAY || d.original == null) d.date else d.today
                val occDate = d.occurrenceDate
                if (repeating) {
                    // 반복 할일: 그날 칠한 블록이 규칙 시간보다 우선이라, 이미 있는 반복 설정에서 바꾼 시간은 그 회차의 블록에 저장
                    if (occDate != null && !ruleChanged && timeTouched) {
                        if (start != null && !d.allDay) {
                            val block = d.block ?: TimeBlock(id = repeatBlockId(task.id, occDate), kind = BlockKind.PLAN, date = occDate, startMin = start, taskId = task.id)
                            db.timeBlockDao().save(block.copy(date = occDate, startMin = start, endMin = d.endMin, deleted = false, updatedAt = now()))
                        } else {
                            // 그 회차만 시간 없음. 규칙에 시간이 있으면 '지움' 표식을 남겨야 규칙 시간이 다시 안 나옴
                            d.blocks.forEach { db.timeBlockDao().save(it.copy(deleted = true, updatedAt = now())) }
                            if (base.repeatStartMin != null) {
                                db.timeBlockDao().save(
                                    TimeBlock(
                                        id = repeatBlockId(task.id, occDate), kind = BlockKind.PLAN, date = occDate,
                                        startMin = base.repeatStartMin, endMin = base.repeatEndMin, taskId = task.id,
                                        deleted = true, updatedAt = now(),
                                    ),
                                )
                            }
                        }
                    } else if (occDate != null) {
                        // 시간은 그대로. 회차를 다른 날로 옮겼으면 칠한 블록도 같이 옮김
                        d.blocks.filter { it.date != occDate }.forEach { db.timeBlockDao().save(it.copy(date = occDate, updatedAt = now())) }
                    }
                } else if (!timeTouched) {
                    // 시간은 그대로. 하루 할일의 날짜를 옮겼으면 계획 블록도 같이 옮김
                    if (d.dateType == DateType.DAY && !d.someday) {
                        d.blocks.filter { it.date != targetDate }.forEach {
                            db.timeBlockDao().save(it.copy(date = targetDate, updatedAt = now()))
                        }
                    }
                } else if (start != null && !d.someday && !d.allDay && !repeating) {
                    val block = d.block ?: TimeBlock(kind = BlockKind.PLAN, date = targetDate, startMin = start, taskId = task.id)
                    db.timeBlockDao().save(block.copy(date = targetDate, startMin = start, endMin = d.endMin, updatedAt = now()))
                } else {
                    // 시간을 비우거나 하루종일로 바꾸면 그날 계획 블록 전체를 정리 (일부만 남아 어긋나지 않게)
                    d.blocks.forEach { db.timeBlockDao().save(it.copy(deleted = true, updatedAt = now())) }
                }
                copied?.invoke(task.id, d.date)
            }
        }
    }

    // 고른 날에 새 할일로 복사. 완료 체크와 실행 기록은 비우고, 반복 할일은 그날 하루만
    // edit 이면 저장하지 않고 채워진 '할일 추가' 화면을 엶
    // startMin·endMin 을 주면 그 시간으로 (주·3일 보기에서 고른 블록의 시간)
    fun copy(
        item: TaskItem, date: LocalDate, edit: Boolean,
        startMin: Int? = null, endMin: Int? = null,
        onSaved: (String, LocalDate) -> Unit = { _, _ -> },
    ) = viewModelScope.launch {
        val source = item.task
        val today = LocalDate.now()
        val start = source.startDate
        val end = source.endDate
        val range = source.dateType == DateType.RANGE && start != null && end != null
        val plan = if (source.repeats) {
            null
        } else {
            db.timeBlockDao().findPlan(source.id, if (source.dateType == DateType.DAY) start ?: date else today)
        }
        draft = TaskDraft(
            original = null, today = today, title = source.title, categoryId = source.categoryId, groupId = source.groupId,
            extraCategoryIds = source.extraCategoryIds.split(",").filter { it.isNotBlank() },
            dateType = if (range) DateType.RANGE else DateType.DAY, date = date,
            // 기간 할일은 길이를 그대로
            endDate = if (range) date.plusDays(ChronoUnit.DAYS.between(start, end)) else date,
            allDay = if (startMin != null) false else source.allDay, // 시간을 정해서 복사하면 하루종일이 아님
            startMin = startMin ?: if (source.repeats) source.repeatStartMin else plan?.startMin,
            endMin = endMin ?: if (source.repeats) source.repeatEndMin else plan?.endMin,
            isDday = source.isDday, memo = source.memo,
            subtasks = item.subtasks.mapIndexed { index, it -> Subtask(taskId = "", title = it.title, position = index) },
        )
        afterCopy = onSaved
        if (!edit) save()
    }

    // 반복 할일의 이번 회차만 삭제
    fun skip() {
        val occurrence = draft?.occurrence ?: return
        val blocks = draft?.blocks.orEmpty()
        draft = null
        viewModelScope.launch {
            db.withTransaction {
                db.occurrenceDao().save(occurrence.copy(skipped = true, updatedAt = now()))
                // 지운 회차에 칠한 계획 블록이 남지 않게
                blocks.forEach { db.timeBlockDao().save(it.copy(deleted = true, updatedAt = now())) }
            }
        }
    }

    // 실제로 지우지 않고 삭제 표시. 실행 기록은 남긴다
    fun delete() {
        val d = draft ?: return
        val task = d.original ?: return
        draft = null
        viewModelScope.launch {
            db.withTransaction {
                db.taskDao().saveTask(task.copy(deleted = true, updatedAt = now()))
                d.originalSubtasks.forEach { db.taskDao().saveSubtask(it.copy(deleted = true, updatedAt = now())) }
                db.timeBlockDao().plansOf(task.id).forEach {
                    db.timeBlockDao().save(it.copy(deleted = true, updatedAt = now()))
                }
            }
        }
    }
}
