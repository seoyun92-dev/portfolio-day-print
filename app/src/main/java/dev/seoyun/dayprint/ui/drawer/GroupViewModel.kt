package dev.seoyun.dayprint.ui.drawer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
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
)

class GroupViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)
    private val dao = db.categoryDao()

    val data = combine(dao.observeGroups(), dao.observeCategories(), db.taskDao().observeTasks()) { groups, categories, tasks ->
        GroupData(groups, categories, tasks.filter { it.doneAt == null }.mapNotNull { it.categoryId }.groupingBy { it }.eachCount())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GroupData())

    // original 이 null 이면 새로 만들기. 옮기거나 새로 만든 것은 맨 뒤에 둔다
    fun saveGroup(original: Group?, name: String, parentId: String?) = viewModelScope.launch {
        val groups = data.value.groups
        val parent = groups.firstOrNull { it.id == parentId }
        val position = if (original != null && original.parentId == parentId) {
            original.position
        } else {
            (groups.filter { it.parentId == parentId }.maxOfOrNull { it.position } ?: -1) + 1
        }
        // '기타' 안에 둔 그룹은 기타로 취급
        val routine = parent?.isRoutine ?: (original?.parentId == null && original?.isRoutine == true)
        val base = original ?: Group(name = name)
        dao.saveGroup(base.copy(name = name.trim(), parentId = parentId, isRoutine = routine, position = position, updatedAt = now()))
    }

    fun saveCategory(original: Category?, name: String, color: String, groupId: String) = viewModelScope.launch {
        val position = if (original != null && original.groupId == groupId) {
            original.position
        } else {
            (data.value.categories.filter { it.groupId == groupId }.maxOfOrNull { it.position } ?: -1) + 1
        }
        val base = original ?: Category(groupId = groupId, name = name, color = color)
        dao.saveCategory(base.copy(name = name.trim(), color = color, groupId = groupId, position = position, updatedAt = now()))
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

    private fun <T> MutableList<T>.swap(index: Int, step: Int): Boolean {
        val other = index + step
        if (index < 0 || other !in indices) return false
        this[index] = this[other].also { this[other] = this[index] }
        return true
    }
}
