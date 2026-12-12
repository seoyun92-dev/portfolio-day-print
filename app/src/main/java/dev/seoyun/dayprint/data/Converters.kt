package dev.seoyun.dayprint.data

import androidx.room.TypeConverter
import java.time.LocalDate

// 날짜는 DB에 "2026-12-12" 형식의 글자로 저장한다
class Converters {
    @TypeConverter
    fun fromDate(date: LocalDate?): String? = date?.toString()

    @TypeConverter
    fun toDate(value: String?): LocalDate? = value?.let(LocalDate::parse)
}
