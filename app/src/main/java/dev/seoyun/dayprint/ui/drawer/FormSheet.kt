package dev.seoyun.dayprint.ui.drawer

import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.Category
import dev.seoyun.dayprint.data.Group
import dev.seoyun.dayprint.ui.common.AppSheet
import dev.seoyun.dayprint.ui.common.ColorPicker
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconAction
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.RibbonTag
import dev.seoyun.dayprint.ui.today.colorOf
import dev.seoyun.dayprint.ui.today.groupTags

// 추가·수정 시트에 넘기는 값. group·category 가 모두 null 이면 새로 만들기
internal data class Form(
    val group: Group? = null,
    val category: Category? = null,
    val isCategory: Boolean,
    val parentId: String?, // 카테고리: 소속 그룹, 그룹: 상위 그룹
    val canChooseKind: Boolean = false,
)

private const val DefaultColor = "#E04848" // 새 카테고리·그룹의 처음 색

private val LabelWidth = 72.dp // 값·리본이 시작하는 세로선

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormSheet(
    form: Form,
    data: GroupData,
    viewModel: GroupViewModel,
    onDelete: (() -> Unit)?, // null 이면 삭제 버튼 없음
    onClose: () -> Unit,
) {
    val isNew = form.group == null && form.category == null
    var isCategory by remember { mutableStateOf(form.isCategory) }
    var name by remember { mutableStateOf(form.group?.name ?: form.category?.name.orEmpty()) }
    var parentId by remember { mutableStateOf(form.parentId) }
    var parentsOpen by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf(setOf<String>()) } // 펼친 1차 그룹

    var paintable by remember { mutableStateOf(form.category?.paintable ?: false) }
    var icon by remember { mutableStateOf(form.category?.icon.orEmpty()) }
    var color by remember { mutableStateOf(form.category?.color ?: form.group?.color ?: DefaultColor) }

    // 그룹으로 고를 수 있는 것
    val top = data.groups.filter { it.parentId == null }
    val parents: List<Pair<String?, String>> = when {
        isCategory -> top.flatMap { group ->
            listOf(group.id to group.name) +
                data.groups.filter { it.parentId == group.id }.map { it.id to "${group.name} › ${it.name}" }
        }
        // 2차 그룹을 가진 그룹은 다른 그룹 안으로 못 옮김
        form.group != null && data.groups.any { it.parentId == form.group.id } ->
            emptyList()
        form.group != null -> listOf(null to "없음 (맨 위)") + top.filter { it.id != form.group.id }.map { it.id to it.name }
        else -> emptyList() // 새 그룹은 누른 자리에 바로 만듦
    }
    val kind = if (isCategory) "카테고리" else if (parentId != null) "2차 그룹" else "그룹"
    val canSave = name.isNotBlank() && (!isCategory || parentId != null)

    AppSheet(onClose) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.95f).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(IconPath.CLOSE, Muted, "취소", Modifier.offset(x = (-15).dp), onClick = onClose)
                Text(
                    if (isNew) "$kind 추가" else "$kind 수정",
                    Modifier.weight(1f).padding(horizontal = 12.dp),
                    fontSize = FontSizes.Title, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
                IconAction(IconPath.CHECK, if (canSave) Accent else Faint, "저장", Modifier.offset(x = 13.dp), enabled = canSave, size = 24.dp) {
                    val parent = parentId
                    if (!isCategory) {
                        viewModel.saveGroup(form.group, name, parent, color)
                    } else if (parent != null) {
                        viewModel.saveCategory(form.category, name, color, parent, paintable, icon)
                    }
                    onClose()
                }
            }

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().underline(Accent, 1.5f).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 칠하기를 체크하면 하트 대신 카드에 보일 아이콘을 직접 입력 (이모지·글자 아무거나)
                    if (paintable && isCategory) {
                        Box(
                            Modifier.padding(end = 10.dp).size(34.dp).border(1.dp, Line, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicTextField(
                                value = icon,
                                onValueChange = { icon = it.take(4) },
                                singleLine = true,
                                textStyle = TextStyle(color = Ink, fontSize = FontSizes.Heading, textAlign = TextAlign.Center),
                                cursorBrush = SolidColor(Accent),
                                modifier = Modifier.width(28.dp),
                                decorationBox = { field ->
                                    Box(contentAlignment = Alignment.Center) {
                                        if (icon.isEmpty()) Text("＋", color = Faint, fontSize = FontSizes.Heading)
                                        field()
                                    }
                                },
                            )
                        }
                    } else {
                        Box(Modifier.padding(end = 10.dp)) { Heart(listOf(colorOf(color)), size = 20.dp) }
                    }
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(color = Ink, fontSize = FontSizes.Heading, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(Accent),
                        decorationBox = { field ->
                            Box {
                                if (name.isEmpty()) Text("$kind 이름", color = Faint, fontSize = FontSizes.Heading)
                                field()
                            }
                        },
                    )
                }

                if (form.canChooseKind) {
                    FieldLine("종류") {
                        Pick("카테고리", isCategory) { isCategory = true }
                        Pick("2차 그룹", !isCategory) { isCategory = false }
                    }
                }

                if (parents.isNotEmpty()) {
                    FieldLine(if (isCategory) "그룹" else "상위 그룹", onClick = { parentsOpen = !parentsOpen }) {
                        Text(parents.firstOrNull { it.first == parentId }?.second ?: "없음", Modifier.weight(1f), color = Ink, fontSize = FontSizes.Body)
                        LineIcon(if (parentsOpen) IconPath.DOWN else IconPath.RIGHT, Faint, size = 13.dp)
                    }
                    if (parentsOpen) {
                        Column(Modifier.fillMaxWidth().underline(Line).padding(vertical = 4.dp)) {
                            parents.forEach { (id, label) ->
                                val group = data.groups.firstOrNull { it.id == id }
                                val above = group?.parentId
                                // 2차 그룹은 위의 1차 그룹을 펼쳤거나 지금 고른 것일 때만
                                if (above == null || above in opened || id == parentId) {
                                    val foldable = isCategory && above == null && data.groups.any { it.parentId == id }
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .background(if (id == parentId) lerp(Surface, Accent, 0.08f) else Color.Transparent)
                                            .clickable {
                                                parentId = id
                                                parentsOpen = false
                                            }
                                            .padding(start = if (above != null) 16.dp else 0.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier.size(36.dp).then(
                                                if (foldable && id != null) {
                                                    Modifier.clickable { opened = if (id in opened) opened - id else opened + id }
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (foldable) LineIcon(if (id in opened) IconPath.DOWN else IconPath.RIGHT, Muted, size = 11.dp)
                                        }
                                        Text(if (above != null) group.name else label, color = Ink, fontSize = FontSizes.Body)
                                    }
                                }
                            }
                        }
                    }
                }

                // 체크하면 일 보기 칠하기 팔레트에 이 카테고리가 나와 할일 없이 바로 칠할 수 있음 (식사·수면 등)
                if (isCategory) {
                    FieldLine("칠하기", onClick = { paintable = !paintable }) {
                        Box(
                            Modifier
                                .size(20.dp)
                                .background(if (paintable) Accent else Color.Transparent, RoundedCornerShape(6.dp))
                                .border(1.5.dp, if (paintable) Accent else Faint, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (paintable) LineIcon(IconPath.CHECK, Color.White, size = 14.dp, strokeWidth = 2.6f)
                        }
                        Text("할일 없이 바로 칠하기", Modifier.padding(start = 10.dp), color = Ink, fontSize = FontSizes.Body)
                    }
                }

                run {
                    FieldLine("색", divider = false) {
                        // 카드에 달리는 리본과 #그룹 미리 보기. 그룹은 카테고리 없이 쓸 때 리본이 되고, 위의 1차 그룹이 #그룹으로 남음
                        val group = data.groups.firstOrNull { it.id == parentId }
                        RibbonTag(name.ifBlank { "이름" }, colorOf(color))
                        Text(
                            if (isCategory) groupTags(data.groups.firstOrNull { it.id == group?.parentId }?.name, group?.name) else groupTags(group?.name),
                            Modifier.weight(1f).padding(start = 8.dp),
                            color = Faint, fontSize = FontSizes.Small, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }

                    ColorPicker(color, { color = it }, Modifier.padding(top = 12.dp))
                }
            }

            // 삭제는 할일 수정 시트와 같은 자리·모양
            if (onDelete != null) {
                IconAction(
                    IconPath.TRASH, Bad, "$kind 삭제",
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 8.dp, bottom = 16.dp)
                        .background(Bad.copy(alpha = 0.12f), CircleShape),
                    size = 22.dp, touch = 52.dp, onClick = onDelete,
                )
            }
        }
    }
}

// 왼쪽 이름 칸 + 오른쪽 값
@Composable
private fun FieldLine(
    label: String,
    divider: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .then(if (divider) Modifier.underline(Line) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.width(LabelWidth), color = Muted, fontSize = FontSizes.Body)
        content()
    }
}

@Composable
private fun Pick(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        Modifier
            .padding(end = 16.dp)
            .clickable(onClick = onClick)
            .then(if (selected) Modifier.underline(Accent, 1.5f) else Modifier)
            .padding(vertical = 5.dp),
        color = if (selected) Accent else Muted,
        fontSize = FontSizes.Body,
    )
}

private fun Modifier.underline(color: Color, width: Float = 1f) = drawBehind {
    val line = width.dp.toPx()
    drawRect(color, Offset(0f, size.height - line), Size(size.width, line))
}
