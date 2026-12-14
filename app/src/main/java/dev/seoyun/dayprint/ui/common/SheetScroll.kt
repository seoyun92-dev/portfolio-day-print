package dev.seoyun.dayprint.ui.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

// 아래 시트 안의 스크롤이 끝에 닿은 뒤 남은 힘이 시트로 넘어가면 화면이 떨림.
// 위로 미는 남은 힘만 여기서 먹음 (맨 위에서 끌어내려 닫기는 그대로)
val KeepSheetStill = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        if (available.y < 0f) available else Offset.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
        if (available.y < 0f) available else Velocity.Zero
}
