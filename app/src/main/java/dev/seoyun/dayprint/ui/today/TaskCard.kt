package dev.seoyun.dayprint.ui.today

import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import dev.seoyun.dayprint.data.TimeBlock
import dev.seoyun.dayprint.ui.common.LocalBulk
import dev.seoyun.dayprint.ui.common.drawMarker
import dev.seoyun.dayprint.ui.edit.CalendarDialog
import dev.seoyun.dayprint.ui.common.LocalCopyTask
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.RepeatUnit
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.common.LocalOpenCategory
import dev.seoyun.dayprint.ui.common.LocalPaintTask
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.NoCategory
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.theme.Surface2
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

fun colorOf(hex: String?): Color = hex?.let { Color(android.graphics.Color.parseColor(it)) } ?: NoCategory

internal val RibbonShape = GenericShape { size, _ ->
    val tip = size.height * 0.38f
    moveTo(0f, 0f)
    lineTo(size.width - tip, 0f)
    lineTo(size.width, size.height / 2)
    lineTo(size.width - tip, size.height)
    lineTo(0f, size.height)
    close()
}

// "#이직준비 #개인프로젝트"
internal fun groupTags(vararg names: String?): String = names.filterNotNull().joinToString(" ") { "#" + it.replace(" ", "") }

// 연한 리본 + 접힌 귀퉁이
@Composable
internal fun RibbonTag(name: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier) {
        Box(
            Modifier
                .widthIn(max = 180.dp)
                .height(24.dp)
                .background(lerp(Surface, color, 0.32f), RibbonShape)
                .padding(start = 10.dp, end = 18.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(name, color = lerp(Ink, color, 0.55f), fontSize = FontSizes.Caption, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Canvas(Modifier.align(Alignment.BottomStart).offset(y = 6.dp).size(6.dp)) {
            val triangle = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height)
                close()
            }
            drawPath(triangle, lerp(Surface, lerp(color, Ink, 0.25f), 0.55f))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskCard(
    item: TaskItem,
    today: LocalDate,
    onToggle: () -> Unit,
    onToggleSubtask: (Subtask) -> Unit,
    onEdit: () -> Unit,
    showWhen: Boolean = true, // 언젠가 화면은 묶음 제목이 대신함
    dateLabel: String? = null, // 오늘이 아닌 날의 카드 (카테고리 모아보기)
    highlight: List<String> = emptyList(), // 검색어(소문자). 있으면 제목·메모·세부할일에서 일치하는 글자를 강조하고, 세부할일에 있으면 펼쳐 둠
    timeline: Boolean = false, // 타임라인 보기: 메모·복사는 빼고 진행 바와 세부할일만 (세부할일은 접어 두고 화살표로 폄)
    segment: Pair<Int, Int>? = null, // 여러 구간인 할일의 n번째 구간 (n, 전체)
    glow: Boolean = false, // 지금 시간에 해당하는 카드
    plain: Boolean = false, // 보기 전용: 체크·펼침·칠하기·복사·수정 버튼을 숨김 (언젠가에서 뽑기 시트)
    trailing: (@Composable () -> Unit)? = null, // plain 일 때 제목줄 끝에 둘 버튼
    onTap: (() -> Unit)? = null, // 리본(리본이 없으면 머리줄 빈 곳)을 눌렀을 때 (타임라인에서 시간 글자 보이기)
) {
    // 사용자가 직접 접고 편 적이 없으면 검색어가 세부할일에 있을 때만 펼쳐 둠. 직접 누른 뒤에는 그 상태를 따름
    var picked by rememberSaveable(item.key) { mutableStateOf<Boolean?>(null) }
    val inSubtasks = highlight.isNotEmpty() && item.subtasks.any { sub -> highlight.any { it in sub.title.lowercase() } }
    val expanded = picked ?: inSubtasks
    var copying by remember { mutableStateOf(false) }
    val copyTask = LocalCopyTask.current
    val paintTask = LocalPaintTask.current
    var painting by remember { mutableStateOf(false) } // 붓을 눌러 계획·실행 중 고르는 중
    LaunchedEffect(painting) {
        if (painting) {
            delay(4000) // 고르지 않으면 붓으로 돌아감
            painting = false
        }
    }
    val openCategory = LocalOpenCategory.current
    if (copying) {
        // ✓ 는 고른 날에 바로 복사, 왼쪽 글자는 내용을 고친 뒤 추가
        val from = item.dueDate ?: item.task.startDate ?: today
        CalendarDialog(
            false, from, from, { copying = false },
            extraLabel = "수정해서 추가", onExtra = { copyTask(item, it, true) },
        ) { date, _ -> copyTask(item, date, false) }
    }
    // 방금 펼친 카드는 세부할일이 보이게 목록을 밀어 올림
    var reveal by remember { mutableStateOf(false) }
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(reveal) {
        if (reveal) {
            withFrameNanos { } // 펼친 높이가 잡힌 다음에
            withFrameNanos { }
            requester.bringIntoView()
            reveal = false
        }
    }
    // 카테고리가 없으면 그룹 색(2차 그룹에 색이 없으면 위의 1차 그룹), 그것도 없으면 중립색
    val color = colorOf(item.category?.color ?: item.group?.color ?: item.topGroup?.color)
    val hasRibbon = item.category != null || item.group != null // 카테고리 없이 그룹만 고른 할일도 리본(중립색)
    val radius = with(LocalDensity.current) { 12.dp.toPx() }

    // 붓(칠하기)·복사·연필 버튼. 타임라인 카드는 폭이 좁아 제목 줄 대신 머리줄에 둠
    val actions: @Composable () -> Unit = {
        // 칠하기는 타임라인 보기에도 있음. 붓을 누르면 그 자리에 계획·실행 아이콘이 나와 고른 쪽 일 보기로 감
        if (plain) {
        } else if (painting) {
            Box(Modifier.offset(x = 6.5.dp).size(28.dp).clickable {
                painting = false
                paintTask(item, BlockKind.PLAN)
            }, contentAlignment = Alignment.Center) {
                LineIcon(IconPath.CLOCK, Accent, size = 15.dp)
            }
            Box(Modifier.offset(x = 6.5.dp).size(28.dp).clickable {
                painting = false
                paintTask(item, BlockKind.DONE)
            }, contentAlignment = Alignment.Center) {
                LineIcon(IconPath.CHECK_CIRCLE, Accent, size = 15.dp)
            }
        } else {
            Box(Modifier.offset(x = 6.5.dp).size(28.dp).clickable { painting = true }, contentAlignment = Alignment.Center) {
                LineIcon(IconPath.BRUSH, Muted, size = 15.dp)
            }
        }
        if (!timeline && !plain) {
            Box(Modifier.offset(x = 6.5.dp).size(28.dp).clickable { copying = true }, contentAlignment = Alignment.Center) {
                LineIcon(IconPath.COPY, Muted, size = 15.dp)
            }
        }
        if (!plain) Box(Modifier.offset(x = 6.5.dp).size(28.dp).clickable(onClick = onEdit), contentAlignment = Alignment.Center) {
            LineIcon(IconPath.PENCIL, Muted, size = 15.dp)
        }
    }
    // 여러 카드 일괄 편집: 길게 눌러 선택 모드로 들어가고, 이후에는 카드를 눌러 선택·해제 (선택한 카드는 보라색 테두리)
    val bulk = LocalBulk.current
    Box(
        Modifier
            .fillMaxWidth()
            // clip 을 꺼야 왼쪽으로 걸친 리본이 안 잘림
            .then(if (glow) Modifier.shadow(10.dp, RoundedCornerShape(12.dp), clip = false, ambientColor = color, spotColor = color) else Modifier)
            .bringIntoViewRequester(requester)
            .then(
                if (bulk != null) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null,
                        onClick = { if (bulk.active) bulk.toggle(item) },
                        onLongClick = { if (bulk.active) bulk.toggle(item) else bulk.start(item) },
                    )
                } else Modifier,
            )
            .drawBehind {
                val picked = bulk?.has(item.key) == true
                drawRoundRect(if (picked) lerp(Surface, Accent, 0.07f) else if (item.canceled) lerp(Surface, Bg, 0.3f) else Surface, cornerRadius = CornerRadius(radius))
                // 외곽선도 여기서(리본보다 먼저) 그려야 리본 위로 겹치지 않음
                val line = (if (picked) 2.dp else 1.dp).toPx()
                drawRoundRect(
                    color = if (picked) Accent else Line,
                    topLeft = Offset(line / 2, line / 2),
                    size = Size(size.width - line, size.height - line),
                    cornerRadius = CornerRadius(radius),
                    style = Stroke(line),
                )
            },
    ) {
        // 취소한 카드는 희미하게. 투명도는 따로 그리지 않고 각 그림에 곱해야 왼쪽으로 걸친 리본이 안 잘림
        Column(
            Modifier
                .graphicsLayer {
                    alpha = if (item.canceled) 0.55f else 1f
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .padding(top = 10.dp, bottom = 10.dp),
        ) {
            // 머리줄: 카테고리 리본(왼쪽으로 8dp 걸침) · #그룹 · 날짜
            Row(
                Modifier.fillMaxWidth().height(24.dp)
                    .then(if (!hasRibbon && onTap != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap) else Modifier)
                    .padding(start = if (hasRibbon) 0.dp else 12.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasRibbon) RibbonTag(
                    item.category?.name ?: item.group?.name ?: "카테고리 없음", color,
                    Modifier.offset(x = (-8).dp)
                        .then(if (onTap != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap) else Modifier),
                )
                // #그룹 뒤에 #태그(보조 카테고리)를 이어 붙임. 누르면 그 그룹·카테고리 모아보기로.
                // 태그는 모두 같은 모양(Muted 한 색)
                val tagLine = buildAnnotatedString {
                    fun hashtag(name: String, id: String) {
                        if (length > 0) append("  ") // 태그 사이는 넉넉하게
                        // 스타일을 안 주면 Material3 가 기본 링크 모양(대표색+밑줄)을 입힘. 색은 고정하고 밑줄은 끔
                        val styles = TextLinkStyles(SpanStyle(color = Muted, textDecoration = TextDecoration.None))
                        withLink(LinkAnnotation.Clickable(id, styles) { openCategory(id) }) { append("#" + name.replace(" ", "")) }
                    }
                    // 카테고리 없이 그룹만 고른 할일도 #그룹(1차 그룹)
                    item.topGroup?.let { hashtag(it.name, it.id) }
                    // 카테고리가 없으면 그룹이 리본에 표시되므로 #그룹은 생략
                    if (item.category != null) item.group?.let { hashtag(it.name, it.id) }
                    item.extras.forEach { hashtag(it.name, it.id) }
                }
                if (timeline) Box(Modifier.weight(1f)) else Text(
                    tagLine,
                    Modifier.weight(1f).padding(end = 6.dp),
                    color = Muted, fontSize = FontSizes.Small, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (segment != null) Text(
                    "${segment.first}/${segment.second}구간",
                    Modifier.background(lerp(Surface, color, 0.14f), RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                    color = lerp(Ink, color, 0.55f), fontSize = FontSizes.Small, fontWeight = FontWeight.Bold,
                )
                if (showWhen) When(item, today, color, dateLabel, Modifier)
                if (timeline) actions()
            }

            Column(
                Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 취소한 카드는 끝낸 게 아니라 하지 않기로 한 것: 체크·취소선 없이 완료 전 모양으로 희미하게만 보임
                    val finished = item.done && !item.canceled
                    if (!plain) Check(finished, color, 15, onToggle)
                    HighlightText(
                        item.task.title, highlight,
                        Modifier.weight(1f),
                        color = if (finished) Muted else Ink,
                        textDecoration = if (finished) TextDecoration.LineThrough else null,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = if (timeline) 1 else Int.MAX_VALUE, // 타임라인 카드는 폭이 좁아 한 줄 + …
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (plain) {
                        trailing?.let { Box(Modifier.offset(x = 6.5.dp).size(28.dp), contentAlignment = Alignment.Center) { it() } }
                    } else if (item.subtasks.isNotEmpty()) {
                        Box(Modifier.offset(x = 6.5.dp).size(28.dp).clickable {
                            val next = !expanded
                            picked = next
                            reveal = next
                        }, contentAlignment = Alignment.Center) {
                            LineIcon(if (expanded) IconPath.DOWN else IconPath.RIGHT, Muted, size = 14.dp)
                        }
                    }
                    if (!timeline) actions()
                }

                if (item.task.memo.isNotEmpty() && !timeline) {
                    HighlightText(item.task.memo, highlight, Modifier.padding(start = if (plain) 0.dp else 25.dp), color = Muted, fontSize = FontSizes.Caption)
                }

                if (item.subtasks.isNotEmpty() || timeline) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(4.dp).background(Surface2, CircleShape)) {
                            Box(Modifier.fillMaxWidth(item.progress).height(4.dp).background(lerp(Surface, color, 0.65f), CircleShape))
                        }
                        Text(
                            "${(item.progress * 100).roundToInt()}%",
                            Modifier.padding(start = 8.dp).width(34.dp),
                            color = Muted, fontSize = FontSizes.Small, fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace, textAlign = TextAlign.End,
                        )
                    }
                }

                if (expanded && !plain && item.subtasks.isNotEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp)
                            .drawBehind {
                                drawLine(Line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                            }
                            .padding(top = 4.dp),
                    ) {
                        item.subtasks.forEachIndexed { index, subtask ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Check(subtask.done, color, 13) { onToggleSubtask(subtask) }
                                HighlightText(
                                    subtask.title, highlight,
                                    Modifier.weight(1f),
                                    color = if (subtask.done) Muted else Ink,
                                    textDecoration = if (subtask.done) TextDecoration.LineThrough else null,
                                    fontSize = FontSizes.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                if (index == 0) {
                                    Text(
                                        "${item.subtasks.count { it.done }}/${item.subtasks.size}",
                                        color = color, fontSize = FontSizes.Caption, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        // 선택 모드에서는 카드 어디를 눌러도 선택·해제 (카드 안의 버튼은 동작하지 않음)
        if (bulk != null && bulk.active) {
            Box(
                Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { bulk.toggle(item) },
            )
        }
    }
}

// 검색어와 일치하는 구간(띄어쓰기로 나눈 단어마다, 대소문자 구분 없이. terms 는 소문자). 겹치면 합침
private fun matchRanges(text: String, terms: List<String>): List<IntRange> {
    val lower = text.lowercase()
    if (terms.isEmpty() || lower.length != text.length) return emptyList()
    val marked = BooleanArray(text.length)
    terms.filter { it.isNotEmpty() }.forEach { term ->
        var at = lower.indexOf(term)
        while (at >= 0) {
            for (i in at until at + term.length) marked[i] = true
            at = lower.indexOf(term, at + 1)
        }
    }
    val ranges = mutableListOf<IntRange>()
    var i = 0
    while (i < text.length) {
        if (!marked[i]) { i++; continue }
        var j = i
        while (j < text.length && marked[j]) j++
        ranges += i until j
        i = j
    }
    return ranges
}

private val Marker = Color(0xFFFFE14D) // 형광펜 노랑: 어두운 글자(Ink·Muted) 뒤에서도 잘 읽힘

// 일치한 글자 뒤에 형광펜: D-day 고르기와 같은 모양(위쪽이 오른쪽으로 기울어진 평행사변형, 글자 아래쪽, 양옆으로 살짝 나감). 줄바꿈되면 줄마다 그림
@Composable
internal fun HighlightText(
    text: String,
    terms: List<String>,
    modifier: Modifier = Modifier,
    color: Color,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textDecoration: TextDecoration? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val ranges = remember(text, terms) { matchRanges(text, terms) }
    if (ranges.isEmpty()) {
        Text(text, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight, textDecoration = textDecoration, maxLines = maxLines, overflow = overflow)
        return
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text,
        modifier.drawBehind {
            val result = layout ?: return@drawBehind
            ranges.forEach { range ->
                val first = result.getLineForOffset(range.first)
                val last = result.getLineForOffset(range.last)
                for (line in first..last) {
                    // 말줄임으로 가려진 글자는 건너뜀
                    val start = maxOf(range.first, result.getLineStart(line))
                    val end = minOf(range.last + 1, result.getLineEnd(line, visibleEnd = true))
                    if (start >= end) continue
                    val left = result.getHorizontalPosition(start, true)
                    val right = result.getHorizontalPosition(end, true)
                    // 모양은 D-day 고르기와 같은 공용 형광펜(MarkerStyle)
                    val lineHeight = result.getLineBottom(line) - result.getLineTop(line)
                    drawMarker(left, right, result.getLineBottom(line), lineHeight, Marker)
                }
            }
        },
        color = color, fontSize = fontSize, fontWeight = fontWeight, textDecoration = textDecoration,
        maxLines = maxLines, overflow = overflow,
        onTextLayout = { layout = it },
    )
}

// 보이는 동그라미는 작게, 누르는 영역은 넓게
@Composable
fun Check(done: Boolean, color: Color, size: Int, onClick: () -> Unit) {
    Box(Modifier.size((size + 10).dp).clickable(onClick = onClick), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier
                .size(size.dp)
                .background(if (done) color else Color.Transparent, CircleShape)
                .border(1.6.dp, color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) LineIcon(IconPath.CHECK, Color.White, size = (size - 5).dp, strokeWidth = 3.5f)
        }
    }
}

// 시작 뒤에 붙는 "– 끝" + (구간이 여럿이면) " · N구간". 여러 구간이면 끝은 마지막 구간의 끝
private fun planTail(item: TaskItem, plan: TimeBlock): String {
    val end = if (item.planCount > 1) item.planEnd else plan.endMin
    return ((end?.let { "– ${clock(it)}" } ?: "") + if (item.planCount > 1) " · ${item.planCount}구간" else "").trim()
}

// 카드 오른쪽 위: 시간 / 기간 / 따라오는 중
@Composable
private fun When(item: TaskItem, today: LocalDate, color: Color, dateLabel: String?, modifier: Modifier) {
    val task = item.task
    val plan = item.plan
    var strong = "오늘"
    // 날짜만 있고 시간이 없으면 하루종일
    val allDay = task.allDay || (plan == null && (task.dateType == DateType.DAY || task.dateType == DateType.RANGE))
    var light = if (allDay) "하루종일" else ""
    val due = item.dueDate
    when {
        // 밀린 회차: 언제 것인지 보여 줌
        due != null && due < today && !item.done -> {
            strong = "${due.monthValue}.${due.dayOfMonth} 회차"
            light = "${ChronoUnit.DAYS.between(due, today)}일 밀림"
        }
        plan != null -> {
            strong = clock(plan.startMin)
            light = planTail(item, plan)
        }
        task.dateType == DateType.FOLLOW -> {
            val days = task.followSince?.let { ChronoUnit.DAYS.between(it, today) + 1 } ?: 1
            strong = "${days}일째"
            light = "따라오는 중"
        }
        task.dateType == DateType.RANGE && task.startDate != null && task.endDate != null -> {
            strong = "${task.startDate.monthValue}.${task.startDate.dayOfMonth} – ${task.endDate.monthValue}.${task.endDate.dayOfMonth}"
            light = ""
        }
    }
    if (dateLabel != null) {
        strong = dateLabel
        light = plan?.let { p -> clock(p.startMin) + planTail(item, p).let { if (it.isEmpty()) "" else " $it" } }
            ?: if (allDay) "하루종일" else ""
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(strong, color = Ink, fontSize = FontSizes.Caption, fontWeight = FontWeight.SemiBold)
        if (light.isNotEmpty()) Text(light, color = Muted, fontSize = FontSizes.Caption)
        if (task.repeatUnit != RepeatUnit.NONE) Text(repeatName(task.repeatUnit, task.lunar), color = Muted, fontSize = FontSizes.Caption)
        val target = due ?: task.endDate ?: task.startDate
        if (task.isDday && target != null) {
            Text(
                ddayText(ChronoUnit.DAYS.between(today, target)),
                Modifier.background(lerp(Surface, color, 0.12f), RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                color = color, fontSize = FontSizes.Small, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
            )
        }
    }
}

fun repeatName(unit: RepeatUnit, lunar: Boolean): String = when (unit) {
    RepeatUnit.NONE -> "안 함"
    RepeatUnit.DAILY -> "매일"
    RepeatUnit.WEEKLY -> "매주"
    RepeatUnit.MONTHLY -> "매월"
    RepeatUnit.YEARLY -> if (lunar) "매년(음)" else "매년"
}

fun ddayText(days: Long): String = when {
    days == 0L -> "D-DAY"
    days > 0 -> "D-$days"
    else -> "D+${-days}"
}

private fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)
