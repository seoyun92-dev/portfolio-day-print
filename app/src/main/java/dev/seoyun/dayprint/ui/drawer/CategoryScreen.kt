package dev.seoyun.dayprint.ui.drawer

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import dev.seoyun.dayprint.ui.common.IconAction
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LocalOpenMenu
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.day.duration
import dev.seoyun.dayprint.ui.day.repeatBlockId
import dev.seoyun.dayprint.ui.today.QuickAdd
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.today.SectionTitle
import dev.seoyun.dayprint.ui.today.TaskCard
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.Instant
import java.time.LocalDate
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
    var showDone by rememberSaveable(category?.id ?: pickedGroup?.id) { mutableStateOf(false) }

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
        var plan = rows.filter { !it.deleted && it.kind == BlockKind.PLAN && it.taskId == task.id && it.date == date }
            .minByOrNull { it.startMin }
        if (plan == null && occurrence != null && date != null && repeatBlockId(task.id, date) !in rowIds) {
            plan = task.repeatStartMin?.let {
                TimeBlock(kind = BlockKind.PLAN, date = date, startMin = it, endMin = task.repeatEndMin, taskId = task.id)
            }
        }
        val cat = data.categories.firstOrNull { it.id == task.categoryId }
        val grp = data.groups.firstOrNull { it.id == (cat?.groupId ?: task.groupId) }
        return TaskItem(task, cat, grp, own, plan, occurrence, data.groups.firstOrNull { it.id == grp?.parentId })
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

    fun LazyListScope.cards(prefix: String, list: List<Pair<TaskItem, String?>>) =
        items(list, key = { "$prefix:${it.first.key}" }) { (item, date) ->
            TaskCard(
                item, today,
                { onToggle(item) }, { onToggleSubtask(item, it) }, { onEdit(item) },
                dateLabel = date,
            )
        }

    fun LazyListScope.section(prefix: String, title: String, list: List<Pair<TaskItem, String?>>) {
        if (list.isEmpty()) return
        item { SectionTitle(title, list.size) }
        cards(prefix, list)
    }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            // 뒤로가기 대신 서랍 버튼. 바로 다른 항목을 고를 수 있게 (시스템 뒤로가기는 MainActivity 에서 처리)
            IconAction(IconPath.MENU, Ink, "서랍", size = 22.dp, touch = 40.dp, onClick = LocalOpenMenu.current)
            val bold = SpanStyle(color = Ink, fontWeight = FontWeight.Bold)
            Text(
                buildAnnotatedString {
                    append("남은 할일 ")
                    withStyle(bold) { append("$openCount") }
                    append(" · 이번 달 실행 ")
                    withStyle(bold) { append(duration(minutes)) }
                },
                Modifier.weight(1f).padding(start = 8.dp),
                color = Muted, fontSize = 11.5.sp, textAlign = TextAlign.End,
            )
        }
        Row(
            Modifier.padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val colors = if (category != null) listOf(category.color) else data.categories.filter { it.id in categoryIds }.map { it.color }.distinct().take(4)
            Heart(colors.map(::colorOf).ifEmpty { listOf(colorOf(null)) }, size = 24.dp)
            // 이름 옆에 소속 경로. 글자 아랫선을 맞춤
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(category?.name ?: pickedGroup?.name.orEmpty(), Modifier.alignByBaseline(), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                val path = if (pickedGroup != null) headTop?.name.orEmpty() else listOfNotNull(headTop?.name, headGroup?.name).joinToString(" › ")
                if (path.isNotEmpty()) {
                    Text(path, Modifier.alignByBaseline(), color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            section("past", "지난", past.map { it to dateOf(it, null) })
            section("now", "오늘", now.map { it to null })
            section("next", "앞으로", upcoming.map { it to dateOf(it, null) })
            section("later", "언젠가", later.map { it to null })
            if (finished.isNotEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clickable { showDone = !showDone },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SectionTitle("완료", finished.size)
                        LineIcon(if (showDone) IconPath.DOWN else IconPath.RIGHT, Muted, size = 12.dp, modifier = Modifier.offset(x = (-4).dp))
                    }
                }
                if (showDone) cards("done", finished.map { it.first to dateOf(it.first, it.second) })
            }
            if (openCount == 0 && finished.isEmpty()) {
                item { Text(if (pickedGroup != null) "이 그룹의 할일이 없어요" else "이 카테고리의 할일이 없어요", color = Muted, fontSize = 12.sp) }
            }
        }
        QuickAdd("오늘 할일 적기", onAdd, onAddDetail)
        bottomBar()
    }
}
