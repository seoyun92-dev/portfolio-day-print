package dev.seoyun.dayprint

import dev.seoyun.dayprint.ui.common.LocalCopyTask
import dev.seoyun.dayprint.ui.stats.StatViewModel
import dev.seoyun.dayprint.ui.stats.SettingsScreen
import dev.seoyun.dayprint.ui.stats.BucketScreen
import dev.seoyun.dayprint.ui.day.PeriodSheet
import dev.seoyun.dayprint.ui.calendar.Period
import dev.seoyun.dayprint.ui.today.percentOfItems
import dev.seoyun.dayprint.ui.today.TaskItem
import dev.seoyun.dayprint.ui.today.DdaySheet
import dev.seoyun.dayprint.ui.today.QuickAdd
import dev.seoyun.dayprint.ui.today.addDayText
import dev.seoyun.dayprint.ui.common.LocalHeaderActions
import dev.seoyun.dayprint.ui.common.HeaderActions
import androidx.compose.runtime.key
import dev.seoyun.dayprint.data.SyncManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.seoyun.dayprint.data.BlockKind
import dev.seoyun.dayprint.data.DateType
import dev.seoyun.dayprint.data.Occurrence
import dev.seoyun.dayprint.ui.calendar.CalendarView
import dev.seoyun.dayprint.ui.calendar.CalendarViewModel
import dev.seoyun.dayprint.ui.calendar.MonthScreen
import dev.seoyun.dayprint.ui.calendar.ThreeDayScreen
import dev.seoyun.dayprint.ui.calendar.WeekScreen
import dev.seoyun.dayprint.ui.calendar.YearScreen
import dev.seoyun.dayprint.ui.common.BottomBar
import dev.seoyun.dayprint.ui.common.BulkBars
import dev.seoyun.dayprint.ui.common.BulkSelection
import dev.seoyun.dayprint.ui.common.LocalBulk
import dev.seoyun.dayprint.ui.common.MainTab
import dev.seoyun.dayprint.ui.common.LocalOpenCategory
import dev.seoyun.dayprint.ui.common.LocalOpenMenu
import dev.seoyun.dayprint.ui.common.LocalPaintCategory
import dev.seoyun.dayprint.ui.common.LocalPaintTask
import dev.seoyun.dayprint.ui.day.DayScreen
import dev.seoyun.dayprint.ui.day.DayViewModel
import dev.seoyun.dayprint.ui.day.PaintTarget
import dev.seoyun.dayprint.ui.day.SummarySheet
import dev.seoyun.dayprint.ui.day.end
import dev.seoyun.dayprint.ui.day.itemOf
import dev.seoyun.dayprint.ui.drawer.CategoryScreen
import dev.seoyun.dayprint.ui.drawer.GroupDrawer
import dev.seoyun.dayprint.ui.drawer.GroupViewModel
import dev.seoyun.dayprint.ui.edit.EditSheet
import dev.seoyun.dayprint.ui.edit.EditViewModel
import dev.seoyun.dayprint.ui.search.SearchScreen
import dev.seoyun.dayprint.ui.someday.SomedayScreen
import dev.seoyun.dayprint.ui.theme.DayprintTheme
import dev.seoyun.dayprint.ui.today.TodayScreen
import dev.seoyun.dayprint.ui.today.TodayViewModel
import java.time.LocalDate
import kotlinx.coroutines.launch

private data class SummaryRequest(val date: LocalDate, val tab: String? = null, val items: List<TaskItem>? = null)

class MainActivity : ComponentActivity() {
    private val todayViewModel: TodayViewModel by viewModels()

    private val editViewModel: EditViewModel by viewModels()
    private val calendarViewModel: CalendarViewModel by viewModels()
    private val dayViewModel: DayViewModel by viewModels()
    private val groupViewModel: GroupViewModel by viewModels()
    private val statViewModel: StatViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        // 앱을 열 때마다 서버와 맞춤 (설정 전이면 아무 일도 안 함)
        SyncManager.get(this).syncSoon()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SyncManager.get(this).start()
        // 밝은 배경이라 상태바 아이콘은 항상 어둡게
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            DayprintTheme {
                var tab by rememberSaveable { mutableStateOf(MainTab.TODAY) }
                val today by todayViewModel.state.collectAsState()
                val bulk = remember { BulkSelection() } // 여러 카드 일괄 편집의 선택 상태 (TaskCard 를 쓰는 모든 화면이 같이 씀)
                val pickItems by editViewModel.pickItems.collectAsState()
                var categoryId by rememberSaveable { mutableStateOf<String?>(null) } // 열어 둔 카테고리 모아보기
                // 모아보기에서 카드의 #태그로 다른 모아보기에 갔을 때, 뒤로 가기로 돌아갈 직전 것들 (쉼표로 이은 id)
                var categoryBack by rememberSaveable { mutableStateOf("") }
                // 모아보기를 나가면(어디서든 categoryId 가 비면) 기록도 비움
                LaunchedEffect(categoryId) { if (categoryId == null) categoryBack = "" }
                // 일 보기를 벗어나면(다른 탭, 월·주 등 다른 보기, 카테고리 모아보기) 칠하던 것을 무조건 비움
                val calendarView = calendarViewModel.view
                LaunchedEffect(tab, categoryId, calendarView) {
                    if (tab != MainTab.CALENDAR || calendarView != CalendarView.DAY || categoryId != null) {
                        dayViewModel.closePaint()
                        dayViewModel.returnTo = null
                    }
                }
                // 월 보기에서 날짜를 눌러 온 오늘 탭이면 뒤로가기로 월 보기에 돌아감
                var fromMonth by rememberSaveable { mutableStateOf(false) }
                // 오늘 탭과 캘린더는 보던 날짜를 이어받음
                val switchTab = { next: MainTab ->
                    if (tab == MainTab.CALENDAR && next != MainTab.CALENDAR) {
                        todayViewModel.day = calendarViewModel.day.takeIf { it != today.today }
                    }
                    if (tab != MainTab.CALENDAR && next == MainTab.CALENDAR) {
                        calendarViewModel.day = todayViewModel.day ?: today.today
                    }
                    tab = next
                }
                val bottomBar = @androidx.compose.runtime.Composable {
                    val shownDay = if (tab == MainTab.CALENDAR) calendarViewModel.day else todayViewModel.day ?: today.today
                    BottomBar(shownDay, tab) {
                        val again = it == tab && categoryId == null
                        fromMonth = false
                        switchTab(it)
                        // 오늘 탭에서 한 번 더 누르면 오늘로(타임라인 보기도 해제), 캘린더에서 한 번 더 누르면 월 보기로
                        if (again && it == MainTab.TODAY) {
                            todayViewModel.day = null
                            todayViewModel.timeline = false
                        }
                        if (again && it == MainTab.CALENDAR) calendarViewModel.view = CalendarView.MONTH
                        categoryId = null
                    }
                }

                var summary by remember { mutableStateOf<SummaryRequest?>(null) } // 열어 둔 하루 요약
                var period by remember { mutableStateOf<Period?>(null) } // 열어 둔 기간 요약
                var ddayOpen by remember { mutableStateOf(false) }
                var bucketsOpen by rememberSaveable { mutableStateOf(false) } // 통계 분류 화면
                // 요약 시트에서 '분류 편집'
                val editBuckets = {
                    summary = null
                    period = null
                    bucketsOpen = true
                }
                var jump by remember { mutableStateOf(0) } // 머리말에서 날짜를 고를 때마다 일 보기를 새로 엶
                val headerActions = remember {
                    HeaderActions(
                        openDay = { date ->
                            calendarViewModel.day = date
                            calendarViewModel.view = CalendarView.DAY
                            tab = MainTab.CALENDAR
                            fromMonth = false
                            jump++
                        },
                        openDday = { ddayOpen = true },
                    )
                }

                // ☰ 서랍. 캘린더의 좌우 밀기와 겹치지 않게 밀어서 열지는 않음
                val drawer = rememberDrawerState(DrawerValue.Closed)
                val scope = rememberCoroutineScope()
                CompositionLocalProvider(
                    LocalOpenMenu provides { scope.launch { drawer.open() } },
                    LocalOpenCategory provides { id ->
                        val current = categoryId
                        // 모아보기 안에서 갈아탈 때만 직전 것을 쌓음 (탭 화면에서 처음 들어갈 때는 쌓지 않음)
                        if (current != null && current != id) categoryBack = (categoryBack.split(",").filter { it.isNotEmpty() } + current).joinToString(",")
                        categoryId = id
                    },
                    LocalBulk provides bulk,
                    LocalHeaderActions provides headerActions,
                    LocalCopyTask provides { item, date, edit ->
                        editViewModel.copy(item, date, edit) { id, day ->
                            // 복사된 날의 오늘 탭으로 가서 그 카드로 스크롤
                            categoryId = null
                            fromMonth = false
                            switchTab(MainTab.TODAY)
                            todayViewModel.day = day.takeIf { it != today.today }
                            todayViewModel.focusId = id
                        }
                    },
                    LocalPaintTask provides { item, kind ->
                        val now = today.today
                        val start = item.task.startDate
                        // 칠할 날: 보고 있는 날. 카테고리 모아보기는 그 할일의 날(기간이면 오늘에 가까운 쪽)
                        val date = when {
                            categoryId == null && tab == MainTab.TODAY -> todayViewModel.day ?: now
                            categoryId == null -> now
                            item.dueDate != null -> item.dueDate ?: now
                            start == null || item.task.dateType == DateType.FOLLOW -> now
                            now < start -> start
                            now > (item.task.endDate ?: start) -> item.task.endDate ?: start
                            else -> now
                        }
                        // 뒤로가기로 카드가 있던 화면(오늘 탭 또는 카테고리 모아보기)으로 돌아가기 위해 지금 상태를 기억
                        val originTab = tab
                        val originCategory = categoryId
                        val originBack = categoryBack
                        val originDay = todayViewModel.day
                        categoryId = null
                        calendarViewModel.day = date
                        calendarViewModel.view = CalendarView.DAY
                        tab = MainTab.CALENDAR
                        fromMonth = false
                        dayViewModel.returnTo = {
                            dayViewModel.closePaint()
                            switchTab(originTab)
                            todayViewModel.day = originDay
                            // 오늘 탭에서 왔으면 칠하던 카드로 스크롤
                            if (originTab == MainTab.TODAY) todayViewModel.focusId = item.key
                            categoryId = originCategory
                            categoryBack = originBack
                        }
                        dayViewModel.paintFrom(
                            date,
                            kind, // 카드에서 계획·실행 아이콘 중 고른 쪽
                            PaintTarget(item.task.id, null),
                        )
                        jump++
                    },
                    LocalPaintCategory provides { id, blockId, date, kind ->
                        // 뒤로가기로 오늘 탭으로 돌아가기 위해 지금 상태를 기억
                        val originTab = tab
                        val originCategory = categoryId
                        val originBack = categoryBack
                        val originDay = todayViewModel.day
                        categoryId = null
                        calendarViewModel.day = date
                        calendarViewModel.view = CalendarView.DAY
                        tab = MainTab.CALENDAR
                        fromMonth = false
                        dayViewModel.returnTo = {
                            dayViewModel.closePaint()
                            switchTab(originTab)
                            todayViewModel.day = originDay
                            if (originTab == MainTab.TODAY) todayViewModel.focusId = "cat:$blockId"
                            categoryId = originCategory
                            categoryBack = originBack
                        }
                        dayViewModel.paintFrom(date, kind, PaintTarget(null, id))
                        jump++
                    },
                ) {
                    Box(Modifier.fillMaxSize()) {
                    ModalNavigationDrawer(
                        drawerContent = {
                            GroupDrawer(
                                groupViewModel, open = drawer.isOpen,
                                onCategory = {
                                    categoryBack = ""
                                    categoryId = it.id
                                    scope.launch { drawer.close() }
                                },
                                onGroup = {
                                    categoryBack = ""
                                    categoryId = it.id // 카테고리·그룹 id 는 겹치지 않음
                                    scope.launch { drawer.close() }
                                },
                            )
                        },
                        drawerState = drawer,
                        gesturesEnabled = drawer.isOpen,
                    ) {
                        // 지워진 카테고리면 원래 화면으로
                        val opened = categoryId?.let { id ->
                            val data by calendarViewModel.data.collectAsState()
                            data.categories.firstOrNull { it.id == id }
                        }
                        val openedGroup = categoryId?.let { id ->
                            val data by calendarViewModel.data.collectAsState()
                            data.groups.firstOrNull { it.id == id }
                        }
                        if (bucketsOpen) {
                            BackHandler { bucketsOpen = false }
                            val data by calendarViewModel.data.collectAsState()
                            BucketScreen(data, statViewModel) { bucketsOpen = false }
                        } else if (opened != null || openedGroup != null) {
                            BackHandler {
                                // 직전 모아보기가 있으면 그리로, 없으면 탭 화면으로
                                val back = categoryBack.split(",").filter { it.isNotEmpty() }
                                if (back.isEmpty()) {
                                    categoryId = null
                                } else {
                                    categoryId = back.last()
                                    categoryBack = back.dropLast(1).joinToString(",")
                                }
                            }
                            val data by calendarViewModel.data.collectAsState()
                            val rows by dayViewModel.rows.collectAsState()
                            CategoryScreen(
                                opened, openedGroup.takeIf { opened == null }, data, rows, today,
                                onToggle = { todayViewModel.toggleTask(it) },
                                onToggleSubtask = { item, subtask -> todayViewModel.toggleSubtask(item, subtask) },
                                onEdit = { editViewModel.openEdit(it.task, it.subtasks, it.occurrence, today.today) },
                                onAdd = { todayViewModel.addTask(it, today.today, opened?.id, openedGroup?.id) },
                                onAddDetail = { editViewModel.openNew(it, today.today, categoryId = opened?.id, groupId = openedGroup?.id) },
                                bottomBar = bottomBar,
                            )
                        } else when (tab) {
                            MainTab.SETTINGS -> {
                                BackHandler { tab = MainTab.TODAY }
                                SettingsScreen(
                                    onStats = { bucketsOpen = true },
                                    bottomBar = bottomBar,
                                )
                            }
                            MainTab.TODAY -> {
                                BackHandler(enabled = fromMonth) {
                                    fromMonth = false
                                    switchTab(MainTab.CALENDAR)
                                    calendarViewModel.view = CalendarView.MONTH
                                }
                                val periodData by calendarViewModel.data.collectAsState()
                                val periodRows by dayViewModel.rows.collectAsState()
                                TodayScreen(
                                    todayViewModel,
                                    onEdit = { editViewModel.openEdit(it.task, it.subtasks, it.occurrence, today.today) },
                                    onAddDetail = { title, date, group -> editViewModel.openNew(title, today.today, date = date, groupId = group) },
                                    onSummary = { date, items -> summary = SummaryRequest(date, today.selectedTab, items) },
                                    data = periodData,
                                    rows = periodRows,
                                    bottomBar = bottomBar,
                                )
                            }
                            MainTab.SOMEDAY -> {
                                BackHandler { tab = MainTab.TODAY }
                                SomedayScreen(
                                    todayViewModel,
                                    onEdit = { editViewModel.openEdit(it.task, it.subtasks, it.occurrence, today.today) },
                                    onAddDetail = { editViewModel.openNew(it, today.today, DateType.KEEP) },
                                    onSummary = { summary = SummaryRequest(today.today, it, null) },
                                    bottomBar = bottomBar,
                                )
                            }
                            MainTab.SEARCH -> {
                                BackHandler { tab = MainTab.TODAY }
                                val data by calendarViewModel.data.collectAsState()
                                val rows by dayViewModel.rows.collectAsState()
                                val pickItems by editViewModel.pickItems.collectAsState()
                                SearchScreen(
                                    data, rows, today, pickItems,
                                    onToggle = { todayViewModel.toggleTask(it) },
                                    onToggleSubtask = { item, subtask -> todayViewModel.toggleSubtask(item, subtask) },
                                    onEdit = { editViewModel.openEdit(it.task, it.subtasks, it.occurrence, today.today) },
                                    bottomBar = bottomBar,
                                )
                            }
                            MainTab.CALENDAR -> {
                                BackHandler { switchTab(MainTab.TODAY) }
                                // 캘린더의 진행률은 오늘 탭에서 고른 그룹과 상관없이 전체
                                val whole = today.copy(percent = percentOfItems(today.all))
                                // 보기를 바꿔도 보던 날짜는 그대로
                                val select = { view: CalendarView -> calendarViewModel.view = view }
                                val openDay = { date: LocalDate ->
                                    calendarViewModel.day = date
                                    calendarViewModel.view = CalendarView.DAY
                                }
                                // 캘린더는 어느 보기에서나 아래 입력줄로 고른 날짜에 추가
                                val calendarAdd = @androidx.compose.runtime.Composable {
                                    val date = calendarViewModel.day
                                    QuickAdd(
                                        "${addDayText(date, today.today)} 할일 적기",
                                        onAdd = { todayViewModel.addTask(it, date) },
                                        onDetail = { editViewModel.openNew(it, today.today, date = date) },
                                    )
                                }
                                val calendarBar = @androidx.compose.runtime.Composable {
                                    calendarAdd()
                                    bottomBar()
                                }
                                when (calendarViewModel.view) {
                                    CalendarView.YEAR -> YearScreen(
                                        calendarViewModel,
                                        header = whole,
                                        onDay = openDay,
                                        onMonth = {
                                            // 고른 달로. 날짜는 그대로 (없는 날이면 말일)
                                            val day = calendarViewModel.day
                                            calendarViewModel.day = day.withDayOfMonth(minOf(day.dayOfMonth, it.lengthOfMonth()))
                                                .withMonth(it.monthValue).withYear(it.year)
                                            calendarViewModel.view = CalendarView.MONTH
                                        },
                                        onSelectView = select,
                                        onSummary = { period = it },
                                        bottomBar = calendarBar,
                                    )
                                    CalendarView.MONTH -> MonthScreen(
                                        calendarViewModel,
                                        header = whole,
                                        onOpen = { event, data ->
                                            var subtasks = data.subtasks.filter { it.taskId == event.task.id }
                                            // 반복 할일의 체크는 회차마다 따로
                                            val occurrence: Occurrence? = event.occurrence
                                            if (occurrence != null) subtasks = subtasks.map { it.copy(done = it.id in occurrence.checkedIds) }
                                            editViewModel.openEdit(event.task, subtasks, occurrence, today.today)
                                        },
                                        // 월 보기에서 날짜를 누르면 그날의 오늘 탭으로
                                        onDay = { date ->
                                            calendarViewModel.day = date
                                            switchTab(MainTab.TODAY)
                                            todayViewModel.timeline = true // 캘린더에서 고를 때는 시간순으로 보고 싶을 때
                                            fromMonth = true
                                        },
                                        onSelectView = select,
                                        onSummary = { period = it },
                                        bottomBar = calendarBar,
                                    )
                                    CalendarView.WEEK -> {
                                        val rows by dayViewModel.rows.collectAsState()
                                        WeekScreen(
                                            calendarViewModel, rows, whole, openDay, select,
                                            onSummary = { period = it },
                                            sheetOpen = editViewModel.draft != null,
                                            onAddPlan = { date, start, end -> editViewModel.openNewAt(whole.today, date, start, end) },
                                            onCopyPlan = { block, date ->
                                                val item = block.taskId?.let { id -> itemOf(calendarViewModel.data.value, whole, block.date, id) }
                                                if (item != null) editViewModel.copy(item, date, false, startMin = block.startMin, endMin = block.end)
                                            },
                                        bottomBar = calendarBar,
                                        )
                                    }
                                    CalendarView.THREE -> {
                                        val rows by dayViewModel.rows.collectAsState()
                                        ThreeDayScreen(
                                            calendarViewModel, rows, whole, openDay, select,
                                            onSummary = { period = it },
                                            sheetOpen = editViewModel.draft != null,
                                            onAddPlan = { date, start, end -> editViewModel.openNewAt(whole.today, date, start, end) },
                                            onCopyPlan = { block, date ->
                                                val item = block.taskId?.let { id -> itemOf(calendarViewModel.data.value, whole, block.date, id) }
                                                if (item != null) editViewModel.copy(item, date, false, startMin = block.startMin, endMin = block.end)
                                            },
                                        bottomBar = calendarBar,
                                        )
                                    }
                                    CalendarView.DAY -> {
                                        val data by calendarViewModel.data.collectAsState()
                                        key(jump) {
                                            DayScreen(
                                                dayViewModel,
                                                data = data,
                                                todayState = whole,
                                                initialDate = calendarViewModel.day,
                                                onDateChange = { calendarViewModel.day = it },
                                                onSelectView = select,
                                                onSummary = { summary = SummaryRequest(it) },
                                                quickAdd = calendarAdd,
                                                bottomBar = bottomBar,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // 선택 모드: 위(취소·N개 선택·전체 선택)와 아래(분류 / 날짜 / 내일로 / 완료 / 취소 / 삭제) 줄을 화면 위에 덮음
                    BulkBars(
                        bulk, pickItems, today.today,
                        onCategory = { category, group -> todayViewModel.bulkCategory(bulk.items, category, group) },
                        onDate = { todayViewModel.bulkMove(bulk.items, it) },
                        onDone = { todayViewModel.bulkDone(bulk.items, it) },
                        onCancel = { todayViewModel.bulkCancel(bulk.items, it) },
                        onTomorrow = { todayViewModel.bulkPostpone(bulk.items) },
                        onDelete = { todayViewModel.bulkDelete(bulk.items, it) },
                    )
                    }
                }
                BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
                // 선택 모드에서는 뒤로가기가 선택 취소 (가장 나중에 등록해 다른 뒤로가기보다 먼저)
                BackHandler(enabled = bulk.active) { bulk.clear() }

                period?.let { shown ->
                    val data by calendarViewModel.data.collectAsState()
                    val rows by dayViewModel.rows.collectAsState()
                    PeriodSheet(data, rows, today.today, shown, onEditBuckets = editBuckets) { period = null }
                }
                summary?.let { request ->
                    val data by calendarViewModel.data.collectAsState()
                    val rows by dayViewModel.rows.collectAsState()
                    SummarySheet(data, rows, today, request.date, request.tab, request.items, onEditBuckets = editBuckets) { summary = null }
                }
                if (ddayOpen) {
                    DdaySheet(
                        today,
                        onAdd = {
                            ddayOpen = false
                            editViewModel.openNew("", today.today, isDday = true)
                        },
                        onPin = { todayViewModel.togglePin(it) },
                        onEdit = {
                            ddayOpen = false
                            editViewModel.openEdit(it.task, it.subtasks, it.occurrence, today.today)
                        },
                    ) { ddayOpen = false }
                }
                EditSheet(editViewModel)
            }
        }
    }

    // 날짜가 바뀐 뒤 다시 열면 오늘로
    override fun onResume() {
        super.onResume()
        todayViewModel.refreshDate()
    }
}
