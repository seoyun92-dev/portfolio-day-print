package dev.seoyun.dayprint.ui.search

import androidx.compose.animation.core.Animatable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.Task
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.repeats
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.common.CardMaker
import dev.seoyun.dayprint.ui.common.CategoryPickList
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.common.ListRow
import dev.seoyun.dayprint.ui.common.PeriodHeader
import dev.seoyun.dayprint.ui.common.ScreenFrame
import dev.seoyun.dayprint.ui.common.TitleSlot
import dev.seoyun.dayprint.ui.common.entryKey
import dev.seoyun.dayprint.ui.common.entryLabel
import dev.seoyun.dayprint.ui.common.nextRepeat
import dev.seoyun.dayprint.ui.common.periodRows
import dev.seoyun.dayprint.ui.edit.PickItem
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.ListStart
import dev.seoyun.dayprint.ui.today.Pad
import dev.seoyun.dayprint.ui.today.ScreenHeader
import dev.seoyun.dayprint.ui.today.SectionTitle
import dev.seoyun.dayprint.ui.today.TaskCard
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt
import java.time.YearMonth

// 검색: 제목·메모·세부할일에서 찾고, 완료한 것과 지난 것도 포함. 결과는 카테고리 모아보기와 같은 월·주 구분 목록.
// 입력창은 빠른 할일 입력처럼 아래(키보드 바로 위). 왼쪽 필터 아이콘으로 그룹·카테고리를 여러 개 골라 그 안에서만 찾음
@Composable
fun SearchScreen(
    data: CalendarData,
    rows: List<TimeBlock>,
    todayState: TodayState,
    pickItems: List<PickItem>,
    onToggle: (TaskItem) -> Unit,
    onToggleSubtask: (TaskItem, dev.seoyun.dayprint.data.Subtask) -> Unit,
    onEdit: (TaskItem) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val today = todayState.today
    var query by rememberSaveable { mutableStateOf("") }
    // 고른 그룹·카테고리 id (쉼표로 이어서 저장. 화면을 떠났다 와도 유지). 그룹과 카테고리 id 는 겹치지 않음
    var pickedRaw by rememberSaveable { mutableStateOf("") }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val picked = remember(pickedRaw) { pickedRaw.split(",").filter { it.isNotEmpty() }.toSet() }
    fun toggle(id: String) {
        pickedRaw = (if (id in picked) picked - id else picked + id).joinToString(",")
    }

    val categoryById = remember(data) { data.categories.associateBy { it.id } }
    val groupById = remember(data) { data.groups.associateBy { it.id } }
    val subtasksByTask = remember(data) { data.subtasks.groupBy { it.taskId } }
    val occurrencesByTask = remember(data) { data.occurrences.groupBy { it.taskId } }
    val maker = remember(data, rows) { CardMaker(data, rows) }
    val terms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

    // 고른 곳 안인가. 그룹을 고르면 하위 그룹·카테고리와 그룹만 저장된 할일까지, 카테고리를 고르면 그 카테고리만
    fun Task.inScope(): Boolean {
        if (picked.isEmpty()) return true
        val category = categoryId
        if (category != null && category in picked) return true
        val group = (category?.let { categoryById[it]?.groupId } ?: groupId) ?: return false
        if (group in picked) return true
        val parent = groupById[group]?.parentId ?: return false
        return parent in picked
    }

    fun Task.hit(): Boolean {
        val text = (listOf(title, memo) + subtasksByTask[id].orEmpty().map { it.title }).joinToString("\n").lowercase()
        return terms.all { it in text }
    }

    // 반복 할일은 회차별로: 저장된(끝냈거나 옮긴) 회차 + 오늘 할 회차 + 다음 회차
    val result = remember(query, pickedRaw, data, rows, todayState) {
        val dated = mutableListOf<Triple<TaskItem, String?, LocalDate?>>()
        val later = mutableListOf<TaskItem>()
        if (terms.isNotEmpty()) {
            data.tasks.filter { it.inScope() && it.hit() }.forEach { task ->
                if (!task.repeats) {
                    val card = maker.of(task, null, task.startDate)
                    val at = task.doneAt
                    when {
                        at != null -> dated += Triple(card, entryLabel(card, at, today), entryKey(card, at))
                        task.dateType == DateType.DAY || task.dateType == DateType.RANGE ->
                            dated += Triple(card, entryLabel(card, null, today), entryKey(card, null))
                        else -> later += card
                    }
                } else {
                    val saved = occurrencesByTask[task.id].orEmpty()
                    val cards = mutableListOf<Pair<TaskItem, Long?>>()
                    saved.filter { !it.skipped }.forEach { cards += maker.of(task, it, it.movedTo ?: it.date) to it.doneAt }
                    todayState.all.filter { it.task.id == task.id && it.occurrence != null && !it.done }.forEach { cards += it to null }
                    nextRepeat(task, saved, today)?.let { cards += maker.of(task, it.second, it.first) to null }
                    cards.distinctBy { it.first.key }.forEach { (card, at) ->
                        dated += Triple(card, entryLabel(card, at, today), entryKey(card, at))
                    }
                }
            }
        }
        // 카테고리 모아보기와 같은 정렬: 오래된 날짜가 위
        val sorted = dated.sortedWith(compareBy<Triple<TaskItem, String?, LocalDate?>>({ it.third ?: today }, { it.first.plan?.startMin ?: -1 }))
        Triple(periodRows(sorted, today), later.toList(), sorted.size + later.size)
    }
    val (listRows, later, count) = result

    // 결과가 바뀌면 이번 달 머리글부터 보이게. 이번 달 이후가 없으면 맨 끝
    val listState = rememberLazyListState()
    LaunchedEffect(query, pickedRaw) {
        val start = listRows.indexOfFirst { it is ListRow.Header && it.month && it.yearMonth >= YearMonth.from(today) }
        listState.scrollToItem(if (start >= 0) start else maxOf(0, listRows.lastIndex))
    }

    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }

    // 시스템 뒤로가기로도 필터 목록이 닫힘
    BackHandler(enabled = pickerOpen) { pickerOpen = false }

    ScreenFrame {
        ScreenHeader(
            todayState,
            action = {
                if (terms.isNotEmpty()) Text("결과 ${count}건", color = Muted, fontSize = 11.5.sp)
            },
        ) {
            TitleSlot(todayState) { titleSize ->
                Text("검색", color = Ink, fontSize = titleSize, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp, maxLines = 1)
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(start = ListStart, end = Pad, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(listRows, key = { it.key }) { row ->
                when (row) {
                    is ListRow.Header -> PeriodHeader(row.text, row.month)
                    is ListRow.Card -> TaskCard(
                        row.item, today,
                        { onToggle(row.item) }, { onToggleSubtask(row.item, it) }, { onEdit(row.item) },
                        dateLabel = row.date, highlight = terms,
                    )
                }
            }
            // 날짜 없는 할일은 월 구분 없이 맨 끝
            if (later.isNotEmpty()) {
                item { SectionTitle("언젠가", later.size) }
                items(later, key = { "later:${it.key}" }) { item ->
                    TaskCard(item, today, { onToggle(item) }, { onToggleSubtask(item, it) }, { onEdit(item) }, dateLabel = null, highlight = terms)
                }
            }
            if (count == 0) {
                val note = when {
                    terms.isEmpty() && picked.isEmpty() -> "제목, 메모, 세부할일에서 찾아요. 완료한 할일과 지난 할일도 포함해요"
                    terms.isEmpty() -> "찾을 말을 적어 주세요. 고른 그룹·카테고리 안에서만 찾아요"
                    picked.isEmpty() -> "'${query.trim()}' 검색 결과가 없어요"
                    else -> "고른 그룹·카테고리에서 '${query.trim()}' 검색 결과가 없어요"
                }
                item { Text(note, color = Muted, fontSize = 12.sp) }
            }
        }
        // 필터 목록이 열려 있을 때 목록 쪽을 누르면 닫힘
        if (pickerOpen) {
            Box(Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { pickerOpen = false })
        }
        }

        // 그룹·카테고리 고르는 목록. 다른 시트(캘린더 필터 시트 등)와 같은 모양(위쪽 둥근 모서리, 손잡이, 제목, 같은 줄 모양)으로
        // 입력창 바로 위에 펼쳐짐. 아래에서 올라오는 모달 시트로 만들면 입력창을 눌러도 닫기만 하고 키보드는 안 올라와서 인라인으로 둠.
        // 높이는 화면 높이의 35%로 고정이라 그룹을 펴고 접어도 위쪽 위치가 변하지 않고, 내용은 그 안에서 스크롤됨
        if (pickerOpen) {
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            val sheetHeight = (LocalConfiguration.current.screenHeightDp * 0.35f).dp
            val sheetPx = with(LocalDensity.current) { sheetHeight.toPx() }
            val drag = remember { Animatable(0f) } // 손잡이를 잡고 내린 만큼
            val scope = rememberCoroutineScope()
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(sheetHeight)
                    .offset { IntOffset(0, drag.value.roundToInt()) }
                    .background(Surface, sheetShape),
            ) {
                // 손잡이 줄에서만 드래그: 많이 내리거나 빠르게 던지면 닫고, 아니면 제자리로. 목록 스크롤과는 따로
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta -> scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) } },
                            onDragStopped = { velocity ->
                                if (drag.value > sheetPx * 0.25f || velocity > 1500f) pickerOpen = false
                                else drag.animateTo(0f)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(width = 32.dp, height = 4.dp).background(Faint.copy(alpha = 0.5f), CircleShape))
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    Text("그룹·카테고리", Modifier.padding(bottom = 8.dp), color = Ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    CategoryPickList(pickItems, picked) { toggle(it) }
                }
            }
        }

        // 걸려 있는 필터: 이름 칩(누르면 그것만 해제)과 모두 해제
        // 목록이 열려 있는 동안에는 칩이 없어도 같은 높이(36dp)를 비워 둠: 칩이 생기고 없어져도 위의 목록 위치가 안 변함
        val slide by animateDpAsState(if (picked.isNotEmpty()) 0.dp else 36.dp, label = "chips") // 칩 줄 배경의 위치: 0 이면 올라온 상태, 36dp 면 칸 아래로 숨음
        // 칩이 없으면 그 자리는 패널 바탕색으로 이어 보이고, 칩이 생기면 칩 줄 배경이 아래에서 위로 올라오고(없어지면 내려감) 입력창·패널과 다른 회색(Line)을 깜
        if (picked.isNotEmpty() || pickerOpen) Box(Modifier.fillMaxWidth().height(36.dp).clipToBounds().background(Surface)) {
            Row(
                Modifier.fillMaxSize().offset(y = slide).background(Line).padding(start = Pad, end = Pad),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    picked.forEach { id ->
                        val category = categoryById[id]
                        val name = category?.name ?: groupById[id]?.name ?: return@forEach
                        Row(
                            Modifier
                                .background(Surface, RoundedCornerShape(50))
                                .clickable { toggle(id) }
                                .padding(start = 10.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (category != null) Heart(listOf(colorOf(category.color)), size = 10.dp)
                            Text(name, color = Ink, fontSize = 11.sp, maxLines = 1)
                            LineIcon(IconPath.CLOSE, Muted, size = 9.dp, strokeWidth = 2.4f)
                        }
                    }
                }
                Text("모두 해제", Modifier.clickable { pickedRaw = "" }.padding(vertical = 4.dp), color = Muted, fontSize = 11.sp)
            }
        }

        SearchInput(
            query, { query = it },
            // x 로 검색어를 지울 때도 필터 목록이 닫힘
            onClear = {
                query = ""
                pickerOpen = false
            },
            filterOn = pickerOpen || picked.isNotEmpty(),
            onFilter = {
                pickerOpen = !pickerOpen
                if (pickerOpen) focusManager.clearFocus()
            },
            // 입력창을 누르면(포커스를 받으면) 필터 목록이 닫히고 키보드가 올라옴
            modifier = Modifier.focusRequester(focus).onFocusChanged { if (it.isFocused) pickerOpen = false },
        )
        bottomBar()
    }
}

// 빠른 할일 입력(QuickAdd)과 같은 모양의 입력줄. 왼쪽 필터 아이콘, 오른쪽은 지우기(적은 게 없으면 돋보기)
@Composable
private fun SearchInput(query: String, onQuery: (String) -> Unit, onClear: () -> Unit, filterOn: Boolean, onFilter: () -> Unit, modifier: Modifier) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Pad, end = Pad, bottom = 12.dp)
            .height(44.dp)
            .drawBehind { drawRect(Accent, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp).clickable(onClick = onFilter), contentAlignment = Alignment.CenterStart) {
            LineIcon(IconPath.FILTER, if (filterOn) Accent else Muted, size = 18.dp, strokeWidth = if (filterOn) 2.2f else 1.8f)
        }
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.weight(1f).then(modifier),
            singleLine = true,
            textStyle = TextStyle(color = Ink, fontSize = 14.sp),
            cursorBrush = SolidColor(Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { }),
            decorationBox = { field ->
                Box {
                    if (query.isEmpty()) Text("제목·메모·세부할일 검색", color = Muted)
                    field()
                }
            },
        )
        Box(Modifier.size(36.dp).clickable(onClick = onClear), contentAlignment = Alignment.Center) {
            LineIcon(if (query.isEmpty()) IconPath.SEARCH else IconPath.CLOSE, Muted, size = 16.dp)
        }
    }
}
