package dev.seoyun.dayprint.ui.edit

import dev.seoyun.dayprint.ui.theme.FontSizes
import dev.seoyun.dayprint.ui.theme.Sat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.LAST_DAY_BIT
import dev.seoyun.dayprint.data.RepeatUnit
import dev.seoyun.dayprint.data.Subtask
import dev.seoyun.dayprint.data.monthDayBit
import dev.seoyun.dayprint.data.toLunar
import dev.seoyun.dayprint.ui.common.SheetHeader
import dev.seoyun.dayprint.ui.common.AppSheet
import dev.seoyun.dayprint.ui.common.ChoiceSheet
import dev.seoyun.dayprint.ui.common.DeleteSheet
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.CategoryMark
import dev.seoyun.dayprint.ui.common.IconAction
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.common.ModalSheet
import dev.seoyun.dayprint.ui.common.SheetCheck
import dev.seoyun.dayprint.ui.common.SheetChoice
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.theme.Surface2
import dev.seoyun.dayprint.ui.today.Check
import dev.seoyun.dayprint.ui.today.DayNames
import dev.seoyun.dayprint.ui.today.colorOf
import dev.seoyun.dayprint.ui.today.repeatName
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.drop

private enum class Picker { DATE, RANGE, UNTIL, MOVE, START_TIME, END_TIME, DELETE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSheet(viewModel: EditViewModel) {
    val draft = viewModel.draft ?: return
    val categories by viewModel.categories.collectAsState()
    val pickItems by viewModel.pickItems.collectAsState()
    var picker by remember { mutableStateOf<Picker?>(null) }
    var categoryOpen by remember { mutableStateOf(draft.original == null && draft.groupId != null) } // 탭에서 온 그룹이 있으면 목록을 열어 둠
    var tagOpen by remember { mutableStateOf(false) }
    var focusSubtask by remember { mutableStateOf<String?>(null) } // 방금 추가한 세부할일
    val category = categories.firstOrNull { it.id == draft.categoryId }
    val color = colorOf(category?.color)

    AppSheet(viewModel::close) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            SheetHeader(
                if (draft.original == null) "할일 추가" else "할일 수정", viewModel::close,
                modifier = Modifier.padding(bottom = 4.dp),
                action = { SheetCheck("저장", draft.title.isNotBlank()) { viewModel.save() } },
            )

            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(bottom = if (draft.original != null) 72.dp else 0.dp), // 삭제 버튼 높이만큼 비워 마지막 줄이 가려지지 않게
                ) {
                    // 제목. 왼쪽 동그라미로 완료 (새 할일에는 없음)
                    Row(
                        Modifier.fillMaxWidth().underline(Accent, 1.5.dp).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (draft.original != null) Check(draft.done, color, 18, viewModel::toggleDone)
                        Field(
                            draft.title, { value -> viewModel.update { it.copy(title = value) } }, "할일 이름",
                            Modifier.weight(1f),
                            TextStyle(color = Ink, fontSize = FontSizes.Heading, fontWeight = FontWeight.Bold),
                        )
                    }

                    // 카테고리: 누르면 아래 줄들을 밀면서 목록이 펼쳐짐
                    Line9("카테고리", open = categoryOpen, onClick = { categoryOpen = !categoryOpen }) {
                        // 카테고리 없이 그룹만 고른 경우 (지워진 그룹이면 없음)
                        val groupPath = draft.groupId?.let { id ->
                            pickItems.firstOrNull { it.choice == null && it.path.last().first == id }?.path?.joinToString(" › ") { it.second }
                        }
                        if (category != null) {
                            CategoryMark(category.icon, color)
                            Value(category.label)
                        } else if (groupPath != null) {
                            Value("$groupPath › 카테고리 없음", Ink)
                        } else {
                            Value("없음", Faint)
                        }
                    }
                    AnimatedVisibility(categoryOpen) {
                        Column(Modifier.fillMaxWidth().underline(Line).padding(vertical = 4.dp)) {
                            // 처음엔 1차 그룹만. 고른 카테고리나 그룹이 있는 곳은 펼쳐 둠
                            var opened by remember {
                                val chosen = category?.groups?.map { it.first }
                                    ?: pickItems.firstOrNull { it.choice == null && it.path.last().first == draft.groupId }?.path?.map { it.first }
                                mutableStateOf(chosen.orEmpty().toSet())
                            }
                            var query by remember { mutableStateOf("") }
                            val shown = pickMatches(pickItems, query) // 검색 중이면 보일 그룹·카테고리 id (접힘과 상관없이), 아니면 null
                            PickSearch(query, { query = it }, "카테고리 검색")

                            @Composable
                            fun PickRow(level: Int, selected: Boolean, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(if (selected) lerp(Surface, Accent, 0.08f) else Color.Transparent)
                                        .clickable(onClick = onClick)
                                        .padding(start = (8 + level * 16).dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    content = content,
                                )
                            }

                            fun choose(categoryId: String?, groupId: String? = null) {
                                // 주 카테고리·주 그룹으로 고른 것은 태그에서 뺌
                                viewModel.update { it.copy(categoryId = categoryId, groupId = groupId, extraCategoryIds = it.extraCategoryIds - listOfNotNull(categoryId, groupId)) }
                                categoryOpen = false
                            }

                            if (shown == null) PickRow(0, draft.categoryId == null && draft.groupId == null, { choose(null) }) {
                                Box(Modifier.size(13.dp))
                                Text("없음", color = Muted, fontSize = FontSizes.Body)
                            }
                            // 그룹 줄은 누르면 그 그룹만 고르고, 화살표는 접고 펴기. 카테고리 줄은 그 카테고리를 고름
                            pickItems.forEach { item ->
                                val choice = item.choice
                                if (choice == null) {
                                    val id = item.path.last().first
                                    val ancestors = item.path.dropLast(1)
                                    if (shown?.let { id in it } ?: ancestors.all { it.first in opened }) {
                                        val open = id in opened || shown != null
                                        PickRow(item.path.size - 1, draft.categoryId == null && draft.groupId == id, { choose(null, id) }) {
                                            Box(Modifier.clickable { opened = if (open) opened - id else opened + id }.padding(4.dp)) {
                                                LineIcon(if (open) IconPath.DOWN else IconPath.RIGHT, Muted, size = 11.dp)
                                            }
                                            Text(item.path.last().second, color = Ink, fontSize = FontSizes.Body, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                } else if (shown?.let { choice.id in it } ?: item.path.all { it.first in opened }) {
                                    PickRow(item.path.size, choice.id == draft.categoryId, { choose(choice.id) }) {
                                        CategoryMark(choice.icon, colorOf(choice.color))
                                        Text(choice.name, color = Ink, fontSize = FontSizes.Body)
                                    }
                                }
                            }
                        }
                    }

                    // 태그: 주 카테고리 말고 같이 걸치는 카테고리·그룹을 여러 개 붙임 (색·통계는 주 카테고리 기준)
                    val tags = categories.filter { it.id in draft.extraCategoryIds }
                    val tagGroups = pickItems.filter { it.choice == null && it.path.last().first in draft.extraCategoryIds }
                    Line9("태그", open = tagOpen, onClick = { tagOpen = !tagOpen }) {
                        if (tags.isEmpty() && tagGroups.isEmpty()) {
                            Value("없음", Faint)
                        } else {
                            tags.forEach { CategoryMark(it.icon, colorOf(it.color)) }
                            Value((tags.map { it.name } + tagGroups.map { it.path.last().second }).joinToString(", "))
                        }
                    }
                    AnimatedVisibility(tagOpen) {
                        Column(Modifier.fillMaxWidth().underline(Line).padding(vertical = 4.dp)) {
                            // 카테고리 고르는 곳과 같이 처음엔 1차 그룹만. 이미 붙인 태그가 있는 곳은 펼쳐 둠
                            var opened by remember {
                                val chosen = pickItems.flatMap { item ->
                                    val choice = item.choice
                                    when {
                                        choice != null && choice.id in draft.extraCategoryIds -> choice.groups.map { it.first }
                                        choice == null && item.path.last().first in draft.extraCategoryIds -> item.path.dropLast(1).map { it.first }
                                        else -> emptyList()
                                    }
                                }
                                mutableStateOf(chosen.toSet())
                            }
                            var query by remember { mutableStateOf("") }
                            val shown = pickMatches(pickItems, query)
                            PickSearch(query, { query = it }, "태그 검색")

                            fun toggleTag(id: String, on: Boolean) = viewModel.update {
                                it.copy(extraCategoryIds = if (on) it.extraCategoryIds - id else it.extraCategoryIds + id)
                            }

                            pickItems.forEach { item ->
                                val choice = item.choice
                                if (choice == null) {
                                    // 그룹도 태그로 붙일 수 있음. 주 그룹으로 고른 그룹은 접고 펴기만
                                    val id = item.path.last().first
                                    if (shown?.let { id in it } ?: item.path.dropLast(1).all { it.first in opened }) {
                                        val open = id in opened || shown != null
                                        val selectable = id != draft.groupId || draft.categoryId != null
                                        val on = id in draft.extraCategoryIds
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .background(if (on) lerp(Surface, Accent, 0.08f) else Color.Transparent)
                                                .then(if (selectable) Modifier.clickable { toggleTag(id, on) } else Modifier)
                                                .padding(start = (8 + (item.path.size - 1) * 16).dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(Modifier.clickable { opened = if (open) opened - id else opened + id }.padding(4.dp)) {
                                                LineIcon(if (open) IconPath.DOWN else IconPath.RIGHT, Muted, size = 11.dp)
                                            }
                                            Text(
                                                item.path.last().second, Modifier.weight(1f),
                                                color = if (selectable) Ink else Muted, fontSize = FontSizes.Body, fontWeight = FontWeight.Bold,
                                            )
                                            if (on) LineIcon(IconPath.CHECK, Accent, size = 14.dp)
                                        }
                                    }
                                } else if (choice.id != draft.categoryId && (shown?.let { choice.id in it } ?: item.path.all { it.first in opened })) {
                                    val on = choice.id in draft.extraCategoryIds
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .background(if (on) lerp(Surface, Accent, 0.08f) else Color.Transparent)
                                            .clickable { toggleTag(choice.id, on) }
                                            .padding(start = (8 + item.path.size * 16).dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CategoryMark(choice.icon, colorOf(choice.color))
                                        Text(choice.name, Modifier.weight(1f), color = Ink, fontSize = FontSizes.Body)
                                        if (on) LineIcon(IconPath.CHECK, Accent, size = 14.dp)
                                    }
                                }
                            }
                        }
                    }

                    // 하루종일·시간은 날짜와 합침. 토글은 하루에서만
                    val start = draft.startMin
                    val allDay = draft.allDay || start == null
                    Line9("날짜 및 시간", divider = false) {
                        Choice("하루", draft.dateType == DateType.DAY) {
                            // 하루를 고르면 하루종일이 기본
                            viewModel.update { it.copy(dateType = DateType.DAY, allDay = it.allDay || it.startMin == null) }
                        }
                        // 여러 구간으로 쪼개진 계획은 여기서 시간을 못 고침
                        if (draft.dateType == DateType.DAY && !draft.splitPlan) {
                            Toggle(allDay) { on ->
                                viewModel.update {
                                    if (on) {
                                        it.copy(allDay = true)
                                    } else {
                                        // 끄면 지금 시각부터 1시간
                                        val now = LocalTime.now()
                                        val from = it.startMin ?: minOf(now.hour * 60 + now.minute, 24 * 60 - 10)
                                        it.copy(allDay = false, startMin = from, endMin = it.endMin ?: minOf(from + 60, 24 * 60))
                                    }
                                }
                            }
                        }
                        Choice("기간", draft.dateType == DateType.RANGE) {
                            viewModel.update {
                                // 기간에는 시간이 없음
                                if (it.dateType == DateType.RANGE) it
                                else it.copy(dateType = DateType.RANGE, endDate = maxOf(it.date, it.endDate), allDay = true, startMin = null, endMin = null)
                            }
                        }
                        Choice("언젠가", draft.someday) { if (!draft.someday) viewModel.update { it.copy(dateType = DateType.KEEP) } }
                    }
                    val timed = draft.dateType == DateType.DAY && !allDay && start != null && !draft.splitPlan
                    when (draft.dateType) {
                        DateType.DAY -> Line9(
                            when {
                                !draft.repeating -> ""
                                draft.repeatUnit == RepeatUnit.YEARLY -> "기준일"
                                else -> "시작일"
                            },
                            divider = !timed,
                            onClick = if (timed) null else ({ picker = Picker.DATE }),
                        ) {
                            // 시간이 보이면 날짜와 시간을 따로 눌러 고름 (줄 오른쪽 끝에 맞춤)
                            Value(dateText(draft.date), onClick = if (timed) ({ picker = Picker.DATE }) else null)
                            if (timed && start != null) {
                                Row(
                                    Modifier.padding(start = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Value(clock(start)) { picker = Picker.START_TIME }
                                    Value("\u2013", Muted)
                                    Value(draft.endMin?.let(::clock) ?: "끝 시간") { picker = Picker.END_TIME }
                                }
                            }
                        }
                        DateType.RANGE -> Line9("", onClick = { picker = Picker.RANGE }) {
                            Value("${dateText(draft.date)} \u2013 ${dateText(draft.endDate)}")
                        }
                        else -> Line9("") {
                            Choice("따라오는 할일", draft.dateType == DateType.FOLLOW) { viewModel.update { it.copy(dateType = DateType.FOLLOW) } }
                            Choice("모아둔 할일", draft.dateType == DateType.KEEP) { viewModel.update { it.copy(dateType = DateType.KEEP) } }
                        }
                    }
                    if (timed) {
                        // 끝 시간을 조금씩 밀고 당기기. 누를 때마다 쌓임
                        Row(
                            Modifier.fillMaxWidth().underline(Line).padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(-30, -10, 10, 30).forEach { step ->
                                TimeChip(if (step > 0) "+$step" else "\u2212${-step}", Modifier.weight(1f), color = Ink) {
                                    viewModel.update {
                                        val from = it.startMin ?: return@update it
                                        val end = (it.endMin ?: (from + 60)) + step
                                        it.copy(endMin = end.coerceIn(minOf(from + 10, 24 * 60), 24 * 60))
                                    }
                                }
                            }
                        }
                    }
                    if (draft.dateType == DateType.DAY && draft.splitPlan) {
                        // 계획에서 색칠하다 쪼개진 시간: 여기서는 고치지 않음
                        val first = draft.blocks.first().startMin
                        val last = draft.blocks.maxOfOrNull { it.endMin ?: it.startMin } ?: first
                        Line9("시간", divider = false) {
                            Value("${clock(first)} \u2013 ${clock(last)} \u00b7 ${draft.blocks.size}구간", Ink)
                        }
                        Text(
                            "여러 구간은 계획에서 칠한 구간을 바꿔 주세요",
                            Modifier.fillMaxWidth().underline(Line).padding(bottom = 10.dp),
                            color = Muted, fontSize = FontSizes.Caption,
                        )
                    }

                    if (draft.dateType == DateType.DAY) RepeatLines(viewModel, draft) { picker = it }
                    if (!draft.someday) Line9("D-DAY로 표시") { Toggle(draft.isDday) { on -> viewModel.update { it.copy(isDday = on) } } }

                    Row(Modifier.fillMaxWidth().underline(Line).padding(vertical = 11.dp)) {
                        Text("메모", Modifier.width(72.dp), color = Muted, fontSize = FontSizes.Caption)
                        Field(
                            draft.memo, { value -> viewModel.update { it.copy(memo = value) } }, "메모 적기",
                            Modifier.weight(1f), TextStyle(color = Ink, fontSize = FontSizes.Body), singleLine = false,
                        )
                    }

                    // 세부할일
                    Column(Modifier.padding(top = 11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row {
                            Text("세부할일", Modifier.weight(1f), color = Muted, fontSize = FontSizes.Caption)
                            if (draft.subtasks.isNotEmpty()) {
                                Text(
                                    "${draft.subtasks.count { it.done }}/${draft.subtasks.size}",
                                    color = Accent, fontSize = FontSizes.Caption, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                        draft.subtasks.forEach { subtask ->
                            key(subtask.id) {
                                SubtaskLine(
                                    viewModel, subtask, color,
                                    autoFocus = subtask.id == focusSubtask,
                                    onFocused = { focusSubtask = null },
                                    onNext = { focusSubtask = viewModel.addSubtask(after = subtask.id) },
                                )
                            }
                        }
                        Text(
                            "+ 세부할일 추가",
                            Modifier.fillMaxWidth().clickable { focusSubtask = viewModel.addSubtask() }.padding(start = 23.dp, top = 6.dp, bottom = 6.dp),
                            color = Accent, fontSize = FontSizes.Caption,
                        )
                    }
                }
                // 삭제는 내용 위에 떠서 항상 아래 같은 자리에 (양옆 내용이 비지 않게 겹쳐 보임)
                if (draft.original != null) {
                    IconAction(
                        IconPath.TRASH, Bad, "할일 삭제",
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp)
                            .background(Surface, CircleShape)
                            .background(Bad.copy(alpha = 0.12f), CircleShape),
                        size = 22.dp, touch = 52.dp,
                    ) { picker = Picker.DELETE }
                }
            }
        }
    }

    when (picker) {
        Picker.DATE -> CalendarDialog(false, draft.date, draft.date, { picker = null }) { date, _ ->
            viewModel.update { it.copy(date = date, endDate = maxOf(date, it.endDate)) }
        }
        Picker.RANGE -> CalendarDialog(true, draft.date, draft.endDate, { picker = null }) { start, end ->
            viewModel.update { it.copy(date = start, endDate = end) }
        }
        Picker.UNTIL -> CalendarDialog(false, draft.repeatUntil ?: draft.date, draft.repeatUntil ?: draft.date, { picker = null }) { date, _ ->
            viewModel.update { it.copy(repeatUntil = maxOf(date, it.date)) }
        }
        Picker.MOVE -> {
            val current = draft.occurrenceDate ?: draft.date
            CalendarDialog(false, current, current, { picker = null }) { date, _ ->
                viewModel.update { it.copy(occurrenceDate = date) }
            }
        }
        Picker.START_TIME, Picker.END_TIME -> TimeSheet(
            draft.startMin, draft.endMin, picker == Picker.END_TIME, { picker = null },
        ) { start, end -> viewModel.update { it.copy(startMin = start, endMin = end) } }
        Picker.DELETE -> if (draft.occurrence != null) {
            ChoiceSheet(
                "반복 할일 삭제", { picker = null },
                listOf(
                    SheetChoice("이번만", IconPath.TRASH, Bad) {
                        picker = null
                        viewModel.skip()
                    },
                    SheetChoice("전체", IconPath.TRASH, Bad) {
                        picker = null
                        viewModel.delete()
                    },
                ),
            )
        } else {
            DeleteSheet("할일 삭제", "실행 기록은 남아요.", { picker = null }) {
                picker = null
                viewModel.delete()
            }
        }
        null -> Unit
    }
}

// 반복 (하루 할일에서만)
@Composable
private fun RepeatLines(viewModel: EditViewModel, draft: TaskDraft, open: (Picker) -> Unit) {
    Line9("반복") {
        RepeatUnit.entries.forEach { unit ->
            Choice(repeatName(unit, false), draft.repeatUnit == unit) { viewModel.setRepeat(unit) }
        }
    }
    if (draft.repeatUnit == RepeatUnit.NONE) return

    if (draft.repeatUnit == RepeatUnit.WEEKLY) {
        Row(Modifier.fillMaxWidth().underline(Line).padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            DayNames.forEachIndexed { i, name ->
                val bit = 1 shl i
                val on = draft.repeatDays and bit != 0
                Box(
                    Modifier
                        .size(32.dp)
                        .background(if (on) Accent else Color.Transparent, CircleShape)
                        // 요일은 최소 하나는 남김
                        .clickable { viewModel.update { if (it.repeatDays == bit) it else it.copy(repeatDays = it.repeatDays xor bit) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(name, color = if (on) Color.White else if (i == 6) Bad else if (i == 5) Sat else Muted, fontSize = FontSizes.Caption)
                }
            }
        }
    }
    if (draft.repeatUnit == RepeatUnit.MONTHLY) MonthDays(viewModel, draft.repeatDays)
    if (draft.repeatUnit == RepeatUnit.YEARLY) {
        Line9("음력") {
            if (draft.lunar) {
                val lunar = draft.date.toLunar()
                Value("음력 ${if (lunar.leap) "윤" else ""}${lunar.month}월 ${lunar.day}일", Muted)
            }
            Toggle(draft.lunar) { on -> viewModel.update { it.copy(lunar = on) } }
        }
    }
    Line9("끝나는 날", onClick = { open(Picker.UNTIL) }) {
        val until = draft.repeatUntil
        if (until == null) {
            Value("계속", Faint)
        } else {
            Value(dateText(until))
            CloseButton { viewModel.update { it.copy(repeatUntil = null) } }
        }
    }
    draft.occurrenceDate?.let { date ->
        Line9("이번 회차 날짜", onClick = { open(Picker.MOVE) }) { Value(dateText(date), Accent) }
    }
}

// 매월: 날짜를 여러 개 고를 수 있음. 최소 하나는 남김
@Composable
private fun MonthDays(viewModel: EditViewModel, days: Int) {
    fun toggle(bit: Int) = viewModel.update {
        if (it.repeatDays == bit) it else it.copy(repeatDays = it.repeatDays xor bit)
    }
    Column(Modifier.fillMaxWidth().underline(Line).padding(vertical = 6.dp)) {
        (1..31).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    val on = days and monthDayBit(day) != 0
                    Box(Modifier.weight(1f).height(36.dp).clickable { toggle(monthDayBit(day)) }, contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(32.dp).background(if (on) Accent else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(day.toString(), color = if (on) Color.White else Ink, fontSize = FontSizes.Caption)
                        }
                    }
                }
                // 마지막 줄(29~31) 빈 자리에 '마지막 날' 버튼
                if (week.size < 7) {
                    val on = days and LAST_DAY_BIT != 0
                    Box(
                        Modifier.weight((7 - week.size).toFloat()).height(36.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Text(
                            "마지막 날",
                            Modifier
                                .background(if (on) Accent else Surface2, CircleShape)
                                .clickable { toggle(LAST_DAY_BIT) }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            color = if (on) Color.White else Muted, fontSize = FontSizes.Caption,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubtaskLine(
    viewModel: EditViewModel,
    subtask: Subtask,
    color: Color,
    autoFocus: Boolean,
    onFocused: () -> Unit,
    onNext: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focus.requestFocus()
            onFocused()
        }
    }
    fun change(new: Subtask) = viewModel.update { d ->
        d.copy(subtasks = d.subtasks.map { if (it.id == new.id) new else it })
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Check(subtask.done, color, 13) { change(subtask.copy(done = !subtask.done)) }
        Field(
            subtask.title, { change(subtask.copy(title = it)) }, "세부할일",
            Modifier.weight(1f).focusRequester(focus),
            TextStyle(
                color = if (subtask.done) Muted else Ink,
                textDecoration = if (subtask.done) TextDecoration.LineThrough else null,
                fontSize = FontSizes.Caption,
            ),
            // 엔터: 적은 게 있으면 다음 줄, 빈 줄이면 키보드 닫기
            onNext = { if (subtask.title.isBlank()) focusManager.clearFocus() else onNext() },
        )
        CloseButton { viewModel.removeSubtask(subtask) }
    }
}

// 상자 없는 한 줄: 왼쪽 이름, 오른쪽 값
@Composable
private fun Line9(
    label: String,
    divider: Boolean = true,
    open: Boolean = false, // 펼쳐져 있으면 화살표가 아래로
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .then(if (divider) Modifier.underline(Line) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Muted, fontSize = FontSizes.Caption)
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        if (onClick != null) LineIcon(if (open) IconPath.DOWN else IconPath.RIGHT, Faint, size = 13.dp, modifier = Modifier.offset(x = 3.dp))
    }
}

@Composable
private fun Value(text: String, color: Color = Ink, onClick: (() -> Unit)? = null) {
    Text(
        text,
        if (onClick != null) Modifier.clickable(onClick = onClick).padding(vertical = 6.dp) else Modifier,
        color = color, fontSize = FontSizes.Body,
    )
}

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        Modifier
            .padding(start = 6.dp)
            .clickable(onClick = onClick)
            .then(if (selected) Modifier.underline(Accent, 1.5.dp) else Modifier)
            .padding(vertical = 5.dp),
        color = if (selected) Accent else Muted,
        fontSize = FontSizes.Caption,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
    )
}

@Composable
private fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier
            .size(width = 32.dp, height = 18.dp)
            .background(if (on) Accent else Line, CircleShape)
            .clickable { onChange(!on) },
    ) {
        Box(
            Modifier
                .offset(x = if (on) 16.dp else 2.dp, y = 2.dp)
                .size(14.dp)
                .background(Color.White, CircleShape)
                .border(0.5.dp, Line, CircleShape),
        )
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit) {
    Box(Modifier.size(28.dp).clickable(onClick = onClick), contentAlignment = Alignment.CenterEnd) {
        LineIcon(IconPath.CLOSE, Faint, size = 13.dp)
    }
}

@Composable
private fun PickSearch(query: String, onChange: (String) -> Unit, hint: String) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LineIcon(IconPath.SEARCH, Faint, size = 13.dp)
        Field(query, onChange, hint, Modifier.weight(1f), TextStyle(color = Ink, fontSize = FontSizes.Body))
        if (query.isNotEmpty()) {
            Box(Modifier.clickable { onChange("") }.padding(8.dp)) { LineIcon(IconPath.CLOSE, Faint, size = 11.dp) }
        }
    }
}

// 검색어에 맞는 그룹·카테고리와 그 윗그룹의 id. 검색어가 없으면 null (그룹 이름이 맞으면 그 아래도 경로로 걸림)
private fun pickMatches(items: List<PickItem>, query: String): Set<String>? {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return null
    return buildSet {
        items.forEach { item ->
            val choice = item.choice
            if (choice == null) {
                if (q in item.path.joinToString(" › ") { it.second }.lowercase()) addAll(item.path.map { it.first })
            } else if (q in choice.label.lowercase()) {
                add(choice.id)
                addAll(choice.groups.map { it.first })
            }
        }
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier,
    style: TextStyle,
    singleLine: Boolean = true,
    onNext: (() -> Unit)? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        textStyle = style,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(imeAction = if (onNext != null) ImeAction.Next else ImeAction.Default),
        keyboardActions = if (onNext != null) KeyboardActions(onNext = { onNext() }) else KeyboardActions.Default,
        cursorBrush = SolidColor(Accent),
        decorationBox = { field ->
            Box {
                if (value.isEmpty()) Text(hint, color = Faint, fontSize = style.fontSize)
                field()
            }
        },
    )
}

private fun Modifier.underline(color: Color, width: Dp = 1.dp) = drawBehind {
    drawRect(color, Offset(0f, size.height - width.toPx()), Size(size.width, width.toPx()))
}

// 시작·끝을 한 시트에서. 시작을 바꾸면 길이는 그대로, 처음 고르면 1시간
// 위: 시작·끝 한 줄, 아래: 오전/오후가 숫자 왼쪽에 있는 12시간제 시계 (50% 높이 안에 들어가게 작게)
@Composable
private fun TimeSheet(startMin: Int?, endMin: Int?, endFirst: Boolean, onClose: () -> Unit, onPick: (Int, Int) -> Unit) {
    var start by remember { mutableStateOf(startMin ?: 9 * 60) }
    var length by remember {
        mutableStateOf(if (startMin != null && endMin != null && endMin > startMin) endMin - startMin else 60)
    }
    var onEnd by remember { mutableStateOf(endFirst) }
    val end = (start + length).coerceIn(0, 24 * 60)
    ModalSheet(
        "시간",
        onClose,
        action = {
            SheetCheck("확인") {
                // 끝이 시작보다 이르면 시작 10분 뒤로 (자정 넘기기는 아직 안 됨)
                onPick(start, minOf(start + maxOf(length, 10), 24 * 60))
                onClose()
            }
        },
        scroll = false,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeTab("시작", start, !onEnd, Modifier.weight(1f)) { onEnd = false }
            TimeTab("끝", end, onEnd, Modifier.weight(1f)) { onEnd = true }
        }
        // 숫자와 시계를 한 묶음으로 탭 아래 남은 공간의 세로 가운데에. 시작↔끝을 바꾸면 시계는 시(時) 고르기부터 다시
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            key(onEnd) {
                Clock(if (onEnd) end else start) { picked ->
                    if (!onEnd) start = picked
                    // 끝에서 00:00 은 24:00
                    else length = (if (picked == 0) 24 * 60 else picked) - start
                }
            }
        }
    }
}

private enum class ClockMode { HOUR, MINUTE }

private val DialSize = 184.dp
private val DialNumberRadius = 70.dp

// 12시간제 시계. 숫자 왼쪽에 오전·오후, 숫자를 누르면 시/분 고르기가 바뀌고, 시계를 누르거나 끌어서 고름 (시를 고르면 분으로 넘어감)
@Composable
private fun Clock(minutes: Int, onChange: (Int) -> Unit) {
    var mode by remember { mutableStateOf(ClockMode.HOUR) }
    val value = minutes % (24 * 60)
    val hour24 = value / 60
    val minute = value % 60
    val pm = hour24 >= 12
    val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
    val accentSoft = Accent.copy(alpha = 0.12f)

    // 끌고 있는 동안에도 최신 값으로 계산하려고
    val modeNow by androidx.compose.runtime.rememberUpdatedState(mode)
    val valueNow by androidx.compose.runtime.rememberUpdatedState(value)
    val changeNow by androidx.compose.runtime.rememberUpdatedState(onChange)
    fun pickAt(pos: Offset, width: Int, height: Int) {
        val dx = pos.x - width / 2f
        val dy = pos.y - height / 2f
        var deg = Math.toDegrees(Math.atan2(dx.toDouble(), -dy.toDouble()))
        if (deg < 0) deg += 360.0
        val h = valueNow / 60
        val m = valueNow % 60
        if (modeNow == ClockMode.HOUR) {
            val index = Math.round(deg / 30.0).toInt() % 12
            changeNow((index + if (h >= 12) 12 else 0) * 60 + m)
        } else {
            changeNow(h * 60 + Math.round(deg / 6.0).toInt() % 60)
        }
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // 시 : 분 (가운데). 오전/오후는 아래 시계 판 한가운데에 있음
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClockDigits("%02d".format(hour12), mode == ClockMode.HOUR, accentSoft) { mode = ClockMode.HOUR }
            Text(":", color = Muted, fontSize = FontSizes.Display)
            ClockDigits("%02d".format(minute), mode == ClockMode.MINUTE, accentSoft) { mode = ClockMode.MINUTE }
        }

        Box(
            Modifier
                .padding(top = 10.dp)
                .size(DialSize)
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        pickAt(pos, size.width, size.height)
                        if (modeNow == ClockMode.HOUR) mode = ClockMode.MINUTE
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { pos -> pickAt(pos, size.width, size.height) },
                        onDragEnd = { if (modeNow == ClockMode.HOUR) mode = ClockMode.MINUTE },
                    ) { change, _ ->
                        change.consume()
                        pickAt(change.position, size.width, size.height)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val handDeg = if (mode == ClockMode.HOUR) (hour24 % 12) * 30.0 else minute * 6.0
            Canvas(Modifier.fillMaxSize()) {
                val c = center
                drawCircle(Surface2, size.minDimension / 2, c)
                val rad = Math.toRadians(handDeg)
                val reach = DialNumberRadius.toPx()
                val tip = Offset(c.x + (reach * Math.sin(rad)).toFloat(), c.y - (reach * Math.cos(rad)).toFloat())
                drawLine(Accent, c, tip, strokeWidth = 2.dp.toPx())
                drawCircle(Accent, 3.dp.toPx(), c)
                drawCircle(Accent, 17.dp.toPx(), tip)
            }
            repeat(12) { i ->
                val rad = Math.toRadians(i * 30.0)
                val label = if (mode == ClockMode.HOUR) (if (i == 0) 12 else i).toString() else "%02d".format(i * 5)
                val selected = if (mode == ClockMode.HOUR) i == hour24 % 12 else i * 5 == minute
                Box(
                    Modifier
                        .offset(x = (DialNumberRadius.value * Math.sin(rad)).dp, y = (-DialNumberRadius.value * Math.cos(rad)).dp)
                        .size(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (selected) Color.White else Ink, fontSize = FontSizes.Body)
                }
            }
            // 오전/오후: 시계 판 한가운데 (바늘 뿌리 위)
            Column(Modifier.size(width = 48.dp, height = 40.dp).clip(RoundedCornerShape(8.dp)).background(Surface).border(1.dp, Line, RoundedCornerShape(8.dp))) {
                listOf("오전" to false, "오후" to true).forEach { (label, isPm) ->
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(if (pm == isPm) accentSoft else Color.Transparent)
                            .clickable { if (pm != isPm) onChange(if (pm) value - 12 * 60 else value + 12 * 60) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (pm == isPm) Accent else Muted, fontSize = FontSizes.Caption, fontWeight = if (pm == isPm) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockDigits(text: String, selected: Boolean, selectedBg: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 56.dp, height = 44.dp)
            .background(if (selected) selectedBg else Surface2, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) Accent else Ink, fontSize = FontSizes.Display, fontWeight = FontWeight.SemiBold)
    }
}

// 시작/끝 한 줄 칸: 이름과 시간이 가로로
@Composable
private fun TimeTab(label: String, minutes: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .clickable(onClick = onClick)
            .underline(if (selected) Accent else Line, 2.dp)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (selected) Accent else Muted, fontSize = FontSizes.Caption)
        Text(
            clock(minutes), Modifier.padding(start = 8.dp),
            color = if (selected) Accent else Ink, fontSize = FontSizes.Heading, fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun TimeChip(
    text: String,
    modifier: Modifier,
    selected: Boolean = false,
    color: Color = Muted,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(28.dp)
            .background(if (selected) Accent.copy(alpha = 0.08f) else Color.Transparent, CircleShape)
            .border(1.dp, if (selected) Accent else Line, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) Accent else color, fontSize = FontSizes.Caption)
    }
}

// 올해가 아니면 연도도 보여 줌
private fun dateText(date: LocalDate): String {
    val year = if (date.year == LocalDate.now().year) "" else "${date.year}."
    return "$year${date.monthValue}.${date.dayOfMonth} ${DayNames[date.dayOfWeek.value - 1]}요일"
}

private fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)
