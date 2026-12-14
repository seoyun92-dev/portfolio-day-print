package dev.seoyun.dayprint.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.first

// 처음 쓸 때: DB가 비어 있으면 기본 그룹·카테고리만 넣는다
// 쓰던 데이터는 설정의 '대시보드 가져오기'로 넣는다
suspend fun AppDatabase.seedSampleIfEmpty() {
    if (categoryDao().observeGroups().first().isNotEmpty()) return
    withTransaction { insertDefaults() }
}

private suspend fun AppDatabase.insertDefaults() {
    val dev = Group(name = "개발", position = 0)
    val work = Group(name = "회사", position = 1)
    val etc = Group(name = "기타", position = 2, isRoutine = true)
    listOf(dev, work, etc).forEach { categoryDao().saveGroup(it) }

    listOf(
        Category(groupId = dev.id, name = "강의", color = "#E04848", position = 0),
        Category(groupId = dev.id, name = "DayPrint", color = "#7B4FE0", position = 1),
        Category(groupId = work.id, name = "취준", color = "#4A5FD0", position = 0),
    ).forEach { categoryDao().saveCategory(it) }
}
