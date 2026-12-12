package dev.seoyun.dayprint.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.colorOf

const val NO_CATEGORY = "" // 카테고리 없는 할일

private enum class Mark { ON, PARTIAL, OFF }

// 숨긴 것만 기억한다. 그래야 새로 만든 카테고리는 처음부터 보임
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(title: String, data: CalendarData, hidden: Set<String>, onChange: (Set<String>) -> Unit, onClose: () -> Unit) {
    val topGroups = data.groups.filter { it.parentId == null }
    val groupById = data.groups.associateBy { it.id }
    val all = data.categories.map { it.id }.toSet() + NO_CATEGORY

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                // 모두 해제 · 모두 선택
                Box(Modifier.clickable { onChange(all) }.padding(5.dp)) { CheckMark(Mark.OFF) }
                Box(Modifier.clickable { onChange(emptySet()) }.padding(5.dp)) { CheckMark(Mark.ON) }
            }

            // 카테고리가 있는 그룹만
            val tree = topGroups.map { group ->
                group to data.categories.filter { it.groupId == group.id || groupById[it.groupId]?.parentId == group.id }
            }.filter { it.second.isNotEmpty() }

            tree.forEach { (group, categories) ->
                val ids = categories.map { it.id }.toSet()
                val mark = when {
                    ids.none { it in hidden } -> Mark.ON
                    ids.all { it in hidden } -> Mark.OFF
                    else -> Mark.PARTIAL
                }
                FilterLine(group.name, mark, bold = true) {
                    onChange(if (mark == Mark.ON) hidden + ids else hidden - ids)
                }
                categories.forEach { category ->
                    val on = category.id !in hidden
                    FilterLine(category.name, if (on) Mark.ON else Mark.OFF, color = colorOf(category.color), indent = true) {
                        onChange(if (on) hidden + category.id else hidden - category.id)
                    }
                }
            }

            val on = NO_CATEGORY !in hidden
            FilterLine("카테고리 없음", if (on) Mark.ON else Mark.OFF, bold = true) {
                onChange(if (on) hidden + NO_CATEGORY else hidden - NO_CATEGORY)
            }
        }
    }
}

@Composable
private fun FilterLine(
    name: String,
    mark: Mark,
    bold: Boolean = false,
    color: Color? = null,
    indent: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = if (indent) 14.dp else 0.dp, top = 9.dp, bottom = 9.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (color != null) Heart(listOf(color))
        Text(
            name, Modifier.weight(1f),
            color = if (mark == Mark.OFF) Muted else Ink,
            fontSize = 13.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        )
        CheckMark(mark)
    }
}

@Composable
private fun CheckMark(mark: Mark) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .size(17.dp)
            .background(if (mark == Mark.OFF) Color.Transparent else Accent, shape)
            .border(1.5.dp, if (mark == Mark.OFF) Faint else Accent, shape),
        contentAlignment = Alignment.Center,
    ) {
        when (mark) {
            Mark.ON -> LineIcon(IconPath.CHECK, Color.White, size = 12.dp, strokeWidth = 3.5f)
            Mark.PARTIAL -> LineIcon(IconPath.MINUS, Color.White, size = 12.dp, strokeWidth = 3.5f)
            Mark.OFF -> Unit
        }
    }
}
