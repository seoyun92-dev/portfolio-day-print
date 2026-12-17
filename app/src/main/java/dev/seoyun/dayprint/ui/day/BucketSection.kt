package dev.seoyun.dayprint.ui.day

import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.theme.FontSizes
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Sat
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.StatBucket
import dev.seoyun.dayprint.data.StatGoal
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.today.colorOf
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val Better = Sat // 원하던 방향
private val Worse = Bad // 반대 방향
private val Unsorted = Color(0xFFD5D8E0) // 미분류 조각

private const val ON_RING = 8 // 이 퍼센트부터 도넛 위에 적고, 작으면 이름 옆에 적음

// 블록이 속한 분류의 id. 미분류는 ""
internal fun CalendarData.bucketIdOf(block: TimeBlock): String = bucketOf(block)?.id.orEmpty()

private fun CalendarData.bucketOf(block: TimeBlock): StatBucket? {
    val id = categoryOf(block)?.bucketId ?: return null
    return buckets.firstOrNull { it.id == id }
}

private fun List<TimeBlock>.total() = sumOf { it.end - it.startMin }

// 반올림해도 합이 100이 되도록 나머지가 큰 것부터 1씩 올림
private fun percents(values: List<Int>): List<Int> {
    val sum = values.sum()
    if (sum == 0) return values.map { 0 }
    val result = values.map { it * 100 / sum }.toMutableList()
    values.indices.sortedByDescending { values[it] * 100 % sum }.take(100 - result.sum()).forEach { result[it]++ }
    return result
}

private data class Slice(val id: String, val name: String, val color: Color, val minutes: Int, val percent: Int)

// 분류별로 실행한 시간. before 가 null 이면 비교하지 않음
// selected: 아래 시간 영역에서 보고 있는 분류. 미분류는 "", 전체는 null
@Composable
internal fun BucketSection(
    data: CalendarData,
    done: List<TimeBlock>,
    before: List<TimeBlock>?,
    compareLabel: String,
    selected: String?,
    onSelect: (String?) -> Unit,
    onEdit: () -> Unit,
) {
    Section {
        Row(Modifier.padding(bottom = TitleGap), verticalAlignment = Alignment.CenterVertically) {
            Title("분류", Modifier.weight(1f))
            Text("분류 편집", Modifier.clickable(onClick = onEdit).padding(vertical = 3.dp), color = Accent, fontSize = FontSizes.Small)
        }
        if (data.buckets.isEmpty()) {
            Text("분류를 만들면 어디에 시간을 썼는지 비교할 수 있어요", color = Muted, fontSize = FontSizes.Caption)
            return@Section
        }
        val now = done.groupBy { data.bucketIdOf(it) }
        val old = before?.groupBy { data.bucketIdOf(it) }
        val ids = data.buckets.map { it.id } +
            listOf("").filter { now[it] != null || old?.get(it) != null }
        val minutes = ids.map { now[it].orEmpty().total() }
        val shares = percents(minutes)
        val slices = ids.mapIndexed { i, id ->
            val bucket = data.buckets.firstOrNull { it.id == id }
            Slice(id, bucket?.name ?: "미분류", bucket?.let { colorOf(it.color) } ?: Unsorted, minutes[i], shares[i])
        }.sortedWith(compareBy<Slice> { it.id.isEmpty() }.thenByDescending { it.minutes }) // 시간 많은 순, 미분류는 맨 아래
        val total = minutes.sum()

        Box(Modifier.fillMaxWidth().padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
            Donut(slices)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("기록한 시간", color = Muted, fontSize = FontSizes.Small, lineHeight = 14.sp)
                Text(
                    duration(total, wrap = true), textAlign = TextAlign.Center, color = Ink,
                    fontSize = FontSizes.Caption, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace,
                )
            }
        }

        val longest = slices.maxOf { maxOf(it.minutes, old?.get(it.id).orEmpty().total()) }
        val wide = longest >= 24 * 60 // 하루가 넘는 줄이 있으면 칸을 넓힘
        Column {
            slices.forEach { slice ->
                val goal = data.buckets.firstOrNull { it.id == slice.id }?.goal ?: StatGoal.NONE
                val diff = old?.let { slice.minutes - it[slice.id].orEmpty().total() }
                val picked = selected == slice.id
                // 하트·이름·시간·증감을 한 줄에서 가운데로 맞춤
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect(if (picked) null else slice.id) }.heightIn(min = SummaryRow),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Heart(listOf(slice.color), size = 13.dp)
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            slice.name, Modifier.weight(1f, fill = false), color = if (picked) Accent else Ink,
                            fontSize = FontSizes.Body, fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (slice.minutes > 0 && slice.percent < ON_RING) {
                            Text("${slice.percent}%", Modifier.padding(start = 5.dp), color = Muted, fontSize = FontSizes.Small, maxLines = 1)
                        }
                    }
                    Text(
                        duration(slice.minutes, wrap = true), Modifier.width(if (wide) 82.dp else 56.dp), textAlign = TextAlign.End, color = Ink,
                        fontSize = FontSizes.Caption, lineHeight = 14.sp, fontFamily = FontFamily.Monospace,
                    )
                    Box(Modifier.width(if (wide) 86.dp else 62.dp), contentAlignment = Alignment.CenterEnd) {
                        if (slice.id.isEmpty()) {
                            Text("분류하기 ›", Modifier.clickable(onClick = onEdit).padding(vertical = 2.dp), color = Accent, fontSize = FontSizes.Small)
                        } else if (diff != null && diff != 0) {
                            val tone = when {
                                goal == StatGoal.NONE -> Muted
                                (diff > 0) == (goal == StatGoal.MORE) -> Better
                                else -> Worse
                            }
                            Text(
                                (if (diff > 0) "▲ " else "▼ ") + duration(abs(diff), wrap = true), textAlign = TextAlign.End,
                                color = tone, fontSize = FontSizes.Small, lineHeight = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }
        }
        if (before != null) Text("▲▼ $compareLabel", Modifier.fillMaxWidth().padding(top = 2.dp), color = Muted, fontSize = FontSizes.Small, textAlign = TextAlign.End)
    }
}

@Composable
private fun Donut(slices: List<Slice>) {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.size(152.dp)) {
        val width = 32.dp.toPx()
        val radius = (size.width - width) / 2
        val corner = Offset(width / 2, width / 2)
        val box = Size(size.width - width, size.height - width)
        val shown = slices.filter { it.minutes > 0 }
        if (shown.isEmpty()) {
            drawArc(Unsorted, 0f, 360f, false, corner, box, style = Stroke(width))
            return@Canvas
        }
        val total = shown.sumOf { it.minutes }.toFloat()
        val gap = if (shown.size > 1) 2f else 0f // 조각 사이 틈 (각도)
        var start = -90f
        shown.forEach { slice ->
            val sweep = slice.minutes / total * 360f
            drawArc(slice.color, start, (sweep - gap).coerceAtLeast(0.5f), false, corner, box, style = Stroke(width))
            if (slice.percent >= ON_RING) {
                val middle = Math.toRadians((start + (sweep - gap) / 2).toDouble())
                val text = measurer.measure(
                    "${slice.percent}%",
                    TextStyle(
                        color = if (slice.color.luminance() > 0.6f) Ink else Color.White,
                        fontSize = FontSizes.Small, fontWeight = FontWeight.SemiBold,
                    ),
                )
                drawText(
                    text,
                    topLeft = Offset(
                        center.x + radius * cos(middle).toFloat() - text.size.width / 2f,
                        center.y + radius * sin(middle).toFloat() - text.size.height / 2f,
                    ),
                )
            }
            start += sweep
        }
    }
}
