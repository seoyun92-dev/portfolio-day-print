package dev.seoyun.dayprint.ui.stats

import dev.seoyun.dayprint.ui.theme.FontSizes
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.SyncManager
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Surface

@Composable
fun SettingsScreen(
    onStats: () -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val sync = SyncManager.get(LocalContext.current)
    val status by sync.status.collectAsState()
    var syncOpen by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        Text("설정", Modifier.padding(horizontal = 16.dp, vertical = 14.dp), color = Ink, fontSize = FontSizes.Heading, fontWeight = FontWeight.Bold)
        SettingRow("통계 분류", onStats)
        SettingRow("동기화", { syncOpen = true }, Modifier.padding(top = 8.dp))
        status.error?.let {
            Text(it, Modifier.padding(horizontal = 30.dp, vertical = 10.dp), color = Bad, fontSize = FontSizes.Caption)
        }
        Spacer(Modifier.weight(1f))
        bottomBar()
    }

    if (syncOpen) SyncSheet { syncOpen = false }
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
        Text(label, Modifier.weight(1f), color = Ink, fontSize = FontSizes.Title)
        LineIcon(IconPath.RIGHT, Faint, size = 14.dp)
    }
}
