package dev.seoyun.dayprint.data

import android.content.Context
import androidx.room.withTransaction
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

// 처음 쓸 데이터. DB가 비어 있을 때 한 번만 넣는다
// assets/seed.json(커밋하지 않음)이 있으면 그 내용을, 없으면 그룹·카테고리만
// TODO: 가져오기 기능을 만들면 이 파일과 호출하는 곳을 지운다
suspend fun AppDatabase.seedSampleIfEmpty(context: Context) {
    if (categoryDao().observeGroups().first().isNotEmpty()) return
    val seed = runCatching {
        context.assets.open("seed.json").bufferedReader().use { JSONObject(it.readText()) }
    }.getOrNull()
    withTransaction { if (seed != null) insert(seed) else insertDefaults() }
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

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

private fun JSONObject.text(key: String): String? = if (isNull(key)) null else getString(key)

private suspend fun AppDatabase.insert(seed: JSONObject) {
    seed.getJSONArray("groups").objects().forEachIndexed { i, g ->
        categoryDao().saveGroup(
            Group(
                id = g.getString("id"), name = g.getString("name"), parentId = g.text("parent"),
                isRoutine = g.getBoolean("routine"), position = i,
            ),
        )
    }
    seed.getJSONArray("categories").objects().forEachIndexed { i, c ->
        categoryDao().saveCategory(
            Category(
                id = c.getString("id"), groupId = c.getString("group"), name = c.getString("name"),
                color = c.getString("color"), position = i,
            ),
        )
    }
    seed.getJSONArray("tasks").objects().forEach { t ->
        val start = t.text("start")?.let(LocalDate::parse)
        val end = t.text("end")?.let(LocalDate::parse)
        val id = t.getString("id")
        taskDao().saveTask(
            Task(
                id = id,
                categoryId = t.text("cat"),
                title = t.getString("title"),
                memo = t.text("memo") ?: "",
                dateType = DateType.valueOf(t.getString("type")),
                startDate = start,
                endDate = end,
                allDay = start != null && !t.has("plan"),
                isDday = t.optBoolean("dday"),
                isPinned = t.optBoolean("pinned"),
                // 끝낸 할일은 그날(기간이면 마지막 날) 정오에 끝낸 것으로
                doneAt = if (t.getBoolean("done")) {
                    (end ?: start)?.atTime(12, 0)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                } else {
                    null
                },
            ),
        )
        val subs = t.getJSONArray("subs")
        repeat(subs.length()) { i ->
            val sub = subs.getJSONArray(i)
            taskDao().saveSubtask(Subtask(taskId = id, title = sub.getString(0), done = sub.getBoolean(1), position = i))
        }
        if (t.has("plan") && start != null) {
            val from = t.getInt("plan")
            timeBlockDao().save(TimeBlock(kind = BlockKind.PLAN, date = start, startMin = from, endMin = from + 60, taskId = id))
        }
    }
    seed.getJSONArray("blocks").objects().forEach { b ->
        timeBlockDao().save(
            TimeBlock(
                kind = BlockKind.DONE, date = LocalDate.parse(b.getString("date")),
                startMin = b.getInt("start"), endMin = b.getInt("end"),
                taskId = b.text("task"), categoryId = b.text("cat"),
            ),
        )
    }
}
