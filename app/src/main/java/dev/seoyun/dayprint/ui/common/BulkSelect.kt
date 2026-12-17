package dev.seoyun.dayprint.ui.common

import dev.seoyun.dayprint.ui.theme.FontSizes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.ui.edit.CalendarDialog
import dev.seoyun.dayprint.ui.edit.PickItem
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import dev.seoyun.dayprint.ui.today.MenuRowHeight
import dev.seoyun.dayprint.ui.today.MenuRowTop
import dev.seoyun.dayprint.ui.today.Pad
import dev.seoyun.dayprint.ui.today.TaskItem
import java.time.LocalDate

// 여러 카드를 골라 한꺼번에 고치는 선택 상태. TaskCard 를 쓰는 모든 화면이 이 하나를 같이 씀 (MainActivity 에서 LocalBulk 로 내려줌)
@Stable
class BulkSelection {
    var active by mutableStateOf(false) // 선택 모드 (카드를 길게 눌러 시작)
        private set
    var visible by mutableStateOf<List<TaskItem>>(emptyList()) // 지금 화면에 있는 카드들 (전체 선택용)
    private var picked by mutableStateOf<Map<String, TaskItem>>(emptyMap())

    val count: Int get() = picked.size
    val items: List<TaskItem> get() = picked.values.toList()
    fun has(key: String) = key in picked

    fun start(item: TaskItem) {
        active = true
        picked = picked + (item.key to item)
    }

    // 누르면 선택·해제. 모두 해제하면 선택 모드도 끝
    fun toggle(item: TaskItem) {
        picked = if (item.key in picked) picked - item.key else picked + (item.key to item)
        if (picked.isEmpty()) active = false
    }

    fun selectAll() {
        picked = visible.associateBy { it.key }
    }

    fun clear() {
        picked = emptyMap()
        active = false
    }
}

val LocalBulk = staticCompositionLocalOf<BulkSelection?> { null }

// 화면이 지금 보여 주는 카드들을 알려 줌 (전체 선택이 이 카드들을 고름)
@Composable
fun BulkVisible(items: List<TaskItem>) {
    val bulk = LocalBulk.current
    SideEffect { bulk?.visible = items }
}

private enum class BulkSheet { CATEGORY, DATE, DELETE }

// 글꼴 위아래 여백을 없애고 줄 높이 안에서 가운데에 두는 글자 모양 (좁은 줄 안에서 글자가 아래로 처지지 않게)
private fun centered(size: TextUnit, weight: FontWeight) = TextStyle(
    fontSize = size, fontWeight = weight, lineHeight = size * 1.25f,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

// 선택 모드의 위쪽 줄(취소 · N개 선택 · 전체 선택)과 아래쪽 작업 줄(분류 / 날짜 / 내일로 / 완료 / 취소 / 삭제). 화면 위에 덮음
@Composable
fun BoxScope.BulkBars(
    bulk: BulkSelection,
    pickItems: List<PickItem>,
    today: LocalDate,
    onCategory: (categoryId: String?, groupId: String?) -> Unit,
    onDate: (LocalDate) -> Unit,
    onDone: (Boolean) -> Unit,
    onCancel: (Boolean) -> Unit,
    onTomorrow: () -> Unit,
    onDelete: (whole: Boolean) -> Unit,
) {
    if (!bulk.active) return
    var sheet by remember { mutableStateOf<BulkSheet?>(null) }
    val items = bulk.items
    val finish = { sheet = null; bulk.clear() }

    // 화면 맨 위 ☰ 서랍 줄(위쪽 여백 MenuRowTop + 높이 MenuRowHeight)을 덮음. 바 전체 높이는 ☰ 줄 가운데를 중심으로 위아래가 같게(42dp)라
    // 내용이 바 안에서 가운데이면서 ☰ 와 같은 자리. 날짜 줄은 그 아래 44dp 부터라 안 가림
    Row(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .background(Surface)
            .statusBarsPadding()
            .height(MenuRowTop * 2 + MenuRowHeight) // ☰ 줄 가운데(위 여백 + 줄 높이의 절반)를 중심으로 위아래 대칭
            .padding(horizontal = Pad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ☰ 와 같은 자리에 취소(X)
        Box(Modifier.size(width = 40.dp, height = MenuRowHeight).clickable { bulk.clear() }, contentAlignment = Alignment.CenterStart) {
            LineIcon(IconPath.CLOSE, Muted, size = 20.dp)
        }
        // 글자 위아래의 글꼴 여백을 없애 줄 높이 안에서 정확히 세로 가운데에 오게 함
        Text("${bulk.count}개 선택", Modifier.weight(1f), color = Ink, style = centered(FontSizes.Title, FontWeight.Bold))
        Text("전체 선택", Modifier.clickable { bulk.selectAll() }, color = Accent, style = centered(FontSizes.Body, FontWeight.SemiBold))
    }

    val allDone = items.isNotEmpty() && items.all { it.done }
    val allCanceled = items.isNotEmpty() && items.all { it.canceled }
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(Surface)
            .drawBehind { drawRect(Line, size = Size(size.width, 1.dp.toPx())) }
            .navigationBarsPadding()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BulkButton(IconPath.FOLDER, "분류", Ink) { sheet = BulkSheet.CATEGORY }
        BulkButton(IconPath.CALENDAR, "날짜", Ink) { sheet = BulkSheet.DATE }
        BulkButton(IconPath.RIGHT, "내일로", Ink) {
            onTomorrow()
            bulk.clear()
        }
        BulkButton(IconPath.CHECK, if (allDone) "완료 해제" else "완료", Ink) {
            onDone(!allDone)
            bulk.clear()
        }
        BulkButton(IconPath.CLOSE, if (allCanceled) "취소 해제" else "취소", Ink) {
            onCancel(!allCanceled)
            bulk.clear()
        }
        BulkButton(IconPath.TRASH, "삭제", Bad) { sheet = BulkSheet.DELETE }
    }

    when (sheet) {
        BulkSheet.CATEGORY -> ModalSheet("그룹·카테고리 변경", { sheet = null }) {
            Text(
                "${bulk.count}개 할일을 옮겨요. 반복 할일은 규칙 전체가 바뀌어요.",
                Modifier.padding(bottom = 8.dp), color = Muted, fontSize = FontSizes.Caption,
            )
            Row(
                Modifier.fillMaxWidth().clickable {
                    onCategory(null, null)
                    finish()
                }.padding(vertical = 9.dp),
            ) { Text("없음", color = Muted, fontSize = FontSizes.Body) }
            // 그룹 줄을 누르면 그 그룹만(카테고리 없이), 카테고리 줄을 누르면 그 카테고리로
            CategoryPickList(pickItems, emptySet(), checks = false) { id ->
                if (pickItems.any { it.choice?.id == id }) onCategory(id, null) else onCategory(null, id)
                finish()
            }
        }
        BulkSheet.DATE -> CalendarDialog(false, today, today, { sheet = null }) { date, _ ->
            onDate(date)
            finish()
        }
        BulkSheet.DELETE -> if (items.any { it.occurrence != null }) {
            ChoiceSheet(
                "반복 할일 삭제", { sheet = null },
                listOf(
                    SheetChoice("이번 회차만", IconPath.TRASH, Bad) {
                        onDelete(false)
                        finish()
                    },
                    SheetChoice("전체", IconPath.TRASH, Bad) {
                        onDelete(true)
                        finish()
                    },
                ),
            )
        } else {
            DeleteSheet("${bulk.count}개 삭제", "실행 기록은 남아요.", { sheet = null }) {
                onDelete(true)
                finish()
            }
        }
        null -> Unit
    }
}

@Composable
private fun RowScope.BulkButton(icon: String, label: String, color: Color, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LineIcon(icon, color, size = 20.dp, strokeWidth = 1.7f)
        Text(label, Modifier.padding(top = 3.dp), color = color, style = centered(FontSizes.Small, FontWeight.Normal))
    }
}
