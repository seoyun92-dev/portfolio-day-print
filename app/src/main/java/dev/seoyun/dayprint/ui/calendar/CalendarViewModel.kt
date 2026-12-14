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

    private var filters by mutableStateOf(
        CalendarView.entries.associateWith { prefs.getStringSet(it.filterKey, emptySet()).orEmpty().toSet() },
    )

    fun hidden(view: CalendarView): Set<String> = filters[view].orEmpty()

    // 지금 보기와 보고 있는 날
    var view by mutableStateOf(CalendarView.MONTH)

    // 캘린더에서 보고 있는 날. 고른 적이 없으면 언제나 오늘
    private var chosen by mutableStateOf<LocalDate?>(null)
    var day: LocalDate
        get() = chosen ?: LocalDate.now()
        set(value) {
            chosen = value.takeIf { it != LocalDate.now() }
        }

    fun hide(view: CalendarView, categoryIds: Set<String>) {
        filters = filters + (view to categoryIds)
        prefs.edit().putStringSet(view.filterKey, categoryIds).apply()
    }

    // 월 보기의 키("monthHidden")는 전에 저장한 것 그대로
    private val CalendarView.filterKey: String get() = "${name.lowercase()}Hidden"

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
    }.combine(db.categoryDao().observeAllGroups()) { data, groups ->
        data.copy(allGroups = groups)
    }.combine(db.categoryDao().observeAllCategories()) { data, categories ->
        data.copy(allCategories = categories)
    }.combine(db.categoryDao().observeBuckets()) { data, buckets ->
        data.copy(buckets = buckets)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CalendarData())
}
