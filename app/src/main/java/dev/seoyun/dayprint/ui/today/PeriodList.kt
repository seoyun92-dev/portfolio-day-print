package dev.seoyun.dayprint.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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

private const val FIRST_CHUNK = 30 // 오늘에 가까운 곳에서 위아래로 이만큼씩 먼저 보여 줌
private const val MORE_CHUNK = 40 // 끝에 가까워지면 이만큼씩 더 붙임

// 오늘 탭에 기간 필터가 걸렸을 때의 목록. 모아보기와 같은 월·주 구분 머리글로, 오래된 날짜가 위.
// 카드 계산은 한 번만(백그라운드), 화면에 붙이는 건 오늘에 가까운 곳부터 위아래로 조금씩 늘려 감(무한 스크롤).
// 기간 안의 항목을 다 붙였으면 더 늘리지 않음
@Composable
fun ColumnScope.PeriodList(
    entries: List<TimelineEntry>?, // 기간 안의 카드들(그룹 탭 적용). 계산 중이면 null
    today: LocalDate,
    viewModel: TodayViewModel,
    onEdit: (TaskItem) -> Unit,
) {
    val loaded = entries
    if (loaded == null) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = ListStart, end = Pad, top = 12.dp)) {
            item { Text("불러오는 중", color = Muted, fontSize = 12.sp) }
        }
        return
    }
    if (loaded.isEmpty()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = ListStart, end = Pad, top = 12.dp)) {
            item { Text("이 기간에 할일이 없어요", color = Muted, fontSize = 12.sp) }
        }
        return
    }

    // 오늘(없으면 오늘 뒤 가장 가까운 날, 그것도 없으면 맨 끝)에 가까운 곳에서 시작
    val start = remember(loaded) {
        val i = loaded.indexOfFirst { (it.third ?: today) >= today }
        if (i >= 0) i else loaded.lastIndex
    }
    var lo by remember(loaded) { mutableStateOf(maxOf(0, start - FIRST_CHUNK)) }
    var hi by remember(loaded) { mutableStateOf(minOf(loaded.size, start + FIRST_CHUNK)) }
    val listRows = remember(loaded, lo, hi) { periodRows(loaded.subList(lo, hi), today) }
    val listState = rememberLazyListState()

    // 처음에는 오늘에 가까운 항목이 보이게 (머리글 하나쯤 위부터)
    LaunchedEffect(loaded) {
        val key = loaded[start].first.key
        val index = listRows.indexOfFirst { it is ListRow.Card && it.item.key == key }
        listState.scrollToItem(maxOf(0, index - 2))
    }
    // 위·아래 끝에 가까워지면 더 붙임. 위에 붙여도 보던 카드가 같은 key 라서 화면은 그대로
    LaunchedEffect(loaded) {
        snapshotFlow {
            val info = listState.layoutInfo
            val shown = info.visibleItemsInfo
            Triple(shown.firstOrNull()?.index ?: 0, shown.lastOrNull()?.index ?: 0, info.totalItemsCount)
        }.collect { (first, last, total) ->
            if (total == 0) return@collect
            if (first <= 3 && lo > 0) lo = maxOf(0, lo - MORE_CHUNK)
            if (last >= total - 4 && hi < loaded.size) hi = minOf(loaded.size, hi + MORE_CHUNK)
        }
    }

    BulkVisible(listRows.filterIsInstance<ListRow.Card>().map { it.item })

    LazyColumn(
        Modifier.weight(1f).fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(start = ListStart, end = Pad, top = 12.dp, bottom = 12.dp),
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
