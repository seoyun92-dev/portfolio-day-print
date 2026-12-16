package dev.seoyun.dayprint.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.common.KeepSheetStill
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface

// ⑨-2 디데이 모아보기: 가까운 순. 위의 #카테고리에 형광펜을 그어 골라 봄. 핀 꽂은 하나가 머리말에 뜸. 줄을 누르면 그 할일 수정
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DdaySheet(state: TodayState, onAdd: () -> Unit, onPin: (DdayItem) -> Unit, onEdit: (DdayItem) -> Unit, onClose: () -> Unit) {
    // D-DAY 가 있는 카테고리만, 가까운 순서대로
    val categories = state.ddays.mapNotNull { it.category }.distinctBy { it.id }
    var filter by remember { mutableStateOf<String?>(null) } // 카테고리 id. null 이면 전체
    val selected = filter?.takeIf { id -> categories.any { it.id == id } }
    val shown = state.ddays.filter { selected == null || it.category?.id == selected }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.fillMaxWidth().nestedScroll(KeepSheetStill).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("D-DAY", Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                // 아래 핀과 같은 세로줄
                Box(Modifier.size(40.dp).clickable(onClick = onAdd), contentAlignment = Alignment.Center) {
                    LineIcon(IconPath.PLUS, Accent, size = 18.dp, strokeWidth = 2.4f)
                }
            }
            if (state.ddays.isEmpty()) {
                Text("D-DAY로 표시한 할일이 없어요", Modifier.padding(vertical = 12.dp), color = Muted, fontSize = 13.sp)
            }
            if (categories.isNotEmpty()) {
                FlowRow(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Marked("전체", Accent, selected == null) { filter = null }
                    categories.forEach { category ->
                        Marked("#${category.name.replace(" ", "")}", colorOf(category.color), selected == category.id) { filter = category.id }
                    }
                }
            }
            // 골라도 시트 높이가 출렁이지 않게 전체 줄 수만큼 자리를 둠
            Column(Modifier.heightIn(min = 40.dp * state.ddays.size)) {
            shown.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().clickable { onEdit(item) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(
                        ddayText(item.days),
                        Modifier
                            .widthIn(min = 62.dp)
                            .background(lerp(Surface, Bad, 0.12f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        color = Bad, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center,
                    )
                    Text(item.task.title, Modifier.weight(1f), color = Ink, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val day = item.date
                    val short = "%02d.%02d".format(day.monthValue, day.dayOfMonth)
                    Text(
                        if (day.year == state.today.year) short else "${day.year}.$short",
                        color = Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                    )
                    Box(Modifier.size(40.dp).clickable { onPin(item) }, contentAlignment = Alignment.Center) {
                        Pin(item.task.isPinned)
                    }
                }
            }
            }
        }
    }
}

// 꽂은 핀은 보라색으로 채움
@Composable
private fun Pin(on: Boolean) {
    val shape = remember { PathParser().parsePathString(IconPath.PIN).toPath() }
    val color: Color = if (on) Accent else Faint
    Canvas(Modifier.size(15.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            if (on) drawPath(shape, color)
            drawPath(shape, color, style = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// 고른 것에는 반듯하게 기울인 형광펜
@Composable
private fun Marked(text: String, color: Color, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(28.dp)
            .clickable(onClick = onClick)
            .drawBehind {
                if (on) {
                    val out = 4.dp.toPx() // 글자 양옆으로 나가는 만큼
                    val slant = 5.dp.toPx()
                    val top = 11.dp.toPx()
                    val bottom = 21.dp.toPx()
                    val mark = Path().apply {
                        moveTo(-out + slant, top)
                        lineTo(size.width + out, top)
                        lineTo(size.width + out - slant, bottom)
                        lineTo(-out, bottom)
                        close()
                    }
                    drawPath(mark, lerp(Surface, color, 0.22f))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (on) Ink else Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
