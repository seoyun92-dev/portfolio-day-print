package dev.seoyun.dayprint.ui.common

import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.ui.today.TaskItem
import java.time.LocalDate
import androidx.compose.runtime.staticCompositionLocalOf

// 머리말의 ☰ 가 서랍을 열 때 쓴다 (화면마다 콜백을 넘기지 않도록)
val LocalOpenMenu = staticCompositionLocalOf<() -> Unit> { {} }

// 머리말의 요일·디데이 줄을 눌렀을 때 (LocalOpenMenu 와 같은 이유)
class HeaderActions(val openDay: (LocalDate) -> Unit = {}, val openDday: () -> Unit = {})

val LocalHeaderActions = staticCompositionLocalOf { HeaderActions() }

// 카드의 복사 버튼에서 날짜를 골랐을 때. 마지막 값이 true 면 고쳐서 추가
val LocalCopyTask = staticCompositionLocalOf<(TaskItem, LocalDate, Boolean) -> Unit> { { _, _, _ -> } }

// 카드의 붓 버튼: 그 할일을 골라 둔 채 일 보기의 계획·실행 중 고른 쪽으로
val LocalPaintTask = staticCompositionLocalOf<(TaskItem, BlockKind) -> Unit> { { _, _ -> } }

// 카테고리만으로 칠한 블록 카드의 붓 버튼: 그 카테고리를 골라 둔 채 그 날짜의 일 보기로. 인자는 카테고리 id, 블록 id(돌아올 때 그 카드로 스크롤), 날짜, 계획·실행
val LocalPaintCategory = staticCompositionLocalOf<(String, String, LocalDate, BlockKind) -> Unit> { { _, _, _, _ -> } }

// 카드의 #그룹·#태그를 눌렀을 때: 그 카테고리(또는 그룹) 모아보기로. 카테고리·그룹 id 는 겹치지 않음
val LocalOpenCategory = staticCompositionLocalOf<(String) -> Unit> { { } }
