package dev.seoyun.dayprint.ui.theme

import androidx.compose.ui.unit.sp

// 앱에서 쓰는 글자 크기 8단계. 글씨를 정할 때는 값을 직접 적지 말고 여기서 고른다.
// 줄 높이(lineHeight)·자간(letterSpacing)은 글자 크기가 아니라 이 단계에 포함하지 않는다.
object FontSizes {
    val Mini = 9.5.sp     // 월·주·연 보기 칸 안 글씨, 하단 탭 날짜
    val Small = 10.5.sp   // #그룹·#태그, 작은 라벨, 요일
    val Caption = 12.sp   // 보조 설명, 리본 글씨, 편집 화면 항목 이름
    val Body = 13.sp      // 목록·값·본문
    val Title = 14.5.sp   // 시트 제목, 강조 본문
    val Heading = 18.sp   // 큰 제목, 이름 입력
    val Display = 22.sp   // 퍼센트, 연도 이동 화살표
    val Hero = 44.sp      // 오늘 화면 큰 날짜
}
