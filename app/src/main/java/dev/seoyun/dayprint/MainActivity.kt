package dev.seoyun.dayprint

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import dev.seoyun.dayprint.ui.edit.EditSheet
import dev.seoyun.dayprint.ui.edit.EditViewModel
import dev.seoyun.dayprint.ui.theme.DayprintTheme
import dev.seoyun.dayprint.ui.today.TodayScreen
import dev.seoyun.dayprint.ui.today.TodayViewModel

class MainActivity : ComponentActivity() {
    private val todayViewModel: TodayViewModel by viewModels()

    private val editViewModel: EditViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 밝은 배경이라 상태바 아이콘은 항상 어둡게
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            DayprintTheme {
                TodayScreen(
                    todayViewModel,
                    onEdit = { editViewModel.openEdit(it.task, it.subtasks, it.occurrence, todayViewModel.state.value.today) },
                    onAddDetail = { editViewModel.openNew(it, todayViewModel.state.value.today) },
                )
                EditSheet(editViewModel)
            }
        }
    }

    // 날짜가 바뀐 뒤 다시 열면 오늘로
    override fun onResume() {
        super.onResume()
        todayViewModel.refreshDate()
    }
}
