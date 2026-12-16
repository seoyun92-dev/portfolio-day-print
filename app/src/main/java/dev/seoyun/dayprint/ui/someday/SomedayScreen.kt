package dev.seoyun.dayprint.ui.someday

import dev.seoyun.dayprint.ui.today.ListStart
import dev.seoyun.dayprint.ui.today.Pad
import dev.seoyun.dayprint.ui.common.BulkVisible
import dev.seoyun.dayprint.ui.common.ScreenFrame
import dev.seoyun.dayprint.ui.today.percentOfItems
import dev.seoyun.dayprint.ui.today.within
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.today.FilterTabs
import dev.seoyun.dayprint.ui.today.Header
import dev.seoyun.dayprint.ui.today.QuickAdd
import dev.seoyun.dayprint.ui.today.SectionTitle
import dev.seoyun.dayprint.ui.today.TaskCard
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayViewModel

// 날짜 없는 할일: 따라오는 · 모아둔 · 완료(접힘)
@Composable
fun SomedayScreen(
    viewModel: TodayViewModel,
    onEdit: (TaskItem) -> Unit,
    onAddDetail: (String) -> Unit,
    onSummary: (String?) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    // 필터는 오늘 화면과 따로
    var tab by rememberSaveable { mutableStateOf<String?>(null) }
    var showDone by rememberSaveable { mutableStateOf(false) }

    val shown = state.someday.filter { tab == null || it.group.within(tab!!) }
    val (done, open) = shown.partition { it.done }
    val (following, kept) = open.partition { it.task.dateType == DateType.FOLLOW }
    BulkVisible(shown) // 일괄 편집의 '전체 선택'

    fun LazyListScope.cards(list: List<TaskItem>) = items(list, key = { it.key }) { item ->
        TaskCard(
            item, state.today,
            { viewModel.toggleTask(item) }, { viewModel.toggleSubtask(item, it) }, { onEdit(item) },
            showWhen = false,
        )
    }

    ScreenFrame {
        // 머리말은 다른 탭과 같음 (날짜·이번 주·디데이, 탭 줄 오른쪽 진행률)
        Header(
            state,
            tabs = {
                FilterTabs(state.tabs, state.subTabs, tab, { tab = it }) {
                    Text(
                        // 이 화면에서 고른 탭 기준의 오늘 진행률
                        "${percentOfItems(state.all.filter { item -> tab.let { it == null || item.group.within(it) } })}%",
                        Modifier.clickable { onSummary(tab) }.padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                        color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    )
                }
            },
        )

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = ListStart, end = Pad, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (following.isNotEmpty()) {
                item { SectionTitle("따라오는 할일", following.size) }
                cards(following)
            }
            if (kept.isNotEmpty()) {
                item { SectionTitle("모아둔 할일", kept.size) }
                cards(kept)
            }
            if (done.isNotEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clickable { showDone = !showDone },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SectionTitle("완료", done.size)
                        LineIcon(if (showDone) IconPath.DOWN else IconPath.RIGHT, Muted, size = 12.dp, modifier = Modifier.offset(x = (-4).dp))
                    }
                }
                if (showDone) cards(done)
            }
            if (shown.isEmpty()) {
                item { Text("날짜 없는 할일이 없어요", color = Muted, fontSize = 12.sp) }
            }
        }

        QuickAdd(
            hint = "모아둔 할일 적기",
            onAdd = {
                viewModel.addSomeday(it)
                tab = null // 카테고리가 없는 새 할일이 필터에 가려지지 않게
            },
            onDetail = onAddDetail,
        )
        bottomBar()
    }
}
