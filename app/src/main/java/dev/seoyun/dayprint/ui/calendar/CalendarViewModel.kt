package dev.seoyun.dayprint.ui.calendar

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.seoyun.dayprint.data.AppDatabase
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class CalendarViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)

    // 보기마다 따로 기억하는 필터. 앱을 껐다 켜도 남음
    private val prefs = application.getSharedPreferences("calendar", Context.MODE_PRIVATE)

    var monthHidden by mutableStateOf(prefs.getStringSet("monthHidden", emptySet()).orEmpty().toSet())
        private set

    // 월 ↔ 일 전환과 보고 있는 날
    var view by mutableStateOf(CalendarView.MONTH)
    var day by mutableStateOf<LocalDate>(LocalDate.now())

    fun hideInMonth(categoryIds: Set<String>) {
        monthHidden = categoryIds
        prefs.edit().putStringSet("monthHidden", categoryIds).apply()
    }

    // 달을 넘길 때마다 다시 읽지 않게 통째로 들고, 화면에서 그 달 것만 골라 씀
    val data = combine(
        db.categoryDao().observeCategories(),
        db.taskDao().observeTasks(),
        db.occurrenceDao().observe(),
        db.taskDao().observeSubtasks(),
        db.timeBlockDao().observeBetween(LocalDate.of(1900, 1, 1), LocalDate.of(2200, 12, 31)),
    ) { categories, tasks, occurrences, subtasks, blocks ->
        CalendarData(emptyList(), categories, tasks, occurrences, subtasks, blocks)
    }.combine(db.categoryDao().observeGroups()) { data, groups ->
        data.copy(groups = groups)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CalendarData())
}
