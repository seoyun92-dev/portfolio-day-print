package dev.seoyun.dayprint.ui.calendar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import dev.seoyun.dayprint.ui.today.Header
import androidx.compose.runtime.remember
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.ui.day.BlockSheet
import dev.seoyun.dayprint.ui.day.PaintTarget
import dev.seoyun.dayprint.ui.day.blocksOf
import dev.seoyun.dayprint.ui.day.end
import dev.seoyun.dayprint.ui.day.isFor
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.TodayState
import dev.seoyun.dayprint.ui.today.colorOf
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.delay

// 보고 있는 기간. 누르면 달력에서 바로 이동, 오른쪽은 지금으로 돌아가기
@Composable
fun PeriodRow(label: String?, reset: String?, onLabel: () -> Unit, onReset: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        // 이름이 없어도 빈 글자를 두어 줄 높이와 버튼 위치를 같게
        Text(
            if (label == null) "" else "$label ▾",
            Modifier.clickable(enabled = label != null, onClick = onLabel).padding(vertical = 4.dp),
            fontSize = 14.sp, fontWeight = FontWeight.Bold,
        )
        Box(Modifier.weight(1f))
        if (reset != null) {
            Text(
                reset,
                Modifier.clickable(onClick = onReset).padding(4.dp),
                color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

// 지금 시각 (0시부터 몇 분)
@Composable
fun nowMinute(): Int {
    fun read() = LocalTime.now().let { it.hour * 60 + it.minute }
    val minute by produceState(read()) {
        while (true) {
            delay(20_000)
            value = read()
        }
    }
    return minute
}

// 주·3일 보기에 그릴 블록 하나
data class Painted(val block: TimeBlock, val name: String, val color: androidx.compose.ui.graphics.Color)

// 그날 그 쪽 블록들. 필터로 숨긴 카테고리는 뺌
fun CalendarData.painted(rows: List<TimeBlock>, date: LocalDate, today: LocalDate, kind: BlockKind, hidden: Set<String>): List<Painted> =
    blocksOf(rows, this, date, today, kind).mapNotNull { block ->
        val task = tasks.firstOrNull { it.id == block.taskId }
        val categoryId = task?.categoryId ?: block.categoryId
        if (filterId(categoryId) in hidden) return@mapNotNull null
        val category = allCategories.firstOrNull { it.id == categoryId }
        Painted(block, task?.title ?: category?.name ?: "미지정", colorOf(category?.color))
    }

// 지난 날은 실행만, 오늘은 계획 | 실행, 앞날은 계획만
fun kindsOf(date: LocalDate, today: LocalDate): List<BlockKind> = when {
    date < today -> listOf(BlockKind.DONE)
    date > today -> listOf(BlockKind.PLAN)
    else -> listOf(BlockKind.PLAN, BlockKind.DONE)
}

val BlockKind.label: String get() = if (this == BlockKind.PLAN) "계획" else "실행"

// 타임테이블 블록은 연한 배경 + 진한 글자. 계획은 실행보다 더 연하게
fun BlockKind.fill(color: Color): Color = lerp(Surface, color, if (this == BlockKind.PLAN) 0.08f else 0.3f)

fun BlockKind.ink(color: Color): Color = lerp(Ink, color, if (this == BlockKind.PLAN) 0.75f else 0.55f)

// 누른 시각의 블록. 짧은 블록은 누르기 어려워서 10분까지는 가까운 것으로
fun List<Painted>.at(minute: Int): Painted? {
    fun gap(it: Painted) = when {
        minute < it.block.startMin -> it.block.startMin - minute
        minute >= it.block.end -> minute - it.block.end + 1
        else -> 0
    }
    return minByOrNull(::gap)?.takeIf { gap(it) <= 10 }
}

// 주·3일에서 누른 블록
data class Opened(val date: LocalDate, val target: PaintTarget)

// 일 보기와 같은 블록 시트. 필터와 상관없이 그날 계획·실행을 모두 보여 줌
@Composable
fun OpenedSheet(
    opened: Opened,
    data: CalendarData,
    rows: List<TimeBlock>,
    todayState: TodayState,
    onToggle: (TaskItem) -> Unit,
    onToggleSubtask: (TaskItem, Subtask) -> Unit,
    onClose: () -> Unit,
) {
    fun of(kind: BlockKind) = blocksOf(rows, data, opened.date, todayState.today, kind)
        .filter { it.isFor(opened.target) }
        .sortedBy { it.startMin }
    BlockSheet(
        data, todayState, opened.date, opened.target, of(BlockKind.PLAN), of(BlockKind.DONE),
        onToggle, onToggleSubtask, onClose,
    )
}

// 머리말은 보고 있는 날 기준. 요일·큰 날짜를 눌러도 지금 보기에 머묾
@Composable
fun CalendarHeader(
    header: TodayState,
    data: CalendarData,
    day: LocalDate,
    onPick: (LocalDate) -> Unit,
    tabs: @Composable () -> Unit = {}, // 머리글 아래 보기 전환 탭
    action: @Composable () -> Unit,
) {
    val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val week = remember(data, monday) {
        (0L..6L).map { monday.plusDays(it) to data.doneColors(monday.plusDays(it), emptySet()) }
    }
    Header(header.copy(today = day, week = week), realToday = header.today, onDay = onPick, action = action, tabs = tabs)
}

// 날짜 표시 규칙: 고른 날은 채운 동그라미, 고른 날이 아닌 오늘은 테두리만
@Composable
fun DayMark(number: Int, isSelected: Boolean, isToday: Boolean, color: Color) {
    Box(
        Modifier.size(17.dp)
            .background(if (isSelected) Accent else Color.Transparent, CircleShape)
            .border(1.5.dp, if (isToday && !isSelected) Accent else Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number.toString(),
            color = if (isSelected) Color.White else if (isToday) Accent else color,
            fontSize = 10.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold,
        )
    }
}
