package dev.seoyun.dayprint.ui.day

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import dev.seoyun.dayprint.data.AppDatabase
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.Category
import dev.seoyun.dayprint.data.Group
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.now
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// 되돌리기 한 번에 필요한 것: 바꾸기 전 모습(없던 블록이면 null)
private data class Change(val before: TimeBlock?, val after: TimeBlock)

// '기타'에서 고를 수 있는 색
val RoutineColors = listOf(
    "#E04848", "#E8713A", "#E8A93A", "#8DB33A", "#2FA37A", "#2BA6A6",
    "#3A9BC8", "#4A5FD0", "#7B4FE0", "#D9619A", "#9A7B4F", "#5B6B8C",
)

class DayViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)

    // 삭제 표시된 것까지 (반복 할일의 시간을 지웠는지 알아야 함)
    val rows = db.timeBlockDao().observeRows(LocalDate.of(1900, 1, 1), LocalDate.of(2200, 12, 31))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var side by mutableStateOf(BlockKind.DONE) // 넓게 보는(칠하는) 쪽
        private set
    var target by mutableStateOf<PaintTarget?>(null)
        private set
    var erasing by mutableStateOf(false)
        private set
    var anchor by mutableStateOf<Int?>(null) // 시작 칸 (분)
        private set
    var paletteOpen by mutableStateOf(false)

    private var history by mutableStateOf<List<List<Change>>>(emptyList())
    val canUndo: Boolean get() = history.isNotEmpty()

    fun show(kind: BlockKind) {
        side = kind
        anchor = null
    }

    // 고른 걸 한 번 더 누르면 해제 (블록을 눌러 살펴볼 수 있는 상태)
    fun pick(new: PaintTarget) {
        target = if (target == new && !erasing) null else new
        anchor = null
        erasing = false
    }

    // 카드에서 색칠하러 옴. 날짜를 미리 맞춰 둬야 showDate 가 고른 걸 지우지 않음
    fun paintFrom(date: LocalDate, kind: BlockKind, new: PaintTarget) {
        shownDate = date
        side = kind
        target = new
        erasing = false
        anchor = null
        paletteOpen = false
    }

    // 칠하기를 끝내고 할일 적기로
    fun closePaint() {
        target = null
        erasing = false
        anchor = null
        paletteOpen = false
    }

    // 데이터를 통째로 바꾼 뒤: 골라 둔 것과 되돌리기 기록을 비움
    fun reset() {
        closePaint()
        history = emptyList()
    }

    fun toggleEraser() {
        erasing = !erasing
        anchor = null
    }

    fun clearAnchor() {
        anchor = null
    }

    private var shownDate: LocalDate? = null

    // 보는 날짜가 바뀌면 골라 둔 칠할 것과 지우개를 해제
    fun showDate(date: LocalDate) {
        if (shownDate != null && shownDate != date) {
            target = null
            erasing = false
        }
        shownDate = date
        anchor = null
    }

    // 첫 번째 누르면 시작 칸, 두 번째 누르면 거기까지 칠함
    fun tap(cell: Int, date: LocalDate, blocks: List<TimeBlock>) {
        if (!erasing && target == null) {
            paletteOpen = true
            return
        }
        val first = anchor
        if (first == null) {
            anchor = cell
            return
        }
        anchor = null
        val changes = paint(blocks, date, side, minOf(first, cell), maxOf(first, cell) + 10, if (erasing) null else target)
        if (changes.isEmpty()) return
        viewModelScope.launch {
            val before = rows.value.associateBy { it.id }
            db.withTransaction {
                changes.forEach { db.timeBlockDao().save(it.copy(updatedAt = now())) }
            }
            history = history + listOf(changes.map { Change(before[it.id], it) })
        }
    }

    fun undo() {
        val last = history.lastOrNull() ?: return
        history = history.dropLast(1)
        anchor = null
        viewModelScope.launch {
            db.withTransaction {
                last.forEach { change ->
                    val before = change.before
                    when {
                        before != null -> db.timeBlockDao().save(before.copy(updatedAt = now()))
                        // 원래 없던 반복 블록은 흔적 없이 지워야 다시 보임
                        change.after.id.startsWith("rep:") -> db.timeBlockDao().remove(change.after.id)
                        else -> db.timeBlockDao().save(change.after.copy(deleted = true, updatedAt = now()))
                    }
                }
            }
        }
    }

    fun addRoutine(name: String, color: String, groups: List<Group>, categories: List<Category>) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val group = groups.firstOrNull { it.isRoutine && it.parentId == null }
                ?: Group(name = "기타", position = groups.size, isRoutine = true).also { db.categoryDao().saveGroup(it) }
            val count = categories.count { it.groupId == group.id }
            val category = Category(
                groupId = group.id, name = name.trim(),
                color = color, position = count,
            )
            db.categoryDao().saveCategory(category)
            target = PaintTarget(null, category.id)
            erasing = false
        }
    }

    fun editRoutine(category: Category, name: String, color: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            db.categoryDao().saveCategory(category.copy(name = name.trim(), color = color, updatedAt = now()))
        }
    }

    // 지난 기록의 이름과 색이 남도록 삭제 표시만
    fun removeRoutine(category: Category) {
        if (target?.categoryId == category.id) target = null
        viewModelScope.launch {
            db.categoryDao().saveCategory(category.copy(deleted = true, updatedAt = now()))
        }
    }
}
