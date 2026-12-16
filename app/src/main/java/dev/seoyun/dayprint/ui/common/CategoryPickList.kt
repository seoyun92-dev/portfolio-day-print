package dev.seoyun.dayprint.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.edit.PickItem
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.colorOf

// 그룹·카테고리 여러 개 고르는 목록. 할일 수정 시트의 카테고리 목록과 같은 모양(그룹 줄 › 화살표로 접고 펴기, 카테고리 줄)에 체크로 토글.
// picked 는 고른 그룹·카테고리 id (둘의 id 는 겹치지 않음). 그룹을 고르면 그 아래 줄에는 옅은 체크(포함됨)가 붙음
@Composable
fun CategoryPickList(items: List<PickItem>, picked: Set<String>, onToggle: (String) -> Unit) {
    // 처음엔 1차 그룹만. 고른 것이 있는 곳은 펼쳐 둠
    var opened by remember {
        mutableStateOf(items.filter { item -> (item.choice?.id ?: item.path.last().first) in picked }.flatMap { item -> item.path.map { it.first } }.toSet())
    }

    @Composable
    fun PickRow(level: Int, selected: Boolean, included: Boolean, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (selected) lerp(Surface, Accent, 0.08f) else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(start = (8 + level * 16).dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
            if (selected) LineIcon(IconPath.CHECK, Accent, size = 14.dp, strokeWidth = 2.2f)
            else if (included) LineIcon(IconPath.CHECK, Faint, size = 14.dp, strokeWidth = 2.2f)
            else Box(Modifier.size(14.dp))
        }
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        items.forEach { item ->
            val choice = item.choice
            if (choice == null) {
                val id = item.path.last().first
                val ancestors = item.path.dropLast(1)
                if (ancestors.all { it.first in opened }) {
                    val open = id in opened
                    PickRow(item.path.size - 1, id in picked, ancestors.any { it.first in picked }, { onToggle(id) }) {
                        Box(Modifier.clickable { opened = if (open) opened - id else opened + id }.padding(4.dp)) {
                            LineIcon(if (open) IconPath.DOWN else IconPath.RIGHT, Muted, size = 11.dp)
                        }
                        Text(item.path.last().second, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (item.path.all { it.first in opened }) {
                PickRow(item.path.size, choice.id in picked, item.path.any { it.first in picked }, { onToggle(choice.id) }) {
                    Heart(listOf(colorOf(choice.color)))
                    Text(choice.name, color = Ink, fontSize = 13.sp)
                }
            }
        }
    }
}
