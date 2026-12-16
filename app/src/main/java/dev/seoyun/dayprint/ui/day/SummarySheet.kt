package dev.seoyun.dayprint.ui.day

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.heightIn
import java.time.temporal.ChronoUnit
import dev.seoyun.dayprint.data.repeats
import androidx.compose.runtime.remember
import dev.seoyun.dayprint.ui.common.KeepSheetStill
import dev.seoyun.dayprint.ui.calendar.blocksIn
import dev.seoyun.dayprint.ui.calendar.progressIn
import dev.seoyun.dayprint.ui.calendar.Period
import dev.seoyun.dayprint.ui.today.within
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.calendar.events
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.DayNames
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.LocalDate
import kotlin.math.roundToInt

// 진행률 범례의 하트 색 (완료는 Accent)
private val LightAccent = Color(0xFFB9A8EE)
private val Rest = Color(0xFFDCDFE6)

private enum class Level(val label: String) { GROUP("그룹"), CATEGORY("카테고리"), TASK("할일") }

// 시간 비교 한 줄
private data class TimeRow(val name: String, val colors: List<Color>, val planned: Int, val spent: Int)

// 블록이 가리키는 것: 할일이면 할일, 아니면 '기타' 카테고리
private val TimeBlock.subject: PaintTarget
    get() = if (taskId != null) PaintTarget(taskId, null) else PaintTarget(null, categoryId)

private fun List<TimeBlock>.minutes() = sumOf { it.end - it.startMin }

internal fun CalendarData.categoryOf(block: TimeBlock) =
    allCategories.firstOrNull { it.id == (tasks.firstOrNull { t -> t.id == block.taskId }?.categoryId ?: block.categoryId) }

// 할일 없이 '기타' 그룹의 항목만 칠한 것
private fun CalendarData.isRoutine(block: TimeBlock): Boolean {
    if (block.taskId != null) return false
    val groupId = categoryOf(block)?.groupId
    return allGroups.any { it.id == groupId && it.isRoutine }
}

private fun CalendarData.nameOf(target: PaintTarget) =
    tasks.firstOrNull { it.id == target.taskId }?.title
        ?: allCategories.firstOrNull { it.id == target.categoryId }?.name
        ?: "미지정"

private fun CalendarData.colorOfSubject(target: PaintTarget): Color {
    val task = tasks.firstOrNull { it.id == target.taskId }
    return colorOf(allCategories.firstOrNull { it.id == (task?.categoryId ?: target.categoryId) }?.color)
}

// bySub: 탭으로 좁혔을 때는 그룹 통계를 2차 그룹까지 나눔
private fun CalendarData.rows(level: Level, plan: List<TimeBlock>, done: List<TimeBlock>, bySub: Boolean): List<TimeRow> {
    fun key(block: TimeBlock): String = when (level) {
        Level.TASK -> block.taskId ?: block.categoryId.orEmpty()
        Level.CATEGORY -> categoryOf(block)?.id.orEmpty()
        Level.GROUP -> {
            val group = allGroups.firstOrNull { it.id == categoryOf(block)?.groupId }
            if (bySub) group?.id.orEmpty() else group?.parentId ?: group?.id.orEmpty()
        }
    }
    val planned = plan.groupBy(::key)
    val spent = done.groupBy(::key)
    return (planned.keys + spent.keys).map { id ->
        val blocks = planned[id].orEmpty() + spent[id].orEmpty()
        val colors = blocks.mapNotNull { categoryOf(it)?.color }.distinct().take(4).map { colorOf(it) }
            .ifEmpty { listOf(colorOf(null)) }
        val name = when (level) {
            Level.TASK -> nameOf(blocks.first().subject)
            Level.CATEGORY -> allCategories.firstOrNull { it.id == id }?.name
            Level.GROUP -> allGroups.firstOrNull { it.id == id }?.name
        } ?: "미지정"
        TimeRow(name, colors, planned[id].orEmpty().minutes(), spent[id].orEmpty().minutes())
    }.sortedWith(compareByDescending<TimeRow> { it.spent }.thenByDescending { it.planned })
}

// 하루 요약과 기간 요약은 같은 틀(SummaryBody)을 씀
@Composable
fun SummarySheet(
    data: CalendarData,
    rows: List<TimeBlock>,
    todayState: TodayState,
    date: LocalDate,
    tab: String?, // 고른 그룹 탭. null 이면 전체
    dayItems: List<TaskItem>?, // 연 화면이 보여 주던 그날의 할일 (퍼센트가 어긋나지 않게)
    onEditBuckets: () -> Unit,
    onClose: () -> Unit,
) {
    val today = todayState.today
    fun inTab(block: TimeBlock) =
        tab == null || data.allGroups.firstOrNull { it.id == data.categoryOf(block)?.groupId }.within(tab)
    val plan = blocksOf(rows, data, date, today, BlockKind.PLAN).filter(::inTab)
    val done = blocksOf(rows, data, date, today, BlockKind.DONE).filter(::inTab)
    val tabName = data.groups.firstOrNull { it.id == tab }?.name
    // 오늘은 필터와 상관없이 오늘 카드 전체, 다른 날은 그날의 할일
    val items: List<TaskItem> = (dayItems ?: if (date == today) {
        todayState.all
    } else {
        data.events(date, date, today).distinctBy { it.task.id }.mapNotNull { itemOf(data, todayState, date, it.task.id) }
    }).filter { tab == null || it.group.within(tab) }
    val checked = items.filter { it.done }.map { it.task.id }.toSet()

    SummaryBody(
        title = if (tabName == null) "하루 요약" else "하루 요약 · $tabName",
        dateText = "${fullDate(date)} ${DayNames[date.dayOfWeek.value - 1]}요일",
        data = data,
        progress = items.map { it.done to it.progress },
        plan = plan,
        done = done,
        isChecked = { taskId, _ -> taskId in checked },
        before = blocksOf(rows, data, date.minusDays(1), today, BlockKind.DONE).filter(::inTab),
        compareLabel = "전날과 비교",
        onEditBuckets = onEditBuckets,
        multiDay = false,
        bySub = tab != null,
        onClose = onClose,
    )
}

// 캘린더에 보이는 기간의 요약
@Composable
fun PeriodSheet(
    data: CalendarData,
    rows: List<TimeBlock>,
    today: LocalDate,
    period: Period,
    onEditBuckets: () -> Unit,
    onClose: () -> Unit,
) {
    // 직전 같은 기간. 아직 안 끝난 기간이면 같은 날수까지만 비교. 앞날이면 비교하지 않음
    val before = remember(data, rows, period, today) {
        if (period.from > today) {
            null
        } else {
            val (from, last) = when (period.name) {
                "월" -> period.from.minusMonths(1) to period.from.minusDays(1)
                "년" -> period.from.minusYears(1) to period.from.minusDays(1)
                "3일" -> period.from.minusDays(3) to period.from.minusDays(1)
                else -> period.from.minusDays(7) to period.from.minusDays(1)
            }
            val to = if (today >= period.to) last else minOf(from.plusDays(period.from.until(today, ChronoUnit.DAYS)), last)
            data.blocksIn(rows, Period(period.name, from, to, period.hidden), today, BlockKind.DONE)
        }
    }
    val partial = today < period.to
    val compareLabel = when (period.name) {
        "월" -> if (partial) "지난달 같은 날까지와 비교" else "지난달과 비교"
        "년" -> if (partial) "작년 같은 날까지와 비교" else "작년과 비교"
        "3일" -> if (partial) "이전 3일의 같은 날까지와 비교" else "이전 3일과 비교"
        else -> if (partial) "지난주 같은 날까지와 비교" else "지난주와 비교"
    }
    val progress = remember(data, period, today) { data.progressIn(period, today) }
    val plan = remember(data, rows, period, today) { data.blocksIn(rows, period, today, BlockKind.PLAN) }
    val done = remember(data, rows, period, today) { data.blocksIn(rows, period, today, BlockKind.DONE) }
    // 반복 할일은 회차(날짜)마다, 나머지는 할일이 끝났는지
    val checked = remember(data) {
        val repeated = data.occurrences.filter { it.doneAt != null }.map { it.taskId to (it.movedTo ?: it.date) }.toSet()
        val tasks = data.tasks.associateBy { it.id }
        val isChecked: (String, LocalDate) -> Boolean = { taskId, day ->
            val task = tasks[taskId]
            if (task?.repeats == true) (taskId to day) in repeated else task?.doneAt != null
        }
        isChecked
    }

    SummaryBody(
        title = if (period.hidden.isEmpty()) "${period.name} 요약" else "${period.name} 요약 · 필터 적용",
        dateText = "${fullDate(period.from)} – ${fullDate(period.end(today))}",
        data = data,
        progress = progress,
        plan = plan,
        done = done,
        isChecked = checked,
        before = before,
        compareLabel = compareLabel,
        onEditBuckets = onEditBuckets,
        multiDay = true,
        bySub = false,
        onClose = onClose,
    )
}

private fun fullDate(date: LocalDate) = "%d.%02d.%02d".format(date.year, date.monthValue, date.dayOfMonth)

// 진행률 → 분류 → 시간 → 계획 없이 한 일 → 오래 걸렸는데 → 계획했는데 안 한 일
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SummaryBody(
    title: String,
    dateText: String,
    data: CalendarData,
    progress: List<Pair<Boolean, Float>>,
    plan: List<TimeBlock>,
    done: List<TimeBlock>,
    isChecked: (String, LocalDate) -> Boolean,
    before: List<TimeBlock>?, // 비교할 이전 기간의 실행
    compareLabel: String,
    onEditBuckets: () -> Unit,
    multiDay: Boolean, // 여러 날이면 항목마다 날 수를 붙이고 위의 몇 개만 먼저 보여 줌
    bySub: Boolean,
    onClose: () -> Unit,
) {
    var level by rememberSaveable { mutableStateOf(Level.CATEGORY) }

    // 기타(수면·식사 등)는 '계획 없이 한 일'에서 뺌
    val work = done.filterNot { data.isRoutine(it) }

    // 분류에서 고른 것만 시간 영역에 보여 줌. 전체는 분류한 것만 (아직 분류한 게 없으면 모두)
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = picked?.takeIf { id -> data.buckets.isNotEmpty() && (id.isEmpty() || data.buckets.any { it.id == id }) }
    val classified = data.allCategories.any { category -> data.buckets.any { it.id == category.bucketId } }
    fun inBucket(block: TimeBlock) = when {
        selected != null -> data.bucketIdOf(block) == selected
        classified -> data.bucketIdOf(block).isNotEmpty()
        else -> true
    }
    val selectedName = selected?.let { id -> data.buckets.firstOrNull { it.id == id }?.name ?: "미분류" }
    val planned = plan.map { it.subject to it.date }.toSet()
    val unplanned = work.filter { (it.subject to it.date) !in planned }

    // 그날 계획보다 오래 했는데 체크 안 한 것
    val wanted = plan.filter { it.taskId != null }.groupBy { it.subject to it.date }.mapValues { it.value.minutes() }
    val spent = done.groupBy { it.subject to it.date }
    val over = wanted.flatMap { (key, want) ->
        val own = spent[key].orEmpty()
        val open = !isChecked(key.first.taskId.orEmpty(), key.second)
        if (open && own.minutes() > want) own else emptyList()
    }

    // 계획했는데 안 한 일: 할일만, 체크한 것은 빼고
    val missed = plan.filter {
        val id = it.taskId
        id != null && !isChecked(id, it.date) && (it.subject to it.date) !in spent
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).nestedScroll(KeepSheetStill).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(title, Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(dateText, color = Muted, fontSize = 11.5.sp)
            }

            Progress(progress)
            BucketSection(data, done, before, compareLabel, selected, { picked = it }, onEditBuckets)
            TimeSection(if (selectedName == null) "시간" else "시간 · $selectedName", data, plan.filter(::inBucket), done.filter(::inBucket), level, bySub) { level = it }
            ListSection("계획 없이 한 일", data, unplanned, multiDay)
            ListSection("오래 걸렸는데 체크 안 한 일", data, over, multiDay)
            ListSection("계획했는데 안 한 일", data, missed, multiDay)
        }
    }
}

private const val SHOWN_ROWS = 5
private const val SHOWN_TASKS = 20 // 시간 영역의 할일 탭

// 대상마다 한 줄: 이름, (여러 날이면) 날 수, 합계 시간. 없으면 그리지 않음
@Composable
private fun ListSection(title: String, data: CalendarData, blocks: List<TimeBlock>, multiDay: Boolean) {
    if (blocks.isEmpty()) return
    var all by rememberSaveable(title) { mutableStateOf(false) }
    val groups = blocks.groupBy { it.subject }.toList().sortedByDescending { it.second.minutes() }
    Section {
        Row(Modifier.padding(bottom = TitleGap), verticalAlignment = Alignment.CenterVertically) {
            Title(title, Modifier.weight(1f))
            Text(duration(blocks.minutes()), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
        }
        val shown = if (multiDay && !all) groups.take(SHOWN_ROWS) else groups
        shown.forEach { (target, own) ->
            val days = if (multiDay) "%02d일".format(own.map { it.date }.distinct().size) else ""
            Line4(data.colorOfSubject(target), data.nameOf(target), duration(own.minutes()), days)
        }
        if (multiDay && groups.size > SHOWN_ROWS) MoreButton(all, groups.size - SHOWN_ROWS) { all = !all }
    }
}

@Composable
private fun TimeSection(title: String, data: CalendarData, plan: List<TimeBlock>, done: List<TimeBlock>, level: Level, bySub: Boolean, onLevel: (Level) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    Section {
        Row(Modifier.padding(bottom = TitleGap), verticalAlignment = Alignment.CenterVertically) {
            Title(title, Modifier.weight(1f))
            Level.entries.forEach { each ->
                val selected = each == level
                Text(
                    each.label,
                    Modifier
                        .padding(start = 12.dp)
                        .clickable { onLevel(each) }
                        .drawBehind {
                            if (selected) drawRect(Accent, Offset(0f, size.height - 1.5.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 1.5.dp.toPx()))
                        }
                        .padding(vertical = 3.dp),
                    color = if (selected) Accent else Muted, fontSize = 11.5.sp,
                )
            }
        }
        if (plan.isEmpty() && done.isEmpty()) {
            Text("아직 칠한 시간이 없어요", color = Muted, fontSize = 12.sp)
        } else {
            Row(Modifier.padding(bottom = 4.dp)) {
                // 하루가 넘어 길어지면 두 줄로
                val gap = if (maxOf(plan.minutes(), done.minutes()) >= DAY_MINUTES) "\n" else " · "
                Text("계획 ${duration(plan.minutes())}${gap}실행 ${duration(done.minutes())}", Modifier.weight(1f).alignByBaseline(), color = Muted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                if (level != Level.TASK) Text("위 계획 · 아래 실행", Modifier.alignByBaseline(), color = Muted, fontSize = 10.5.sp)
            }
            val timeRows = data.rows(level, plan, done, bySub)
            val longest = timeRows.maxOf { maxOf(it.planned, it.spent) }.coerceAtLeast(1)
            if (level == Level.TASK) {
                (if (all) timeRows else timeRows.take(SHOWN_TASKS)).forEach { TaskTime(it) }
                if (timeRows.size > SHOWN_TASKS) MoreButton(all, timeRows.size - SHOWN_TASKS) { all = !all }
            } else {
                timeRows.forEach { TimeBars(it, longest) }
            }
        }
    }
}

@Composable
private fun MoreButton(all: Boolean, rest: Int, onClick: () -> Unit) {
    Text(
        if (all) "접기" else "더 보기 ($rest)",
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        color = Accent, fontSize = 12.sp, textAlign = TextAlign.Center,
    )
}

// 진행률 막대: 진한 보라 = 완료, 연보라 = 진행 중 할일이 채운 몫
@Composable
private fun Progress(items: List<Pair<Boolean, Float>>) {
    val finished = items.count { it.first }
    val partial = items.filter { !it.first && it.second > 0f }
    val part = partial.sumOf { it.second.toDouble() }.toFloat()
    val total = items.size
    val percent = if (total == 0) 0 else ((finished + part) * 100f / total).roundToInt()

    Section {
        Title("진행률", Modifier.padding(bottom = TitleGap))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).padding(end = 12.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(lerp(Surface, Accent, 0.16f)),
            ) {
                if (total > 0) {
                    val solid = finished.toFloat() / total
                    val light = part / total
                    if (solid > 0f) Box(Modifier.weight(solid).height(12.dp).background(Accent))
                    if (light > 0f) Box(Modifier.weight(light).height(12.dp).background(LightAccent))
                    if (solid + light < 1f) Box(Modifier.weight(1f - solid - light))
                }
            }
            Text("$percent%", color = Accent, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Count(Accent, "완료", finished)
            Count(LightAccent, "진행 중", partial.size)
            Count(Rest, "남음", total - finished - partial.size)
        }
    }
}

@Composable
private fun Count(color: Color, label: String, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Heart(listOf(color), size = 10.dp)
        // 한글과 숫자는 글자체가 달라 밑선에 맞춰야 나란함
        Text(label, Modifier.alignByBaseline(), color = Muted, fontSize = 12.sp)
        Text("$count", Modifier.alignByBaseline(), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
    }
}

// 상자 없이 얇은 구분선으로만 나눔
@Composable
internal fun Section(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawLine(Line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(top = 10.dp, bottom = 8.dp),
        content = content,
    )
}

@Composable
internal fun Title(text: String, modifier: Modifier = Modifier) {
    // 영역 타이틀이 가장 크고, 하트와 글자는 가운데로 맞춤
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Heart(listOf(Accent), size = 14.dp)
        Text(text, color = Ink, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TimeBars(row: TimeRow, longest: Int) {
    val color = row.colors.first()
    val soft = lerp(Surface, color, 0.3f)
    Row(Modifier.heightIn(min = SummaryRow), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Heart(row.colors, size = 12.dp)
        Text(row.name, Modifier.width(72.dp), color = Ink, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.fillMaxWidth(row.planned.toFloat() / longest).height(5.dp).background(soft, RoundedCornerShape(3.dp)))
            Box(Modifier.fillMaxWidth(row.spent.toFloat() / longest).height(5.dp).background(color, RoundedCornerShape(3.dp)))
        }
        // 하루가 넘는 줄이 있으면 칸을 넓힘 (막대 길이를 맞추려고 모든 줄이 같은 폭)
        Column(Modifier.width(if (longest >= DAY_MINUTES) 82.dp else 56.dp), horizontalAlignment = Alignment.End) {
            Text(duration(row.planned, wrap = true), textAlign = TextAlign.End, color = lerp(Surface, color, 0.55f), fontSize = 9.sp, lineHeight = 10.sp, fontFamily = FontFamily.Monospace, style = Tight)
            Text(
                duration(row.spent, wrap = true),
                textAlign = TextAlign.End,
                color = if (row.spent == 0) color.copy(alpha = 0.45f) else color,
                fontSize = 11.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, style = Tight,
            )
        }
    }
}

// 할일은 막대 없이 제목 한 줄과 실행한 시간만
@Composable
private fun TaskTime(row: TimeRow) {
    val color = row.colors.first()
    Row(Modifier.heightIn(min = SummaryRow), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Heart(row.colors, size = 12.dp)
        Text(row.name, Modifier.weight(1f), color = Ink, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            duration(row.spent),
            color = if (row.spent == 0) color.copy(alpha = 0.45f) else color,
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
internal fun Line4(color: Color, name: String, value: String, days: String) {
    Box(Modifier.heightIn(min = SummaryRow), contentAlignment = Alignment.Center) {
      Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.align(Alignment.CenterVertically)) { Heart(listOf(color), size = 12.dp) }
        Text(name, Modifier.weight(1f).alignByBaseline(), color = Ink, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (days.isNotEmpty()) Text(days, Modifier.alignByBaseline(), color = Muted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
        Text(value, Modifier.alignByBaseline(), color = Ink, fontSize = 12.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
      }
    }
}

private const val DAY_MINUTES = 24 * 60

// 요약 화면의 줄 높이와 타이틀 아래 간격
internal val SummaryRow = 22.dp
internal val TitleGap = 10.dp

// 두 줄 값을 lineHeight 그대로 붙여 쌓음
private val Tight = TextStyle(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

// 하루가 넘으면 년·개월·일까지 (1일=24시간, 1개월=30일, 1년=365일)
// wrap: 좁은 칸에서는 달·년까지 가는 긴 값만 두 줄로 (일까지는 한 줄)
internal fun duration(minutes: Int, wrap: Boolean = false): String {
    val time = span(minutes % DAY_MINUTES)
    val total = minutes / DAY_MINUTES
    if (total == 0) return time
    val years = total / 365
    val months = minOf(total % 365 / 30, 11)
    val days = total % 365 - months * 30
    val date = listOfNotNull(
        "${years}y".takeIf { years > 0 },
        "%02dmo".format(months).takeIf { months > 0 },
        "%02dd".format(days).takeIf { days > 0 || months > 0 },
    ).joinToString(" ")
    return date + (if (wrap && total >= 30) "\n" else " ") + time
}

