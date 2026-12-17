package dev.seoyun.dayprint.ui.today

import androidx.compose.ui.unit.sp
import dev.seoyun.dayprint.ui.theme.FontSizes
import dev.seoyun.dayprint.ui.common.ScreenFrame
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import dev.seoyun.dayprint.ui.calendar.PeriodRow
import androidx.compose.runtime.produceState
import dev.seoyun.dayprint.ui.common.CardMaker
import dev.seoyun.dayprint.ui.common.TimelineEntry
import dev.seoyun.dayprint.ui.common.timelineEntries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.seoyun.dayprint.ui.calendar.CalendarData
import dev.seoyun.dayprint.ui.calendar.FilterButton
import dev.seoyun.dayprint.data.TimeBlock
import kotlinx.coroutines.launch
import java.time.temporal.ChronoUnit
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import dev.seoyun.dayprint.ui.theme.Sat
import androidx.compose.runtime.remember
import dev.seoyun.dayprint.ui.edit.CalendarDialog
import dev.seoyun.dayprint.ui.common.LocalHeaderActions
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.Group
import dev.seoyun.dayprint.ui.common.Heart
import dev.seoyun.dayprint.ui.common.IconPath
import dev.seoyun.dayprint.ui.common.BulkVisible
import dev.seoyun.dayprint.ui.common.LineIcon
import dev.seoyun.dayprint.ui.common.LocalOpenMenu
import dev.seoyun.dayprint.ui.theme.Accent
import dev.seoyun.dayprint.ui.theme.Bad
import dev.seoyun.dayprint.ui.theme.Bg
import dev.seoyun.dayprint.ui.theme.Faint
import dev.seoyun.dayprint.ui.theme.Ink
import dev.seoyun.dayprint.ui.theme.Line
import dev.seoyun.dayprint.ui.theme.Muted
import dev.seoyun.dayprint.ui.theme.Surface
import java.time.DayOfWeek
import java.time.LocalDate

val Pad = 16.dp
val ListStart = 20.dp // 카드 목록의 시작선 (제목·탭의 Pad 보다 한 칸 안쪽) // 모든 제목·카드·목록의 시작선
val DayNames = listOf("월", "화", "수", "목", "금", "토", "일")

private const val DAY_PAGES = 4000
private const val TODAY_INDEX = DAY_PAGES / 2

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onEdit: (TaskItem) -> Unit,
    onAddDetail: (String, LocalDate, String?) -> Unit,
    onSummary: (LocalDate, List<TaskItem>) -> Unit,
    data: CalendarData,
    rows: List<TimeBlock>,
    bottomBar: @Composable () -> Unit,
) {
    val real by viewModel.state.collectAsState()
    val today = real.today
    fun pageOf(day: LocalDate) = TODAY_INDEX + ChronoUnit.DAYS.between(today, day).toInt()

    // 좌우로 밀면 하루씩
    val pager = rememberPagerState(initialPage = pageOf(viewModel.day ?: today)) { DAY_PAGES }
    val scope = rememberCoroutineScope()
    val date = today.plusDays((pager.currentPage - TODAY_INDEX).toLong())
    LaunchedEffect(pager.currentPage) { viewModel.day = date.takeIf { it != today } }
    // 하단 탭을 다시 눌러 오늘로 돌아온 경우 등
    LaunchedEffect(viewModel.day, today) {
        val page = pageOf(viewModel.day ?: today)
        if (page != pager.currentPage) pager.scrollToPage(page)
    }
    // 기간 필터 ("시작,끝"). 걸리면 일별 목록 자리에 그 기간의 목록이 나오고, 머리글·탭·퍼센트는 그대로
    var periodRaw by rememberSaveable { mutableStateOf("") }
    // 날짜를 옮기면(큰 날짜의 캘린더, 주간 보기의 날짜, "오늘") 기간 필터는 풀리고 그날의 일 보기로
    val go: (LocalDate) -> Unit = { day ->
        periodRaw = ""
        scope.launch { pager.scrollToPage(pageOf(day)) }
    }

    var filtering by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) } // 언젠가에서 뽑기 시트
    // 타임라인 보기 모드 (앱을 다시 열면 일반 목록). 월 보기에서 날짜를 눌러 오면 켜진 채로 열림
    val timeline = viewModel.timeline
    val periodList = rememberLazyListState()
    var periodJump by remember { mutableStateOf(0) }
    val period = remember(periodRaw) {
        periodRaw.split(",").takeIf { it.size == 2 }?.let { LocalDate.parse(it[0]) to LocalDate.parse(it[1]) }
    }
    if (filtering) PeriodFilterSheet(
        period, today,
        onPick = { picked -> periodRaw = picked?.let { "${it.first},${it.second}" }.orEmpty(); filtering = false },
        onClose = { filtering = false },
    )

    // 기간 안의 카드들(그룹 탭 거르기 전). 카드 계산은 백그라운드에서 한 번만
    val periodEntries by produceState<List<TimelineEntry>?>(null, period, data, rows, real.all) {
        val r = period
        value = if (r == null) null else withContext(Dispatchers.Default) {
            val (sorted, _) = timelineEntries(data.tasks, data, CardMaker(data, rows), real.all, today)
            sorted.filter { (_, _, day) -> day != null && day >= r.first && day <= r.second }
        }
    }

    val flow = remember(date) { viewModel.stateOf(date) }
    val viewed by flow.collectAsState(initial = real)
    // 디데이는 언제나 진짜 오늘 기준
    val header0 = viewed.copy(today = date, dday = real.dday, ddays = real.ddays)
    // 기간 필터가 걸려 있으면 그룹 탭 안의 그 기간 카드만 보이고, 퍼센트도 그 카드들 기준(평균 진행률). 없으면 지금 그대로
    val periodShown = remember(periodEntries, header0.selectedTab) {
        val tab = header0.selectedTab
        periodEntries?.filter { tab == null || it.first.group.within(tab) }
    }
    val periodItems = remember(periodShown) { periodShown?.map { it.first } }
    val header = periodItems?.let { header0.copy(percent = percentOfItems(it), all = it) } ?: header0

    ScreenFrame {
        Header(
            header, realToday = today, onDay = go,
            action = {
                // 기간 필터 중에는 날짜별 타임라인이 의미 없어서 전환 버튼을 숨김
                if (period == null) TimelineButton(active = timeline) { viewModel.timeline = !timeline }
                FilterButton(active = period != null) { filtering = true }
            },
            tabs = {
                FilterTabs(header.tabs, header.subTabs, header.selectedTab, viewModel::selectTab) {
                    Text(
                        "${header.percent}%",
                        Modifier.clickable { onSummary(date, header.all) }.padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                        color = Accent, fontSize = FontSizes.Body, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                    )
                }
            },
        )

        // 날짜마다의 목록 스크롤 상태
        val lists = remember { mutableStateMapOf<LocalDate, LazyListState>() }
        var addedId by remember { mutableStateOf<String?>(null) } // 방금 추가한 할일, 목록에 나타나면 그 카드로 이동
        // 다른 화면에서 복사한 할일도 같은 방식으로 이동
        LaunchedEffect(viewModel.focusId) {
            viewModel.focusId?.let { addedId = it }
            viewModel.focusId = null
        }
        val range = period
        if (range != null) Box(Modifier.weight(1f).fillMaxWidth()) {
            PeriodList(periodShown, real.today, periodList, periodJump, viewModel, onEdit)
            // 날짜 일 보기와 같은 "오늘" 버튼. 기간 목록에서는 항상 보이고, 오늘에 가장 가까운 항목으로 감(기간 필터는 유지)
            PeriodRow(
                null, "오늘", onLabel = {}, onReset = { periodJump++ },
                modifier = if (periodList.canScrollBackward) Modifier.background(Bg) else Modifier,
            )
        } else Box(Modifier.weight(1f).fillMaxWidth()) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { index ->
                val day = today.plusDays((index - TODAY_INDEX).toLong())
                val pageFlow = remember(day) { viewModel.stateOf(day) }
                val state by pageFlow.collectAsState(initial = if (day == today) real else null)
                val list = rememberLazyListState()
                DisposableEffect(day) {
                    lists[day] = list
                    onDispose { lists.remove(day) }
                }
                state?.let { loaded ->
                    if (timeline) TimelineList(loaded, today, viewModel, onEdit, list, addedId.takeIf { day == date }) { addedId = null }
                    else DayList(loaded, today, viewModel, onEdit, list, addedId.takeIf { day == date }) { addedId = null }
                    // 일괄 편집의 '전체 선택'은 지금 보는 날의 카드들
                    if (day == date) BulkVisible(loaded.open + loaded.finished + loaded.canceled)
                }
            }
            // 캘린더의 "오늘"과 같은 자리. 목록을 스크롤해도 그대로 있음
            // 스크롤해서 카드가 밑으로 지나갈 때만 줄 전체에 바탕색
            if (date != today) PeriodRow(
                null, "오늘", onLabel = {}, onReset = { go(today) },
                modifier = if (lists[date]?.canScrollBackward == true) Modifier.background(Bg) else Modifier,
            )
        }

        QuickAdd(
            "${addDayText(date, today)} 할일 적기", { viewModel.addTask(it, date, groupId = header.selectedTab) { id -> addedId = id } }, { onAddDetail(it, date, header.selectedTab) },
            onPick = { picking = true },
        )
        if (picking) SomedayPickSheet(real, date, viewModel) { picking = false }
        bottomBar()
    }
}

@Composable
private fun DayList(state: TodayState, today: LocalDate, viewModel: TodayViewModel, onEdit: (TaskItem) -> Unit, list: LazyListState, addedId: String?, onFocused: () -> Unit) {
    // 새로 추가한 카드가 목록에 들어오면 그 위치로 스크롤 (맨 위 "할 일" 제목이 0번)
    LaunchedEffect(addedId, state.open) {
        if (addedId == null) return@LaunchedEffect
        val index = state.open.indexOfFirst { it.key == addedId }
        if (index >= 0) {
            list.animateScrollToItem(index + 1)
            onFocused()
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(start = ListStart, end = Pad, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SectionTitle("할 일", state.open.size) }
        items(state.open, key = { it.key }) { item ->
            TaskCard(item, today, { viewModel.toggleTask(item) }, { viewModel.toggleSubtask(item, it) }, { onEdit(item) })
        }
        if (state.finished.isNotEmpty()) {
            item { SectionTitle("완료", state.finished.size) }
            items(state.finished, key = { it.key }) { item ->
                TaskCard(item, today, { viewModel.toggleTask(item) }, { viewModel.toggleSubtask(item, it) }, { onEdit(item) })
            }
        }
        if (state.canceled.isNotEmpty()) {
            item { SectionTitle("취소", state.canceled.size) }
            items(state.canceled, key = { it.key }) { item ->
                TaskCard(item, today, { viewModel.toggleTask(item) }, { viewModel.toggleSubtask(item, it) }, { onEdit(item) })
            }
        }
    }
}

@Composable
fun Header(
    state: TodayState,
    onDateClick: (() -> Unit)? = null,
    realToday: LocalDate = state.today, // 일 보기처럼 state.today 가 보고 있는 날일 때 넘김
    onDay: ((LocalDate) -> Unit)? = null, // 있으면 날짜·요일을 눌러도 이 화면에 머묾
    action: @Composable () -> Unit = {},
    tabs: @Composable () -> Unit = {}, // 머리글 아래에 이어 붙는 탭 줄
) {
    val today = state.today
    val actions = LocalHeaderActions.current
    // 날짜를 직접 옮기는 화면이 아니면, 고른 날의 일 보기로
    var picking by remember { mutableStateOf(false) }
    val openDay = onDay ?: actions.openDay
    if (picking) CalendarDialog(false, today, today, { picking = false }) { picked, _ -> openDay(picked) }
    ScreenHeader(state, action, tabs) {
        HeaderDate(today, state.week, realToday, { if (onDateClick != null) onDateClick() else picking = true }, openDay)
    }
}

// 날짜 자리 줄의 내용(큰 날짜, 연월·요일, 주간 보기). 이 줄의 높이는 이 내용이 정함.
// 모아보기는 같은 내용을 투명하게 깔아 두어 높이를 똑같이 차지하고, 그 위에 제목을 얹음
@Composable
fun RowScope.HeaderDate(
    today: LocalDate,
    week: List<Pair<LocalDate, List<String>>>,
    realToday: LocalDate,
    onDateClick: () -> Unit,
    openDay: (LocalDate) -> Unit,
) {
    Text(
        today.dayOfMonth.toString(),
        Modifier.clickable(onClick = onDateClick),
        fontSize = FontSizes.Hero, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace,
        letterSpacing = (-2).sp,
    )
    Column(Modifier.padding(start = 10.dp)) {
        Text("${today.year}.${today.monthValue}", color = Muted, fontSize = FontSizes.Caption)
        Text(
            "${DayNames[today.dayOfWeek.value - 1]}요일",
            color = weekendColor(today, Ink), fontSize = FontSizes.Title, fontWeight = FontWeight.Bold,
        )
    }
    // 날짜 옆에 남는 폭만큼 키움
    Box(Modifier.weight(1f).padding(start = 8.dp), contentAlignment = Alignment.CenterEnd) {
        Week(week, today, realToday, openDay)
    }
}

// 머리글의 틀: ☰ 줄(+화면별 버튼), 날짜 자리 줄, D-day 줄. 오늘 탭과 모아보기 등이 같이 쓰므로 세로 위치가 구조적으로 같음.
// ☰ 서랍 줄의 위쪽 여백과 높이. 일괄 선택 모드의 위쪽 바(BulkBars)가 이 줄만 정확히 덮도록 같은 값을 씀
val MenuRowTop = 10.dp
val MenuRowHeight = 22.dp

// dateRow 만 화면마다 갈아끼움
@Composable
fun HeaderFrame(
    state: TodayState,
    action: @Composable () -> Unit = {},
    dateRow: @Composable RowScope.() -> Unit,
) {
    val actions = LocalHeaderActions.current
    Column(Modifier.padding(start = Pad, end = Pad, top = MenuRowTop)) {
        // ☰ 오른쪽 끝은 화면별 버튼 자리. 버튼이 있든 없든 높이는 같게
        Row(Modifier.height(MenuRowHeight), verticalAlignment = Alignment.CenterVertically) {
            val openMenu = LocalOpenMenu.current
            Box(Modifier.size(width = 40.dp, height = MenuRowHeight).clickable(onClick = openMenu), contentAlignment = Alignment.CenterStart) {
                LineIcon(IconPath.MENU, Ink, size = 22.dp)
            }
            Spacer(Modifier.weight(1f))
            action()
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, content = dateRow)
        val dday = state.dday
        if (dday != null) {
            DdayLine(dday.first, dday.second, actions.openDday)
        } else if (state.ddays.isNotEmpty()) {
            // 핀이 없어도 목록은 열 수 있게
            Text(
                "D-DAY ${state.ddays.size}",
                Modifier.padding(top = 10.dp).clickable(onClick = actions.openDday),
                color = Muted, fontSize = FontSizes.Caption,
            )
        }
    }
}

// 머리글의 D-day 줄: 빨간 배지 + 이름. 모아보기 화면도 같이 씀
@Composable
fun DdayLine(days: Long, title: String, onClick: () -> Unit) {
    Row(Modifier.padding(top = 10.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(
            ddayText(days),
            Modifier.background(lerp(Surface, Bad, 0.12f), RoundedCornerShape(5.dp)).padding(horizontal = 7.dp, vertical = 3.dp),
            color = Bad, fontSize = FontSizes.Body, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
        )
        Text(title, Modifier.padding(start = 7.dp), fontSize = FontSizes.Caption, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun weekendColor(day: LocalDate, other: Color) = when (day.dayOfWeek) {
    DayOfWeek.SUNDAY -> Bad
    DayOfWeek.SATURDAY -> Sat
    else -> other
}

// 이번 주 월~일: 지난 날은 실행한 카테고리 색 하트, 고른 날은 보라 동그라미.
// 다른 날을 보고 있으면 오늘은 테두리 동그라미
@Composable
fun Week(week: List<Pair<LocalDate, List<String>>>, selected: LocalDate, today: LocalDate, onDay: (LocalDate) -> Unit) {
    BoxWithConstraints(contentAlignment = Alignment.CenterEnd) {
        // 폰 너비에 맞춰 한 칸 크기를 정함 (접은 폴드처럼 좁으면 작아짐)
        val cell = (maxWidth / 7).coerceAtMost(30.dp)
        val circle = cell - 2.dp
        Row {
            week.forEach { (day, colors) ->
                val isSelected = day == selected
                Column(Modifier.width(cell).clickable { onDay(day) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        DayNames[day.dayOfWeek.value - 1],
                        color = if (isSelected) Accent else weekendColor(day, Muted),
                        fontSize = FontSizes.Caption,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                    Box(Modifier.size(circle), contentAlignment = Alignment.Center) {
                        if (isSelected) {
                            Box(Modifier.size(circle).background(Accent, CircleShape), contentAlignment = Alignment.Center) {
                                Text(day.dayOfMonth.toString(), color = Color.White, fontSize = FontSizes.Caption, lineHeight = 13.sp, fontFamily = FontFamily.Monospace)
                            }
                        } else if (day == today) {
                            Box(Modifier.size(circle).border(1.5.dp, Accent, CircleShape), contentAlignment = Alignment.Center) {
                                Text(day.dayOfMonth.toString(), color = Accent, fontSize = FontSizes.Caption, lineHeight = 13.sp, fontFamily = FontFamily.Monospace)
                            }
                        } else if (day < today) {
                            Heart(colors.map(::colorOf), size = circle * 0.7f)
                        }
                    }
                }
            }
        }
    }
}

// 탭 줄 영역의 틀: 머리글 아래 6dp. 오늘 탭·모아보기가 같이 씀
@Composable
fun TabArea(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), content = content)
}

// 글자 탭 한 줄 + 아래 구분선. 탭이 많으면 이 줄만 좌우로 밀어 보고, trailing(퍼센트 등)은 오른쪽에 고정
@Composable
fun <T> TabBar(
    items: List<Pair<T, String>>,
    selected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().bottomLine().padding(start = Pad, end = Pad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (id, name) -> TabLabel(name, selected(id), FontSizes.Body) { onSelect(id) } }
        }
        // 오른쪽 글자가 없는 화면도 같은 높이의 투명 글자를 두어, 탭 줄 높이(=아래 구분선 위치)가 오늘 탭과 같게 함
        if (trailing != null) {
            trailing()
        } else {
            Text(
                "0%",
                Modifier.alpha(0f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                fontSize = FontSizes.Body, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
            )
        }
    }
}

// 상단 공통 레이아웃: 머리글 틀(☰ 줄 + 날짜 자리 + D-day 줄) 아래에 탭 영역. 슬롯: action(☰ 오른쪽), dateRow(날짜·제목·주간 보기), tabs
@Composable
fun ScreenHeader(
    state: TodayState,
    action: @Composable () -> Unit = {},
    tabs: @Composable () -> Unit = {},
    dateRow: @Composable RowScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        HeaderFrame(state, action, dateRow)
        tabs()
    }
}

// 2차 그룹이 있는 탭을 고르면 아래에 하위 탭 줄이 생기고 화면이 밀림
@Composable
fun FilterTabs(
    tabs: List<Group>,
    subTabs: List<Group>,
    selectedTab: String?,
    onSelect: (String?) -> Unit,
    trailing: @Composable () -> Unit,
) {
    var folded by rememberSaveable { mutableStateOf(false) } // 고른 탭을 다시 눌러 접음
    // 고른 것이 2차면 그 위의 1차
    val parent = subTabs.firstOrNull { it.id == selectedTab }?.parentId ?: selectedTab
    val children = if (parent == null) emptyList() else subTabs.filter { it.parentId == parent }

    TabArea {
        TabBar(
            items = listOf<Pair<String?, String>>(null to "전체") + tabs.map { it.id to it.name },
            selected = { parent == it },
            onSelect = { id ->
                // 고른 탭을 다시 누르면 하위 탭 줄을 접고(접을 때는 안 보이는 필터가 남지 않게 1차 전체로), 다른 탭이면 펼침
                folded = if (parent == id) !folded else false
                onSelect(id)
            },
            trailing = trailing,
        )
        AnimatedVisibility(visible = children.isNotEmpty() && !folded) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Pad),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                (listOf(parent to "전체") + children.map { it.id to it.name }).forEach { (id, name) ->
                    TabLabel(name, selectedTab == id, FontSizes.Caption) { onSelect(id) }
                }
            }
        }
    }
}

fun Modifier.bottomLine() =
    drawBehind { drawRect(Line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }

@Composable
fun TabLabel(name: String, selected: Boolean, fontSize: TextUnit, onClick: () -> Unit) {
    Text(
        name,
        Modifier
            .clickable(onClick = onClick)
            .drawBehind {
                if (selected) drawRect(Ink, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
            }
            .padding(vertical = 8.dp),
        color = if (selected) Ink else Muted,
        fontSize = fontSize,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
    )
}

// 카드는 리본 자리 때문에 4dp 들어가 있어서, 제목은 그만큼 당겨 시작선에 맞춤
@Composable
fun SectionTitle(title: String, count: Int) {
    Row(Modifier.offset(x = (-4).dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // 한글과 숫자의 높이가 맞게: 같은 글꼴, 아랫선 맞춤
        Text(title, Modifier.alignByBaseline(), color = Muted, fontSize = FontSizes.Caption, fontWeight = FontWeight.Bold)
        Text(count.toString(), Modifier.alignByBaseline(), color = Muted, fontSize = FontSizes.Caption)
    }
}

// 입력줄에 보여 줄, 추가될 날짜
fun addDayText(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "오늘"
    today.plusDays(1) -> "내일"
    today.minusDays(1) -> "어제"
    else -> "${date.monthValue}월 ${date.dayOfMonth}일 (${DayNames[date.dayOfWeek.value - 1]})"
}

@Composable
fun QuickAdd(hint: String, onAdd: (String) -> Unit, onDetail: (String) -> Unit, onPick: (() -> Unit)? = null) {
    var text by rememberSaveable { mutableStateOf("") }
    val submit = {
        onAdd(text)
        text = ""
    }
    Row(Modifier.fillMaxWidth().padding(start = Pad, end = Pad, bottom = 12.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
    // 밑줄은 입력 영역(엔터까지)에만. 보관함 버튼은 줄 밖
    Row(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .offset(y = 4.dp) // 입력줄을 조금 아래로 (보관함 버튼 위치는 그대로)
            .drawBehind { drawRect(Accent, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // + 는 적던 제목을 채운 채로 추가 시트를 연다
        Box(
            Modifier.size(28.dp).clickable {
                onDetail(text)
                text = ""
            },
            contentAlignment = Alignment.CenterStart,
        ) {
            LineIcon(IconPath.PLUS, Accent, size = 18.dp, strokeWidth = 2.4f)
        }
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = TextStyle(color = Ink, fontSize = FontSizes.Title),
            cursorBrush = SolidColor(Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            decorationBox = { field ->
                Box {
                    if (text.isEmpty()) Text(hint, color = Muted)
                    field()
                }
            },
        )
        Box(Modifier.size(36.dp).clickable { submit() }, contentAlignment = Alignment.Center) {
            LineIcon(IconPath.ENTER, Muted, size = 16.dp)
        }
    }
    // 모아둔 할일에서 뽑기 (아이콘만)
    if (onPick != null) {
        // 대표색 버튼: 입력줄은 그대로 두고 버튼만 아래로 내려 위·아래 카드/바 사이 가운데에 둠
        Box(
            Modifier.padding(start = 8.dp).offset(y = 4.dp).size(36.dp).background(Accent, RoundedCornerShape(10.dp)).clickable(onClick = onPick),
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(IconPath.STACK, Color.White, size = 20.dp, strokeWidth = 1.8f)
        }
    }
    }
}

// 일반 목록 ↔ 타임라인 전환. 타임라인일 때 보라색 (FilterButton 과 같은 크기)
@Composable
private fun TimelineButton(active: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(width = 28.dp, height = 22.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        LineIcon(IconPath.TIMELINE, if (active) Accent else Faint, size = 19.dp, strokeWidth = 1.7f)
    }
}
