package dev.seoyun.dayprint.ui.common

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Surface

// 아래 시트 안의 스크롤이 끝에 닿은 뒤 남은 힘이 시트로 넘어가면 화면이 떨림.
// 위로 미는 남은 힘만 여기서 먹음 (맨 위에서 끌어내려 닫기는 그대로)
private val KeepSheetStill = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        if (available.y < 0f) available else Offset.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
        if (available.y < 0f) available else Velocity.Zero
}

// 앱의 모든 아래 시트가 쓰는 바깥틀. 시트 안 스크롤 처리와 높이를 여기서 한 번에 함.
// 높이: 내용 양과 상관없이 모든 시트가 기본 화면의 50%, 손잡이를 누르면 95%로 늘어나고 다시 누르면 줄어듦. 끌어서 늘어나지는 않음.
// 시트 안에서는 높이를 따로 정하지 말고, 긴 내용은 스크롤(weight)로 이 높이에 맞출 것
private const val SheetNormal = 0.5f
private const val SheetFull = 0.95f
private val HandleArea = 48.dp // 기본 시트 손잡이와 같은 높이

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val screen = LocalConfiguration.current.screenHeightDp.dp
    // 시트 아래에는 하단 내비게이션 바 높이가 따로 더해지므로, 그만큼 빼야 시트 전체가 95%를 넘지 않음
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val maxHeight = screen * (if (expanded) SheetFull else SheetNormal) - HandleArea - navBar
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
        dragHandle = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(HandleArea)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { expanded = !expanded },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(width = 32.dp, height = 4.dp).background(Faint, RoundedCornerShape(2.dp)))
            }
        },
    ) {
        Column(Modifier.nestedScroll(KeepSheetStill).animateContentSize().height(maxHeight), content = content)
    }
}
