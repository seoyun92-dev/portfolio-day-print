package dev.seoyun.dayprint.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface

// ⑨-2 디데이 모아보기: 가까운 순. 핀 꽂은 하나가 머리말에 뜸. 줄을 누르면 그 할일 수정
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DdaySheet(state: TodayState, onAdd: () -> Unit, onPin: (DdayItem) -> Unit, onEdit: (DdayItem) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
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
            state.ddays.forEach { item ->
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
