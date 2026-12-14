package dev.seoyun.dayprint.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

// Upsert: 없으면 추가, 있으면 수정

@Dao
interface CategoryDao {
    @Query("SELECT * FROM `groups` WHERE deleted = 0 ORDER BY position")
    fun observeGroups(): Flow<List<Group>>

    @Query("SELECT * FROM categories WHERE deleted = 0 ORDER BY position")
    fun observeCategories(): Flow<List<Category>>

    // 지난 시간 기록에 이름·색을 보여 줄 때만: 삭제한 것까지
    @Query("SELECT * FROM `groups` ORDER BY position")
    fun observeAllGroups(): Flow<List<Group>>

    @Query("SELECT * FROM categories ORDER BY position")
    fun observeAllCategories(): Flow<List<Category>>

    @Upsert
    suspend fun saveGroup(group: Group)

    @Upsert
    suspend fun saveCategory(category: Category)

    @Query("SELECT * FROM stat_buckets WHERE deleted = 0 ORDER BY position")
    fun observeBuckets(): Flow<List<StatBucket>>

    @Upsert
    suspend fun saveBucket(bucket: StatBucket)

    // 가져오기(전부 바꾸기)에서만 실제로 지움
    @Query("DELETE FROM `groups`")
    suspend fun clearGroups()

    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    @Query("DELETE FROM stat_buckets")
    suspend fun clearBuckets()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE deleted = 0")
    fun observeTasks(): Flow<List<Task>>

    @Query("SELECT * FROM subtasks WHERE deleted = 0 ORDER BY position")
    fun observeSubtasks(): Flow<List<Subtask>>

    @Upsert
    suspend fun saveTask(task: Task)

    @Upsert
    suspend fun saveSubtask(subtask: Subtask)

    @Query("DELETE FROM tasks")
    suspend fun clearTasks()

    @Query("DELETE FROM subtasks")
    suspend fun clearSubtasks()
}

@Dao
interface OccurrenceDao {
    @Query("SELECT * FROM occurrences WHERE deleted = 0")
    fun observe(): Flow<List<Occurrence>>

    @Query("SELECT * FROM occurrences WHERE deleted = 0 AND taskId = :taskId")
    suspend fun of(taskId: String): List<Occurrence>

    @Upsert
    suspend fun save(occurrence: Occurrence)

    @Query("DELETE FROM occurrences")
    suspend fun clear()
}

@Dao
interface TimeBlockDao {
    @Query("SELECT * FROM time_blocks WHERE deleted = 0 AND date BETWEEN :from AND :to ORDER BY date, startMin")
    fun observeBetween(from: LocalDate, to: LocalDate): Flow<List<TimeBlock>>

    // 실행 중인 블록은 한 번에 하나
    @Query("SELECT * FROM time_blocks WHERE deleted = 0 AND kind = 'DONE' AND endMin IS NULL LIMIT 1")
    fun observeRunning(): Flow<TimeBlock?>

    @Query("SELECT * FROM time_blocks WHERE deleted = 0 AND kind = 'PLAN' AND taskId = :taskId AND date = :date ORDER BY startMin LIMIT 1")
    suspend fun findPlan(taskId: String, date: LocalDate): TimeBlock?

    @Query("SELECT * FROM time_blocks WHERE deleted = 0 AND kind = 'PLAN' AND taskId = :taskId")
    suspend fun plansOf(taskId: String): List<TimeBlock>

    @Query("SELECT * FROM time_blocks WHERE date BETWEEN :from AND :to ORDER BY date, startMin")
    fun observeRows(from: LocalDate, to: LocalDate): Flow<List<TimeBlock>>

    // 되돌리기 전용. 보통은 삭제 표시만 한다
    @Query("DELETE FROM time_blocks WHERE id = :id")
    suspend fun remove(id: String)

    @Upsert
    suspend fun save(block: TimeBlock)

    @Query("DELETE FROM time_blocks")
    suspend fun clear()
}
