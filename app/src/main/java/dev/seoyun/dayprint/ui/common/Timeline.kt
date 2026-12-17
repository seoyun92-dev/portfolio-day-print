package dev.seoyun.dayprint.ui.common

import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.extraIds
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.Occurrence
import dev.seoyun.dayprint.data.Task
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.data.matches
import dev.seoyun.dayprint.data.repeats
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.day.repeatBlockId
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.today.HeaderDate
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.lastEndOf
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

// 카테고리·그룹 모아보기와 검색이 같이 쓰는 부품: 카드 만들기, 날짜 표기·정렬 기준, 월·주 구분(머리글), 제목 자리

fun doneDay(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()

fun dayLabel(day: LocalDate, today: LocalDate): String =
    if (day.year == today.year) "%02d.%02d".format(day.monthValue, day.dayOfMonth)
    else "%d.%02d.%02d".format(day.year, day.monthValue, day.dayOfMonth)

// 오늘이 아닌 카드는 오른쪽 위에 날짜를 보여 줌
fun entryLabel(item: TaskItem, done: Long?, today: LocalDate): String? {
    val task = item.task
    val start = item.dueDate ?: task.startDate
    val end = task.endDate
    return when {
        task.dateType == DateType.RANGE && start != null && end != null -> "${dayLabel(start, today)} – ${dayLabel(end, today)}"
        task.dateType == DateType.DAY && start != null -> dayLabel(start, today)
        done != null -> dayLabel(doneDay(done), today)
        else -> null // 따라오는·모아둔
    }
}

// 정렬·구분에 쓰는 날짜. 카드 오른쪽 위 날짜와 같은 기준
fun entryKey(item: TaskItem, done: Long?): LocalDate? = when (item.task.dateType) {
    DateType.DAY, DateType.RANGE -> item.dueDate ?: item.task.startDate
    else -> done?.let(::doneDay)
}

// 할일(과 회차)로 카드를 만듦. 그날 계획 블록, 회차별 세부할일 체크, 반복 규칙의 시간까지 같은 규칙으로
class CardMaker(private val data: CalendarData, private val rows: List<TimeBlock>) {
    private val rowIds = rows.map { it.id }.toSet()

    fun of(task: Task, occurrence: Occurrence?, date: LocalDate?): TaskItem {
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
            extras = task.extraIds.mapNotNull { id -> data.categories.firstOrNull { it.id == id } }.filter { it.id != task.categoryId },
        )
    }
}

// 반복 할일의 다음 회차 하나 (날짜, 회차). 오늘 이후, 이미 끝냈거나 건너뛴 회차는 빼고 옮겨 둔 회차도 포함
fun nextRepeat(task: Task, saved: List<Occurrence>, today: LocalDate): Pair<LocalDate, Occurrence>? {
    val byDate = saved.associateBy { it.date }
    val tomorrow = today.plusDays(1)
    val from = maxOf(tomorrow, task.repeatFrom ?: tomorrow)
    val byRule = (0L..800L).asSequence().map { from.plusDays(it) }.firstOrNull { day ->
        val found = byDate[day]
        task.matches(day) && (found == null || (found.doneAt == null && !found.skipped && found.movedTo == null))
    }?.let { it to (byDate[it] ?: Occurrence.of(task.id, it)) }
    val moved = saved.filter { it.doneAt == null && !it.skipped && it.movedTo != null && it.movedTo > today }
        .map { it.movedTo!! to it }
    return (moved + listOfNotNull(byRule)).minByOrNull { it.first }
}

sealed class ListRow(val key: String) {
    class Header(key: String, val text: String, val month: Boolean, val yearMonth: YearMonth) : ListRow(key)
    class Card(key: String, val item: TaskItem, val date: String?) : ListRow(key)
}

// 월 머리글 › 주(일요일 시작) 머리글 › 카드. 항목은 (카드, 오른쪽 위 날짜, 구분 기준 날짜) 순서대로. 접기는 없음
fun periodRows(entries: List<Triple<TaskItem, String?, LocalDate?>>, today: LocalDate): List<ListRow> = buildList {
    var month: YearMonth? = null
    var week: LocalDate? = null
    entries.forEachIndexed { index, (card, date, key) ->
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
            add(ListRow.Header("w:$index", "${dayLabel(from, today).takeLast(5)} – ${dayLabel(to, today).takeLast(5)}", false, m))
        }
        add(ListRow.Card("c:$index:${card.key}", card, date))
    }
}

// 월·주 경계. 월: 가운데 글자 + 양쪽에서 이어지는 가는 선. 주: 연한 회색 알약 칩(채운 배경만, 테두리 없음)을 가운데에
@Composable
fun PeriodHeader(text: String, month: Boolean) {
    if (month) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f).height(1.dp).background(Line))
            Text(text, color = Ink, fontSize = FontSizes.Caption, fontWeight = FontWeight.Bold)
            Box(Modifier.weight(1f).height(1.dp).background(Line))
        }
    } else {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text,
                Modifier.background(Line.copy(alpha = 0.5f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
                color = Muted, fontSize = FontSizes.Small, letterSpacing = 0.4.sp,
            )
        }
    }
}

// ScreenHeader 의 날짜 자리에 제목을 넣는 칸. 오늘 탭 날짜 줄을 투명하게 깔아 높이를 똑같이 차지하고,
// 제목은 그 위에 얹기만 해서 줄 높이를 늘리지 못함. 제목 크기는 그 높이에 들어가는 최대(오늘 탭 큰 날짜 44sp 까지)로 자동 계산
@Composable
fun RowScope.TitleSlot(state: TodayState, content: @Composable RowScope.(titleSize: TextUnit) -> Unit) {
    Box(Modifier.weight(1f)) {
        Row(Modifier.fillMaxWidth().alpha(0f), verticalAlignment = Alignment.CenterVertically) {
            HeaderDate(state.today, state.week, state.today, {}, {})
        }
        BoxWithConstraints(Modifier.matchParentSize()) {
            // 100sp 로 실제 재서 sp 당 줄 높이(px)를 구한 뒤 나눔 (한글 줄 높이·글꼴 패딩 포함)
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
                content(titleSize)
            }
        }
    }
}


typealias TimelineEntry = Triple<TaskItem, String?, java.time.LocalDate?>

// 할일들을 (카드, 날짜 글자, 정렬 날짜)로 펼치고 오래된 날짜가 위로 정렬. 날짜 없는 할일은 따로(later).
// 반복 할일은 회차별로: 저장된(끝냈거나 옮긴) 회차 + 오늘 할 회차 + 다음 회차
fun timelineEntries(
    tasks: List<Task>,
    data: CalendarData,
    maker: CardMaker,
    todayAll: List<TaskItem>,
    today: java.time.LocalDate,
): Pair<List<TimelineEntry>, List<TaskItem>> {
    val occurrencesByTask = data.occurrences.groupBy { it.taskId }
    val dated = mutableListOf<TimelineEntry>()
    val later = mutableListOf<TaskItem>()
    tasks.forEach { task ->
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
            todayAll.filter { it.task.id == task.id && it.occurrence != null && !it.done }.forEach { cards += it to null }
            nextRepeat(task, saved, today)?.let { cards += maker.of(task, it.second, it.first) to null }
            cards.distinctBy { it.first.key }.forEach { (card, at) ->
                dated += Triple(card, entryLabel(card, at, today), entryKey(card, at))
            }
        }
    }
    val sorted = dated.sortedWith(compareBy<TimelineEntry>({ it.third ?: today }, { it.first.plan?.startMin ?: -1 }))
    return sorted to later
}
