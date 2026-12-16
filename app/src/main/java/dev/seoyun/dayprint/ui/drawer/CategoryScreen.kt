package dev.seoyun.dayprint.ui.drawer

import dev.seoyun.dayprint.ui.common.ScreenFrame
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.Category
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.Group
import dev.seoyun.dayprint.data.Occurrence
import dev.seoyun.dayprint.data.Task
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.matches
import dev.seoyun.dayprint.data.repeats
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.common.BulkVisible
import dev.seoyun.dayprint.ui.common.CardMaker
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.ListRow
import dev.seoyun.dayprint.ui.common.PeriodHeader
import dev.seoyun.dayprint.ui.common.TitleSlot
import dev.seoyun.dayprint.ui.common.doneDay
import dev.seoyun.dayprint.ui.common.entryKey
import dev.seoyun.dayprint.ui.common.entryLabel
import dev.seoyun.dayprint.ui.common.nextRepeat
import dev.seoyun.dayprint.ui.common.periodRows
import dev.seoyun.dayprint.ui.day.duration
import dev.seoyun.dayprint.ui.day.repeatBlockId
import dev.seoyun.dayprint.ui.today.QuickAdd
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.today.SectionTitle
import dev.seoyun.dayprint.ui.today.ScreenHeader
import dev.seoyun.dayprint.ui.today.TabArea
import dev.seoyun.dayprint.ui.today.TabBar
import dev.seoyun.dayprint.ui.today.HeaderDate
import dev.seoyun.dayprint.ui.today.ListStart
import dev.seoyun.dayprint.ui.today.lastEndOf
import dev.seoyun.dayprint.ui.today.Pad
import dev.seoyun.dayprint.ui.today.TaskCard
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

// ⑩-3 카테고리 모아보기: 날짜와 상관없이 그 카테고리 할일 전부
// pickedGroup 이 있으면 그룹 모아보기: 그 그룹(하위 그룹 포함)의 카테고리 할일과 그룹만 고른 할일 전부
@Composable
fun CategoryScreen(
    category: Category?,
    pickedGroup: Group?,
    data: CalendarData,
    rows: List<TimeBlock>,
    todayState: TodayState, // 진짜 오늘
    onToggle: (TaskItem) -> Unit,
    onToggleSubtask: (TaskItem, dev.seoyun.dayprint.data.Subtask) -> Unit,
    onEdit: (TaskItem) -> Unit,
    onAdd: (String) -> Unit, // 오늘 날짜, 이 카테고리로
    onAddDetail: (String) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val today = todayState.today

    // 머리글에 보일 소속. 그룹 모아보기면 그 그룹의 윗그룹만
    val headGroup = pickedGroup ?: data.groups.firstOrNull { it.id == category?.groupId }
    val headTop = data.groups.firstOrNull { it.id == headGroup?.parentId }
    val groupIds = pickedGroup?.let { g -> setOf(g.id) + data.groups.filter { it.parentId == g.id }.map { it.id } }.orEmpty()
    val categoryIds = if (pickedGroup != null) data.categories.filter { it.groupId in groupIds }.map { it.id }.toSet() else setOfNotNull(category?.id)
    fun Task.inside() =
        if (pickedGroup != null) categoryId in categoryIds || (categoryId == null && groupId in groupIds) else categoryId == category?.id
    val tasks = data.tasks.filter { it.inside() }
    val (repeating, single) = tasks.partition { it.repeats }
    val occurrencesByTask = data.occurrences.groupBy { it.taskId }
    val rowIds = rows.map { it.id }.toSet()

    val maker = remember(data, rows) { CardMaker(data, rows) }
    fun cardOf(task: Task, occurrence: Occurrence?, date: LocalDate?): TaskItem = maker.of(task, occurrence, date)

    val open = single.filter { it.doneAt == null }
    val (dated, someday) = open.partition { it.dateType == DateType.DAY || it.dateType == DateType.RANGE }
    fun Task.first() = startDate ?: today
    fun Task.last() = if (dateType == DateType.RANGE) endDate ?: first() else first()

    // 날짜가 지났는데 안 끝낸 것
    val past = dated.filter { it.last() < today }.sortedByDescending { it.last() }.map { cardOf(it, null, it.startDate) }
    // 반복 할일의 밀렸거나 오늘인 회차는 오늘 화면과 같게
    val dueRepeats = todayState.all.filter { it.task.inside() && it.occurrence != null && !it.done }
    val now = (dated.filter { it.first() <= today && it.last() >= today }.map { cardOf(it, null, today) } + dueRepeats)
        .sortedBy { it.plan?.startMin ?: -1 }

    // 오늘 나온 게 없는 반복 할일은 다음 회차 하나만
    val nextRepeats = repeating.filter { task -> dueRepeats.none { it.task.id == task.id } }.mapNotNull { task ->
        nextRepeat(task, occurrencesByTask[task.id].orEmpty(), today)?.let { cardOf(task, it.second, it.first) to it.first }
    }
    val upcoming = (dated.filter { it.first() > today }.map { cardOf(it, null, it.startDate) to it.first() } + nextRepeats)
        .sortedBy { it.second }.map { it.first }

    val later = someday.map { cardOf(it, null, null) }

    val finished = (
        single.mapNotNull { task -> task.doneAt?.let { at -> cardOf(task, null, task.startDate) to at } } +
            repeating.flatMap { task ->
                occurrencesByTask[task.id].orEmpty().filter { !it.skipped }.mapNotNull { occurrence ->
                    occurrence.doneAt?.let { at -> cardOf(task, occurrence, occurrence.movedTo ?: occurrence.date) to at }
                }
            }
        ).sortedByDescending { it.second }

    val openCount = (past + now + upcoming + later).map { it.task.id }.distinct().size

    // 이번 달에 실행으로 칠한 시간
    val taskById = data.tasks.associateBy { it.id }
    val minutes = rows.filter {
        val owner = taskById[it.taskId]
        !it.deleted && it.kind == BlockKind.DONE && it.date.year == today.year && it.date.month == today.month &&
            if (owner != null && (owner.categoryId != null || owner.groupId != null)) owner.inside() else it.categoryId in categoryIds
    }.sumOf { (it.endMin ?: it.startMin) - it.startMin }

    fun dateOf(item: TaskItem, done: Long?): String? = entryLabel(item, done, today)

    // 정렬·구분에 쓰는 날짜. 카드 오른쪽 위 날짜와 같은 기준
    fun keyOf(item: TaskItem, done: Long?): LocalDate? = entryKey(item, done)

    // 상태 필터. 이 화면 안에서만 기억
    var filter by remember(category?.id ?: pickedGroup?.id) { mutableStateOf(StatusFilter.ALL) }
    val overdueKeys = past.map { it.key }.toSet()
    // 날짜 없는 할일은 아직 안 끝난 것이라 진행중·전체에서만
    val shownLater = if (filter == StatusFilter.ALL || filter == StatusFilter.OPEN) later else emptyList()

    // 지난·오늘·앞으로·완료를 나누지 않고 한 줄로. 오래된 날짜가 위, 완료는 카드 체크로만 구분
    val timeline = (
        past.map { Triple(it, dateOf(it, null), keyOf(it, null)) } +
            now.map { Triple(it, null, today) } + // 오늘 걸친 기간 할일은 오늘 자리에
            upcoming.map { Triple(it, dateOf(it, null), keyOf(it, null)) } +
            finished.map { (item, at) -> Triple(item, dateOf(item, at), keyOf(item, at)) }
        ).sortedWith(compareBy<Triple<TaskItem, String?, LocalDate?>>({ it.third ?: today }, { it.first.plan?.startMin ?: -1 }))
        .filter { (card, _, _) ->
            when (filter) {
                StatusFilter.ALL -> true
                StatusFilter.OPEN -> !card.done
                StatusFilter.DONE -> card.done
                StatusFilter.OVERDUE -> card.key in overdueKeys
            }
        }

    // 월 머리글 › 주(일요일 시작) 머리글 › 카드. 검색과 같은 구분 로직
    val listRows = periodRows(timeline, today)

    BulkVisible(listRows.filterIsInstance<ListRow.Card>().map { it.item } + shownLater) // 일괄 편집의 '전체 선택'

    // 열면 이번 달 머리글부터 보이게. 이번 달 이후가 없으면 맨 끝
    val listState = rememberLazyListState()
    LaunchedEffect(category?.id ?: pickedGroup?.id, filter) {
        val start = listRows.indexOfFirst { it is ListRow.Header && it.month && it.yearMonth >= YearMonth.from(today) }
        listState.scrollToItem(if (start >= 0) start else maxOf(0, listRows.lastIndex))
    }

    ScreenFrame {
        // 머리글은 오늘 탭과 같은 틀(HeaderFrame)을 씀: ☰ 줄, 날짜 자리 줄, D-day 줄의 높이·위치가 구조적으로 같음.
        // 갈아끼우는 것: 날짜 자리 → 제목, 주간 보기 → 없음(같은 높이만 차지), ☰ 줄 오른쪽 → 요약
        val bold = SpanStyle(color = Ink, fontWeight = FontWeight.Bold)
        ScreenHeader(
            todayState,
            action = {
                Text(
                    buildAnnotatedString {
                        append("남은 할일 ")
                        withStyle(bold) { append("$openCount") }
                        append(" · 이번 달 실행 ")
                        withStyle(bold) { append(duration(minutes)) }
                    },
                    color = Muted, fontSize = 11.5.sp,
                )
            },
            // 상태 필터도 오늘 탭 필터 탭과 같은 부품(TabBar)
            tabs = {
                TabArea {
                    TabBar(
                        items = StatusFilter.values().map { it to it.label },
                        selected = { it == filter },
                        onSelect = { filter = it },
                    )
                }
            },
        ) {
            TitleSlot(todayState) { titleSize ->
                val density = LocalDensity.current
                val colors = if (category != null) listOf(category.color) else data.categories.filter { it.id in categoryIds }.map { it.color }.distinct().take(4)
                Heart(colors.map(::colorOf).ifEmpty { listOf(colorOf(null)) }, size = with(density) { (titleSize * 0.78f).toDp() })
                // 이름과 소속 경로는 같은 글자 기준선(베이스라인)에 맞춤
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        category?.name ?: pickedGroup?.name.orEmpty(),
                        Modifier.weight(1f, fill = false).alignByBaseline(),
                        color = Ink, fontSize = titleSize, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val path = if (pickedGroup != null) headTop?.name.orEmpty() else listOfNotNull(headTop?.name, headGroup?.name).joinToString(" › ")
                    if (path.isNotEmpty()) {
                        Text(path, Modifier.widthIn(max = 96.dp).alignByBaseline(), color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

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
                        { onToggle(row.item) }, { onToggleSubtask(row.item, it) }, { onEdit(row.item) },
                        dateLabel = row.date,
                    )
                }
            }
            // 날짜 없는 할일은 월 구분 없이 맨 끝
            if (shownLater.isNotEmpty()) {
                item { SectionTitle("언젠가", shownLater.size) }
                items(shownLater, key = { "later:${it.key}" }) { item ->
                    TaskCard(item, today, { onToggle(item) }, { onToggleSubtask(item, it) }, { onEdit(item) }, dateLabel = null)
                }
            }
            if (listRows.isEmpty() && shownLater.isEmpty()) {
                val none = if (pickedGroup != null) "이 그룹의 할일이 없어요" else "이 카테고리의 할일이 없어요"
                item { Text(if (filter == StatusFilter.ALL) none else "'${filter.label}' 할일이 없어요", color = Muted, fontSize = 12.sp) }
            }
        }
        QuickAdd("오늘 할일 적기", onAdd, onAddDetail)
        bottomBar()
    }
}

private enum class StatusFilter(val label: String) {
    ALL("전체"), OPEN("진행중"), DONE("완료"), OVERDUE("기한 지남")
}
