package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.AppDestination
import com.example.data.model.CalendarViewMode
import com.example.data.model.EventType
import com.example.data.model.ParsedEventDraft
import com.example.data.model.ThemeMode
import com.example.ui.components.CalendarNavigationDrawerContent
import com.example.ui.components.EventDetailSheet
import com.example.ui.components.EventEditorSheet
import com.example.ui.components.GoogleAccountPickerDialog
import com.example.ui.components.OAuthSigningDiagnosticDialog
import com.example.ui.components.QuickAddAndTemplatesSheet
import com.example.ui.components.SettingsModalSheet
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.MiniMonthCalendar
import com.example.ui.screens.MonthGridView
import com.example.ui.screens.MultiDayTimeGridView
import com.example.ui.screens.ScheduleAgendaView
import com.example.ui.screens.SmartHubScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.MyCalendarTheme
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyCalendarApp(
    viewModel: MyCalendarViewModel,
    onRequestGoogleAuthorization: () -> Unit,
    onConnectOrSyncCalendar: () -> Unit = onRequestGoogleAuthorization
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var fabExpanded by remember { mutableStateOf(false) }

    val darkTheme = when (state.settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        val actionLabel = if (state.undoEventSnapshot != null) "Undo" else null
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = actionLabel,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.undoLastEventAction()
        }
        viewModel.clearSnackbar()
    }

    BackHandler(
        enabled = drawerState.isOpen || state.isSearchActive || state.activeDestination != AppDestination.CALENDAR || fabExpanded
    ) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            fabExpanded -> fabExpanded = false
            state.isSearchActive -> viewModel.setSearchActive(false)
            state.activeDestination != AppDestination.CALENDAR -> viewModel.selectDestination(AppDestination.CALENDAR)
        }
    }

    MyCalendarTheme(
        darkTheme = darkTheme,
        dynamicColor = state.settings.dynamicColorEnabled
    ) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                CalendarNavigationDrawerContent(
                    activeViewMode = state.viewMode,
                    calendars = state.calendars,
                    settings = state.settings,
                    isCalendarConnected = state.isCalendarConnected,
                    hasActiveGoogleToken = state.hasActiveGoogleToken,
                    isSyncing = state.isSyncing,
                    onSelectViewMode = { mode ->
                        viewModel.setViewMode(mode)
                        viewModel.selectDestination(AppDestination.CALENDAR)
                        scope.launch { drawerState.close() }
                    },
                    onToggleCalendarVisibility = { id, visible ->
                        viewModel.toggleCalendarVisibility(id, visible)
                    },
                    onConnectOrSyncCalendar = {
                        scope.launch { drawerState.close() }
                        if (state.hasActiveGoogleToken) viewModel.syncGoogleWorkspace()
                        else onConnectOrSyncCalendar()
                    },
                    onConnectGoogleWorkspace = {
                        scope.launch { drawerState.close() }
                        if (state.hasActiveGoogleToken) viewModel.syncGoogleWorkspace()
                        else onRequestGoogleAuthorization()
                    },
                    onOpenSettings = {
                        scope.launch { drawerState.close() }
                        viewModel.openSettings(true)
                    }
                )
            }
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isExpandedScreen = maxWidth >= 600.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    if (isExpandedScreen) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight().testTag("adaptive_nav_rail")
                        ) {
                            Spacer(modifier = Modifier.height(16.dp))
                            AppDestination.entries.forEach { dest ->
                                val selected = state.activeDestination == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectDestination(dest) },
                                    icon = { Icon(destinationIcon(dest, selected), contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag("nav_tab_${dest.name}")
                                )
                            }
                        }
                    }

                    Scaffold(
                        modifier = Modifier.weight(1f),
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                navigationIcon = {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("top_menu_button")
                                    ) {
                                        Icon(Icons.Default.Menu, contentDescription = "Open navigation menu")
                                    }
                                },
                                title = {
                                    if (state.isSearchActive) {
                                        OutlinedTextField(
                                            value = state.searchQuery,
                                            onValueChange = { viewModel.updateSearchQuery(it) },
                                            placeholder = { Text("Search events, guests, places...") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("calendar_search_input")
                                        )
                                    } else if (state.activeDestination == AppDestination.CALENDAR) {
                                        TextButton(
                                            onClick = { viewModel.toggleMiniMonth() },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                            modifier = Modifier.testTag("month_dropdown_button")
                                        ) {
                                            Column {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = "${state.selectedDate.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${state.selectedDate.year}",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1
                                                    )
                                                    Icon(
                                                        imageVector = if (state.isMiniMonthExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                        contentDescription = "Toggle mini calendar"
                                                    )
                                                }
                                                Text(
                                                    text = "MyCalendar v${BuildConfig.VERSION_NAME}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    modifier = Modifier.testTag("app_title_version")
                                                )
                                            }
                                        }
                                    } else {
                                        Column {
                                            Text(
                                                text = state.activeDestination.label,
                                                style = MaterialTheme.typography.titleLarge
                                            )
                                            Text(
                                                text = "MyCalendar v${BuildConfig.VERSION_NAME}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                actions = {
                                    if (state.activeDestination == AppDestination.CALENDAR) {
                                        IconButton(
                                            onClick = { viewModel.setSearchActive(!state.isSearchActive) },
                                            modifier = Modifier.testTag("top_search_button")
                                        ) {
                                            Icon(
                                                imageVector = if (state.isSearchActive) Icons.Default.Close else Icons.Default.Search,
                                                contentDescription = if (state.isSearchActive) "Close search" else "Search events"
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.jumpToToday() },
                                            modifier = Modifier.testTag("top_today_button")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.Today, contentDescription = "Jump to today")
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            if (state.hasActiveGoogleToken) viewModel.syncGoogleWorkspace()
                                            else onConnectOrSyncCalendar()
                                        },
                                        modifier = Modifier.testTag("top_google_sync_button")
                                    ) {
                                        Icon(
                                            imageVector = if (state.isCalendarConnected) Icons.Default.CloudDone else Icons.Default.CloudSync,
                                            contentDescription = if (state.isCalendarConnected) "Sync Google Calendar" else "Connect Google Calendar",
                                            tint = if (state.isCalendarConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            )
                        },
                        bottomBar = {
                            if (!isExpandedScreen) {
                                NavigationBar(modifier = Modifier.testTag("bottom_nav_bar")) {
                                    AppDestination.entries.forEach { dest ->
                                        val selected = state.activeDestination == dest
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { viewModel.selectDestination(dest) },
                                            icon = { Icon(destinationIcon(dest, selected), contentDescription = dest.label) },
                                            label = { Text(dest.label) },
                                            modifier = Modifier.testTag("nav_tab_${dest.name}")
                                        )
                                    }
                                }
                            }
                        },
                        floatingActionButton = {
                            if (state.activeDestination == AppDestination.CALENDAR) {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AnimatedVisibility(
                                        visible = fabExpanded,
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            SmallFabActionRow(
                                                label = "Focus Block",
                                                icon = Icons.Default.Shield,
                                                tag = "fab_focus_block",
                                                onClick = {
                                                    fabExpanded = false
                                                    viewModel.openNewEventEditor(eventType = EventType.FOCUS_TIME)
                                                }
                                            )
                                            SmallFabActionRow(
                                                label = "Quick-Add & AI",
                                                icon = Icons.Default.AutoAwesome,
                                                tag = "fab_quick_add",
                                                onClick = {
                                                    fabExpanded = false
                                                    viewModel.openQuickAdd(true)
                                                }
                                            )
                                            SmallFabActionRow(
                                                label = "New Event",
                                                icon = Icons.Default.CalendarMonth,
                                                tag = "fab_new_event",
                                                onClick = {
                                                    fabExpanded = false
                                                    viewModel.openNewEventEditor()
                                                }
                                            )
                                        }
                                    }
                                    ExtendedFloatingActionButton(
                                        onClick = { fabExpanded = !fabExpanded },
                                        icon = {
                                            Icon(
                                                imageVector = if (fabExpanded) Icons.Default.Close else Icons.Default.Add,
                                                contentDescription = if (fabExpanded) "Close create menu" else "Create event or quick add"
                                            )
                                        },
                                        text = { Text(if (fabExpanded) "Close" else "Create") },
                                        modifier = Modifier.testTag("calendar_main_fab")
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 960.dp)
                            ) {
                                when (state.activeDestination) {
                                    AppDestination.CALENDAR -> {
                                        // Quick view-mode pill bar + day stepper
                                        CalendarViewToolbar(
                                            activeMode = state.viewMode,
                                            selectedDate = state.selectedDate,
                                            onSelectMode = { viewModel.setViewMode(it) },
                                            onStepPrev = {
                                                val delta = when (state.viewMode) {
                                                    CalendarViewMode.MONTH -> -30L
                                                    CalendarViewMode.WEEK -> -7L
                                                    CalendarViewMode.THREE_DAY -> -3L
                                                    else -> -1L
                                                }
                                                viewModel.shiftDateBy(delta)
                                            },
                                            onStepNext = {
                                                val delta = when (state.viewMode) {
                                                    CalendarViewMode.MONTH -> 30L
                                                    CalendarViewMode.WEEK -> 7L
                                                    CalendarViewMode.THREE_DAY -> 3L
                                                    else -> 1L
                                                }
                                                viewModel.shiftDateBy(delta)
                                            }
                                        )

                                        AnimatedVisibility(visible = state.isMiniMonthExpanded) {
                                            MiniMonthCalendar(
                                                selectedDate = state.selectedDate,
                                                events = state.visibleEvents,
                                                onSelectDate = { d ->
                                                    viewModel.selectDate(d)
                                                    viewModel.toggleMiniMonth()
                                                }
                                            )
                                        }

                                        when (state.viewMode) {
                                            CalendarViewMode.SCHEDULE -> ScheduleAgendaView(
                                                selectedDate = state.selectedDate,
                                                events = state.visibleEvents,
                                                onEventClick = { viewModel.openEventDetail(it.id) },
                                                onCreateEventClick = { viewModel.openQuickAdd(true) },
                                                tasks = state.tasks,
                                                onToggleTask = { viewModel.toggleTaskCompleted(it) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            CalendarViewMode.DAY -> MultiDayTimeGridView(
                                                selectedDate = state.selectedDate,
                                                dayCount = 1,
                                                events = state.visibleEvents,
                                                onEventClick = { viewModel.openEventDetail(it.id) },
                                                onEmptySlotClick = { date, hour -> viewModel.openNewEventEditor(date, hour) },
                                                onDayHeaderClick = { viewModel.selectDate(it) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            CalendarViewMode.THREE_DAY -> MultiDayTimeGridView(
                                                selectedDate = state.selectedDate,
                                                dayCount = 3,
                                                events = state.visibleEvents,
                                                onEventClick = { viewModel.openEventDetail(it.id) },
                                                onEmptySlotClick = { date, hour -> viewModel.openNewEventEditor(date, hour) },
                                                onDayHeaderClick = { viewModel.selectDate(it) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            CalendarViewMode.WEEK -> MultiDayTimeGridView(
                                                selectedDate = state.selectedDate,
                                                dayCount = 7,
                                                events = state.visibleEvents,
                                                onEventClick = { viewModel.openEventDetail(it.id) },
                                                onEmptySlotClick = { date, hour -> viewModel.openNewEventEditor(date, hour) },
                                                onDayHeaderClick = { viewModel.selectDate(it) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            CalendarViewMode.MONTH -> MonthGridView(
                                                selectedDate = state.selectedDate,
                                                events = state.visibleEvents,
                                                onSelectDate = { viewModel.selectDate(it) },
                                                onEventClick = { viewModel.openEventDetail(it.id) },
                                                onCreateEventClick = { viewModel.openQuickAdd(true) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }

                                    AppDestination.TASKS -> TasksScreen(
                                        tasks = state.tasks,
                                        taskLists = state.taskLists,
                                        selectedTaskListId = state.selectedTaskListId,
                                        hasGoogleToken = state.hasActiveGoogleToken,
                                        isSyncing = state.isSyncing,
                                        onSelectTaskList = { viewModel.selectTaskList(it) },
                                        onSyncOrConnectGoogleTasks = {
                                            if (state.hasActiveGoogleToken) viewModel.syncGoogleTasksOnly()
                                            else onRequestGoogleAuthorization()
                                        },
                                        onOpenGoogleTasksApp = { viewModel.openGoogleTasksApp() },
                                        onCreateTask = { t, n, p, d, due -> viewModel.createTask(t, n, p, d, dueDate = due) },
                                        onToggleTask = { viewModel.toggleTaskCompleted(it) },
                                        onDeleteTask = { viewModel.deleteTask(it) },
                                        onTimeBlockTask = { viewModel.timeBlockTaskOntoCalendar(it) }
                                    )

                                    AppDestination.SMART_HUB -> SmartHubScreen(
                                        briefingState = state.briefingState,
                                        conflicts = state.conflicts,
                                        aiConflictState = state.aiConflictState,
                                        freeSlots = state.freeSlots,
                                        durationFilter = state.freeSlotDurationFilter,
                                        energyFilter = state.freeSlotEnergyFilter,
                                        workspaceScanState = state.workspaceScanState,
                                        optimalMeetingState = state.optimalMeetingState,
                                        hasGoogleToken = state.hasActiveGoogleToken,
                                        onGenerateBriefing = { viewModel.generateDailyBriefing() },
                                        onRunConflictResolver = { viewModel.runAiConflictResolver() },
                                        onApplyConflictQuickFix = { warn ->
                                            val target = state.allEvents.firstOrNull { it.id == warn.secondaryEventId }
                                            if (target != null && warn.suggestedNewStartMillis != null) {
                                                viewModel.snoozeOrRescheduleEvent(target, warn.suggestedNewStartMillis, "Conflict Resolved")
                                            }
                                        },
                                        onUpdateFreeSlotFilter = { dur, en, clr -> viewModel.updateFreeSlotFilter(dur, en, clr) },
                                        onBookFreeSlot = { slot ->
                                            viewModel.openNewEventEditor(
                                                draft = ParsedEventDraft(
                                                    title = "",
                                                    startEpochMillis = slot.startEpochMillis,
                                                    endEpochMillis = slot.startEpochMillis + minOf(slot.durationMinutes, 60) * 60_000L,
                                                    energyLevel = slot.recommendedEnergy,
                                                    preBufferMinutes = state.settings.defaultBufferMinutes,
                                                    postBufferMinutes = state.settings.defaultBufferMinutes
                                                )
                                            )
                                        },
                                        onScanGmailAndDrive = { viewModel.scanGmailAndDrive() },
                                        onImportScannedItem = { viewModel.importScannedWorkspaceItem(it) },
                                        onFindOptimalMeetingTimes = { title, dur, loc, emails ->
                                            viewModel.findOptimalMeetingTimes(title, dur, loc, emails)
                                        },
                                        onBookOptimalMeeting = { title, loc, emails, suggestion ->
                                            viewModel.scheduleOptimalMeetingSlot(title, loc, emails, suggestion)
                                        }
                                    )

                                    AppDestination.INSIGHTS -> InsightsScreen(
                                        report = state.analytics,
                                        onPrevWeek = { viewModel.shiftDateBy(-7) },
                                        onNextWeek = { viewModel.shiftDateBy(7) },
                                        onProtectFocusBlock = {
                                            val focusTemplate = state.templates.firstOrNull { it.eventType == EventType.FOCUS_TIME }
                                            if (focusTemplate != null) {
                                                viewModel.applyTemplate(focusTemplate)
                                            } else {
                                                viewModel.openNewEventEditor(eventType = EventType.FOCUS_TIME)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Sheets
                val detailEvent = state.selectedEvent
                if (detailEvent != null) {
                    EventDetailSheet(
                        event = detailEvent,
                        checklist = state.checklistsByEvent[detailEvent.id].orEmpty(),
                        nextFreeSlot = state.freeSlots.firstOrNull { it.durationMinutes >= detailEvent.durationMinutes },
                        launcher = viewModel.launcher,
                        onDismiss = { viewModel.openEventDetail(null) },
                        onEdit = { viewModel.openEditEvent(it) },
                        onDelete = { viewModel.deleteEvent(it) },
                        onReschedule = { ev, newStart, label -> viewModel.snoozeOrRescheduleEvent(ev, newStart, label) },
                        onAddChecklist = { evId, text -> viewModel.addChecklistItem(evId, text) },
                        onToggleChecklist = { itemId, done -> viewModel.toggleChecklistItem(itemId, done) },
                        onDeleteChecklist = { itemId -> viewModel.deleteChecklistItem(itemId) },
                        onTriggerFocusDnd = { enable -> viewModel.triggerFocusDnd(enable) },
                        onFeedbackMessage = { msg -> viewModel.showSnackbar(msg) }
                    )
                }

                if (state.isQuickAddOpen) {
                    QuickAddAndTemplatesSheet(
                        referenceDate = state.selectedDate,
                        templates = state.templates,
                        aiParseState = state.aiParseState,
                        onDismiss = { viewModel.openQuickAdd(false) },
                        onInstantCreate = { draft -> viewModel.openNewEventEditor(draft = draft) },
                        onParseWithAi = { text -> viewModel.parseWithGeminiAi(text) },
                        onApplyTemplate = { tpl -> viewModel.applyTemplate(tpl) },
                        onOpenFullEditor = { viewModel.openNewEventEditor() }
                    )
                }

                if (state.isEditorOpen) {
                    EventEditorSheet(
                        existingEvent = state.editingEvent,
                        draft = state.editingDraft,
                        calendars = state.calendars,
                        defaultBufferMinutes = state.settings.defaultBufferMinutes,
                        onDismiss = { viewModel.closeEditor() },
                        onSave = { ev, checklist, addMeet -> viewModel.saveEvent(ev, checklist, addMeet) }
                    )
                }

                if (state.isSettingsOpen) {
                    SettingsModalSheet(
                        settings = state.settings,
                        onDismiss = { viewModel.openSettings(false) },
                        onUpdateSettings = { transform -> viewModel.updateUserSettings(transform) }
                    )
                }

                if (state.isAccountPickerOpen && state.availableDeviceAccounts.isNotEmpty()) {
                    GoogleAccountPickerDialog(
                        accounts = state.availableDeviceAccounts,
                        currentlySelected = state.settings.selectedCalendarAccounts,
                        currentPrimary = state.settings.connectedEmail,
                        onDismiss = { viewModel.dismissAccountPicker() },
                        onConfirm = { selected, primary ->
                            viewModel.confirmSelectedCalendarAccounts(selected, primary)
                        }
                    )
                }

                state.oauthDiagnostic?.let { diag ->
                    OAuthSigningDiagnosticDialog(
                        diagnostic = diag,
                        onDismiss = { viewModel.dismissOAuthDiagnostic() }
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarViewToolbar(
    activeMode: CalendarViewMode,
    selectedDate: LocalDate,
    onSelectMode: (CalendarViewMode) -> Unit,
    onStepPrev: () -> Unit,
    onStepNext: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(
                CalendarViewMode.SCHEDULE to "Agenda",
                CalendarViewMode.DAY to "Day",
                CalendarViewMode.THREE_DAY to "3D",
                CalendarViewMode.WEEK to "Wk",
                CalendarViewMode.MONTH to "Mo"
            ).forEach { (mode, shortLabel) ->
                FilterChip(
                    selected = activeMode == mode,
                    onClick = { onSelectMode(mode) },
                    label = { Text(shortLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.testTag("view_chip_${mode.name}")
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onStepPrev, modifier = Modifier.size(36.dp).testTag("date_step_prev")) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous period")
            }
            IconButton(onClick = onStepNext, modifier = Modifier.size(36.dp).testTag("date_step_next")) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next period")
            }
        }
    }
}

@Composable
private fun SmallFabActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        SmallFloatingActionButton(
            onClick = onClick,
            modifier = Modifier.testTag(tag)
        ) {
            Icon(icon, contentDescription = label)
        }
    }
}

private fun destinationIcon(dest: AppDestination, selected: Boolean) = when (dest) {
    AppDestination.CALENDAR -> if (selected) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth
    AppDestination.TASKS -> if (selected) Icons.Filled.TaskAlt else Icons.Outlined.TaskAlt
    AppDestination.SMART_HUB -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    AppDestination.INSIGHTS -> if (selected) Icons.Filled.BarChart else Icons.Outlined.BarChart
}
