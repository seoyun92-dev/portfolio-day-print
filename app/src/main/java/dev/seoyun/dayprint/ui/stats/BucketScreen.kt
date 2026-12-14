package dev.seoyun.dayprint.ui.stats

import dev.seoyun.dayprint.ui.theme.Sat
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.runtime.saveable.rememberSaveable
import dev.seoyun.dayprint.data.Category
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.StatBucket
import dev.seoyun.dayprint.data.StatGoal
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconAction
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.day.RoutineColors
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.colorOf

private fun label(goal: StatGoal) = when (goal) {
    StatGoal.MORE -> "늘리고 싶어요"
    StatGoal.LESS -> "줄이고 싶어요"
    StatGoal.NONE -> "상관없어요"
}

private fun Modifier.underline(color: Color = Line) =
    drawBehind { drawRect(color, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }

// 서랍 순서대로 그룹별로 묶음. 2차 그룹은 '상위 › 하위'
private fun byGroup(data: CalendarData, categories: List<Category>): List<Pair<String, List<Category>>> {
    val ordered = data.groups.filter { it.parentId == null }.flatMap { top ->
        listOf(top.id to top.name) + data.groups.filter { it.parentId == top.id }.map { it.id to "${top.name} › ${it.name}" }
    }
    val known = ordered.map { it.first }.toSet()
    val grouped = ordered.map { (id, name) -> name to categories.filter { it.groupId == id } }
    val others = "그룹 없음" to categories.filter { it.groupId !in known }
    return (grouped + others).filter { it.second.isNotEmpty() }
}

// 요약의 ▲▼ 색이 무엇을 뜻하는지
@Composable
private fun ArrowHelp() {
    Column(
        Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("요약의 ▲▼는 이전 같은 기간보다 늘고 줄었다는 뜻이에요.", color = Muted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("파랑 긍정적 변화", color = Sat, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("빨강 부정적 변화", color = Bad, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("회색 상관없음", color = Muted, fontSize = 12.sp)
        }
    }
}

// 고른 목표에서 ▲▼가 어떤 색으로 보이는지
private fun hint(goal: StatGoal) = buildAnnotatedString {
    fun tone(text: String, color: Color) = withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(text) }
    when (goal) {
        StatGoal.MORE -> {
            append("늘면 ")
            tone("긍정적 변화(파랑)", Sat)
            append(", 줄면 ")
            tone("부정적 변화(빨강)", Bad)
        }
        StatGoal.LESS -> {
            append("늘면 ")
            tone("부정적 변화(빨강)", Bad)
            append(", 줄면 ")
            tone("긍정적 변화(파랑)", Sat)
        }
        StatGoal.NONE -> append("늘거나 줄어도 회색으로 보여요")
    }
}

@Composable
private fun Chip(category: Category) {
    Row(
        Modifier.background(Bg, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Heart(listOf(colorOf(category.color)), size = 11.dp)
        Text(category.name, color = Ink, fontSize = 12.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BucketScreen(data: CalendarData, viewModel: StatViewModel, onBack: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<StatBucket?>(null) }
    var restOpen by rememberSaveable { mutableStateOf(false) } // 미분류 펼치기
    val rest = data.categories.filter { category -> data.buckets.none { it.id == category.bucketId } }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(IconPath.LEFT, Ink, "뒤로", onClick = onBack)
            Text("통계 분류", Modifier.weight(1f).padding(start = 4.dp), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            IconAction(IconPath.PLUS, Accent, "분류 추가") { adding = true }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ArrowHelp()
            if (data.buckets.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(12.dp)).padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("보고 싶은 분류를 만들어 보세요", color = Muted, fontSize = 13.sp)
                    Row(
                        Modifier.clickable { adding = true }.underline(Accent).padding(horizontal = 2.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        LineIcon(IconPath.PLUS, Accent, size = 13.dp, strokeWidth = 2.4f)
                        Text("분류 만들기", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            data.buckets.forEach { bucket ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Surface, RoundedCornerShape(12.dp))
                        .clickable { editing = bucket }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(12.dp).background(colorOf(bucket.color), RoundedCornerShape(4.dp)))
                        Text(bucket.name, Modifier.weight(1f), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(label(bucket.goal), color = Muted, fontSize = 12.sp)
                        LineIcon(IconPath.RIGHT, Faint, size = 13.dp)
                    }
                    val own = data.categories.filter { it.bucketId == bucket.id }
                    if (own.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            own.forEach { Chip(it) }
                        }
                    }
                }
            }
            if (rest.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(12.dp)),
                ) {
                    Row(
                        Modifier.fillMaxWidth().clickable { restOpen = !restOpen }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("미분류", color = Ink, fontSize = 13.sp)
                        Text("${rest.size}", Modifier.weight(1f), color = Muted, fontSize = 13.sp)
                        LineIcon(if (restOpen) IconPath.DOWN else IconPath.RIGHT, Faint, size = 13.dp)
                    }
                    if (restOpen) {
                        Column(
                            Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            byGroup(data, rest).forEach { (group, own) ->
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(group, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        own.forEach { Chip(it) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (adding) BucketSheet(null, data, viewModel) { adding = false }
    editing?.let { bucket -> BucketSheet(bucket, data, viewModel) { editing = null } }
}

// 분류 추가·수정
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BucketSheet(original: StatBucket?, data: CalendarData, viewModel: StatViewModel, onClose: () -> Unit) {
    var name by remember { mutableStateOf(original?.name.orEmpty()) }
    var color by remember {
        val used = data.buckets.map { it.color }.toSet()
        mutableStateOf(original?.color ?: RoutineColors.firstOrNull { it !in used } ?: RoutineColors.first())
    }
    var goal by remember { mutableStateOf(original?.goal ?: StatGoal.NONE) }
    var picked by remember {
        mutableStateOf(data.categories.filter { original != null && it.bucketId == original.id }.map { it.id }.toSet())
    }
    var removing by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconAction(IconPath.CLOSE, Muted, "취소", onClick = onClose)
                Text(
                    if (original == null) "분류 추가" else "분류 수정",
                    Modifier.weight(1f), color = Ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
                IconAction(IconPath.CHECK, if (name.isBlank()) Faint else Accent, "저장", enabled = name.isNotBlank(), size = 24.dp) {
                    viewModel.save(original, name, color, goal, picked, data.buckets, data.categories)
                    onClose()
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BasicTextField(
                    name, { name = it },
                    Modifier.fillMaxWidth().underline(Accent).padding(vertical = 10.dp),
                    singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(Accent),
                    decorationBox = { field ->
                        Box {
                            if (name.isEmpty()) Text("분류 이름", color = Faint, fontSize = 18.sp)
                            field()
                        }
                    },
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        StatGoal.entries.forEach { each ->
                            val selected = each == goal
                            Text(
                                label(each),
                                Modifier
                                    .clickable { goal = each }
                                    .drawBehind {
                                        if (selected) drawRect(Accent, Offset(0f, size.height - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx()))
                                    }
                                    .padding(vertical = 5.dp),
                                color = if (selected) Accent else Muted, fontSize = 13.sp,
                            )
                        }
                    }
                    Text(hint(goal), color = Muted, fontSize = 11.5.sp)
                }
                RoutineColors.chunked(6).forEach { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        line.forEach { hex ->
                            val selected = hex.equals(color, ignoreCase = true)
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .background(if (selected) Bg else Color.Transparent, RoundedCornerShape(8.dp))
                                    .clickable { color = hex },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.size(18.dp).background(colorOf(hex), RoundedCornerShape(6.dp)))
                            }
                        }
                    }
                }
                byGroup(data, data.categories).forEach { (group, own) ->
                    Column {
                        val ids = own.map { it.id }.toSet()
                        val all = picked.containsAll(ids)
                        // 그룹 이름을 누르면 전부 고르거나 전부 풂
                        Row(
                            Modifier.fillMaxWidth().clickable { picked = if (all) picked - ids else picked + ids }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(group, Modifier.weight(1f), color = Muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                                LineIcon(IconPath.CHECK, if (all) Accent else Line, size = 18.dp)
                            }
                        }
                        own.forEach { category ->
                            val selected = category.id in picked
                            val other = data.buckets.firstOrNull { it.id == category.bucketId && it.id != original?.id }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .underline()
                                    .clickable { picked = if (selected) picked - category.id else picked + category.id }
                                    .padding(vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Heart(listOf(colorOf(category.color)), size = 14.dp)
                                Text(category.name, color = Ink, fontSize = 13.5.sp)
                                Text(
                                    if (other != null && !selected) "지금 ${other.name}" else "",
                                    Modifier.weight(1f), color = Faint, fontSize = 11.5.sp,
                                )
                                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                                    if (selected) LineIcon(IconPath.CHECK, Accent, size = 18.dp)
                                }
                            }
                        }
                    }
                }
                if (original != null) {
                    IconAction(IconPath.TRASH, Bad, "분류 삭제", Modifier.align(Alignment.CenterHorizontally)) { removing = true }
                }
            }
        }
    }

    if (removing && original != null) {
        AlertDialog(
            onDismissRequest = { removing = false },
            containerColor = Surface,
            title = { Text("'${original.name}' 삭제", fontSize = 16.sp) },
            text = { Text("카테고리와 시간 기록은 남고 '미분류'가 돼요.", fontSize = 13.sp) },
            confirmButton = {
                IconAction(IconPath.TRASH, Bad, "삭제") {
                    viewModel.remove(original, data.categories)
                    removing = false
                    onClose()
                }
            },
            dismissButton = { IconAction(IconPath.CLOSE, Muted, "취소") { removing = false } },
        )
    }
}
