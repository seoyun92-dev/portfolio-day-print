package dev.seoyun.dayprint.data

import androidx.room.withTransaction
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

// 할일 대시보드의 '내보내기' 파일을 읽어 앱 데이터를 통째로 바꾼다

class DashboardData(
    val groups: List<Group>,
    val categories: List<Category>,
    val tasks: List<Task>,
    val subtasks: List<Subtask>,
    val blocks: List<TimeBlock>,
)

// 대시보드의 기타 항목은 배경용 연한 색이라 앱에서는 진한 색으로
private val routineColors = mapOf(
    "식사" to "#E8713A", "수면" to "#4A5FD0", "휴식" to "#2FA37A", "집안일" to "#5B6B8C",
    "씻기" to "#3A9BC8", "계획/회고" to "#E8A93A", "준비/이동" to "#9A7B4F",
)

private const val ROUTINE_GROUP = "g_etc"

// 이름 앞의 이모지를 떼고 비교
private fun nameKey(name: String) = name.dropWhile { !it.isLetterOrDigit() }.trim()

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).ifEmpty { null }

private fun JSONObject.date(key: String): LocalDate? = text(key)?.let(LocalDate::parse)

// 'HH:MM' → 0시부터 몇 분
private fun minuteOf(time: String): Int = time.split(":").let { (h, m) -> h.toInt() * 60 + m.toInt() }

fun parseDashboard(json: String): DashboardData {
    val root = JSONObject(json)
    require(root.optString("app") == "todo-dashboard") { "대시보드 파일이 아님" }

    val groups = mutableListOf<Group>()
    val categories = mutableListOf<Category>()
    root.getJSONArray("groups").objects().forEachIndexed { i, g ->
        val id = g.getString("id")
        groups += Group(
            id = id, name = g.getString("name"), parentId = g.text("parentId"),
            isRoutine = id == ROUTINE_GROUP || g.getString("name") == "기타", position = i,
        )
        g.optJSONArray("cats").objects().forEach { c ->
            categories += Category(
                id = c.getString("id"), groupId = id, name = c.getString("name"),
                color = c.getString("color"), position = categories.size,
            )
        }
    }

    // 기타 항목(식사·수면 등)은 '기타' 그룹의 카테고리로. 같은 이름이 있으면 하나로 합침
    val routine = groups.firstOrNull { it.isRoutine }
        ?: Group(id = ROUTINE_GROUP, name = "기타", isRoutine = true, position = groups.size).also { groups += it }
    val extraIds = mutableMapOf<String, String>() // 대시보드 id → 카테고리 id
    val extras = mutableListOf<Category>()
    root.optJSONArray("extras").objects().forEach { e ->
        val id = e.getString("id")
        val name = e.getString("name")
        val key = nameKey(name)
        val same = categories.firstOrNull { it.groupId == routine.id && nameKey(it.name) == key }
        if (same != null) categories.remove(same)
        val categoryId = same?.id ?: id
        extraIds[id] = categoryId
        extras += Category(
            id = categoryId, groupId = routine.id, name = name,
            color = routineColors[key] ?: same?.color ?: e.getString("color"),
        )
    }
    val rest = categories.filter { it.groupId == routine.id }
    categories.removeAll(rest)
    (extras + rest).forEach { categories += it.copy(position = categories.size) }

    val categoryIds = categories.map { it.id }.toSet()
    val tasks = mutableListOf<Task>()
    val subtasks = mutableListOf<Subtask>()
    val blocks = mutableListOf<TimeBlock>()
    root.getJSONArray("tasks").objects().forEach { t ->
        val id = t.getString("id")
        val kind = t.optString("dateType")
        val day = t.date("date")
        var start: LocalDate? = null
        var end: LocalDate? = null
        var type = DateType.KEEP // 날짜가 없으면 모아둔 할일
        if (kind == "range") {
            start = t.date("start") ?: t.date("end")
            end = t.date("end") ?: start
            if (start != null) type = DateType.RANGE
        } else if (kind == "allday" || kind == "datetime") {
            start = day
            if (start != null) type = DateType.DAY
        }
        val from = if (kind == "datetime" && start != null) t.text("time")?.let(::minuteOf) else null

        // 끝낸 할일은 그날(기간이면 마지막 날) 정오에 끝낸 것으로
        val doneAt = if (!t.optBoolean("done")) {
            null
        } else {
            (end ?: start)?.atTime(12, 0)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: now()
        }
        tasks += Task(
            id = id,
            categoryId = t.text("catId")?.takeIf { it in categoryIds },
            title = t.getString("title"),
            memo = t.text("note") ?: "",
            dateType = type,
            startDate = start,
            endDate = end,
            allDay = start != null && from == null,
            isDday = t.optBoolean("dday"),
            doneAt = doneAt,
        )

        // 앱의 세부할일은 한 단계라, 아래 단계는 '└'를 붙여 바로 밑에 둔다
        var position = 0
        fun add(sub: JSONObject, prefix: String) {
            subtasks += Subtask(
                taskId = id, title = prefix + sub.getString("title"),
                done = sub.optBoolean("done"), position = position++,
            )
            sub.optJSONArray("children").objects().forEach { add(it, "└ ") }
        }
        t.optJSONArray("subtasks").objects().forEach { add(it, "") }

        if (from != null && start != null) {
            blocks += TimeBlock(
                kind = BlockKind.PLAN, date = start, startMin = from,
                endMin = minOf(from + 60, 1440), taskId = id,
            )
        }
    }

    // 타임테이블 기록 [시작 칸, 칸 수, id, 제목] → 실행 (한 칸 10분)
    val taskIds = tasks.map { it.id }.toSet()
    val log = root.optJSONObject("log") ?: JSONObject()
    log.keys().forEach { date ->
        val runs = log.getJSONArray(date)
        repeat(runs.length()) { i ->
            val run = runs.getJSONArray(i)
            val from = run.getInt(0) * 10
            val id = run.getString(2)
            blocks += TimeBlock(
                kind = BlockKind.DONE, date = LocalDate.parse(date),
                startMin = from, endMin = minOf(from + run.getInt(1) * 10, 1440),
                taskId = id.takeIf { it in taskIds },
                categoryId = extraIds[id],
            )
        }
    }
    return DashboardData(groups, categories, tasks, subtasks, blocks)
}

// 앱의 데이터를 모두 지우고 넣는다. 중간에 실패하면 지우기 전 상태 그대로 남는다
suspend fun AppDatabase.replaceWith(data: DashboardData) = withTransaction {
    // '기타' 항목은 앱에서 고른 색이 있으면 이어 씀
    val routineIds = categoryDao().observeGroups().first().filter { it.isRoutine }.map { it.id }.toSet()
    val kept = categoryDao().observeCategories().first()
        .filter { it.groupId in routineIds }.associate { nameKey(it.name) to it.color }
    val newRoutineIds = data.groups.filter { it.isRoutine }.map { it.id }.toSet()

    categoryDao().clearGroups()
    categoryDao().clearCategories()
    categoryDao().clearBuckets()
    taskDao().clearTasks()
    taskDao().clearSubtasks()
    occurrenceDao().clear()
    timeBlockDao().clear()

    data.groups.forEach { categoryDao().saveGroup(it) }
    data.categories.forEach { c ->
        val color = if (c.groupId in newRoutineIds) kept[nameKey(c.name)] else null
        categoryDao().saveCategory(if (color == null) c else c.copy(color = color))
    }
    data.tasks.forEach { taskDao().saveTask(it) }
    data.subtasks.forEach { taskDao().saveSubtask(it) }
    data.blocks.forEach { timeBlockDao().save(it) }
}
