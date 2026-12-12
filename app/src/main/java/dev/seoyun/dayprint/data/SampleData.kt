package dev.seoyun.dayprint.data

import kotlinx.coroutines.flow.first

// 처음 쓸 그룹·카테고리. DB가 비어 있을 때 한 번만 넣는다
// (카테고리를 추가하는 화면이 아직 없음)
// TODO: 대시보드 데이터를 옮겨 오기 전에 이 파일과 호출하는 곳을 지운다
suspend fun AppDatabase.seedSampleIfEmpty() {
    val categories = categoryDao()
    if (categories.observeGroups().first().isNotEmpty()) return

    val dev = Group(name = "개발", position = 0)
    val work = Group(name = "회사", position = 1)
    val etc = Group(name = "기타", position = 2, isRoutine = true)
    listOf(dev, work, etc).forEach { categories.saveGroup(it) }

    val lecture = Category(groupId = dev.id, name = "강의", color = "#E04848", position = 0)
    val project = Category(groupId = dev.id, name = "DayPrint", color = "#7B4FE0", position = 1)
    val job = Category(groupId = work.id, name = "취준", color = "#4A5FD0", position = 0)
    listOf(lecture, project, job).forEach { categories.saveCategory(it) }
}
