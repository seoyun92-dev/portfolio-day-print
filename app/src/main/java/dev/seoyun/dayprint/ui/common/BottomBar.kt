package dev.seoyun.dayprint.ui.common

import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Surface
import java.time.LocalDate

enum class MainTab { TODAY, CALENDAR, SOMEDAY, SEARCH, SETTINGS }

@Composable
fun BottomBar(today: LocalDate, selected: MainTab, onSelect: (MainTab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(Surface)
            .drawBehind { drawRect(Line, size = Size(size.width, 1.dp.toPx())) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val todayColor = if (selected == MainTab.TODAY) Accent else Faint
        Box(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(MainTab.TODAY) }, contentAlignment = Alignment.Center) {
            LineIcon(IconPath.TODAY, todayColor, size = 21.dp, strokeWidth = 1.5f)
            Text(today.dayOfMonth.toString(), color = todayColor, fontSize = FontSizes.Mini, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
        }
        Box(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(MainTab.CALENDAR) }, contentAlignment = Alignment.Center) {
            LineIcon(IconPath.CALENDAR, if (selected == MainTab.CALENDAR) Accent else Faint, size = 21.dp, strokeWidth = 1.5f)
        }
        Box(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(MainTab.SOMEDAY) }, contentAlignment = Alignment.Center) {
            LineIcon(IconPath.INBOX, if (selected == MainTab.SOMEDAY) Accent else Faint, size = 21.dp, strokeWidth = 1.5f)
        }
        Box(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(MainTab.SEARCH) }, contentAlignment = Alignment.Center) {
            LineIcon(IconPath.SEARCH, if (selected == MainTab.SEARCH) Accent else Faint, size = 21.dp, strokeWidth = 1.5f)
        }
        Box(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(MainTab.SETTINGS) }, contentAlignment = Alignment.Center) {
            LineIcon(IconPath.GEAR, if (selected == MainTab.SETTINGS) Accent else Faint, size = 21.dp, strokeWidth = 1.5f)
        }
    }
}
