package dev.seoyun.dayprint.data

import java.time.LocalDate
import kotlinx.coroutines.flow.first

// 화면 확인용 예시 데이터. DB가 비어 있을 때 한 번만 넣는다
// TODO: 대시보드 데이터를 옮겨 오기 전에 이 파일과 호출하는 곳을 지운다
suspend fun AppDatabase.seedSampleIfEmpty(today: LocalDate) {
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

    val js = Task(
        categoryId = lecture.id, title = "JS 40항목 다시 학습", memo = "하루 4개씩",
        dateType = DateType.RANGE, startDate = today.minusDays(5), endDate = today.plusDays(7),
        isDday = true, isPinned = true,
    )
    val algorithm = Task(categoryId = lecture.id, title = "알고리즘 3문제", dateType = DateType.DAY, startDate = today)
    val resume = Task(categoryId = job.id, title = "이력서 보완", memo = "경력 요약부터", dateType = DateType.DAY, startDate = today)
    val blog = Task(categoryId = project.id, title = "블로그 원고", dateType = DateType.FOLLOW, followSince = today.minusDays(2))
    listOf(js, algorithm, resume, blog).forEach { taskDao().saveTask(it) }

    listOf("12930. 이상한 문자 만들기", "12951. JadenCase", "12954. x만큼 간격").forEachIndexed { i, title ->
        taskDao().saveSubtask(Subtask(taskId = algorithm.id, title = title, done = i < 2, position = i))
    }

    val blocks = timeBlockDao()
    blocks.save(TimeBlock(kind = BlockKind.PLAN, date = today, startMin = 13 * 60, endMin = 14 * 60 + 30, taskId = algorithm.id))
    blocks.save(TimeBlock(kind = BlockKind.PLAN, date = today, startMin = 20 * 60, endMin = 21 * 60, taskId = resume.id))
    // 지난 날의 실행 기록 (이번 주 하트 확인용)
    (1L..3L).forEach { back ->
        listOf(lecture, project, job).take(back.toInt()).forEachIndexed { i, category ->
            blocks.save(TimeBlock(kind = BlockKind.DONE, date = today.minusDays(back), startMin = 600 + i * 60, endMin = 660 + i * 60, categoryId = category.id))
        }
    }
}
