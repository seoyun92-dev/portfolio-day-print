package dev.seoyun.dayprint.ui.stats

import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.SyncManager
import dev.seoyun.dayprint.ui.common.IconAction
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.ModalSheet
import dev.seoyun.dayprint.ui.common.SheetCheck
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// 세 줄 모두 같은 라벨 칸 너비라서 글자 시작선이 맞는다
private val LabelWidth = 96.dp

private val TimeFormat = DateTimeFormatter.ofPattern("MM.dd HH:mm")

fun syncTimeText(lastSyncAt: Long): String =
    if (lastSyncAt == 0L) "아직 안 했어요"
    else Instant.ofEpochMilli(lastSyncAt).atZone(ZoneId.systemDefault()).format(TimeFormat)

@Composable
fun SyncSheet(onClose: () -> Unit) {
    val sync = SyncManager.get(LocalContext.current)
    val status by sync.status.collectAsState()
    var url by rememberSaveable { mutableStateOf(sync.serverUrl) }
    var token by rememberSaveable { mutableStateOf(sync.token) }
    val ready = url.isNotBlank() && token.isNotBlank()

    ModalSheet(
        "동기화", onClose,
        action = {
            SheetCheck("저장", enabled = ready) {
                sync.saveConfig(url, token)
                onClose()
            }
        },
    ) {
        SyncField("서버 주소", url, { url = it }, KeyboardType.Uri, secret = false)
        SyncField("토큰", token, { token = it }, KeyboardType.Password, secret = true)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 46.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("마지막 동기화", Modifier.width(LabelWidth), color = Muted, fontSize = FontSizes.Body)
            Text(
                if (status.running) "동기화 중…" else syncTimeText(status.lastSyncAt),
                Modifier.weight(1f), color = Ink, fontSize = FontSizes.Title,
            )
            IconAction(
                IconPath.SYNC, Accent, "지금 동기화",
                enabled = ready && !status.running, size = 20.dp,
                onClick = { sync.saveConfig(url, token) },
            )
        }
        status.error?.let {
            Text(it, Modifier.padding(top = 2.dp), color = Bad, fontSize = FontSizes.Caption)
        }
    }
}

@Composable
private fun SyncField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardType,
    secret: Boolean,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .drawBehind {
                val line = 1.dp.toPx()
                drawRect(Line, Offset(0f, size.height - line), Size(size.width, line))
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.width(LabelWidth), color = Muted, fontSize = FontSizes.Body)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = TextStyle(color = Ink, fontSize = FontSizes.Title),
            cursorBrush = SolidColor(Accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        )
    }
}
