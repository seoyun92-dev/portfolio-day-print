package dev.seoyun.dayprint.data

import java.time.LocalDate
import org.json.JSONObject

// 서버로 오가는 행: { table, id, updatedAt, deleted, data }
// data 에는 id·updatedAt·deleted 를 뺀 나머지 칸이 들어간다. 날짜는 "2026-12-15", enum 은 이름 글자
class SyncItem(val table: String, val id: String, val updatedAt: Long, val json: JSONObject)

private fun nul(value: Any?): Any = value ?: JSONObject.NULL

private fun JSONObject.str(key: String): String? = if (isNull(key)) null else getString(key)
private fun JSONObject.long(key: String): Long? = if (isNull(key)) null else getLong(key)
private fun JSONObject.int(key: String): Int? = if (isNull(key)) null else getInt(key)
private fun JSONObject.date(key: String): LocalDate? = str(key)?.let(LocalDate::parse)

private fun item(table: String, id: String, updatedAt: Long, deleted: Boolean, data: JSONObject) = SyncItem(
    table, id, updatedAt,
    JSONObject()
        .put("table", table)
        .put("id", id)
        .put("updatedAt", updatedAt)
        .put("deleted", deleted)
        .put("data", data),
)

object SyncJson {
    // ---- 폰 → 서버
    fun of(g: Group) = item(
        "groups", g.id, g.updatedAt, g.deleted,
        JSONObject().put("name", g.name).put("parentId", nul(g.parentId))
            .put("isRoutine", g.isRoutine).put("position", g.position).put("color", nul(g.color)),
    )

    fun of(c: Category) = item(
        "categories", c.id, c.updatedAt, c.deleted,
        JSONObject().put("groupId", c.groupId).put("name", c.name).put("color", c.color)
            .put("position", c.position).put("bucketId", nul(c.bucketId)).put("paintable", c.paintable).put("icon", c.icon),
    )

    fun of(b: StatBucket) = item(
        "stat_buckets", b.id, b.updatedAt, b.deleted,
        JSONObject().put("name", b.name).put("color", b.color)
            .put("goal", b.goal.name).put("position", b.position),
    )

    fun of(t: Task) = item(
        "tasks", t.id, t.updatedAt, t.deleted,
        JSONObject()
            .put("categoryId", nul(t.categoryId)).put("groupId", nul(t.groupId)).put("extraCategoryIds", t.extraCategoryIds).put("title", t.title).put("memo", t.memo)
            .put("dateType", t.dateType.name)
            .put("startDate", nul(t.startDate?.toString())).put("endDate", nul(t.endDate?.toString()))
            .put("followSince", nul(t.followSince?.toString()))
            .put("allDay", t.allDay).put("remindAt", nul(t.remindAt))
            .put("isDday", t.isDday).put("isPinned", t.isPinned).put("doneAt", nul(t.doneAt)).put("canceled", t.canceled)
            .put("repeatUnit", t.repeatUnit.name).put("repeatDays", t.repeatDays).put("lunar", t.lunar)
            .put("repeatFrom", nul(t.repeatFrom?.toString())).put("repeatUntil", nul(t.repeatUntil?.toString()))
            .put("repeatStartMin", nul(t.repeatStartMin)).put("repeatEndMin", nul(t.repeatEndMin)),
    )

    fun of(s: Subtask) = item(
        "subtasks", s.id, s.updatedAt, s.deleted,
        JSONObject().put("taskId", s.taskId).put("title", s.title).put("done", s.done).put("position", s.position),
    )

    fun of(o: Occurrence) = item(
        "occurrences", o.id, o.updatedAt, o.deleted,
        JSONObject().put("taskId", o.taskId).put("date", o.date.toString())
            .put("movedTo", nul(o.movedTo?.toString())).put("doneAt", nul(o.doneAt))
            .put("doneSubtasks", o.doneSubtasks).put("skipped", o.skipped).put("canceled", o.canceled),
    )

    fun of(b: TimeBlock) = item(
        "time_blocks", b.id, b.updatedAt, b.deleted,
        JSONObject().put("kind", b.kind.name).put("date", b.date.toString())
            .put("startMin", b.startMin).put("endMin", nul(b.endMin))
            .put("taskId", nul(b.taskId)).put("categoryId", nul(b.categoryId)).put("title", b.title),
    )

    // ---- 서버 → 폰
    fun group(id: String, at: Long, deleted: Boolean, d: JSONObject) = Group(
        id = id, name = d.getString("name"), parentId = d.str("parentId"),
        isRoutine = d.optBoolean("isRoutine", false), position = d.optInt("position", 0), color = d.str("color"),
        updatedAt = at, deleted = deleted,
    )

    fun category(id: String, at: Long, deleted: Boolean, d: JSONObject) = Category(
        id = id, groupId = d.getString("groupId"), name = d.getString("name"), color = d.getString("color"),
        position = d.optInt("position", 0), bucketId = d.str("bucketId"), paintable = d.optBoolean("paintable", false), icon = d.optString("icon", ""),
        updatedAt = at, deleted = deleted,
    )

    fun bucket(id: String, at: Long, deleted: Boolean, d: JSONObject) = StatBucket(
        id = id, name = d.getString("name"), color = d.getString("color"),
        goal = StatGoal.valueOf(d.optString("goal", StatGoal.NONE.name)), position = d.optInt("position", 0),
        updatedAt = at, deleted = deleted,
    )

    fun task(id: String, at: Long, deleted: Boolean, d: JSONObject) = Task(
        id = id, categoryId = d.str("categoryId"), groupId = d.str("groupId"), extraCategoryIds = d.optString("extraCategoryIds", ""), title = d.getString("title"), memo = d.optString("memo", ""),
        dateType = DateType.valueOf(d.getString("dateType")),
        startDate = d.date("startDate"), endDate = d.date("endDate"), followSince = d.date("followSince"),
        allDay = d.optBoolean("allDay", false), remindAt = d.long("remindAt"),
        isDday = d.optBoolean("isDday", false), isPinned = d.optBoolean("isPinned", false), doneAt = d.long("doneAt"), canceled = d.optBoolean("canceled", false),
        repeatUnit = RepeatUnit.valueOf(d.optString("repeatUnit", RepeatUnit.NONE.name)),
        repeatDays = d.optInt("repeatDays", 0), lunar = d.optBoolean("lunar", false),
        repeatFrom = d.date("repeatFrom"), repeatUntil = d.date("repeatUntil"),
        repeatStartMin = d.int("repeatStartMin"), repeatEndMin = d.int("repeatEndMin"),
        updatedAt = at, deleted = deleted,
    )

    fun subtask(id: String, at: Long, deleted: Boolean, d: JSONObject) = Subtask(
        id = id, taskId = d.getString("taskId"), title = d.getString("title"),
        done = d.optBoolean("done", false), position = d.optInt("position", 0),
        updatedAt = at, deleted = deleted,
    )

    fun occurrence(id: String, at: Long, deleted: Boolean, d: JSONObject) = Occurrence(
        id = id, taskId = d.getString("taskId"), date = LocalDate.parse(d.getString("date")),
        movedTo = d.date("movedTo"), doneAt = d.long("doneAt"),
        doneSubtasks = d.optString("doneSubtasks", ""), skipped = d.optBoolean("skipped", false), canceled = d.optBoolean("canceled", false),
        updatedAt = at, deleted = deleted,
    )

    fun block(id: String, at: Long, deleted: Boolean, d: JSONObject) = TimeBlock(
        id = id, kind = BlockKind.valueOf(d.getString("kind")), date = LocalDate.parse(d.getString("date")),
        startMin = d.getInt("startMin"), endMin = d.int("endMin"),
        taskId = d.str("taskId"), categoryId = d.str("categoryId"), title = d.optString("title", ""),
        updatedAt = at, deleted = deleted,
    )
}
