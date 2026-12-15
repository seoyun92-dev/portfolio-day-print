package dev.seoyun.dayprint.data

import android.content.Context
import androidx.room.withTransaction
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class SyncHttpException(val code: Int) : Exception("HTTP $code")

// 서버 API (server/ 폴더). 새 라이브러리 없이 안드로이드 기본 HTTP 로 부른다
class SyncApi(baseUrl: String, private val token: String) {
    private val base = baseUrl.trim().trimEnd('/')

    fun push(items: List<SyncItem>): JSONObject =
        call("POST", "/api/sync/push", JSONObject().put("rows", JSONArray(items.map { it.json })).toString())

    fun pull(since: Long, limit: Int): JSONObject = call("GET", "/api/sync/pull?since=$since&limit=$limit", null)

    private fun call(method: String, path: String, body: String?): JSONObject {
        val conn = URL(base + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code !in 200..299) throw SyncHttpException(code)
            return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }
}

data class SyncStatus(
    val running: Boolean = false,
    val lastSyncAt: Long = 0, // 0 이면 아직 한 번도 안 함
    val error: String? = null,
)

// 서버와 데이터를 맞춘다: 안 올린 행을 올리고(push), 서버에서 바뀐 행을 받는다(pull)
// 언제: 앱을 열 때, 데이터가 바뀌고 2초 뒤, 설정에서 '지금 동기화'
class SyncManager private constructor(context: Context) {
    private val db = AppDatabase.get(context)
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex() // 동기화는 한 번에 하나
    private var started = false

    private val _status = MutableStateFlow(SyncStatus(lastSyncAt = prefs.getLong(LAST, 0)))
    val status: StateFlow<SyncStatus> = _status

    val serverUrl: String get() = prefs.getString(URL_KEY, "") ?: ""
    val token: String get() = prefs.getString(TOKEN_KEY, "") ?: ""
    val configured: Boolean get() = serverUrl.isNotBlank() && token.isNotBlank()

    // 설정 저장. 서버 주소가 바뀌면 새 서버에 전부 다시 올린다
    fun saveConfig(url: String, token: String) {
        val newUrl = url.trim().trimEnd('/')
        val newToken = token.trim()
        scope.launch {
            mutex.withLock {
                val urlChanged = newUrl != serverUrl
                prefs.edit().putString(URL_KEY, newUrl).putString(TOKEN_KEY, newToken).apply()
                if (urlChanged) {
                    prefs.edit().putLong(SINCE, 0).apply()
                    db.syncDao().clearMeta()
                }
            }
            sync()
        }
    }

    // 앱이 켜져 있는 동안 데이터가 바뀌면(안 올린 행이 생기면) 2초 뒤 동기화
    @OptIn(FlowPreview::class)
    fun start() {
        if (started) return
        started = true
        scope.launch {
            db.syncDao().observeDirtyCount().debounce(2_000).collect { dirty ->
                if (dirty > 0) sync()
            }
        }
    }

    fun syncSoon() {
        scope.launch { sync() }
    }

    suspend fun sync() {
        if (!configured) return
        mutex.withLock {
            _status.value = _status.value.copy(running = true, error = null)
            try {
                withContext(Dispatchers.IO) {
                    val api = SyncApi(serverUrl, token)
                    pushDirty(api)
                    pullAll(api)
                }
                val at = now()
                prefs.edit().putLong(LAST, at).apply()
                _status.value = SyncStatus(running = false, lastSyncAt = at, error = null)
            } catch (e: Exception) {
                _status.value = _status.value.copy(running = false, error = message(e))
            }
        }
    }

    private fun message(e: Exception): String = when {
        e is SyncHttpException && e.code == 401 -> "토큰이 맞지 않아요"
        e is SyncHttpException -> "서버 오류예요 (${e.code})"
        e is MalformedURLException || e is IllegalArgumentException -> "서버 주소를 확인해 주세요"
        e is UnknownHostException || e is SocketTimeoutException || e is java.io.IOException -> "서버에 연결하지 못했어요"
        else -> "동기화하지 못했어요"
    }

    // 안 올린 행을 500개씩 올린다. 올린 행은 '맞춘 기록'을 남긴다
    // 올리는 동안 또 고친 행은 updatedAt 이 달라서 다음에 다시 올라간다
    private suspend fun pushDirty(api: SyncApi) {
        val dao = db.syncDao()
        while (true) {
            val batch = ArrayList<SyncItem>()
            dao.dirtyGroups(PUSH_BATCH - batch.size).forEach { batch += SyncJson.of(it) }
            dao.dirtyCategories(PUSH_BATCH - batch.size).forEach { batch += SyncJson.of(it) }
            dao.dirtyBuckets(PUSH_BATCH - batch.size).forEach { batch += SyncJson.of(it) }
            dao.dirtyTasks(PUSH_BATCH - batch.size).forEach { batch += SyncJson.of(it) }
            dao.dirtySubtasks(PUSH_BATCH - batch.size).forEach { batch += SyncJson.of(it) }
            dao.dirtyOccurrences(PUSH_BATCH - batch.size).forEach { batch += SyncJson.of(it) }
            dao.dirtyBlocks(PUSH_BATCH - batch.size).forEach { batch += SyncJson.of(it) }
            if (batch.isEmpty()) return
            api.push(batch)
            dao.saveMeta(batch.map { SyncMeta(it.table, it.id, it.updatedAt) })
        }
    }

    // 서버 번호(seq) 기준으로 바뀐 행을 받아 적용한다
    private suspend fun pullAll(api: SyncApi) {
        var since = prefs.getLong(SINCE, 0)
        while (true) {
            val res = api.pull(since, PULL_PAGE)
            apply(res.getJSONArray("rows"))
            since = res.getLong("nextSince")
            prefs.edit().putLong(SINCE, since).apply()
            if (!res.getBoolean("hasMore")) return
        }
    }

    // 폰에 있는 행이 더 최근이면 건드리지 않는다(곧 서버로 올라감). 서버 것이 더 최근이면 덮어쓴다
    private suspend fun apply(rows: JSONArray) {
        val dao = db.syncDao()
        db.withTransaction {
            val groups = ArrayList<Group>()
            val categories = ArrayList<Category>()
            val buckets = ArrayList<StatBucket>()
            val tasks = ArrayList<Task>()
            val subtasks = ArrayList<Subtask>()
            val occurrences = ArrayList<Occurrence>()
            val blocks = ArrayList<TimeBlock>()
            val metas = ArrayList<SyncMeta>()

            for (i in 0 until rows.length()) {
                val r = rows.getJSONObject(i)
                val table = r.getString("table")
                val id = r.getString("id")
                val at = r.getLong("updatedAt")
                val deleted = r.getBoolean("deleted")
                val d = r.getJSONObject("data")

                val local: Long? = when (table) {
                    "groups" -> dao.groupAt(id)
                    "categories" -> dao.categoryAt(id)
                    "stat_buckets" -> dao.bucketAt(id)
                    "tasks" -> dao.taskAt(id)
                    "subtasks" -> dao.subtaskAt(id)
                    "occurrences" -> dao.occurrenceAt(id)
                    "time_blocks" -> dao.blockAt(id)
                    else -> continue // 이 앱이 모르는 표는 건너뜀
                }
                if (local != null && local > at) continue
                if (local == null || local < at) {
                    when (table) {
                        "groups" -> groups += SyncJson.group(id, at, deleted, d)
                        "categories" -> categories += SyncJson.category(id, at, deleted, d)
                        "stat_buckets" -> buckets += SyncJson.bucket(id, at, deleted, d)
                        "tasks" -> tasks += SyncJson.task(id, at, deleted, d)
                        "subtasks" -> subtasks += SyncJson.subtask(id, at, deleted, d)
                        "occurrences" -> occurrences += SyncJson.occurrence(id, at, deleted, d)
                        "time_blocks" -> blocks += SyncJson.block(id, at, deleted, d)
                    }
                }
                metas += SyncMeta(table, id, at)
            }

            dao.putGroups(groups)
            dao.putCategories(categories)
            dao.putBuckets(buckets)
            dao.putTasks(tasks)
            dao.putSubtasks(subtasks)
            dao.putOccurrences(occurrences)
            dao.putBlocks(blocks)
            dao.saveMeta(metas)
        }
    }

    companion object {
        private const val URL_KEY = "url"
        private const val TOKEN_KEY = "token"
        private const val SINCE = "since" // 서버에서 어디(seq)까지 받았는지
        private const val LAST = "lastSyncAt"
        private const val PUSH_BATCH = 500
        private const val PULL_PAGE = 500

        @Volatile
        private var instance: SyncManager? = null

        fun get(context: Context): SyncManager =
            instance ?: synchronized(this) {
                instance ?: SyncManager(context.applicationContext).also { instance = it }
            }
    }
}
