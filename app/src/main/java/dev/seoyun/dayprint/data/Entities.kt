package dev.seoyun.dayprint.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.util.UUID

// 모든 데이터 공통: 고유 ID(UUID), 수정 시각, 삭제 표시 (나중에 동기화를 붙이기 위해)
// 지울 때는 실제로 지우지 않고 deleted = true 로 저장한다

fun newId(): String = UUID.randomUUID().toString()

fun now(): Long = System.currentTimeMillis()

enum class DateType {
    DAY,    // 하루
    RANGE,  // 기간
    FOLLOW, // 따라오는 할일
    KEEP,   // 모아둔 할일
}

enum class BlockKind {
    PLAN, // 계획
    DONE, // 실행
}

@Entity(tableName = "groups")
data class Group(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val parentId: String? = null,   // 2차 그룹이면 상위 그룹
    val isRoutine: Boolean = false, // '기타' 그룹 (식사·수면·쇼츠)
    val position: Int = 0,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "categories", indices = [Index("groupId")])
data class Category(
    @PrimaryKey val id: String = newId(),
    val groupId: String,
    val name: String,
    val color: String, // "#RRGGBB"
    val position: Int = 0,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

// 시간은 여기에 저장하지 않는다. 계획 블록(TimeBlock)에서 읽는다
@Entity(tableName = "tasks", indices = [Index("categoryId")])
data class Task(
    @PrimaryKey val id: String = newId(),
    val categoryId: String? = null,
    val title: String,
    val memo: String = "",
    val dateType: DateType,
    val startDate: LocalDate? = null,   // DAY, RANGE
    val endDate: LocalDate? = null,     // RANGE
    val followSince: LocalDate? = null, // FOLLOW: n일째 계산용
    val allDay: Boolean = false,
    val remindAt: Long? = null,
    val isDday: Boolean = false,
    val isPinned: Boolean = false,
    val doneAt: Long? = null,           // null 이면 안 끝남
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "subtasks", indices = [Index("taskId")])
data class Subtask(
    @PrimaryKey val id: String = newId(),
    val taskId: String,
    val title: String,
    val done: Boolean = false,
    val position: Int = 0,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

// 자정을 넘는 기록은 날짜별로 둘로 나눠 저장한다
// taskId, categoryId 둘 다 null 이면 '계획 없이 시작'한 회색 블록
@Entity(tableName = "time_blocks", indices = [Index("date"), Index("taskId")])
data class TimeBlock(
    @PrimaryKey val id: String = newId(),
    val kind: BlockKind,
    val date: LocalDate,
    val startMin: Int,       // 0시부터 몇 분
    val endMin: Int? = null, // null 이면 실행 중 (24시 = 1440)
    val taskId: String? = null,
    val categoryId: String? = null,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)
