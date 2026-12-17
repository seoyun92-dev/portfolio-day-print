package dev.seoyun.dayprint.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.ui.common.AppSheet
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.FontSizes
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MAX_LAYERS = 3 // 더미에서 겹쳐 보이는 최대 장수
private val LayerStep = 7.dp // 뒤 카드가 오른쪽 아래로 비껴 나가는 간격
private val StackHeight = 44.dp

// 모아둔 할일을 그룹별 카드 더미로 보여 주고, 더미를 눌러 펼친 뒤 카드를 누르면 보고 있는 날의 할일로 가져옴.
// 가져온 카드는 위쪽에 남겨 두고 되돌리기를 누르면 다시 더미(모아둔 할일)로 돌아감
@Composable
fun SomedayPickSheet(state: TodayState, date: LocalDate, viewModel: TodayViewModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var opened by remember { mutableStateOf<String?>(null) } // 펼친 더미(그룹 id)
    val leaving = remember { mutableStateListOf<String>() } // 올라가는 중인 카드 (사라지는 모션)
    val taken = remember { mutableStateListOf<Taken>() } // 이 시트에서 가져온 카드들

    val kept = state.someday.filter { it.task.dateType == DateType.KEEP && !it.done }
    val stacks = kept.groupBy { it.stackKey() }.toList()

    AppSheet(onClose) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
            Text("언젠가에서 뽑기", Modifier.fillMaxWidth().padding(bottom = 12.dp), textAlign = TextAlign.Center, fontSize = FontSizes.Heading, fontWeight = FontWeight.Bold)

            // 가져온 카드: 보라빛 바탕 상자로 아래 더미 영역과 구분
            if (taken.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 20.dp)
                        .background(lerp(Surface, Accent, 0.07f), RoundedCornerShape(16.dp))
                        .border(1.dp, lerp(Surface, Accent, 0.3f), RoundedCornerShape(16.dp))
                        .padding(start = 8.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                ) {
                    Box(Modifier.padding(start = 4.dp)) {
                        SectionTitle(if (date == state.today) "오늘로 가져옴" else "${date.monthValue}월 ${date.dayOfMonth}일로 가져옴", taken.size)
                    }
                    Column(Modifier.padding(top = 8.dp, start = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        taken.toList().forEach { entry ->
                            // 카드 모양 그대로, 제목줄 끝의 되돌리기로 다시 더미로
                            TaskCard(entry.item, state.today, {}, {}, {}, showWhen = false, plain = true, trailing = {
                                Box(Modifier.size(28.dp).clickable {
                                    viewModel.sendBack(entry.item)
                                    taken.remove(entry)
                                    opened = entry.stack
                                }, contentAlignment = Alignment.Center) {
                                    LineIcon(IconPath.UNDO, Accent, size = 16.dp, strokeWidth = 2f)
                                }
                            })
                        }
                    }
                }
            }

            if (stacks.isNotEmpty()) {
                Box(Modifier.padding(start = 4.dp, bottom = 10.dp)) { SectionTitle("모아둔 할일", kept.size) }
            }
            if (stacks.isEmpty()) {
                Text("모아둔 할일이 없어요", Modifier.padding(vertical = 12.dp), color = Muted, fontSize = FontSizes.Body)
            }
            stacks.forEach { (stack, items) ->
                val open = opened == stack.first
                // 리본이 왼쪽으로 걸치므로 clip 되는 영역 안쪽에 여백을 둠
                Box(Modifier.padding(bottom = 14.dp).animateContentSize()) {
                  Box(Modifier.padding(start = 10.dp)) {
                    if (!open) {
                        Stack(stack.second, items.size) { opened = stack.first }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // 접기
                            Row(
                                Modifier.fillMaxWidth().clickable { opened = null }.padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(stack.second, color = Muted, fontSize = FontSizes.Caption, fontWeight = FontWeight.Bold)
                                Text(items.size.toString(), color = Muted, fontSize = FontSizes.Caption)
                                LineIcon(IconPath.UP, Muted, size = 12.dp)
                            }
                            items.forEach { item ->
                                androidx.compose.runtime.key(item.key) {
                                    AnimatedVisibility(
                                        visible = item.key !in leaving,
                                        enter = fadeIn() + slideInVertically { it / 2 },
                                        exit = fadeOut() + slideOutVertically { -it },
                                    ) {
                                        // 카드 모양은 오늘 탭과 같고, 눌러서 고르기만 하게 위를 덮음
                                        Box {
                                            TaskCard(item, state.today, {}, {}, {}, showWhen = false, plain = true)
                                            Box(Modifier.matchParentSize().clickable {
                                                leaving.add(item.key)
                                                scope.launch {
                                                    delay(260)
                                                    taken.add(Taken(item, stack.first))
                                                    viewModel.bulkMove(listOf(item), date)
                                                    leaving.remove(item.key)
                                                }
                                            })
                                        }
                                    }
                                }
                            }
                        }
                    }
                  }
                }
            }
        }
    }
}

private class Taken(val item: TaskItem, val stack: String)

// 그룹별 더미 기준: 1차 그룹. 그룹이 없으면 "그룹 없음"
private fun TaskItem.stackKey(): Pair<String, String> = (topGroup ?: group)?.let { it.id to it.name } ?: ("none" to "그룹 없음")

// 닫힌 더미: 앞 카드에 그룹 이름과 장수, 뒤 카드는 오른쪽 아래로 조금씩 비껴 나감 (최대 3겹)
@Composable
private fun Stack(name: String, count: Int, onClick: () -> Unit) {
    val layers = minOf(count, MAX_LAYERS)
    val shift = LayerStep * (layers - 1)
    Box(Modifier.fillMaxWidth().height(StackHeight + shift).clickable(onClick = onClick)) {
        BoxWithConstraints(Modifier.matchParentSize()) {
            val width = maxWidth - shift
            for (j in layers - 1 downTo 0) {
                Box(
                    Modifier
                        .offset(x = LayerStep * j, y = LayerStep * j)
                        .width(width)
                        .height(StackHeight)
                        .background(Surface, RoundedCornerShape(12.dp))
                        .border(1.dp, Line, RoundedCornerShape(12.dp)),
                ) {
                    if (j == 0) {
                        Row(Modifier.matchParentSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(name, Modifier.weight(1f), color = Ink, fontSize = FontSizes.Title, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("${count}장", color = Muted, fontSize = FontSizes.Caption)
                        }
                    }
                }
            }
        }
    }
}
