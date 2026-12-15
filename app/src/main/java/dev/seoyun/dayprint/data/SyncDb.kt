package dev.seoyun.dayprint.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// 서버와 맞춘 행의 기록: syncedAt = 맞춘 순간의 그 행 updatedAt
// 행의 updatedAt 이 이 값과 다르면(또는 기록이 없으면) 아직 안 올린 행이다
// 시각 하나로 "마지막 push 이후"를 따지면 PC 시계가 빠를 때 폰에서 고친 것을 놓칠 수 있어서 이렇게 한다
@Entity(tableName = "sync_meta", primaryKeys = ["tbl", "id"])
data class SyncMeta(
    val tbl: String,
    val id: String,
    val syncedAt: Long,
)

private const val DIRTY_GROUPS =
    "FROM `groups` t LEFT JOIN sync_meta m ON m.tbl = 'groups' AND m.id = t.id WHERE m.syncedAt IS NULL OR m.syncedAt <> t.updatedAt"
private const val DIRTY_CATEGORIES =
    "FROM categories t LEFT JOIN sync_meta m ON m.tbl = 'categories' AND m.id = t.id WHERE m.syncedAt IS NULL OR m.syncedAt <> t.updatedAt"
private const val DIRTY_BUCKETS =
    "FROM stat_buckets t LEFT JOIN sync_meta m ON m.tbl = 'stat_buckets' AND m.id = t.id WHERE m.syncedAt IS NULL OR m.syncedAt <> t.updatedAt"
private const val DIRTY_TASKS =
    "FROM tasks t LEFT JOIN sync_meta m ON m.tbl = 'tasks' AND m.id = t.id WHERE m.syncedAt IS NULL OR m.syncedAt <> t.updatedAt"
private const val DIRTY_SUBTASKS =
    "FROM subtasks t LEFT JOIN sync_meta m ON m.tbl = 'subtasks' AND m.id = t.id WHERE m.syncedAt IS NULL OR m.syncedAt <> t.updatedAt"
private const val DIRTY_OCCURRENCES =
    "FROM occurrences t LEFT JOIN sync_meta m ON m.tbl = 'occurrences' AND m.id = t.id WHERE m.syncedAt IS NULL OR m.syncedAt <> t.updatedAt"
private const val DIRTY_BLOCKS =
    "FROM time_blocks t LEFT JOIN sync_meta m ON m.tbl = 'time_blocks' AND m.id = t.id WHERE m.syncedAt IS NULL OR m.syncedAt <> t.updatedAt"

@Dao
interface SyncDao {
    // ---- 아직 안 올린 행 (삭제 표시된 행도 포함: 삭제도 서버에 알려야 함)
    @Query("SELECT t.* " + DIRTY_GROUPS + " LIMIT :limit")
    suspend fun dirtyGroups(limit: Int): List<Group>

    @Query("SELECT t.* " + DIRTY_CATEGORIES + " LIMIT :limit")
    suspend fun dirtyCategories(limit: Int): List<Category>

    @Query("SELECT t.* " + DIRTY_BUCKETS + " LIMIT :limit")
    suspend fun dirtyBuckets(limit: Int): List<StatBucket>

    @Query("SELECT t.* " + DIRTY_TASKS + " LIMIT :limit")
    suspend fun dirtyTasks(limit: Int): List<Task>

    @Query("SELECT t.* " + DIRTY_SUBTASKS + " LIMIT :limit")
    suspend fun dirtySubtasks(limit: Int): List<Subtask>

    @Query("SELECT t.* " + DIRTY_OCCURRENCES + " LIMIT :limit")
    suspend fun dirtyOccurrences(limit: Int): List<Occurrence>

    @Query("SELECT t.* " + DIRTY_BLOCKS + " LIMIT :limit")
    suspend fun dirtyBlocks(limit: Int): List<TimeBlock>

    // 안 올린 행이 하나라도 있으면 0보다 큼. 데이터가 바뀔 때마다 다시 알려 줌 (자동 동기화 신호)
    @Query(
        "SELECT (SELECT COUNT(*) " + DIRTY_GROUPS + ") + (SELECT COUNT(*) " + DIRTY_CATEGORIES + ") + " +
            "(SELECT COUNT(*) " + DIRTY_BUCKETS + ") + (SELECT COUNT(*) " + DIRTY_TASKS + ") + " +
            "(SELECT COUNT(*) " + DIRTY_SUBTASKS + ") + (SELECT COUNT(*) " + DIRTY_OCCURRENCES + ") + " +
            "(SELECT COUNT(*) " + DIRTY_BLOCKS + ")",
    )
    fun observeDirtyCount(): Flow<Int>

    // ---- 서버에서 받은 행을 적용할 때: 폰에 있는 행의 updatedAt
    @Query("SELECT updatedAt FROM `groups` WHERE id = :id")
    suspend fun groupAt(id: String): Long?

    @Query("SELECT updatedAt FROM categories WHERE id = :id")
    suspend fun categoryAt(id: String): Long?

    @Query("SELECT updatedAt FROM stat_buckets WHERE id = :id")
    suspend fun bucketAt(id: String): Long?

    @Query("SELECT updatedAt FROM tasks WHERE id = :id")
    suspend fun taskAt(id: String): Long?

    @Query("SELECT updatedAt FROM subtasks WHERE id = :id")
    suspend fun subtaskAt(id: String): Long?

    @Query("SELECT updatedAt FROM occurrences WHERE id = :id")
    suspend fun occurrenceAt(id: String): Long?

    @Query("SELECT updatedAt FROM time_blocks WHERE id = :id")
    suspend fun blockAt(id: String): Long?

    // ---- 서버에서 받은 행 저장
    @Upsert
    suspend fun putGroups(list: List<Group>)

    @Upsert
    suspend fun putCategories(list: List<Category>)

    @Upsert
    suspend fun putBuckets(list: List<StatBucket>)

    @Upsert
    suspend fun putTasks(list: List<Task>)

    @Upsert
    suspend fun putSubtasks(list: List<Subtask>)

    @Upsert
    suspend fun putOccurrences(list: List<Occurrence>)

    @Upsert
    suspend fun putBlocks(list: List<TimeBlock>)

    // ---- 맞춘 기록
    @Upsert
    suspend fun saveMeta(list: List<SyncMeta>)

    // 서버 주소를 바꾸면 새 서버에 전부 다시 올려야 해서 기록을 비움
    @Query("DELETE FROM sync_meta")
    suspend fun clearMeta()
}
