package dev.seoyun.dayprint.ui.stats

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import dev.seoyun.dayprint.data.AppDatabase
import dev.seoyun.dayprint.data.Category
import dev.seoyun.dayprint.data.StatBucket
import dev.seoyun.dayprint.data.StatGoal
import dev.seoyun.dayprint.data.now
import kotlinx.coroutines.launch

// 통계 분류 저장. 보여 줄 값은 CalendarData 에서 읽음
class StatViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)
    private val dao = db.categoryDao()

    // original 이 null 이면 맨 뒤에 새로 만들기. 고른 카테고리는 다른 분류에서 옮겨 옴
    fun save(
        original: StatBucket?,
        name: String,
        color: String,
        goal: StatGoal,
        picked: Set<String>,
        buckets: List<StatBucket>,
        categories: List<Category>,
    ) = viewModelScope.launch {
        val base = original ?: StatBucket(name = name, color = color, position = (buckets.maxOfOrNull { it.position } ?: -1) + 1)
        db.withTransaction {
            dao.saveBucket(base.copy(name = name.trim(), color = color, goal = goal, updatedAt = now()))
            categories.forEach { category ->
                if (category.id in picked && category.bucketId != base.id) {
                    dao.saveCategory(category.copy(bucketId = base.id, updatedAt = now()))
                } else if (category.id !in picked && category.bucketId == base.id) {
                    dao.saveCategory(category.copy(bucketId = null, updatedAt = now()))
                }
            }
        }
    }

    // 카테고리와 시간 기록은 남고 '미분류'가 됨
    fun remove(bucket: StatBucket, categories: List<Category>) = viewModelScope.launch {
        db.withTransaction {
            dao.saveBucket(bucket.copy(deleted = true, updatedAt = now()))
            categories.filter { it.bucketId == bucket.id }.forEach { dao.saveCategory(it.copy(bucketId = null, updatedAt = now())) }
        }
    }
}
