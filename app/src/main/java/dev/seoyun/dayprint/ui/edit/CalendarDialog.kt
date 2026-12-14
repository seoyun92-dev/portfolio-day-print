package dev.seoyun.dayprint.ui.edit

import androidx.compose.foundation.border
import dev.seoyun.dayprint.ui.theme.Sat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.common.IconAction
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.DayNames
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

private enum class Choosing { NONE, YEAR, MONTH }

// 하루 고르기: 누른 날이 선택됨
// 기간 고르기: 누르면 선택, 선택한 날을 다시 누르면 해제. 둘 다 고르면 사이가 이어짐
@Composable
fun CalendarDialog(
    range: Boolean,
    initialStart: LocalDate,
    initialEnd: LocalDate,
    onClose: () -> Unit,
    extraLabel: String? = null, // 있으면 왼쪽 아래에 글자 버튼
    onExtra: (LocalDate) -> Unit = {},
    onPick: (LocalDate, LocalDate) -> Unit,
) {
    // 고른 날짜들 (이른 날짜부터, 최대 2개)
    var picked by remember {
        mutableStateOf(
            when {
                !range -> listOf(initialStart)
                // 아직 기간이 없으면 빈 상태에서 둘 다 고르게
                initialStart == initialEnd -> emptyList()
                else -> listOf(initialStart, initialEnd)
            },
        )
    }
    var month by remember { mutableStateOf(YearMonth.from(initialStart)) }
    var choosing by remember { mutableStateOf(Choosing.NONE) } // 연도·월 고르는 화면
    val ready = picked.size == if (range) 2 else 1

    fun tap(day: LocalDate) {
        picked = when {
            !range -> listOf(day)
            day in picked -> picked - day
            picked.size < 2 -> (picked + day).sorted()
            // 이미 둘 다 골랐으면: 시작보다 앞이면 시작을, 아니면 끝을 바꿈
            day < picked[0] -> listOf(day, picked[1])
            else -> listOf(picked[0], day)
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Surface,
        // 왼쪽 글자 버튼까지 한 줄에 놓으려고 버튼을 모두 여기에 둠
        confirmButton = {
            Row(
                if (extraLabel != null) Modifier.fillMaxWidth() else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (extraLabel != null) {
                    Text(
                        extraLabel,
                        Modifier
                            .clickable(enabled = ready) {
                                onExtra(picked.first())
                                onClose()
                            }
                            .padding(vertical = 8.dp),
                        color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Box(Modifier.weight(1f))
                }
                IconAction(IconPath.CLOSE, Muted, "취소", onClick = onClose)
                IconAction(IconPath.CHECK, if (ready) Accent else Faint, "확인", enabled = ready) {
                    onPick(picked.first(), picked.last())
                    onClose()
                }
            }
        },
        text = {
            Column {
                // 연도와 월을 각각 눌러서 바로 고름
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Title("${month.year}년", choosing == Choosing.YEAR) {
                            choosing = if (choosing == Choosing.YEAR) Choosing.NONE else Choosing.YEAR
                        }
                        Title("${month.monthValue}월", choosing == Choosing.MONTH) {
                            choosing = if (choosing == Choosing.MONTH) Choosing.NONE else Choosing.MONTH
                        }
                    }
                    // 하루 고르기면 오늘을 선택, 기간 고르기면 이번 달로 이동만
                    Text(
                        "오늘",
                        Modifier
                            .clickable {
                                month = YearMonth.now()
                                choosing = Choosing.NONE
                                if (!range) picked = listOf(LocalDate.now())
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                    )
                    if (choosing == Choosing.NONE) {
                        Arrow("‹") { month = month.minusMonths(1) }
                        Arrow("›") { month = month.plusMonths(1) }
                    }
                }
                if (range) {
                    Text(
                        when (picked.size) {
                            0 -> "시작 날짜를 눌러 주세요"
                            1 -> "${short(picked[0])} – 다른 날짜를 눌러 주세요"
                            else -> "${short(picked[0])} – ${short(picked[1])}"
                        },
                        Modifier.padding(top = 2.dp),
                        color = if (ready) Accent else Muted, fontSize = 12.sp,
                    )
                }
                when (choosing) {
                    Choosing.YEAR -> YearChooser(month.year) {
                        month = month.withYear(it)
                        choosing = Choosing.NONE
                    }
                    Choosing.MONTH -> MonthChooser(month.monthValue, month.year == LocalDate.now().year) {
                        month = month.withMonth(it)
                        choosing = Choosing.NONE
                    }
                    Choosing.NONE -> {
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
                            DayNames.forEachIndexed { i, name ->
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Text(name, color = if (i == 6) Bad else if (i == 5) Sat else Muted, fontSize = 11.sp)
                                }
                            }
                        }
                        Month(month, picked, ::tap)
                    }
                }
            }
        },
    )
}

@Composable
private fun Month(month: YearMonth, picked: List<LocalDate>, onTap: (LocalDate) -> Unit) {
    val blank = month.atDay(1).dayOfWeek.value - 1 // 1일 앞의 빈 칸 (월요일 시작)
    val between = lerp(Surface, Accent, 0.16f)
    val start = picked.firstOrNull()
    val end = picked.lastOrNull()
    val connected = picked.size == 2

    // 달마다 높이가 바뀌지 않게 항상 6주
    repeat(6) { week ->
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            repeat(7) { column ->
                val number = week * 7 + column - blank + 1
                if (number !in 1..month.lengthOfMonth()) {
                    Box(Modifier.weight(1f).height(34.dp))
                } else {
                    val day = month.atDay(number)
                    val selected = day in picked
                    val isToday = day == LocalDate.now()
                    Box(
                        Modifier
                            .weight(1f)
                            .height(34.dp)
                            // 사이 날짜의 연한 배경. 시작은 오른쪽 반, 끝은 왼쪽 반만
                            .drawBehind {
                                if (connected && day >= start!! && day <= end!!) {
                                    val left = if (day == start) size.width / 2 else 0f
                                    val right = if (day == end) size.width / 2 else size.width
                                    drawRect(between, Offset(left, 0f), Size(right - left, size.height))
                                }
                            }
                            .clickable { onTap(day) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(34.dp)
                                .background(if (selected) Accent else Color.Transparent, CircleShape)
                                .border(1.5.dp, if (isToday && !selected) Accent else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                number.toString(),
                                color = when {
                                    selected -> Color.White
                                    isToday -> Accent
                                    day.dayOfWeek == DayOfWeek.SUNDAY -> Bad
                                    day.dayOfWeek == DayOfWeek.SATURDAY -> Sat
                                    else -> Ink
                                },
                                fontSize = 13.sp,
                                fontWeight = if (selected || isToday) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String, open: Boolean, onClick: () -> Unit) {
    Text(
        "$text ${if (open) "▴" else "▾"}",
        Modifier.clickable(onClick = onClick).padding(vertical = 6.dp),
        color = if (open) Accent else Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
    )
}

// 1900~2100년, 한 줄에 4개. 지금 연도가 보이는 자리에서 시작
@Composable
private fun YearChooser(selected: Int, onPick: (Int) -> Unit) {
    val years = remember { (1900..2100).toList() }
    val state = rememberLazyGridState(initialFirstVisibleItemIndex = (years.indexOf(selected) - 8).coerceAtLeast(0))
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.padding(top = 10.dp).height(248.dp), state = state) {
        items(years) { value ->
            Box(Modifier.height(44.dp).clickable { onPick(value) }, contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(width = 56.dp, height = 32.dp)
                        .background(if (value == selected) Accent else Color.Transparent, CircleShape)
                        .border(1.5.dp, if (value == LocalDate.now().year && value != selected) Accent else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        value.toString(),
                        color = if (value == selected) Color.White else if (value == LocalDate.now().year) Accent else Ink,
                        fontSize = 13.5.sp,
                        fontWeight = if (value == selected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

// 1~12월, 한 줄에 3개. 달력과 높이를 비슷하게 맞춰 창이 덜 출렁이게
@Composable
private fun MonthChooser(selected: Int, thisYear: Boolean, onPick: (Int) -> Unit) {
    Column(Modifier.padding(top = 10.dp)) {
        (1..12).chunked(3).forEach { months ->
            Row(Modifier.fillMaxWidth()) {
                months.forEach { value ->
                    val isThisMonth = thisYear && value == LocalDate.now().monthValue
                    Box(
                        Modifier.weight(1f).height(62.dp).clickable { onPick(value) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(48.dp)
                                .background(if (value == selected) Accent else Color.Transparent, CircleShape)
                                .border(1.5.dp, if (isThisMonth && value != selected) Accent else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${value}월",
                                color = if (value == selected) Color.White else if (isThisMonth) Accent else Ink,
                                fontSize = 13.5.sp,
                                fontWeight = if (value == selected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Arrow(text: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Faint, fontSize = 22.sp)
    }
}

private fun short(date: LocalDate): String = "${date.monthValue}.${date.dayOfMonth}"
