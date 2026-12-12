package dev.seoyun.dayprint.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [Group::class, Category::class, Task::class, Subtask::class, TimeBlock::class],
    version = 1,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun taskDao(): TaskDao
    abstract fun timeBlockDao(): TimeBlockDao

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
