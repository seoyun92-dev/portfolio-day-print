package dev.seoyun.dayprint.ui.common

import java.time.LocalDate
import androidx.compose.runtime.staticCompositionLocalOf

// 머리말의 ☰ 가 서랍을 열 때 쓴다 (화면마다 콜백을 넘기지 않도록)
val LocalOpenMenu = staticCompositionLocalOf<() -> Unit> { {} }

// 머리말의 요일·디데이 줄을 눌렀을 때 (LocalOpenMenu 와 같은 이유)
class HeaderActions(val openDay: (LocalDate) -> Unit = {}, val openDday: () -> Unit = {})

val LocalHeaderActions = staticCompositionLocalOf { HeaderActions() }
