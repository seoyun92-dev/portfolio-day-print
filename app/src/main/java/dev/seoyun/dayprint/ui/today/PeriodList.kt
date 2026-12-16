package dev.seoyun.dayprint.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import kotlinx.coroutines.flow.first
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.common.BulkVisible
import dev.seoyun.dayprint.ui.common.CardMaker
import dev.seoyun.dayprint.ui.common.ListRow
import dev.seoyun.dayprint.ui.common.PeriodHeader
import dev.seoyun.dayprint.ui.common.TimelineEntry
import dev.seoyun.dayprint.ui.common.periodRows
import dev.seoyun.dayprint.ui.common.timelineEntries
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.data.TimeBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

private const val FIRST_CHUNK = 30 // 맨 위에서 이만큼 먼저 보여 줌 ("오늘"로 갈 때는 오늘 항목 뒤로 이만큼 더)
private const val MORE_CHUNK = 40 // 끝에 가까워지면 이만큼씩 더 붙임

// 오늘 탭에 기간 필터가 걸렸을 때의 목록. 모아보기와 같은 월·주 구분 머리글로, 오래된 날짜가 위.
// 카드 계산은 한 번만(백그라운드), 화면에 붙이는 건 맨 위(기간 시작)부터 아래로 조금씩 늘려 감(무한 스크롤).
// 기간 안의 항목을 다 붙였으면 더 늘리지 않음. 목록이 새로 만들어지면(필터를 켜거나 그룹 탭을 바꾸면) 맨 위에서 시작.
// jump 가 바뀌면 오늘에 가장 가까운 항목으로 이동 (아직 안 붙인 구간이면 거기까지 붙인 뒤)
@Composable
fun PeriodList(
    entries: List<TimelineEntry>?, // 기간 안의 카드들(그룹 탭 적용). 계산 중이면 null
    today: LocalDate,
    state: LazyListState,
    jump: Int,
    viewModel: TodayViewModel,
    onEdit: (TaskItem) -> Unit,
) {
    val loaded = entries
    if (loaded == null || loaded.isEmpty()) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(start = ListStart, end = Pad, top = 40.dp)) {
            item { Text(if (loaded == null) "불러오는 중" else "이 기간에 할일이 없어요", color = Muted, fontSize = 12.sp) }
        }
        return
    }

    // 오늘(없으면 오늘 뒤 가장 가까운 날, 그것도 없으면 맨 끝)에 가장 가까운 항목
    val near = remember(loaded) {
        val i = loaded.indexOfFirst { (it.third ?: today) >= today }
        if (i >= 0) i else loaded.lastIndex
    }
    var hi by remember(loaded) { mutableStateOf(minOf(loaded.size, FIRST_CHUNK * 2)) }
    val listRows = remember(loaded, hi) { periodRows(loaded.subList(0, hi), today) }

    // 새 목록은 맨 위부터
    LaunchedEffect(loaded) { state.scrollToItem(0) }
    // 아래 끝에 가까워지면 더 붙임
    LaunchedEffect(loaded) {
        snapshotFlow {
            val info = state.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }.collect { (last, total) ->
            if (total > 0 && last >= total - 4 && hi < loaded.size) hi = minOf(loaded.size, hi + MORE_CHUNK)
        }
    }
    // "오늘" 버튼: 오늘에 가장 가까운 항목으로. 아직 안 붙인 곳이면 거기(와 뒤로 조금)까지 붙인 뒤 이동
    LaunchedEffect(jump) {
        if (jump == 0) return@LaunchedEffect
        val need = minOf(loaded.size, maxOf(hi, near + FIRST_CHUNK))
        val rows = periodRows(loaded.subList(0, need), today)
        val key = loaded[near].first.key
        val index = rows.indexOfFirst { it is ListRow.Card && it.item.key == key }
        hi = need
        snapshotFlow { state.layoutInfo.totalItemsCount }.first { it >= rows.size }
        state.scrollToItem(maxOf(0, index - 2))
    }

    BulkVisible(listRows.filterIsInstance<ListRow.Card>().map { it.item })

    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(start = ListStart, end = Pad, top = 40.dp, bottom = 12.dp), // 위에 "오늘" 버튼 줄이 겹쳐 있어서
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(listRows, key = { it.key }) { row ->
            when (row) {
                is ListRow.Header -> PeriodHeader(row.text, row.month)
                is ListRow.Card -> TaskCard(
                    row.item, today,
                    { viewModel.toggleTask(row.item) }, { viewModel.toggleSubtask(row.item, it) }, { onEdit(row.item) },
                    dateLabel = row.date,
                )
            }
        }
    }
}
