package dev.seoyun.dayprint.ui.stats

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.seoyun.dayprint.data.AppDatabase
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.DashboardData
import dev.seoyun.dayprint.data.parseDashboard
import dev.seoyun.dayprint.data.replaceWith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ImportViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)

    var pending by mutableStateOf<DashboardData?>(null) // 읽어 둔 파일 (확인을 기다림)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    // 파일을 끝까지 읽어 본 뒤에만 지울지 물어본다
    fun open(uri: Uri) {
        message = null
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    parseDashboard(resolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
                }
            }.onSuccess { pending = it }
                .onFailure { message = "읽을 수 없는 파일이에요. 대시보드에서 내보낸 파일을 골라 주세요." }
        }
    }

    fun cancel() {
        pending = null
    }

    fun replace(onDone: () -> Unit) {
        val data = pending ?: return
        pending = null
        viewModelScope.launch {
            runCatching { db.replaceWith(data) }
                .onSuccess {
                    onDone()
                    val done = data.blocks.count { it.kind == BlockKind.DONE }
                    message = "가져왔어요 · 할일 ${data.tasks.size}개, 시간 기록 ${done}개"
                }
                .onFailure { message = "가져오지 못했어요. 앱의 데이터는 그대로예요." }
        }
    }
}
