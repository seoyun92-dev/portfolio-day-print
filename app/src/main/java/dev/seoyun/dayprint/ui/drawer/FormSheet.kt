package dev.seoyun.dayprint.ui.drawer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.data.Category
import dev.seoyun.dayprint.data.Group
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconAction
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.KeepSheetStill
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.colorOf

// 추가·수정 시트에 넘기는 값. group·category 가 모두 null 이면 새로 만들기
internal data class Form(
    val group: Group? = null,
    val category: Category? = null,
    val isCategory: Boolean,
    val parentId: String?, // 카테고리: 소속 그룹, 그룹: 상위 그룹
    val canChooseKind: Boolean = false,
)

private val Presets = listOf(
    "#E04848", "#E8713A", "#E8A93A", "#C9A800", "#8DB33A", "#00A45E", "#2FA37A", "#2BA6A6",
    "#3A9BC8", "#4A5FD0", "#7B4FE0", "#D13EC0", "#D9619A", "#9A7B4F", "#5B6B8C", "#404040",
)

private val LabelWidth = 72.dp // 값·리본이 시작하는 세로선

private fun hsvOf(hex: String) = FloatArray(3).also { android.graphics.Color.colorToHSV(colorOf(hex).toArgb(), it) }

private fun hexOf(h: Float, s: Float, v: Float) =
    "#%06X".format(0xFFFFFF and android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))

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

    var color by remember { mutableStateOf(form.category?.color ?: Presets.first()) }
    // 색상 값은 따로 들고 있음: 검정·흰색에서 색상이 0 으로 돌아가지 않게
    var hue by remember { mutableFloatStateOf(hsvOf(color)[0]) }
    var sat by remember { mutableFloatStateOf(hsvOf(color)[1]) }
    var bright by remember { mutableFloatStateOf(hsvOf(color)[2]) }
    var typed by remember { mutableStateOf<String?>(null) } // 색 코드를 적는 중
    val pick = { hex: String ->
        val hsv = hsvOf(hex)
        hue = hsv[0]
        sat = hsv[1]
        bright = hsv[2]
        color = hex.uppercase()
        typed = null
    }

    // 그룹으로 고를 수 있는 것
    val top = data.groups.filter { it.parentId == null }
    val parents: List<Pair<String?, String>> = when {
        isCategory -> top.flatMap { group ->
            listOf(group.id to group.name) +
                data.groups.filter { it.parentId == group.id }.map { it.id to "${group.name} › ${it.name}" }
        }
        // 2차 그룹을 가진 그룹과 '기타'는 다른 그룹 안으로 못 옮김
        form.group != null && (data.groups.any { it.parentId == form.group.id } || (form.group.isRoutine && form.group.parentId == null)) ->
            emptyList()
        form.group != null -> listOf(null to "없음 (맨 위)") + top.filter { it.id != form.group.id }.map { it.id to it.name }
        else -> emptyList() // 새 그룹은 누른 자리에 바로 만듦
    }
    val kind = if (isCategory) "카테고리" else if (parentId != null) "2차 그룹" else "그룹"
    val canSave = name.isNotBlank() && (!isCategory || parentId != null)

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.95f).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(IconPath.CLOSE, Muted, "취소", Modifier.offset(x = (-15).dp), onClick = onClose)
                Text(
                    if (isNew) "$kind 추가" else "$kind 수정",
                    Modifier.weight(1f).padding(horizontal = 12.dp),
                    fontSize = 14.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
                IconAction(IconPath.CHECK, if (canSave) Accent else Faint, "저장", Modifier.offset(x = 13.dp), enabled = canSave, size = 24.dp) {
                    val parent = parentId
                    if (!isCategory) {
                        viewModel.saveGroup(form.group, name, parent)
                    } else if (parent != null) {
                        viewModel.saveCategory(form.category, name, color, parent)
                    }
                    onClose()
                }
            }

            Column(Modifier.weight(1f).nestedScroll(KeepSheetStill).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().underline(Accent, 1.5f).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isCategory) {
                        Box(Modifier.padding(end = 10.dp)) { Heart(listOf(colorOf(color)), size = 20.dp) }
                    }
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(Accent),
                        decorationBox = { field ->
                            Box {
                                if (name.isEmpty()) Text("$kind 이름", color = Faint, fontSize = 18.sp)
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
                        Text(parents.firstOrNull { it.first == parentId }?.second ?: "없음", Modifier.weight(1f), color = Ink, fontSize = 13.5.sp)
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
                                        Text(if (above != null) group.name else label, color = Ink, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                if (isCategory) {
                    FieldLine("색", divider = false) {
                        // 카드에 달리는 리본 미리 보기 (두 줄)
                        val group = data.groups.firstOrNull { it.id == parentId }
                        val path = listOfNotNull(data.groups.firstOrNull { it.id == group?.parentId }?.name, group?.name).joinToString(" › ")
                        Column(Modifier.background(colorOf(color), Ribbon).padding(start = 10.dp, end = 20.dp, top = 3.dp, bottom = 3.dp)) {
                            if (path.isNotEmpty()) {
                                Text(path, color = Color.White.copy(alpha = 0.85f), fontSize = 9.5.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(name.ifBlank { "이름" }, color = Color.White, fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Presets.chunked(8).forEach { line ->
                        Row(Modifier.fillMaxWidth()) {
                            line.forEach { each ->
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clickable { pick(each) }
                                        .semantics { contentDescription = each },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(Modifier.padding(top = 6.dp)) { Heart(listOf(colorOf(each)), size = 24.dp) }
                                    Box(
                                        Modifier
                                            .padding(top = 4.dp)
                                            .size(width = 16.dp, height = 2.dp)
                                            .background(if (each.equals(color, ignoreCase = true)) Accent else Color.Transparent),
                                    )
                                }
                            }
                        }
                    }

                    // 진하기(가로)·밝기(세로) 판
                    val pure = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                    Canvas(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .height(170.dp)
                            .picking { x, y ->
                                sat = x
                                bright = 1f - y
                                color = hexOf(hue, sat, bright)
                                typed = null
                            },
                    ) {
                        val radius = CornerRadius(12.dp.toPx())
                        drawRoundRect(Brush.horizontalGradient(listOf(Color.White, pure)), cornerRadius = radius)
                        drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), cornerRadius = radius)
                        knob(Offset(sat * size.width, (1f - bright) * size.height), colorOf(color), 9.dp.toPx())
                    }

                    // 색상 막대
                    Canvas(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .height(28.dp)
                            .picking { x, _ ->
                                hue = x * 359.9f
                                color = hexOf(hue, sat, bright)
                                typed = null
                            },
                    ) {
                        val bar = 16.dp.toPx()
                        drawRoundRect(
                            Brush.horizontalGradient(
                                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                            ),
                            topLeft = Offset(0f, (size.height - bar) / 2),
                            size = Size(size.width, bar),
                            cornerRadius = CornerRadius(bar / 2),
                        )
                        knob(Offset(hue / 360f * size.width, size.height / 2), pure, 10.dp.toPx())
                    }

                    FieldLine("색 코드") {
                        BasicTextField(
                            value = typed ?: color.uppercase(),
                            onValueChange = { value ->
                                val text = value.take(7)
                                val full = if (text.startsWith("#")) text else "#$text"
                                if (Regex("#[0-9a-fA-F]{6}").matches(full)) pick(full) else typed = text
                            },
                            singleLine = true,
                            textStyle = TextStyle(color = Ink, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
                            cursorBrush = SolidColor(Accent),
                        )
                    }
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

private val Ribbon = GenericShape { size, _ ->
    val tip = size.height * 0.38f
    moveTo(0f, 0f)
    lineTo(size.width - tip, 0f)
    lineTo(size.width, size.height / 2)
    lineTo(size.width - tip, size.height)
    lineTo(0f, size.height)
    close()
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
        Text(label, Modifier.width(LabelWidth), color = Muted, fontSize = 13.sp)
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
        fontSize = 13.sp,
    )
}

private fun Modifier.underline(color: Color, width: Float = 1f) = drawBehind {
    val line = width.dp.toPx()
    drawRect(color, Offset(0f, size.height - line), Size(size.width, line))
}

// 누르거나 끄는 위치를 0~1 로. 시트가 같이 끌려가지 않게 여기서 다 받음
private fun Modifier.picking(onPick: (Float, Float) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        var change = awaitFirstDown()
        while (change.pressed) {
            change.consume()
            onPick((change.position.x / size.width).coerceIn(0f, 1f), (change.position.y / size.height).coerceIn(0f, 1f))
            val id = change.id
            change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: break
        }
        change.consume()
    }
}

private fun DrawScope.knob(center: Offset, color: Color, radius: Float) {
    drawCircle(Color.Black.copy(alpha = 0.35f), radius + 1.dp.toPx(), center)
    drawCircle(Color.White, radius, center)
    drawCircle(color, radius - 2.dp.toPx(), center)
}
