package dev.seoyun.dayprint.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [Group::class, Category::class, Task::class, Subtask::class, TimeBlock::class, Occurrence::class, StatBucket::class, SyncMeta::class],
    version = 10,
    // 2: 반복 (tasks 에 열 추가, occurrences 테이블)
    // 3: 통계 분류 (stat_buckets 테이블, categories 에 bucketId)
    // 4: 서버 동기화 (sync_meta 테이블)
    // 5: 카테고리 없이 그룹만 고른 할일 (tasks 에 groupId)
    // 6: 보조 카테고리(태그) (tasks 에 extraCategoryIds)
    // 7: 그룹 색 (groups 에 color)
    // 8: 할일 취소 (tasks·occurrences 에 canceled)
    // 9: 카테고리만으로 칠하기 (categories 에 paintable, time_blocks 에 title)
    // 10: 카테고리 아이콘 (categories 에 icon)
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun taskDao(): TaskDao
    abstract fun timeBlockDao(): TimeBlockDao
    abstract fun occurrenceDao(): OccurrenceDao
    abstract fun syncDao(): SyncDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        // 앱과 위젯이 같은 DB 하나를 함께 쓴다
        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "day-print.db",
                ).build().also { instance = it }
            }
    }
}
