package dev.seoyun.dayprint.ui.calendar

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.seoyun.dayprint.data.AppDatabase
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class CalendarViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)

    // 달을 넘길 때마다 다시 읽지 않게 통째로 들고, 화면에서 그 달 것만 골라 씀
    val data = combine(
        db.categoryDao().observeCategories(),
        db.taskDao().observeTasks(),
        db.occurrenceDao().observe(),
        db.taskDao().observeSubtasks(),
        db.timeBlockDao().observeBetween(LocalDate.of(1900, 1, 1), LocalDate.of(2200, 12, 31)),
    ) { categories, tasks, occurrences, subtasks, blocks ->
        CalendarData(categories, tasks, occurrences, subtasks, blocks)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CalendarData())
}
