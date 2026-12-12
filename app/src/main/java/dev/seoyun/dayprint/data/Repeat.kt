package dev.seoyun.dayprint.data

import android.icu.util.Calendar
import android.icu.util.ULocale
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

// 반복 규칙 계산. 회차는 미리 만들어 두지 않고 날짜를 보고 그때그때 판단한다

data class LunarDate(val month: Int, val day: Int, val leap: Boolean, val monthLength: Int)

private val lunarCache = ConcurrentHashMap<LocalDate, LunarDate>()

// 한국 음력(dangi). 중국 음력과 하루 다른 해가 있어서 따로 써야 함 (예: 2027년 설날)
fun LocalDate.toLunar(): LunarDate = lunarCache.getOrPut(this) {
    val calendar = Calendar.getInstance(ULocale("ko_KR@calendar=dangi"))
    calendar.timeInMillis = atTime(12, 0).atZone(ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()
    LunarDate(
        month = calendar.get(Calendar.MONTH) + 1,
        day = calendar.get(Calendar.DAY_OF_MONTH),
        leap = calendar.get(Calendar.IS_LEAP_MONTH) == 1,
        monthLength = calendar.getActualMaximum(Calendar.DAY_OF_MONTH),
    )
}

val Task.repeats: Boolean get() = repeatUnit != RepeatUnit.NONE

// repeatDays: 월요일이 1번 비트, 화요일이 2번 비트 ...
fun weekdayBit(date: LocalDate): Int = 1 shl (date.dayOfWeek.value - 1)

// 매월: repeatDays 의 0~30번 비트가 1~31일, 31번 비트가 '마지막 날'
const val LAST_DAY_BIT: Int = 1 shl 31

fun monthDayBit(day: Int): Int = 1 shl (day - 1)

private fun Task.matchesMonthDay(date: LocalDate): Boolean {
    val last = date.lengthOfMonth()
    if (date.dayOfMonth == last) {
        if (repeatDays and LAST_DAY_BIT != 0) return true
        // 고른 날이 이 달에 없으면(31일 등) 마지막 날에
        if ((last..31).any { repeatDays and monthDayBit(it) != 0 }) return true
    }
    return repeatDays and monthDayBit(date.dayOfMonth) != 0
}

// 이 날짜가 반복 회차인지
fun Task.matches(date: LocalDate): Boolean {
    val start = startDate ?: return false
    if (date < start) return false
    if (repeatUntil != null && date > repeatUntil) return false
    // 매년: 2월 29일처럼 그 해에 없는 날은 마지막 날에
    val sameDay = date.dayOfMonth == minOf(start.dayOfMonth, date.lengthOfMonth())
    return when (repeatUnit) {
        RepeatUnit.NONE -> false
        RepeatUnit.DAILY -> true
        RepeatUnit.WEEKLY -> repeatDays and weekdayBit(date) != 0
        RepeatUnit.MONTHLY -> matchesMonthDay(date)
        RepeatUnit.YEARLY -> if (lunar) matchesLunar(start, date) else date.monthValue == start.monthValue && sameDay
    }
}

// 윤달에 태어났어도 평달에 챙김. 30일이 없는 해에는 29일에
private fun matchesLunar(start: LocalDate, date: LocalDate): Boolean {
    val anchor = start.toLunar()
    val day = date.toLunar()
    return !day.leap && day.month == anchor.month &&
        (day.day == anchor.day || (anchor.day == 30 && day.day == 29 && day.monthLength == 29))
}

// from 부터 가장 가까운 회차 (음력은 1년이 385일까지라 넉넉히 800일)
fun Task.nextDate(from: LocalDate): LocalDate? =
    (0L..800L).asSequence().map { from.plusDays(it) }.firstOrNull { matches(it) }
