package dev.seoyun.dayprint.ui.common

import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.ui.calendar.CheckMark
import dev.seoyun.dayprint.ui.calendar.Mark
import dev.seoyun.dayprint.ui.edit.PickItem
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.today.colorOf

// 그룹·카테고리 여러 개 고르는 목록. 캘린더 필터 시트(FilterSheet)와 같은 줄 모양: 왼쪽 접기 화살표, 이름, 오른쪽 체크박스.
// picked 는 고른 그룹·카테고리 id (둘의 id 는 겹치지 않음). 그룹을 고르면 그 아래 줄은 옅은 체크(포함됨), 아래에 고른 게 있으면 체크박스에 −
@Composable
fun CategoryPickList(items: List<PickItem>, picked: Set<String>, checks: Boolean = true, onToggle: (String) -> Unit) {
    // 처음엔 1차 그룹만. 고른 것이 있는 곳은 펼쳐 둠
    var opened by remember {
        mutableStateOf(items.filter { item -> (item.choice?.id ?: item.path.last().first) in picked }.flatMap { item -> item.path.map { it.first } }.toSet())
    }

    @Composable
    fun PickLine(level: Int, name: String, bold: Boolean, mark: Mark, included: Boolean, fold: Boolean?, onFold: () -> Unit, heart: String?, icon: String = "", onClick: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = (level * 16).dp, top = 9.dp, bottom = 9.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 화살표는 접기, 줄의 나머지는 체크
            Box(Modifier.size(20.dp).then(if (fold != null) Modifier.clickable(onClick = onFold) else Modifier), contentAlignment = Alignment.Center) {
                if (fold != null) LineIcon(if (fold) IconPath.DOWN else IconPath.RIGHT, Muted, size = 11.dp)
            }
            if (heart != null) CategoryMark(icon, colorOf(heart))
            Text(
                name, Modifier.weight(1f),
                color = if (mark == Mark.OFF) Muted else Ink,
                fontSize = FontSizes.Body, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            )
            if (checks) Box(Modifier.alpha(if (included) 0.45f else 1f)) { CheckMark(mark) }
        }
    }

    // 이 그룹 아래(하위 그룹·카테고리)에서 고른 것이 있는가
    fun hasPickedBelow(groupId: String) = items.any { other ->
        other.path.any { it.first == groupId } && (other.choice?.id ?: other.path.last().first).let { it != groupId && it in picked }
    }

    Column(Modifier.fillMaxWidth()) {
        items.forEach { item ->
            val choice = item.choice
            if (choice == null) {
                val id = item.path.last().first
                val ancestors = item.path.dropLast(1)
                if (ancestors.all { it.first in opened }) {
                    val open = id in opened
                    val included = ancestors.any { it.first in picked }
                    val mark = when {
                        id in picked || included -> Mark.ON
                        hasPickedBelow(id) -> Mark.PARTIAL
                        else -> Mark.OFF
                    }
                    PickLine(item.path.size - 1, item.path.last().second, true, mark, included && id !in picked, open, { opened = if (open) opened - id else opened + id }, null) { onToggle(id) }
                }
            } else if (item.path.all { it.first in opened }) {
                val included = item.path.any { it.first in picked }
                val mark = if (choice.id in picked || included) Mark.ON else Mark.OFF
                PickLine(item.path.size, choice.name, false, mark, included && choice.id !in picked, null, {}, choice.color, icon = choice.icon) { onToggle(choice.id) }
            }
        }
    }
}
