package dev.seoyun.dayprint.ui.stats

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.common.IconAction
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.common.ModalSheet
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface

@Composable
fun SettingsScreen(
    onStats: () -> Unit,
    importer: ImportViewModel,
    onImported: () -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    // 파일 앱마다 json 종류를 다르게 알려 줘서 모든 파일을 고를 수 있게 둠
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importer.open(uri)
    }
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        Text("설정", Modifier.padding(horizontal = 16.dp, vertical = 14.dp), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        SettingRow("통계 분류", onStats)
        SettingRow("대시보드 가져오기", { picker.launch(arrayOf("*/*")) }, Modifier.padding(top = 8.dp))
        importer.message?.let {
            Text(it, Modifier.padding(horizontal = 30.dp, vertical = 10.dp), color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.weight(1f))
        bottomBar()
    }

    importer.pending?.let { data ->
        ModalSheet("전부 바꾸기", importer::cancel) {
            Text(
                "앱의 할일·시간 기록·통계 분류를 모두 지우고\n파일의 할일 ${data.tasks.size}개로 바꿀까요?",
                Modifier.fillMaxWidth().padding(top = 8.dp),
                color = Muted, fontSize = 12.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
            )
            IconAction(
                IconPath.CHECK, Bad, "바꾸기",
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 16.dp)
                    .background(Bad.copy(alpha = 0.12f), CircleShape),
                size = 22.dp, touch = 52.dp, onClick = { importer.replace(onImported) },
            )
        }
    }
}

@Composable
private fun SettingRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .background(Surface, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = Ink, fontSize = 14.sp)
        LineIcon(IconPath.RIGHT, Faint, size = 14.dp)
    }
}
