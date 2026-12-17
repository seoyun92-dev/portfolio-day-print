package dev.seoyun.dayprint.ui.today

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import dev.seoyun.dayprint.ui.common.AppSheet
import dev.seoyun.dayprint.ui.common.IconAction
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.common.LocalPaintCategory
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.FontSizes
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface

// 왼쪽 시간 열(시작·끝 글자와 점)이 들어갈 만큼의 최소 높이
private val CatCardMinHeight = 72.dp

private fun clock(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

// 할일 없이 카테고리만으로 칠한 블록 카드: 점선 테두리, 왼쪽부터 아이콘 · 카테고리 · 제목 (제목은 눌러서 적음)
@Composable
internal fun CatCard(cat: CatBlock, glow: Boolean, onClick: () -> Unit) {
    val color = colorOf(cat.category?.color)
    val radius = with(LocalDensity.current) { 12.dp.toPx() }
    val paintCategory = LocalPaintCategory.current
    var painting by remember { mutableStateOf(false) } // 붓을 눌러 계획·실행 중 고르는 중
    LaunchedEffect(painting) {
        if (painting) {
            delay(4000) // 고르지 않으면 붓으로 돌아감
            painting = false
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = CatCardMinHeight)
            // clip 을 꺼야 왼쪽으로 걸친 리본이 안 잘림
            .then(if (glow) Modifier.shadow(10.dp, RoundedCornerShape(12.dp), clip = false, ambientColor = color, spotColor = color) else Modifier)
            .drawBehind {
                // 할일 카드와 구별되게 점선 테두리 (카테고리 색)
                val line = 1.5.dp.toPx()
                drawRoundRect(
                    Surface, cornerRadius = CornerRadius(radius),
                )
                drawRoundRect(
                    color, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(radius),
                    style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))),
                )
            }
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        // 아이콘 - 카테고리 - 제목 (제목이 없으면 카테고리까지만)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // 사용자가 입력한 아이콘. 비었으면 카테고리 색 하트
            val icon = cat.category?.icon.orEmpty()
            if (icon.isNotEmpty()) Text(icon, fontSize = FontSizes.Heading, maxLines = 1) else Heart(listOf(color), size = 20.dp)
            Text(
                cat.category?.name ?: "카테고리 없음",
                color = lerp(Ink, color, 0.55f), fontSize = FontSizes.Title, fontWeight = FontWeight.Bold, maxLines = 1,
            )
            if (cat.block.title.isNotEmpty()) {
                Text(cat.block.title, Modifier.weight(1f), color = Muted, fontSize = FontSizes.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Spacer(Modifier.weight(1f))
            }
            // 칠하기: 붓을 누르면 그 자리에 계획·실행 아이콘이 나와 고른 쪽 일 보기로 (할일 카드와 같음)
            val id = cat.category?.id
            if (id != null) {
                if (painting) {
                    Box(Modifier.offset(x = 6.5.dp).size(28.dp).clickable {
                        painting = false
                        paintCategory(id, cat.block.id, cat.block.date, BlockKind.PLAN)
                    }, contentAlignment = Alignment.Center) { LineIcon(IconPath.CLOCK, Accent, size = 15.dp) }
                    Box(Modifier.offset(x = 6.5.dp).size(28.dp).clickable {
                        painting = false
                        paintCategory(id, cat.block.id, cat.block.date, BlockKind.DONE)
                    }, contentAlignment = Alignment.Center) { LineIcon(IconPath.CHECK_CIRCLE, Accent, size = 15.dp) }
                } else {
                    Box(Modifier.offset(x = 6.5.dp).size(28.dp).clickable { painting = true }, contentAlignment = Alignment.Center) {
                        LineIcon(IconPath.BRUSH, Muted, size = 15.dp)
                    }
                }
            }
        }
    }
}

// 카테고리 카드를 눌렀을 때: 제목 적기, 삭제. 시간은 일 보기에서 칠해서 고침
@Composable
internal fun CatBlockSheet(cat: CatBlock, viewModel: TodayViewModel, onClose: () -> Unit) {
    var title by remember { mutableStateOf(cat.block.title) }
    val color = colorOf(cat.category?.color)
    AppSheet(onClose) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(IconPath.CLOSE, Muted, "취소", Modifier.offset(x = (-15).dp), onClick = onClose)
                Text(
                    "${clock(cat.block.startMin)}–${clock(cat.block.endMin ?: cat.block.startMin)}",
                    Modifier.weight(1f).padding(horizontal = 12.dp),
                    fontSize = FontSizes.Title, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
                IconAction(IconPath.CHECK, Accent, "저장", Modifier.offset(x = 13.dp), size = 24.dp) {
                    viewModel.setBlockTitle(cat.block, title)
                    onClose()
                }
            }
            Box(Modifier.padding(top = 4.dp, bottom = 12.dp)) { RibbonTag(cat.category?.name ?: "카테고리 없음", color, Modifier.offset(x = (-8).dp)) }
            Row(
                Modifier.fillMaxWidth().drawBehind { drawRect(Accent, Offset(0f, size.height - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx())) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = FontSizes.Heading, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(Accent),
                    decorationBox = { field ->
                        Box {
                            if (title.isEmpty()) Text("제목 (선택)", color = Faint, fontSize = FontSizes.Heading)
                            field()
                        }
                    },
                )
            }
            IconAction(
                IconPath.TRASH, Bad, "삭제",
                Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp).background(Bad.copy(alpha = 0.12f), CircleShape),
                size = 22.dp, touch = 52.dp,
            ) {
                viewModel.deleteBlock(cat.block)
                onClose()
            }
        }
    }
}
