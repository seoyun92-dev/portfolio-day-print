package dev.seoyun.dayprint.ui.drawer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.Category
import dev.seoyun.dayprint.data.Group
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconAction
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.colorOf

// ☰ 서랍: 그룹 › (2차 그룹) › 카테고리. 연필을 누르면 편집 모드.
// 편집 모드에서는 항목을 눌러 고른 뒤 위쪽 ▲▼로 순서를 바꿈
@Composable
fun GroupDrawer(viewModel: GroupViewModel, open: Boolean, onCategory: (Category) -> Unit) {
    val data by viewModel.data.collectAsState()
    var editing by rememberSaveable { mutableStateOf(false) }
    var flipped by rememberSaveable { mutableStateOf(listOf<String>()) } // 기본값과 반대로 바꾼 그룹 (1차는 펼침, 2차는 접힘이 기본)
    var form by remember { mutableStateOf<Form?>(null) }
    var deleting by remember { mutableStateOf<Form?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) } // 순서를 옮길 항목의 id
    var before by remember { mutableStateOf<GroupData?>(null) } // 편집을 시작할 때의 모습
    var asking by remember { mutableStateOf(false) } // 저장할지 묻는 중
    val finish = {
        editing = false
        selected = null
        before = null
        asking = false
    }
    // 편집 중에 서랍을 닫으면, 바뀐 게 있을 때만 묻기
    LaunchedEffect(open) {
        if (!open && editing) {
            if (before?.let(viewModel::changed) == true) asking = true else finish()
        }
    }

    ModalDrawerSheet(Modifier.width(292.dp).fillMaxHeight(), drawerContainerColor = Surface) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("그룹 · 카테고리", Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (editing) {
                    val group = data.groups.firstOrNull { it.id == selected }
                    val category = data.categories.firstOrNull { it.id == selected }
                    // 고른 항목이 그 방향으로 더 갈 수 있을 때만 진하게. 같은 묶음 안에서만 움직임
                    val siblings = when {
                        group != null -> data.groups.filter { it.parentId == group.parentId }.map { it.id }
                        category != null -> data.categories.filter { it.groupId == category.groupId }.map { it.id }
                        else -> emptyList()
                    }
                    val index = siblings.indexOf(selected)
                    fun move(step: Int) {
                        group?.let { viewModel.moveGroup(it, step) }
                        category?.let { viewModel.moveCategory(it, step) }
                    }
                    IconAction(IconPath.UP, if (index > 0) Ink else Faint, "위로", size = 18.dp, touch = 36.dp) { move(-1) }
                    IconAction(IconPath.DOWN, if (index >= 0 && index < siblings.lastIndex) Ink else Faint, "아래로", size = 18.dp, touch = 36.dp) { move(1) }
                    IconAction(IconPath.CHECK, Accent, "완료", size = 20.dp, touch = 36.dp) { finish() }
                } else {
                    IconAction(IconPath.PENCIL, Accent, "편집", size = 17.dp, touch = 36.dp) {
                        before = data
                        editing = true
                    }
                }
            }

            Column(Modifier.padding(top = 8.dp).verticalScroll(rememberScrollState())) {
                @Composable
                fun CategoryLine(category: Category, level: Int) {
                    TreeLine(
                        level = level,
                        heart = { Heart(listOf(colorOf(category.color))) },
                        name = category.name,
                        selected = editing && selected == category.id,
                        onClick = if (editing) {
                            { selected = if (selected == category.id) null else category.id }
                        } else {
                            { onCategory(category) }
                        },
                    ) {
                        if (editing) {
                            EditIcon(IconPath.PENCIL, "수정") { form = Form(category = category, isCategory = true, parentId = category.groupId) }
                            EditIcon(IconPath.CLOSE, "삭제", Bad) { deleting = Form(category = category, isCategory = true, parentId = category.groupId) }
                        } else {
                            Count(data.openCounts[category.id] ?: 0)
                        }
                    }
                }

                @Composable
                fun GroupLine(group: Group, level: Int) {
                    val children = data.groups.filter { it.parentId == group.id }
                    val own = data.categories.filter { it.groupId == group.id }
                    val all = data.categories.filter { c -> c.groupId == group.id || children.any { it.id == c.groupId } }
                    val open = (group.parentId == null) != (group.id in flipped)
                    val toggle = { flipped = if (group.id in flipped) flipped - group.id else flipped + group.id }
                    TreeLine(
                        level = level,
                        fold = open,
                        onFold = toggle,
                        heart = { Heart(all.map { it.color }.distinct().take(4).map(::colorOf).ifEmpty { listOf(colorOf(null)) }) },
                        name = group.name,
                        bold = true,
                        selected = editing && selected == group.id,
                        onClick = if (editing) {
                            { selected = if (selected == group.id) null else group.id }
                        } else {
                            toggle
                        },
                    ) {
                        if (editing) {
                            EditIcon(IconPath.PENCIL, "수정") { form = Form(group = group, isCategory = false, parentId = group.parentId) }
                            EditIcon(IconPath.PLUS, "안에 추가", Accent) {
                                if (!open) toggle() // 새로 넣은 것이 보이게
                                form = Form(isCategory = true, parentId = group.id, canChooseKind = group.parentId == null)
                            }
                            // '기타' 그룹은 지울 수 없음
                            if (group.isRoutine && group.parentId == null) {
                                Box(Modifier.size(30.dp))
                            } else {
                                EditIcon(IconPath.CLOSE, "삭제", Bad) { deleting = Form(group = group, isCategory = false, parentId = group.parentId) }
                            }
                        } else {
                            Count(all.sumOf { data.openCounts[it.id] ?: 0 })
                        }
                    }
                    if (open) {
                        // 2차 그룹은 한 단계까지
                        if (level == 0) children.forEach { GroupLine(it, 1) }
                        own.forEach { CategoryLine(it, level + 1) }
                    }
                }

                data.groups.filter { it.parentId == null }.forEach { GroupLine(it, 0) }

                if (editing) {
                    Row(
                        Modifier.fillMaxWidth().clickable { form = Form(isCategory = false, parentId = null) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LineIcon(IconPath.PLUS, Accent, size = 14.dp)
                        Text("그룹 추가", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    form?.let { target ->
        val group = target.group
        // 새로 만들 때와 '기타' 그룹은 삭제 없음
        val removable = target.category != null || (group != null && !(group.isRoutine && group.parentId == null))
        FormSheet(target, data, viewModel, onDelete = if (removable) ({ deleting = target }) else null) { form = null }
    }

    if (asking) {
        AlertDialog(
            // 바깥을 누르면 아무것도 정하지 않음. 서랍을 다시 열면 편집 중 그대로
            onDismissRequest = { asking = false },
            title = { Text("수정한 내용을 저장할까요?", fontSize = 16.sp) },
            confirmButton = { TextButton({ finish() }) { Text("저장", color = Accent) } },
            dismissButton = {
                TextButton({
                    before?.let(viewModel::restore)
                    finish()
                }) { Text("되돌리기", color = Muted) }
            },
            containerColor = Surface,
        )
    }

    deleting?.let { target ->
        val name = target.group?.name ?: target.category?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("'$name' 삭제", fontSize = 16.sp) },
            text = {
                Text(
                    (if (target.group != null) "안에 있는 2차 그룹·카테고리도 함께 삭제돼요. " else "") +
                        "할일은 남고 '카테고리 없음'이 돼요. 지난 시간 기록의 이름·색도 사라져요.",
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                IconAction(IconPath.TRASH, Bad, "삭제") {
                    target.group?.let(viewModel::deleteGroup)
                    target.category?.let(viewModel::deleteCategory)
                    deleting = null
                    form = null
                }
            },
            dismissButton = { IconAction(IconPath.CLOSE, Muted, "취소") { deleting = null } },
            containerColor = Surface,
        )
    }
}

@Composable
private fun TreeLine(
    level: Int,
    heart: @Composable () -> Unit,
    name: String,
    onClick: (() -> Unit)?,
    fold: Boolean? = null, // null 이면 접기 화살표 없음 (카테고리)
    onFold: () -> Unit = {},
    bold: Boolean = false,
    selected: Boolean = false,
    end: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .background(if (selected) Accent.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(8.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = (level * 18).dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(20.dp).then(if (fold != null) Modifier.clickable(onClick = onFold) else Modifier), contentAlignment = Alignment.Center) {
            if (fold != null) LineIcon(if (fold) IconPath.DOWN else IconPath.RIGHT, Muted, size = 11.dp)
        }
        heart()
        Text(
            name, Modifier.weight(1f), color = Ink, fontSize = 13.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        // 편집 아이콘은 서로 붙여서
        Row(verticalAlignment = Alignment.CenterVertically) { end() }
    }
}

@Composable
private fun EditIcon(path: String, label: String, color: Color = Muted, onClick: () -> Unit) {
    IconAction(path, color, label, size = 14.dp, touch = 30.dp, onClick = onClick)
}

@Composable
private fun Count(count: Int) {
    if (count > 0) Text("$count", color = Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
}
