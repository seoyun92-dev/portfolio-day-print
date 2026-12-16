package dev.seoyun.dayprint.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.seoyun.dayprint.ui.theme.Bg

// 머리글이 있는 화면(오늘·일·3일·주·월·년·언젠가·모아보기)의 바깥 틀: 바탕색과 상태바·내비·키보드 여백이 한 곳에서 정해짐
@Composable
fun ScreenFrame(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().imePadding(), content = content)
}
