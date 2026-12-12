package dev.seoyun.dayprint.ui.edit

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
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.data.Task
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.newId
import dev.seoyun.dayprint.data.now
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CategoryChoice(val id: String, val label: String, val color: String)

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
    val removed: List<Subtask> = emptyList(),
    val originalSubtasks: List<Subtask> = emptyList(),
    val block: TimeBlock? = null, // 원래 있던 계획 블록
) {
    val someday: Boolean get() = dateType == DateType.FOLLOW || dateType == DateType.KEEP
}

class EditViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)

    var draft by mutableStateOf<TaskDraft?>(null)
        private set

    val categories = combine(
        db.categoryDao().observeGroups(),
        db.categoryDao().observeCategories(),
    ) { groups, categories ->
        val groupById = groups.associateBy { it.id }
        categories.sortedWith(compareBy({ groupById[it.groupId]?.position }, { it.position })).map {
            val group = groupById[it.groupId]?.name
            CategoryChoice(it.id, if (group == null) it.name else "$group › ${it.name}", it.color)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun openNew(title: String, today: LocalDate) {
        draft = TaskDraft(
            original = null, today = today, title = title, categoryId = null,
            dateType = DateType.DAY, date = today, endDate = today, allDay = false,
            startMin = null, endMin = null, isDday = false, memo = "", subtasks = emptyList(),
        )
    }

    fun openEdit(task: Task, subtasks: List<Subtask>, today: LocalDate) = viewModelScope.launch {
        val date = task.startDate ?: today
        // 계획 시간: 하루 할일은 그날, 기간·따라오는 할일은 오늘 것
        val anchor = if (task.dateType == DateType.DAY) date else today
        val block = db.timeBlockDao().findPlan(task.id, anchor)
        draft = TaskDraft(
            original = task, today = today, title = task.title, categoryId = task.categoryId,
            dateType = task.dateType, date = date, endDate = task.endDate ?: date, allDay = task.allDay,
            startMin = block?.startMin, endMin = block?.endMin, isDday = task.isDday, memo = task.memo,
            subtasks = subtasks, originalSubtasks = subtasks, block = block,
        )
    }

    fun update(change: (TaskDraft) -> TaskDraft) {
        draft = draft?.let(change)
    }

    // 화면에서 바로 포커스를 줄 수 있게 새 ID를 돌려준다
    fun addSubtask(): String {
        val id = newId()
        update { it.copy(subtasks = it.subtasks + Subtask(id = id, taskId = "", title = "")) }
        return id
    }

    fun removeSubtask(subtask: Subtask) = update {
        it.copy(subtasks = it.subtasks.filter { s -> s.id != subtask.id }, removed = it.removed + subtask)
    }

    fun close() {
        draft = null
    }

    fun save() {
        val d = draft ?: return
        if (d.title.isBlank()) return
        draft = null // 두 번 눌러도 한 번만 저장
        viewModelScope.launch {
            db.withTransaction {
                val base = d.original ?: Task(title = d.title.trim(), dateType = d.dateType)
                val kept = d.subtasks.filter { it.title.isNotBlank() }

                // 세부할일이 바뀐 경우에만 완료 여부를 다시 맞춤 (모두 체크 = 완료)
                fun List<Subtask>.marks() = map { it.id to it.done }
                val doneAt = if (kept.isNotEmpty() && kept.marks() != d.originalSubtasks.marks()) {
                    if (kept.all { it.done }) base.doneAt ?: now() else null
                } else {
                    base.doneAt
                }

                val task = base.copy(
                    title = d.title.trim(),
                    categoryId = d.categoryId,
                    memo = d.memo.trim(),
                    dateType = d.dateType,
                    startDate = if (d.someday) null else d.date,
                    endDate = if (d.dateType == DateType.RANGE) d.endDate else null,
                    followSince = if (d.dateType == DateType.FOLLOW) base.followSince ?: d.today else null,
                    allDay = !d.someday && d.allDay,
                    isDday = !d.someday && d.isDday,
                    isPinned = !d.someday && d.isDday && base.isPinned,
                    doneAt = doneAt,
                    updatedAt = now(),
                )
                db.taskDao().saveTask(task)

                kept.forEachIndexed { index, subtask ->
                    db.taskDao().saveSubtask(
                        subtask.copy(taskId = task.id, title = subtask.title.trim(), position = index, updatedAt = now()),
                    )
                }
                // 지운 것 + 제목을 비운 기존 세부할일
                val emptied = d.subtasks.filter { s -> s.title.isBlank() && d.originalSubtasks.any { it.id == s.id } }
                (d.removed.filter { it.taskId.isNotEmpty() } + emptied).forEach {
                    db.taskDao().saveSubtask(it.copy(deleted = true, updatedAt = now()))
                }

                val start = d.startMin
                if (start != null && !d.someday && !d.allDay) {
                    val date = if (d.dateType == DateType.DAY) d.date else d.today
                    val block = d.block ?: TimeBlock(kind = BlockKind.PLAN, date = date, startMin = start, taskId = task.id)
                    db.timeBlockDao().save(block.copy(date = date, startMin = start, endMin = d.endMin, updatedAt = now()))
                } else {
                    d.block?.let { db.timeBlockDao().save(it.copy(deleted = true, updatedAt = now())) }
                }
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
