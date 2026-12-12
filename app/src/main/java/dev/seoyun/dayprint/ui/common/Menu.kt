package dev.seoyun.dayprint.ui.common

import androidx.compose.runtime.staticCompositionLocalOf

// 머리말의 ☰ 가 서랍을 열 때 쓴다 (화면마다 콜백을 넘기지 않도록)
val LocalOpenMenu = staticCompositionLocalOf<() -> Unit> { {} }
