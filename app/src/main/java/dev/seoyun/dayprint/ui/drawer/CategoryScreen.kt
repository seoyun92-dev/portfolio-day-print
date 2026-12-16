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
import dev.seoyun.dayprint.ui.common.Heart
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

    fun cardOf(task: Task, occurrence: Occurrence?, date: LocalDate?): TaskItem {
        var own = data.subtasks.filter { it.taskId == task.id }
        // 세부할일 체크는 회차마다 따로
        if (occurrence != null) own = own.map { it.copy(done = it.id in occurrence.checkedIds) }
        val plans = rows.filter { !it.deleted && it.kind == BlockKind.PLAN && it.taskId == task.id && it.date == date }.sortedBy { it.startMin }
        var plan = plans.firstOrNull()
        if (plan == null && occurrence != null && date != null && repeatBlockId(task.id, date) !in rowIds) {
            plan = task.repeatStartMin?.let {
                TimeBlock(kind = BlockKind.PLAN, date = date, startMin = it, endMin = task.repeatEndMin, taskId = task.id)
            }
        }
        val cat = data.categories.firstOrNull { it.id == task.categoryId }
        val grp = data.groups.firstOrNull { it.id == (cat?.groupId ?: task.groupId) }
        return TaskItem(
            task, cat, grp, own, plan, occurrence, data.groups.firstOrNull { it.id == grp?.parentId },
            planCount = plans.size.coerceAtLeast(1), planEnd = lastEndOf(plans),
        )
    }

    fun doneDay(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()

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
        val saved = occurrencesByTask[task.id].orEmpty()
        val byDate = saved.associateBy { it.date }
        val tomorrow = today.plusDays(1)
        val from = maxOf(tomorrow, task.repeatFrom ?: tomorrow)
        val byRule = (0L..800L).asSequence().map { from.plusDays(it) }.firstOrNull { day ->
            val found = byDate[day]
            task.matches(day) && (found == null || (found.doneAt == null && !found.skipped && found.movedTo == null))
        }?.let { it to (byDate[it] ?: Occurrence.of(task.id, it)) }
        val moved = saved.filter { it.doneAt == null && !it.skipped && it.movedTo != null && it.movedTo > today }
            .map { it.movedTo!! to it }
        (moved + listOfNotNull(byRule)).minByOrNull { it.first }?.let { cardOf(task, it.second, it.first) to it.first }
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

    fun label(day: LocalDate) =
        if (day.year == today.year) "%02d.%02d".format(day.monthValue, day.dayOfMonth)
        else "%d.%02d.%02d".format(day.year, day.monthValue, day.dayOfMonth)

    // 오늘이 아닌 카드는 오른쪽 위에 날짜를 보여 줌
    fun dateOf(item: TaskItem, done: Long?): String? {
        val task = item.task
        val start = item.dueDate ?: task.startDate
        val end = task.endDate
        return when {
            task.dateType == DateType.RANGE && start != null && end != null -> "${label(start)} – ${label(end)}"
            task.dateType == DateType.DAY && start != null -> label(start)
            done != null -> label(doneDay(done))
            else -> null // 따라오는·모아둔
        }
    }

    // 정렬·구분에 쓰는 날짜. 카드 오른쪽 위 날짜와 같은 기준
    fun keyOf(item: TaskItem, done: Long?): LocalDate? = when (item.task.dateType) {
        DateType.DAY, DateType.RANGE -> item.dueDate ?: item.task.startDate
        else -> done?.let(::doneDay)
    }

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

    // 월 머리글 › 주(일요일 시작) 머리글 › 카드. 접기는 없음
    val listRows = buildList<ListRow> {
        var month: YearMonth? = null
        var week: LocalDate? = null
        timeline.forEachIndexed { index, (card, date, key) ->
            val day = key ?: today
            val m = YearMonth.from(day)
            val w = day.minusDays((day.dayOfWeek.value % 7).toLong())
            if (m != month) {
                month = m
                week = null
                add(ListRow.Header("m:$index", "${m.year}년 ${m.monthValue}월", true, m))
            }
            if (w != week) {
                week = w
                // 달이 걸치는 주는 그 달 안의 날짜만
                val from = maxOf(w, m.atDay(1))
                val to = minOf(w.plusDays(6), m.atEndOfMonth())
                add(ListRow.Header("w:$index", "${label(from).takeLast(5)} – ${label(to).takeLast(5)}", false, m))
            }
            add(ListRow.Card("c:$index:${card.key}", card, date))
        }
    }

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
            Box(Modifier.weight(1f)) {
                // 오늘 탭 날짜 줄(큰 날짜·연월·요일·주간 보기)을 투명하게 깔아 높이를 똑같이 차지함.
                // 제목은 그 위에 얹기만 해서(matchParentSize) 글꼴·줄 높이가 달라도 줄 높이를 늘리지 못함
                Row(Modifier.fillMaxWidth().alpha(0f), verticalAlignment = Alignment.CenterVertically) {
                    HeaderDate(todayState.today, todayState.week, todayState.today, {}, {})
                }
                BoxWithConstraints(Modifier.matchParentSize()) {
                    // 날짜 줄(위의 투명 HeaderDate)이 정한 높이 안에 한글 줄 높이(글꼴 패딩 포함)가 들어가는 최대 크기로 자동 계산.
                    // 100sp 로 실제 재서 sp 당 줄 높이(px)를 구한 뒤 나눔. 최대 44sp = 오늘 탭 큰 날짜
                    val measurer = rememberTextMeasurer()
                    val density = LocalDensity.current
                    val pxPerSp = remember(measurer, density) {
                        measurer.measure("가Ag", TextStyle(fontSize = 100.sp, fontWeight = FontWeight.ExtraBold)).size.height / 100f
                    }
                    val titleSize = (constraints.maxHeight / pxPerSp * 0.97f).coerceIn(18f, 44f).sp
                    Row(
                        Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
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

// 월·주 경계. 월: 가운데 글자 + 양쪽에서 이어지는 가는 선. 주: 연한 회색 알약 칩(채운 배경만, 테두리 없음)을 가운데에
@Composable
private fun PeriodHeader(text: String, month: Boolean) {
    if (month) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f).height(1.dp).background(Line))
            Text(text, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.weight(1f).height(1.dp).background(Line))
        }
    } else {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text,
                Modifier.background(Line.copy(alpha = 0.5f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
                color = Muted, fontSize = 10.5.sp, letterSpacing = 0.4.sp,
            )
        }
    }
}

private sealed class ListRow(val key: String) {
    class Header(key: String, val text: String, val month: Boolean, val yearMonth: YearMonth) : ListRow(key)
    class Card(key: String, val item: TaskItem, val date: String?) : ListRow(key)
}

private enum class StatusFilter(val label: String) {
    ALL("전체"), OPEN("진행중"), DONE("완료"), OVERDUE("기한 지남")
}
