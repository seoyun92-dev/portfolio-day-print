package dev.seoyun.dayprint.ui.day

import androidx.compose.runtime.remember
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

private fun CalendarData.categoryOf(block: TimeBlock) =
    categories.firstOrNull { it.id == (tasks.firstOrNull { t -> t.id == block.taskId }?.categoryId ?: block.categoryId) }

// 할일 없이 '기타' 그룹의 항목만 칠한 것
private fun CalendarData.isRoutine(block: TimeBlock): Boolean {
    if (block.taskId != null) return false
    val groupId = categoryOf(block)?.groupId
    return groups.any { it.id == groupId && it.isRoutine }
}

private fun CalendarData.nameOf(target: PaintTarget) =
    tasks.firstOrNull { it.id == target.taskId }?.title
        ?: categories.firstOrNull { it.id == target.categoryId }?.name
        ?: "미지정"

private fun CalendarData.colorOfSubject(target: PaintTarget): Color {
    val task = tasks.firstOrNull { it.id == target.taskId }
    return colorOf(categories.firstOrNull { it.id == (task?.categoryId ?: target.categoryId) }?.color)
}

// bySub: 탭으로 좁혔을 때는 그룹 통계를 2차 그룹까지 나눔
private fun CalendarData.rows(level: Level, plan: List<TimeBlock>, done: List<TimeBlock>, bySub: Boolean): List<TimeRow> {
    fun key(block: TimeBlock): String = when (level) {
        Level.TASK -> block.taskId ?: block.categoryId.orEmpty()
        Level.CATEGORY -> categoryOf(block)?.id.orEmpty()
        Level.GROUP -> {
            val group = groups.firstOrNull { it.id == categoryOf(block)?.groupId }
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
            Level.CATEGORY -> categories.firstOrNull { it.id == id }?.name
            Level.GROUP -> groups.firstOrNull { it.id == id }?.name
        } ?: "미지정"
        TimeRow(name, colors, planned[id].orEmpty().minutes(), spent[id].orEmpty().minutes())
    }.sortedWith(compareByDescending<TimeRow> { it.planned }.thenByDescending { it.spent })
}

// 하루 요약: 진행률, 계획·실행 시간, 놓친 것들
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummarySheet(
    data: CalendarData,
    rows: List<TimeBlock>,
    todayState: TodayState,
    date: LocalDate,
    tab: String?, // 고른 그룹 탭. null 이면 전체
    dayItems: List<TaskItem>?, // 연 화면이 보여 주던 그날의 할일 (퍼센트가 어긋나지 않게)
    onClose: () -> Unit,
) {
    var level by rememberSaveable { mutableStateOf(Level.CATEGORY) }
    val today = todayState.today
    fun inTab(block: TimeBlock) =
        tab == null || data.groups.firstOrNull { it.id == data.categoryOf(block)?.groupId }.within(tab)
    val plan = blocksOf(rows, data, date, today, BlockKind.PLAN).filter(::inTab).sortedBy { it.startMin }
    val done = blocksOf(rows, data, date, today, BlockKind.DONE).filter(::inTab).sortedBy { it.startMin }
    val tabName = data.groups.firstOrNull { it.id == tab }?.name
    // 오늘은 필터와 상관없이 오늘 카드 전체, 다른 날은 그날의 할일
    val items: List<TaskItem> = (dayItems ?: if (date == today) {
        todayState.all
    } else {
        data.events(date, date, today).distinctBy { it.task.id }.mapNotNull { itemOf(data, todayState, date, it.task.id) }
    }).filter { tab == null || it.group.within(tab) }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(if (tabName == null) "하루 요약" else "하루 요약 · $tabName", Modifier.weight(1f), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("${date.monthValue}.${date.dayOfMonth} ${DayNames[date.dayOfWeek.value - 1]}요일", color = Muted, fontSize = 11.5.sp)
            }

            Progress(items.map { it.done to it.progress })

            TimeSection(data, plan, done, level, bySub = tab != null) { level = it }

            // 계획 없이 한 일: 실행에만 칠한 것 (수면·식사 같은 '기타'는 맨 아래에 따로)
            val (routine, work) = done.partition { data.isRoutine(it) }
            val planned = plan.map { it.subject }.toSet()
            DoneSection("계획 없이 한 일", data, work.filter { it.subject !in planned })

            // 오래 걸렸는데 체크 안 한 일
            val over = items.filter { !it.done }.mapNotNull { item ->
                val want = plan.filter { it.taskId == item.task.id }.minutes()
                val spent = done.filter { it.taskId == item.task.id }.minutes()
                if (want > 0 && spent > want) item to (spent * 100f / want).roundToInt() else null
            }
            if (over.isNotEmpty()) {
                Section {
                    Title("오래 걸렸는데 체크 안 한 일")
                    over.forEach { (item, percent) ->
                        val sub = if (item.subtasks.isEmpty()) "" else "세부 ${item.subtasks.count { it.done }}/${item.subtasks.size}"
                        Line4(colorOf(item.category?.color), item.task.title, "$percent%", sub, Accent)
                    }
                }
            }

            // 계획했는데 안 한 일: 할일만, 체크한 것은 빼고
            val checked = items.filter { it.done }.map { it.task.id }.toSet()
            val worked = done.map { it.subject }.toSet()
            val missed = plan.filter { it.taskId != null && it.taskId !in checked && it.subject !in worked }.groupBy { it.subject }
            if (missed.isNotEmpty()) {
                Section {
                    Title("계획했는데 안 한 일")
                    missed.forEach { (target, blocks) -> Line4(data.colorOfSubject(target), data.nameOf(target), ranges(blocks)) }
                }
            }

            DoneSection("기타", data, routine)
        }
    }
}

@Composable
private fun TimeSection(data: CalendarData, plan: List<TimeBlock>, done: List<TimeBlock>, level: Level, bySub: Boolean, onLevel: (Level) -> Unit) {
    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title("시간", Modifier.weight(1f))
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
            Row {
                // 하루가 넘어 길어지면 두 줄로
                val gap = if (maxOf(plan.minutes(), done.minutes()) >= DAY_MINUTES) "\n" else " · "
                Text("계획 ${duration(plan.minutes())}${gap}실행 ${duration(done.minutes())}", Modifier.weight(1f).alignByBaseline(), color = Muted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                Text("위 계획 · 아래 실행", Modifier.alignByBaseline(), color = Muted, fontSize = 10.5.sp)
            }
            val timeRows = data.rows(level, plan, done, bySub)
            val longest = timeRows.maxOf { maxOf(it.planned, it.spent) }.coerceAtLeast(1)
            timeRows.forEach { TimeBars(it, longest) }
        }
    }
}

// 기간 요약: 캘린더에 보이는 기간의 진행률과 시간. 날짜별 목록은 뺌
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodSheet(data: CalendarData, rows: List<TimeBlock>, today: LocalDate, period: Period, onClose: () -> Unit) {
    var level by rememberSaveable { mutableStateOf(Level.CATEGORY) }
    val items = remember(data, period, today) { data.progressIn(period, today) }
    val plan = remember(data, rows, period, today) { data.blocksIn(rows, period, today, BlockKind.PLAN) }
    val done = remember(data, rows, period, today) { data.blocksIn(rows, period, today, BlockKind.DONE) }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            val end = period.end(today)
            fun short(day: LocalDate) = "%02d.%02d".format(day.monthValue, day.dayOfMonth)
            Row(verticalAlignment = Alignment.Bottom) {
                val filtered = if (period.hidden.isEmpty()) "" else " · 필터 적용"
                Text("${period.name} 요약$filtered", Modifier.weight(1f), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("${period.from.year}.${short(period.from)} – ${short(end)}", color = Muted, fontSize = 11.5.sp)
            }

            Progress(items)
            TimeSection(data, plan, done, level, bySub = false) { level = it }
            DoneSection("기타", data, done.filter { data.isRoutine(it) }, totalsOnly = true)
        }
    }
}

// 실행한 것들을 대상별로 묶어 시간대와 합계를 보여 줌. 없으면 그리지 않음
@Composable
// totalsOnly: 여러 날을 볼 때는 시간대를 늘어놓지 않고 항목마다 합계와 날 수만
private fun DoneSection(title: String, data: CalendarData, blocks: List<TimeBlock>, totalsOnly: Boolean = false) {
    if (blocks.isEmpty()) return
    Section {
        Row {
            Title(title, Modifier.weight(1f).alignByBaseline())
            Text(short(blocks.minutes()), Modifier.alignByBaseline(), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
        }
        val groups = blocks.groupBy { it.subject }.toList().sortedByDescending { it.second.minutes() }
        groups.forEach { (target, own) ->
            if (totalsOnly) {
                val days = own.map { it.date }.distinct().size
                Line4(data.colorOfSubject(target), data.nameOf(target), short(own.minutes()), "${days}일")
            } else {
                Line4(data.colorOfSubject(target), data.nameOf(target), ranges(own))
            }
        }
    }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$percent%", color = Accent, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
            Row(
                Modifier.weight(1f).padding(start = 12.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(lerp(Surface, Accent, 0.16f)),
            ) {
                if (total > 0) {
                    val solid = finished.toFloat() / total
                    val light = part / total
                    if (solid > 0f) Box(Modifier.weight(solid).height(6.dp).background(Accent))
                    if (light > 0f) Box(Modifier.weight(light).height(6.dp).background(LightAccent))
                    if (solid + light < 1f) Box(Modifier.weight(1f - solid - light))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Count(Accent, "완료", finished)
            Count(LightAccent, "진행 중", partial.size)
            Count(Rest, "남음", total - finished - partial.size)
            Text("할일 ${total}개", Modifier.weight(1f), color = Muted, fontSize = 11.sp, textAlign = TextAlign.End)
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
private fun Section(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawLine(Line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        content = content,
    )
}

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = Muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun TimeBars(row: TimeRow, longest: Int) {
    val color = row.colors.first()
    val soft = lerp(Surface, color, 0.3f)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Heart(row.colors, size = 12.dp)
        Text(row.name, Modifier.width(72.dp), color = Ink, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.fillMaxWidth(row.planned.toFloat() / longest).height(5.dp).background(soft, RoundedCornerShape(3.dp)))
            Box(Modifier.fillMaxWidth(row.spent.toFloat() / longest).height(5.dp).background(color, RoundedCornerShape(3.dp)))
        }
        // 하루가 넘는 줄이 있으면 칸을 넓힘 (막대 길이를 맞추려고 모든 줄이 같은 폭)
        Column(Modifier.width(if (longest >= DAY_MINUTES) 76.dp else 56.dp), horizontalAlignment = Alignment.End) {
            Text(duration(row.planned, wrap = true), textAlign = TextAlign.End, color = lerp(Surface, color, 0.55f), fontSize = 9.5.sp, lineHeight = 12.sp, fontFamily = FontFamily.Monospace)
            Text(
                duration(row.spent, wrap = true),
                textAlign = TextAlign.End,
                color = if (row.spent == 0) color.copy(alpha = 0.45f) else color,
                fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun Line4(color: Color, name: String, value: String, sub: String = "", valueColor: Color = Ink) {
    // 시간이 여러 줄이면 하트와 이름은 첫 줄에 맞춤
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.padding(top = 3.dp)) { Heart(listOf(color), size = 12.dp) }
        // 이름 쪽이 남는 폭을 다 가져가야 오른쪽 값이 줄마다 같은 자리에 옴
        Row(Modifier.weight(1f).alignByBaseline(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(name, Modifier.weight(1f, fill = false).alignByBaseline(), color = Ink, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, Modifier.alignByBaseline(), color = Muted, fontSize = 10.5.sp)
        }
        Text(value, Modifier.alignByBaseline(), color = valueColor, fontSize = 12.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
    }
}

private const val DAY_MINUTES = 24 * 60

// 하루가 넘으면 년·개월·일까지 (1일=24시간, 1개월=30일, 1년=365일)
// wrap: 좁은 칸에서는 날짜 부분과 시간 부분을 두 줄로
private fun duration(minutes: Int, wrap: Boolean = false): String {
    val time = "%02dh %02dm".format(minutes % DAY_MINUTES / 60, minutes % 60)
    val total = minutes / DAY_MINUTES
    if (total == 0) return time
    val years = total / 365
    val months = minOf(total % 365 / 30, 11)
    val days = total % 365 - months * 30
    val date = listOfNotNull(
        "${years}년".takeIf { years > 0 },
        "${months}개월".takeIf { months > 0 },
        "${days}일".takeIf { days > 0 },
    ).joinToString(" ")
    return date + (if (wrap) "\n" else " ") + time
}

private fun short(minutes: Int) = if (minutes < 60) "${minutes}m" else duration(minutes)

private fun clock(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

private fun ranges(blocks: List<TimeBlock>) = blocks.joinToString("\n") { "${clock(it.startMin)} – ${clock(it.end)}" }
