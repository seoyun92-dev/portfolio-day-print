package dev.seoyun.dayprint.ui.drawer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import dev.seoyun.dayprint.data.extraIds
import dev.seoyun.dayprint.data.AppDatabase
import dev.seoyun.dayprint.data.Category
import dev.seoyun.dayprint.data.Group
import dev.seoyun.dayprint.data.now
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GroupData(
    val groups: List<Group> = emptyList(),
    val categories: List<Category> = emptyList(),
    val openCounts: Map<String, Int> = emptyMap(), // 카테고리별 안 끝낸 할일
    val groupCounts: Map<String, Int> = emptyMap(), // 카테고리 없이 그룹만 고른, 안 끝낸 할일
)

class GroupViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)
    private val dao = db.categoryDao()

    val data = combine(dao.observeGroups(), dao.observeCategories(), db.taskDao().observeTasks()) { groups, categories, tasks ->
        val open = tasks.filter { it.doneAt == null }
        GroupData(
            groups, categories,
            open.flatMap { listOfNotNull(it.categoryId) + it.extraIds.filter { id -> id != it.categoryId } }.groupingBy { it }.eachCount(),
            (open.filter { it.categoryId == null }.mapNotNull { it.groupId } + open.flatMap { t -> t.extraIds.filter { id -> id != t.groupId } }).groupingBy { it }.eachCount(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GroupData())

    // original 이 null 이면 새로 만들기. 옮기거나 새로 만든 것은 맨 뒤에 둔다
    fun saveGroup(original: Group?, name: String, parentId: String?, color: String) = viewModelScope.launch {
        val groups = data.value.groups
        val position = if (original != null && original.parentId == parentId) {
            original.position
        } else {
            (groups.filter { it.parentId == parentId }.maxOfOrNull { it.position } ?: -1) + 1
        }
        val base = original ?: Group(name = name)
        dao.saveGroup(base.copy(name = name.trim(), parentId = parentId, color = color, position = position, updatedAt = now()))
    }

    fun saveCategory(original: Category?, name: String, color: String, groupId: String, paintable: Boolean = original?.paintable ?: false, icon: String = original?.icon ?: "") = viewModelScope.launch {
        val position = if (original != null && original.groupId == groupId) {
            original.position
        } else {
            (data.value.categories.filter { it.groupId == groupId }.maxOfOrNull { it.position } ?: -1) + 1
        }
        val base = original ?: Category(groupId = groupId, name = name, color = color)
        dao.saveCategory(base.copy(name = name.trim(), color = color, groupId = groupId, position = position, paintable = paintable, icon = icon, updatedAt = now()))
    }

    // 같은 자리(같은 상위) 안에서 한 칸 위·아래로
    fun moveGroup(group: Group, step: Int) = viewModelScope.launch {
        val list = data.value.groups.filter { it.parentId == group.parentId }.toMutableList()
        if (!list.swap(list.indexOfFirst { it.id == group.id }, step)) return@launch
        db.withTransaction {
            list.forEachIndexed { i, it -> if (it.position != i) dao.saveGroup(it.copy(position = i, updatedAt = now())) }
        }
    }

    fun moveCategory(category: Category, step: Int) = viewModelScope.launch {
        val list = data.value.categories.filter { it.groupId == category.groupId }.toMutableList()
        if (!list.swap(list.indexOfFirst { it.id == category.id }, step)) return@launch
        db.withTransaction {
            list.forEachIndexed { i, it -> if (it.position != i) dao.saveCategory(it.copy(position = i, updatedAt = now())) }
        }
    }

    // 안에 있는 2차 그룹·카테고리도 함께. 할일은 남고 카테고리 없음이 됨
    fun deleteGroup(group: Group) = viewModelScope.launch {
        val groups = data.value.groups.filter { it.id == group.id || it.parentId == group.id }
        val ids = groups.map { it.id }.toSet()
        db.withTransaction {
            data.value.categories.filter { it.groupId in ids }
                .forEach { dao.saveCategory(it.copy(deleted = true, updatedAt = now())) }
            groups.forEach { dao.saveGroup(it.copy(deleted = true, updatedAt = now())) }
        }
    }

    fun deleteCategory(category: Category) = viewModelScope.launch {
        dao.saveCategory(category.copy(deleted = true, updatedAt = now()))
    }

    // 편집을 시작할 때(before)와 달라진 게 있는지
    fun changed(before: GroupData): Boolean =
        before.groups.map { it.copy(updatedAt = 0) }.toSet() != data.value.groups.map { it.copy(updatedAt = 0) }.toSet() ||
            before.categories.map { it.copy(updatedAt = 0) }.toSet() != data.value.categories.map { it.copy(updatedAt = 0) }.toSet()

    // 편집 전으로 되돌리기: 바뀌거나 지운 것은 예전 값으로, 새로 만든 것은 삭제
    fun restore(before: GroupData) = viewModelScope.launch {
        val current = data.value
        db.withTransaction {
            before.groups.filter { it !in current.groups }.forEach { dao.saveGroup(it.copy(updatedAt = now())) }
            before.categories.filter { it !in current.categories }.forEach { dao.saveCategory(it.copy(updatedAt = now())) }
            current.groups.filter { c -> before.groups.none { it.id == c.id } }
                .forEach { dao.saveGroup(it.copy(deleted = true, updatedAt = now())) }
            current.categories.filter { c -> before.categories.none { it.id == c.id } }
                .forEach { dao.saveCategory(it.copy(deleted = true, updatedAt = now())) }
        }
    }

    private fun <T> MutableList<T>.swap(index: Int, step: Int): Boolean {
        val other = index + step
        if (index < 0 || other !in indices) return false
        this[index] = this[other].also { this[other] = this[index] }
        return true
    }
}
