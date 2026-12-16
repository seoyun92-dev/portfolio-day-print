package dev.seoyun.dayprint.ui.calendar

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import dev.seoyun.dayprint.data.AppDatabase
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.repeats
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.now
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    // 주·3일 보기에서 시간대를 만들거나 옮기거나 지울 때 (삭제는 deleted = true 로 저장)
    fun savePlan(block: TimeBlock) {
        viewModelScope.launch { db.timeBlockDao().save(block.copy(updatedAt = now())) }
    }

    // 상단 막대(하루종일·따라오는 할일)를 시간표에 놓았을 때: 그날 하루 할일로 하고 시간을 정함.
    // 다른 날에 있던 계획 블록은 남지 않게 지움. 반복 할일은 규칙은 그대로 두고 그 회차만 그날로 옮겨 시간을 정함
    fun placeTask(event: CalendarEvent, date: LocalDate, startMin: Int, endMin: Int) {
        val task = event.task
        val occurrence = event.occurrence
        viewModelScope.launch {
            db.withTransaction {
                if (task.repeats) {
                    if (occurrence != null) {
                        db.occurrenceDao().save(occurrence.copy(movedTo = date.takeIf { it != occurrence.date }, updatedAt = now()))
                    }
                    db.timeBlockDao().plansOn(task.id, event.start).filter { it.date != date }.forEach {
                        db.timeBlockDao().save(it.copy(deleted = true, updatedAt = now()))
                    }
                    db.timeBlockDao().save(
                        TimeBlock(kind = BlockKind.PLAN, date = date, startMin = startMin, endMin = endMin, taskId = task.id),
                    )
                    return@withTransaction
                }
                val moved = when (task.dateType) {
                    DateType.FOLLOW -> task.copy(
                        dateType = DateType.DAY, startDate = date, endDate = null, followSince = null,
                        allDay = false, updatedAt = now(),
                    )
                    else -> task.copy(startDate = date, allDay = false, updatedAt = now())
                }
                db.taskDao().saveTask(moved)
                db.timeBlockDao().plansOf(task.id).filter { it.date != date }.forEach {
                    db.timeBlockDao().save(it.copy(deleted = true, updatedAt = now()))
                }
                db.timeBlockDao().save(
                    TimeBlock(kind = BlockKind.PLAN, date = date, startMin = startMin, endMin = endMin, taskId = task.id),
                )
            }
        }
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
