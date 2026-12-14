package dev.seoyun.dayprint.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface

// 앱의 작은 창은 모두 아래에서 올라오는 시트: 왼쪽 위 X, 가운데 제목, 필요하면 오른쪽 위 ✓
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalSheet(
    title: String,
    onClose: () -> Unit,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Box(Modifier.fillMaxWidth().height(40.dp)) {
                IconAction(IconPath.CLOSE, Muted, "취소", Modifier.align(Alignment.CenterStart).offset(x = (-10).dp), onClick = onClose)
                Text(
                    title, Modifier.align(Alignment.Center).padding(horizontal = 40.dp),
                    color = Ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (action != null) {
                    Box(Modifier.align(Alignment.CenterEnd).offset(x = 8.dp)) { action() }
                }
            }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .nestedScroll(KeepSheetStill)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
                content = content,
            )
        }
    }
}

@Composable
fun SheetCheck(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconAction(IconPath.CHECK, if (enabled) Accent else Faint, label, enabled = enabled, size = 24.dp, onClick = onClick)
}

// 삭제 확인: 설명 아래 동그란 휴지통 (할일 수정 시트의 삭제와 같은 모양)
@Composable
fun DeleteSheet(title: String, message: String, onClose: () -> Unit, onDelete: () -> Unit) {
    ModalSheet(title, onClose) {
        Text(
            message, Modifier.fillMaxWidth().padding(top = 8.dp),
            color = Muted, fontSize = 12.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
        )
        IconAction(
            IconPath.TRASH, Bad, "삭제",
            Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 16.dp)
                .background(Bad.copy(alpha = 0.12f), CircleShape),
            size = 22.dp, touch = 52.dp, onClick = onDelete,
        )
    }
}

class SheetChoice(val label: String, val icon: String, val color: Color, val onClick: () -> Unit)

// 둘 중 하나 고르기: 한 줄에 하나씩, 누르면 바로 실행
@Composable
fun ChoiceSheet(title: String, onClose: () -> Unit, choices: List<SheetChoice>) {
    ModalSheet(title, onClose) {
        choices.forEachIndexed { index, choice ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .drawBehind {
                        if (index < choices.lastIndex) {
                            val line = 1.dp.toPx()
                            drawRect(Line, Offset(0f, size.height - line), Size(size.width, line))
                        }
                    }
                    .clickable(onClick = choice.onClick),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(choice.label, Modifier.weight(1f), color = Ink, fontSize = 14.sp)
                LineIcon(choice.icon, choice.color, size = 18.dp)
            }
        }
    }
}
