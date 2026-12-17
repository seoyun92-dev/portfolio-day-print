package dev.seoyun.dayprint.data

import androidx.room.ColumnInfo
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

enum class RepeatUnit {
    NONE, DAILY, WEEKLY, MONTHLY, YEARLY,
}

// 통계 분류의 목표: 지난 기간과 비교할 때 색을 정함
enum class StatGoal {
    MORE, // 늘리고 싶음
    LESS, // 줄이고 싶음
    NONE, // 상관없음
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
    val isRoutine: Boolean = false, // 더 이상 쓰지 않음 (예전 '기타' 그룹 표시). 동기화 때문에 열만 남김
    @ColumnInfo(defaultValue = "NULL") val color: String? = null, // "#RRGGBB". 카테고리 없이 그룹만 고른 할일의 리본·강조색. null 이면 중립색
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
    val bucketId: String? = null, // 통계 분류. null 이면 '미분류'
    @ColumnInfo(defaultValue = "0") val paintable: Boolean = false, // 할일 없이 이 카테고리만으로 시간표를 칠할 수 있음 (식사·수면 등)
    @ColumnInfo(defaultValue = "") val icon: String = "", // 칠한 블록 카드에 보일 아이콘 이름 (CategoryIcons). 비면 기본 아이콘
)

// 통계에서 시간을 묶어 보는 분류. 이름·색·목표를 직접 정함
@Entity(tableName = "stat_buckets")
data class StatBucket(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val color: String, // "#RRGGBB"
    val goal: StatGoal = StatGoal.NONE,
    val position: Int = 0,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

// 시간은 여기에 저장하지 않는다. 계획 블록(TimeBlock)에서 읽는다
@Entity(tableName = "tasks", indices = [Index("categoryId")])
data class Task(
    @PrimaryKey val id: String = newId(),
    val categoryId: String? = null,
    @ColumnInfo(defaultValue = "NULL") val groupId: String? = null, // 카테고리 없이 그룹까지만 고른 할일. 카테고리가 있으면 쓰지 않음
    // 태그처럼 붙이는 보조 카테고리. id 를 쉼표로 이어 저장 ("" 이면 없음). 색·통계는 주 카테고리(categoryId) 기준
    @ColumnInfo(defaultValue = "") val extraCategoryIds: String = "",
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
    val doneAt: Long? = null,           // null 이면 안 끝남 (반복 할일은 Occurrence 에)
    @ColumnInfo(defaultValue = "0") val canceled: Boolean = false, // 하지 않기로 함. doneAt 도 함께 채워 끝낸 것으로 다루고, 카드에만 취소로 보임
    // 반복 (dateType 이 DAY 일 때만). startDate 가 기준일
    @ColumnInfo(defaultValue = "NONE") val repeatUnit: RepeatUnit = RepeatUnit.NONE,
    @ColumnInfo(defaultValue = "0") val repeatDays: Int = 0,  // 매주: 요일 비트, 매월: 날짜 비트 (Repeat.kt)
    @ColumnInfo(defaultValue = "0") val lunar: Boolean = false, // 매년: 음력
    val repeatFrom: LocalDate? = null,  // 이날부터의 회차만 챙김 (태어난 해부터 밀리지 않게)
    val repeatUntil: LocalDate? = null, // null 이면 계속
    val repeatStartMin: Int? = null,    // 반복 할일의 시간 (회차마다 블록을 만들지 않음)
    val repeatEndMin: Int? = null,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

// 하트 대신 보일 아이콘 (할일 없이 바로 칠하기를 쓰는 카테고리만. 없으면 빈 문자열)
val Category.mark: String get() = if (paintable) icon else ""

// 태그처럼 붙인 보조 카테고리 id 들 (주 카테고리는 categoryId)
val Task.extraIds: List<String> get() = extraCategoryIds.split(",").filter { it.isNotBlank() }

// 반복 할일의 회차 중 '손댄 것'만 저장: 완료, 이번만 삭제, 날짜 변경
@Entity(tableName = "occurrences", indices = [Index("taskId")])
data class Occurrence(
    @PrimaryKey val id: String,
    val taskId: String,
    val date: LocalDate,               // 원래 날짜
    val movedTo: LocalDate? = null,    // 이번만 날짜 변경
    val doneAt: Long? = null,
    val doneSubtasks: String = "",     // 이 회차에서 체크한 세부할일 ID (쉼표로 구분)
    val skipped: Boolean = false,      // 이번만 삭제
    @ColumnInfo(defaultValue = "0") val canceled: Boolean = false, // 이번 회차를 하지 않기로 함 (doneAt 도 함께 채움)
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
) {
    val checkedIds: Set<String> get() = doneSubtasks.split(",").filter { it.isNotEmpty() }.toSet()

    companion object {
        fun of(taskId: String, date: LocalDate) = Occurrence(id = "$taskId:$date", taskId = taskId, date = date)
    }
}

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
    @ColumnInfo(defaultValue = "") val title: String = "", // 카테고리만으로 칠한 블록의 제목 (예: 김치찌개). 비면 리본(카테고리 이름)만 보임
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)
