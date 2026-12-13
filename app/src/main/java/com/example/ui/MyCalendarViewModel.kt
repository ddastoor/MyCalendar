package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiCalendarAssistant
import com.example.data.ai.AiConflictResolution
import com.example.data.local.DeviceCalendarAccount
import com.example.data.model.AppDestination
import com.example.data.model.Attendee
import com.example.data.model.CalendarEvent
import com.example.data.model.CalendarSource
import com.example.data.model.CalendarTask
import com.example.data.model.CalendarViewMode
import com.example.data.model.ConflictWarning
import com.example.data.model.EnergyLevel
import com.example.data.model.EventTemplate
import com.example.data.model.EventType
import com.example.data.model.FreeTimeSlot
import com.example.data.model.OptimalMeetingSuggestion
import com.example.data.model.ParsedEventDraft
import com.example.data.model.PrepChecklistItem
import com.example.data.model.ScannedItemCategory
import com.example.data.model.ScannedWorkspaceItem
import com.example.data.model.TaskPriority
import com.example.data.model.UserSettings
import com.example.data.model.WeeklyAnalyticsReport
import com.example.data.repository.GoogleTaskListInfo
import com.example.data.repository.MyCalendarRepository
import com.example.domain.AppIntegrationLauncher
import com.example.domain.ProductivityEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

private const val TAG = "MyCalendarViewModel"

sealed interface AiTaskState<out T> {
    data object Idle : AiTaskState<Nothing>
    data object Loading : AiTaskState<Nothing>
    data class Streaming(val partialText: String) : AiTaskState<Nothing>
    data class Success<T>(val data: T) : AiTaskState<T>
    data class Error(val message: String) : AiTaskState<Nothing>
}

data class OAuthSigningDiagnostic(
    val statusCode: Int,
    val actualSha1: String,
    val expectedSha1: String
)

data class MyCalendarUiState(
    val activeDestination: AppDestination = AppDestination.CALENDAR,
    val viewMode: CalendarViewMode = CalendarViewMode.DAY,
    val selectedDate: LocalDate = LocalDate.now(),
    val isMiniMonthExpanded: Boolean = false,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val calendars: List<CalendarSource> = emptyList(),
    val allEvents: List<CalendarEvent> = emptyList(),
    val visibleEvents: List<CalendarEvent> = emptyList(),
    val checklistsByEvent: Map<String, List<PrepChecklistItem>> = emptyMap(),
    val tasks: List<CalendarTask> = emptyList(),
    val taskLists: List<GoogleTaskListInfo> = listOf(GoogleTaskListInfo("@default", "My Tasks")),
    val selectedTaskListId: String? = null,
    val templates: List<EventTemplate> = emptyList(),
    val settings: UserSettings = UserSettings(),
    val conflicts: List<ConflictWarning> = emptyList(),
    val freeSlots: List<FreeTimeSlot> = emptyList(),
    val freeSlotDurationFilter: Int = 30,
    val freeSlotEnergyFilter: EnergyLevel? = null,
    val analytics: WeeklyAnalyticsReport = ProductivityEngine.computeWeeklyAnalytics(emptyList(), LocalDate.now()),
    val selectedEventId: String? = null,
    val editingEvent: CalendarEvent? = null,
    val editingDraft: ParsedEventDraft? = null,
    val isEditorOpen: Boolean = false,
    val isQuickAddOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val isSyncing: Boolean = false,
    val hasActiveGoogleToken: Boolean = false,
    val hasDeviceCalendarPermission: Boolean = false,
    val availableDeviceAccounts: List<DeviceCalendarAccount> = emptyList(),
    val isAccountPickerOpen: Boolean = false,
    val oauthDiagnostic: OAuthSigningDiagnostic? = null,
    val briefingState: AiTaskState<String> = AiTaskState.Idle,
    val aiParseState: AiTaskState<ParsedEventDraft> = AiTaskState.Idle,
    val aiConflictState: AiTaskState<List<AiConflictResolution>> = AiTaskState.Idle,
    val workspaceScanState: AiTaskState<List<ScannedWorkspaceItem>> = AiTaskState.Idle,
    val optimalMeetingState: AiTaskState<List<OptimalMeetingSuggestion>> = AiTaskState.Idle,
    val snackbarMessage: String? = null,
    val undoEventSnapshot: CalendarEvent? = null
) {
    val isCalendarConnected: Boolean
        get() = hasActiveGoogleToken || hasDeviceCalendarPermission

    val selectedEvent: CalendarEvent?
        get() = selectedEventId?.let { id ->
            allEvents.firstOrNull { it.id == id } ?: visibleEvents.firstOrNull { it.id == id }
        }
}

class MyCalendarViewModel(
    private val repository: MyCalendarRepository,
    private val aiAssistant: AiCalendarAssistant,
    val launcher: AppIntegrationLauncher
) : ViewModel() {

    private var accessToken: String? = null

    private val _localState = MutableStateFlow(LocalUiControls())

    private data class LocalUiControls(
        val activeDestination: AppDestination = AppDestination.CALENDAR,
        val viewMode: CalendarViewMode = CalendarViewMode.DAY,
        val selectedDate: LocalDate = LocalDate.now(),
        val isMiniMonthExpanded: Boolean = false,
        val searchQuery: String = "",
        val isSearchActive: Boolean = false,
        val freeSlotDurationFilter: Int = 30,
        val freeSlotEnergyFilter: EnergyLevel? = null,
        val selectedEventId: String? = null,
        val editingEvent: CalendarEvent? = null,
        val editingDraft: ParsedEventDraft? = null,
        val isEditorOpen: Boolean = false,
        val isQuickAddOpen: Boolean = false,
        val isSettingsOpen: Boolean = false,
        val isSyncing: Boolean = false,
        val hasActiveGoogleToken: Boolean = false,
        val hasDeviceCalendarPermission: Boolean = false,
        val availableDeviceAccounts: List<DeviceCalendarAccount> = emptyList(),
        val isAccountPickerOpen: Boolean = false,
        val oauthDiagnostic: OAuthSigningDiagnostic? = null,
        val taskLists: List<GoogleTaskListInfo> = listOf(GoogleTaskListInfo("@default", "My Tasks")),
        val selectedTaskListId: String? = null,
        val briefingState: AiTaskState<String> = AiTaskState.Idle,
        val aiParseState: AiTaskState<ParsedEventDraft> = AiTaskState.Idle,
        val aiConflictState: AiTaskState<List<AiConflictResolution>> = AiTaskState.Idle,
        val workspaceScanState: AiTaskState<List<ScannedWorkspaceItem>> = AiTaskState.Idle,
        val optimalMeetingState: AiTaskState<List<OptimalMeetingSuggestion>> = AiTaskState.Idle,
        val snackbarMessage: String? = null,
        val undoEventSnapshot: CalendarEvent? = null
    )

    private val dataBundleFlow = combine(
        repository.calendarsFlow,
        repository.eventsFlow,
        repository.allChecklistsFlow,
        repository.tasksFlow,
        repository.templatesFlow
    ) { calendars, events, checklists, tasks, templates ->
        DataBundle(calendars, events, checklists, tasks, templates)
    }

    private data class DataBundle(
        val calendars: List<CalendarSource>,
        val events: List<CalendarEvent>,
        val checklists: List<PrepChecklistItem>,
        val tasks: List<CalendarTask>,
        val templates: List<EventTemplate>
    )

    val uiState: StateFlow<MyCalendarUiState> = combine(
        _localState,
        dataBundleFlow,
        repository.settingsFlow
    ) { controls, data, settings ->
        val visibleCalIds = data.calendars.filter { it.isVisible }.map { it.id }.toSet()
        val filteredBase = data.events.filter { ev ->
            val calOk = visibleCalIds.isEmpty() || ev.calendarId in visibleCalIds
            val queryOk = controls.searchQuery.isBlank() ||
                ev.title.contains(controls.searchQuery, true) ||
                ev.location.contains(controls.searchQuery, true) ||
                ev.description.contains(controls.searchQuery, true) ||
                ev.energyLevel.label.contains(controls.searchQuery, true) ||
                ev.attendees.any { it.name.contains(controls.searchQuery, true) || it.email.contains(controls.searchQuery, true) }
            calOk && queryOk
        }

        val rangeStart = controls.selectedDate.minusDays(14)
        val rangeEnd = controls.selectedDate.plusDays(45)
        val expanded = ProductivityEngine.expandEventsForRange(filteredBase, rangeStart, rangeEnd)
        val freeSlots = ProductivityEngine.findSmartFreeSlots(
            events = filteredBase,
            startDate = controls.selectedDate,
            daysAhead = 5,
            minDurationMinutes = controls.freeSlotDurationFilter,
            preferredEnergy = controls.freeSlotEnergyFilter,
            settings = settings
        )
        val dayEvents = expanded.filter { it.startDate() == controls.selectedDate }
        val conflicts = ProductivityEngine.detectConflicts(dayEvents, freeSlots)
        val analytics = ProductivityEngine.computeWeeklyAnalytics(filteredBase, controls.selectedDate)

        MyCalendarUiState(
            activeDestination = controls.activeDestination,
            viewMode = controls.viewMode,
            selectedDate = controls.selectedDate,
            isMiniMonthExpanded = controls.isMiniMonthExpanded,
            searchQuery = controls.searchQuery,
            isSearchActive = controls.isSearchActive,
            calendars = data.calendars,
            allEvents = data.events,
            visibleEvents = expanded,
            checklistsByEvent = data.checklists.groupBy { it.eventId },
            tasks = data.tasks,
            taskLists = controls.taskLists,
            selectedTaskListId = controls.selectedTaskListId,
            templates = data.templates,
            settings = settings,
            conflicts = conflicts,
            freeSlots = freeSlots,
            freeSlotDurationFilter = controls.freeSlotDurationFilter,
            freeSlotEnergyFilter = controls.freeSlotEnergyFilter,
            analytics = analytics,
            selectedEventId = controls.selectedEventId,
            editingEvent = controls.editingEvent,
            editingDraft = controls.editingDraft,
            isEditorOpen = controls.isEditorOpen,
            isQuickAddOpen = controls.isQuickAddOpen,
            isSettingsOpen = controls.isSettingsOpen,
            isSyncing = controls.isSyncing,
            hasActiveGoogleToken = controls.hasActiveGoogleToken,
            hasDeviceCalendarPermission = controls.hasDeviceCalendarPermission,
            availableDeviceAccounts = controls.availableDeviceAccounts,
            isAccountPickerOpen = controls.isAccountPickerOpen,
            oauthDiagnostic = controls.oauthDiagnostic,
            briefingState = controls.briefingState,
            aiParseState = controls.aiParseState,
            aiConflictState = controls.aiConflictState,
            workspaceScanState = controls.workspaceScanState,
            optimalMeetingState = controls.optimalMeetingState,
            snackbarMessage = controls.snackbarMessage,
            undoEventSnapshot = controls.undoEventSnapshot
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MyCalendarUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeededDefaults()
        }
    }

    // -------------------- Navigation & View Controls --------------------

    fun selectDestination(dest: AppDestination) {
        _localState.update { it.copy(activeDestination = dest) }
    }

    fun setViewMode(mode: CalendarViewMode) {
        _localState.update { it.copy(viewMode = mode) }
    }

    fun selectDate(date: LocalDate) {
        _localState.update { it.copy(selectedDate = date) }
    }

    fun jumpToToday() {
        _localState.update { it.copy(selectedDate = LocalDate.now()) }
    }

    fun shiftDateBy(days: Long) {
        _localState.update { it.copy(selectedDate = it.selectedDate.plusDays(days)) }
    }

    fun toggleMiniMonth() {
        _localState.update { it.copy(isMiniMonthExpanded = !it.isMiniMonthExpanded) }
    }

    fun setSearchActive(active: Boolean) {
        _localState.update {
            it.copy(isSearchActive = active, searchQuery = if (!active) "" else it.searchQuery)
        }
    }

    fun updateSearchQuery(query: String) {
        _localState.update { it.copy(searchQuery = query) }
    }

    fun toggleCalendarVisibility(calendarId: String, isVisible: Boolean) {
        viewModelScope.launch {
            repository.setCalendarVisibility(calendarId, isVisible)
        }
    }

    fun openSettings(open: Boolean) {
        _localState.update { it.copy(isSettingsOpen = open) }
    }

    fun updateUserSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            repository.updateSettings(transform)
        }
    }

    // -------------------- Default Phone Google Calendar & OAuth Workspace Sync --------------------

    fun onDeviceCalendarPermissionChanged(
        granted: Boolean,
        triggerSync: Boolean = true,
        promptAccountPicker: Boolean = false
    ) {
        _localState.update { it.copy(hasDeviceCalendarPermission = granted) }
        if (!granted) return
        if (promptAccountPicker) {
            openDeviceAccountPicker()
        } else if (triggerSync) {
            viewModelScope.launch {
                val accounts = repository.discoverDeviceCalendarAccounts()
                _localState.update { it.copy(availableDeviceAccounts = accounts) }
                val savedSelection = uiState.value.settings.selectedCalendarAccounts
                if (savedSelection.isEmpty() && accounts.size > 1) {
                    _localState.update { it.copy(isAccountPickerOpen = true) }
                } else {
                    syncDeviceGoogleCalendar(
                        selectedAccounts = savedSelection.takeIf { it.isNotEmpty() },
                        silentIfEmpty = true
                    )
                }
            }
        }
    }

    fun openDeviceAccountPicker() {
        viewModelScope.launch {
            val accounts = repository.discoverDeviceCalendarAccounts()
            if (accounts.isEmpty()) {
                syncDeviceGoogleCalendar(silentIfEmpty = false)
            } else {
                _localState.update {
                    it.copy(
                        availableDeviceAccounts = accounts,
                        isAccountPickerOpen = true
                    )
                }
            }
        }
    }

    fun dismissAccountPicker() {
        _localState.update { it.copy(isAccountPickerOpen = false) }
    }

    fun confirmSelectedCalendarAccounts(selectedAccounts: Set<String>, primaryAccount: String?) {
        if (selectedAccounts.isEmpty()) {
            showSnackbar("Select at least one account to sync.")
            return
        }
        _localState.update { it.copy(isAccountPickerOpen = false) }
        syncDeviceGoogleCalendar(
            selectedAccounts = selectedAccounts,
            primaryAccount = primaryAccount,
            silentIfEmpty = false
        )
    }

    fun showOAuthSigningDiagnostic(statusCode: Int, actualSha1: String, expectedSha1: String) {
        _localState.update {
            it.copy(
                oauthDiagnostic = OAuthSigningDiagnostic(
                    statusCode = statusCode,
                    actualSha1 = actualSha1,
                    expectedSha1 = expectedSha1
                )
            )
        }
    }

    fun dismissOAuthDiagnostic() {
        _localState.update { it.copy(oauthDiagnostic = null) }
    }

    fun syncDeviceGoogleCalendar(
        selectedAccounts: Set<String>? = null,
        primaryAccount: String? = null,
        silentIfEmpty: Boolean = false
    ) {
        viewModelScope.launch {
            _localState.update { it.copy(isSyncing = true) }
            runCatching {
                repository.syncWithDeviceGoogleCalendar(
                    selectedAccounts = selectedAccounts,
                    primaryAccount = primaryAccount
                )
            }.onSuccess { summary ->
                val message = when {
                    summary.calendarsSynced > 0 ->
                        "Synced ${summary.calendarsSynced} calendar(s) & ${summary.eventsSynced} events"
                    silentIfEmpty -> null
                    else -> "Calendar access granted — no calendars found for the selected account(s)."
                }
                _localState.update {
                    it.copy(
                        isSyncing = false,
                        snackbarMessage = message ?: it.snackbarMessage
                    )
                }
            }.onFailure { e ->
                Log.e(TAG, "Device Google Calendar sync failed", e)
                _localState.update {
                    it.copy(
                        isSyncing = false,
                        snackbarMessage = "Calendar sync failed: ${e.localizedMessage ?: "Please retry"}"
                    )
                }
            }
        }
    }

    fun onGoogleAuthorized(token: String, email: String?) {
        accessToken = token
        _localState.update { it.copy(hasActiveGoogleToken = true) }
        syncGoogleWorkspace(email)
    }

    fun syncGoogleWorkspace(emailOverride: String? = null) {
        val token = accessToken
        if (token.isNullOrBlank()) {
            if (_localState.value.hasDeviceCalendarPermission) {
                syncDeviceGoogleCalendar()
            } else {
                showSnackbar("Connect your Google Calendar first to sync events.")
            }
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isSyncing = true) }
            runCatching {
                repository.syncWithGoogleWorkspace(token, emailOverride ?: uiState.value.settings.connectedEmail)
            }.onSuccess { summary ->
                _localState.update {
                    it.copy(
                        isSyncing = false,
                        taskLists = summary.taskLists.ifEmpty { it.taskLists },
                        snackbarMessage = "Synced ${summary.calendarsSynced} calendars, ${summary.eventsSynced} events & ${summary.tasksSynced} Google Tasks"
                    )
                }
            }.onFailure { e ->
                Log.e(TAG, "Google sync error", e)
                _localState.update {
                    it.copy(
                        isSyncing = false,
                        snackbarMessage = "Sync failed: ${e.localizedMessage ?: "Check network & Google permissions"}"
                    )
                }
            }
        }
    }

    fun selectTaskList(listId: String?) {
        _localState.update { it.copy(selectedTaskListId = listId) }
    }

    fun syncGoogleTasksOnly() {
        val token = accessToken
        if (token.isNullOrBlank()) {
            showSnackbar("Connect Google Workspace to sync directly with Google Tasks.")
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isSyncing = true) }
            runCatching {
                repository.syncGoogleTasksOnly(token)
            }.onSuccess { result ->
                _localState.update {
                    it.copy(
                        isSyncing = false,
                        taskLists = result.taskLists.ifEmpty { it.taskLists },
                        snackbarMessage = "Synced ${result.tasksSynced} task(s) across ${result.taskLists.size} Google Task list(s)"
                    )
                }
            }.onFailure { e ->
                Log.e(TAG, "Google Tasks sync failed", e)
                _localState.update {
                    it.copy(
                        isSyncing = false,
                        snackbarMessage = "Google Tasks sync failed: ${e.localizedMessage ?: "Check network"}"
                    )
                }
            }
        }
    }

    fun openGoogleTasksApp() {
        val opened = launcher.launchGoogleTasksApp()
        if (!opened) {
            showSnackbar("Unable to open Google Tasks on this device.")
        }
    }

    // -------------------- Event CRUD, Quick-Add, Templates & Reschedule --------------------

    fun openEventDetail(eventId: String?) {
        val baseId = eventId?.substringBefore("__occ_")
        _localState.update { it.copy(selectedEventId = baseId) }
    }

    fun openNewEventEditor(
        initialDate: LocalDate = uiState.value.selectedDate,
        initialHour: Int = 10,
        eventType: EventType = EventType.DEFAULT,
        draft: ParsedEventDraft? = null
    ) {
        val zone = ZoneId.systemDefault()
        val resolvedDraft = draft ?: run {
            val start = LocalDateTime.of(initialDate, LocalTime.of(initialHour.coerceIn(0, 23), 0))
                .atZone(zone).toInstant().toEpochMilli()
            ParsedEventDraft(
                title = if (eventType == EventType.FOCUS_TIME) "Deep Work Block" else if (eventType == EventType.OUT_OF_OFFICE) "Out of Office" else "",
                startEpochMillis = start,
                endEpochMillis = start + 60 * 60_000L,
                eventType = eventType,
                energyLevel = if (eventType == EventType.FOCUS_TIME) EnergyLevel.PEAK else EnergyLevel.STEADY,
                preBufferMinutes = uiState.value.settings.defaultBufferMinutes,
                postBufferMinutes = uiState.value.settings.defaultBufferMinutes,
                colorId = if (eventType == EventType.FOCUS_TIME) "2" else "7"
            )
        }
        _localState.update {
            it.copy(
                editingEvent = null,
                editingDraft = resolvedDraft,
                isEditorOpen = true,
                isQuickAddOpen = false
            )
        }
    }

    fun openEditEvent(event: CalendarEvent) {
        _localState.update {
            it.copy(
                editingEvent = event,
                editingDraft = null,
                isEditorOpen = true,
                selectedEventId = null
            )
        }
    }

    fun closeEditor() {
        _localState.update { it.copy(isEditorOpen = false, editingEvent = null, editingDraft = null) }
    }

    fun openQuickAdd(open: Boolean) {
        _localState.update { it.copy(isQuickAddOpen = open, aiParseState = AiTaskState.Idle) }
    }

    fun applyTemplate(template: EventTemplate) {
        val zone = ZoneId.systemDefault()
        val date = uiState.value.selectedDate
        val nextSlot = uiState.value.freeSlots.firstOrNull {
            it.durationMinutes >= template.durationMinutes
        }
        val startMs = nextSlot?.startEpochMillis
            ?: LocalDateTime.of(date, LocalTime.of(10, 0)).atZone(zone).toInstant().toEpochMilli()

        val draft = ParsedEventDraft(
            title = template.defaultTitle,
            location = template.location,
            startEpochMillis = startMs,
            endEpochMillis = startMs + template.durationMinutes * 60_000L,
            eventType = template.eventType,
            energyLevel = template.energyLevel,
            preBufferMinutes = template.preBufferMinutes,
            postBufferMinutes = template.postBufferMinutes,
            checklistItems = template.defaultChecklist,
            colorId = template.colorId
        )
        openNewEventEditor(draft = draft)
    }

    fun saveEvent(
        event: CalendarEvent,
        checklistTexts: List<String>? = null,
        requestGoogleMeet: Boolean = false
    ) {
        _localState.update {
            it.copy(
                isEditorOpen = false,
                editingEvent = null,
                editingDraft = null
            )
        }
        viewModelScope.launch {
            repository.saveEvent(event, checklistTexts, accessToken, requestGoogleMeet)
            _localState.update {
                it.copy(snackbarMessage = "Saved \"${event.title}\"")
            }
        }
    }

    fun deleteEvent(event: CalendarEvent) {
        viewModelScope.launch {
            repository.deleteEvent(event, accessToken)
            _localState.update {
                it.copy(
                    selectedEventId = null,
                    undoEventSnapshot = event,
                    snackbarMessage = "Deleted \"${event.title}\""
                )
            }
        }
    }

    fun snoozeOrRescheduleEvent(event: CalendarEvent, newStartMillis: Long, label: String) {
        viewModelScope.launch {
            val duration = (event.endEpochMillis - event.startEpochMillis).coerceAtLeast(15 * 60_000L)
            val updated = event.copy(
                startEpochMillis = newStartMillis,
                endEpochMillis = newStartMillis + duration
            )
            repository.saveEvent(updated, accessToken = accessToken)
            _localState.update {
                it.copy(
                    undoEventSnapshot = event,
                    snackbarMessage = "Moved \"${event.title}\" ($label)"
                )
            }
        }
    }

    fun undoLastEventAction() {
        val snapshot = _localState.value.undoEventSnapshot ?: return
        viewModelScope.launch {
            repository.saveEvent(snapshot, accessToken = accessToken)
            _localState.update {
                it.copy(
                    undoEventSnapshot = null,
                    snackbarMessage = "Restored \"${snapshot.title}\""
                )
            }
        }
    }

    // -------------------- Meeting Prep Checklist --------------------

    fun addChecklistItem(eventId: String, text: String) {
        if (text.isBlank()) return
        val existingCount = uiState.value.checklistsByEvent[eventId]?.size ?: 0
        viewModelScope.launch {
            repository.addChecklistItem(eventId, text, existingCount)
        }
    }

    fun toggleChecklistItem(itemId: String, isDone: Boolean) {
        viewModelScope.launch {
            repository.toggleChecklistItem(itemId, isDone)
        }
    }

    fun deleteChecklistItem(itemId: String) {
        viewModelScope.launch {
            repository.deleteChecklistItem(itemId)
        }
    }

    // -------------------- Tasks & Time-Blocking --------------------

    fun createTask(
        title: String,
        notes: String,
        priority: TaskPriority,
        estimatedMinutes: Int,
        dueDate: LocalDate = uiState.value.selectedDate,
        taskListId: String? = uiState.value.selectedTaskListId
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val targetListId = taskListId?.takeIf { it.isNotBlank() }
                ?: uiState.value.taskLists.firstOrNull()?.id
                ?: "@default"
            val task = CalendarTask(
                id = UUID.randomUUID().toString(),
                taskListId = targetListId,
                title = title.trim(),
                notes = notes.trim(),
                dueEpochMillis = LocalDateTime.of(dueDate, LocalTime.of(17, 0))
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                priority = priority,
                estimatedMinutes = estimatedMinutes
            )
            val saved = repository.saveTask(task, accessToken)
            val suffix = if (saved.remoteId != null) " (synced to Google Tasks)" else ""
            showSnackbar("Task \"${task.title}\" added$suffix")
        }
    }

    fun toggleTaskCompleted(task: CalendarTask) {
        viewModelScope.launch {
            repository.saveTask(task.copy(isCompleted = !task.isCompleted), accessToken)
        }
    }

    fun deleteTask(task: CalendarTask) {
        viewModelScope.launch {
            repository.deleteTask(task, accessToken)
            showSnackbar("Removed task \"${task.title}\"")
        }
    }

    fun timeBlockTaskOntoCalendar(task: CalendarTask) {
        viewModelScope.launch {
            val slot = uiState.value.freeSlots.firstOrNull { it.durationMinutes >= task.estimatedMinutes }
            val zone = ZoneId.systemDefault()
            val startMs = slot?.startEpochMillis
                ?: LocalDateTime.of(uiState.value.selectedDate, LocalTime.of(14, 0))
                    .atZone(zone).toInstant().toEpochMilli()
            val eventId = UUID.randomUUID().toString()
            val blockEvent = CalendarEvent(
                id = eventId,
                calendarId = "focus_blocks",
                title = "Focus: ${task.title}",
                description = task.notes,
                startEpochMillis = startMs,
                endEpochMillis = startMs + task.estimatedMinutes * 60_000L,
                eventType = EventType.FOCUS_TIME,
                colorId = "2",
                energyLevel = if (task.priority == TaskPriority.HIGH) EnergyLevel.PEAK else EnergyLevel.STEADY,
                preBufferMinutes = 5,
                postBufferMinutes = 5
            )
            repository.saveEvent(blockEvent, accessToken = accessToken)
            repository.saveTask(task.copy(linkedEventId = eventId), accessToken)
            showSnackbar("Time-blocked \"${task.title}\" onto your calendar")
        }
    }

    // -------------------- Smart Slots Filters --------------------

    fun updateFreeSlotFilter(durationMinutes: Int? = null, energyLevel: EnergyLevel? = null, clearEnergy: Boolean = false) {
        _localState.update {
            it.copy(
                freeSlotDurationFilter = durationMinutes ?: it.freeSlotDurationFilter,
                freeSlotEnergyFilter = if (clearEnergy) null else (energyLevel ?: it.freeSlotEnergyFilter)
            )
        }
    }

    // -------------------- Gemini AI Features --------------------

    fun generateDailyBriefing() {
        viewModelScope.launch {
            _localState.update { it.copy(briefingState = AiTaskState.Loading) }
            try {
                val state = uiState.value
                val todayEvents = state.visibleEvents.filter { it.startDate() == state.selectedDate }
                var latestText = ""
                aiAssistant.streamDailyBriefing(state.selectedDate, todayEvents, state.tasks)
                    .collect { partial ->
                        latestText = partial
                        _localState.update { it.copy(briefingState = AiTaskState.Streaming(partial)) }
                    }
                if (latestText.isNotBlank()) {
                    _localState.update { it.copy(briefingState = AiTaskState.Success(latestText)) }
                } else {
                    _localState.update { it.copy(briefingState = AiTaskState.Error("Gemini returned an empty briefing.")) }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Daily briefing timed out", e)
                _localState.update { it.copy(briefingState = AiTaskState.Error("Daily briefing timed out. Please try again.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Daily briefing failed", e)
                _localState.update {
                    it.copy(briefingState = AiTaskState.Error(e.localizedMessage ?: "Failed to generate daily briefing."))
                }
            }
        }
    }

    fun parseWithGeminiAi(naturalInput: String) {
        if (naturalInput.isBlank()) return
        viewModelScope.launch {
            _localState.update { it.copy(aiParseState = AiTaskState.Loading) }
            try {
                val draft = aiAssistant.parseNaturalLanguageEvent(naturalInput, uiState.value.selectedDate)
                _localState.update { it.copy(aiParseState = AiTaskState.Success(draft)) }
                openNewEventEditor(draft = draft)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI event parse timed out", e)
                _localState.update { it.copy(aiParseState = AiTaskState.Error("AI parsing timed out. You can still use instant Quick-Add below.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI event parse failed", e)
                _localState.update {
                    it.copy(aiParseState = AiTaskState.Error(e.localizedMessage ?: "AI parsing failed."))
                }
            }
        }
    }

    fun runAiConflictResolver() {
        viewModelScope.launch {
            _localState.update { it.copy(aiConflictState = AiTaskState.Loading) }
            try {
                val state = uiState.value
                val resolutions = aiAssistant.resolveConflicts(state.visibleEvents, state.freeSlots)
                _localState.update { it.copy(aiConflictState = AiTaskState.Success(resolutions)) }
            } catch (e: TimeoutCancellationException) {
                _localState.update { it.copy(aiConflictState = AiTaskState.Error("Conflict analysis timed out. Please retry.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI conflict resolver failed", e)
                _localState.update {
                    it.copy(aiConflictState = AiTaskState.Error(e.localizedMessage ?: "Conflict resolution failed."))
                }
            }
        }
    }

    // -------------------- Gmail & Google Drive Smart Scanner --------------------

    fun scanGmailAndDrive() {
        val token = accessToken
        if (token.isNullOrBlank()) {
            _localState.update {
                it.copy(
                    workspaceScanState = AiTaskState.Error(
                        "Connect your Google account (Calendar, Gmail & Drive) from the top bar to scan your live inbox and Drive files."
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(workspaceScanState = AiTaskState.Loading) }
            try {
                val items = repository.scanGmailAndDrive(token)
                _localState.update { it.copy(workspaceScanState = AiTaskState.Success(items)) }
                if (items.isEmpty()) {
                    showSnackbar("Scan complete — no upcoming flights, invoices, or deadlines found.")
                }
            } catch (e: TimeoutCancellationException) {
                _localState.update { it.copy(workspaceScanState = AiTaskState.Error("Workspace scan timed out. Please try again.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gmail & Drive scan failed", e)
                _localState.update {
                    it.copy(workspaceScanState = AiTaskState.Error(e.localizedMessage ?: "Gmail & Drive scan failed."))
                }
            }
        }
    }

    fun importScannedWorkspaceItem(item: ScannedWorkspaceItem) {
        viewModelScope.launch {
            val colorId = when (item.category) {
                ScannedItemCategory.FLIGHT -> "9"
                ScannedItemCategory.INVOICE -> "6"
                ScannedItemCategory.DEADLINE -> "11"
            }
            val event = CalendarEvent(
                id = UUID.randomUUID().toString(),
                calendarId = uiState.value.calendars.firstOrNull { it.isPrimary }?.id ?: "primary",
                title = item.title,
                description = "${item.description}\n\nSource: ${item.sourceEmailSubject}",
                location = item.location,
                startEpochMillis = item.startEpochMillis,
                endEpochMillis = item.endEpochMillis,
                isAllDay = item.isAllDay,
                colorId = colorId,
                preBufferMinutes = if (item.category == ScannedItemCategory.FLIGHT) 45 else 10,
                postBufferMinutes = if (item.category == ScannedItemCategory.FLIGHT) 30 else 0,
                attachments = item.attachments
            )
            repository.saveEvent(event, accessToken = accessToken)

            _localState.update { controls ->
                val current = controls.workspaceScanState
                val updatedState = if (current is AiTaskState.Success) {
                    AiTaskState.Success(
                        current.data.map { if (it.id == item.id) it.copy(isImported = true) else it }
                    )
                } else current
                controls.copy(
                    workspaceScanState = updatedState,
                    snackbarMessage = "Created \"${item.title}\" with ${item.attachments.size} Drive attachment(s)"
                )
            }
        }
    }

    // -------------------- AI Optimal Meeting Scheduler --------------------

    fun findOptimalMeetingTimes(
        title: String,
        durationMinutes: Int,
        location: String,
        participantsRaw: String
    ) {
        viewModelScope.launch {
            _localState.update { it.copy(optimalMeetingState = AiTaskState.Loading) }
            try {
                val participants = participantsRaw
                    .split(",", ";", "\n")
                    .map { it.trim() }
                    .filter { it.contains("@") }
                val state = uiState.value
                val suggestions = repository.findOptimalMeetingTimes(
                    title = title,
                    durationMinutes = durationMinutes,
                    location = location,
                    participantEmails = participants,
                    localEvents = state.allEvents,
                    settings = state.settings,
                    accessToken = accessToken
                )
                _localState.update { it.copy(optimalMeetingState = AiTaskState.Success(suggestions)) }
            } catch (e: TimeoutCancellationException) {
                _localState.update { it.copy(optimalMeetingState = AiTaskState.Error("Meeting optimizer timed out. Please retry.")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Optimal meeting scheduler failed", e)
                _localState.update {
                    it.copy(optimalMeetingState = AiTaskState.Error(e.localizedMessage ?: "Unable to compute optimal times."))
                }
            }
        }
    }

    fun scheduleOptimalMeetingSlot(
        title: String,
        location: String,
        participantsRaw: String,
        suggestion: OptimalMeetingSuggestion
    ) {
        viewModelScope.launch {
            val attendees = participantsRaw
                .split(",", ";", "\n")
                .map { it.trim() }
                .filter { it.contains("@") }
                .map { Attendee(name = it.substringBefore("@"), email = it) }

            val event = CalendarEvent(
                id = UUID.randomUUID().toString(),
                calendarId = uiState.value.calendars.firstOrNull { it.isPrimary }?.id ?: "primary",
                title = title.ifBlank { "Scheduled Meeting" },
                description = "Scheduled via MyCalendar AI Optimizer: ${suggestion.rationale}",
                location = location,
                startEpochMillis = suggestion.startEpochMillis,
                endEpochMillis = suggestion.endEpochMillis,
                attendees = attendees,
                preBufferMinutes = suggestion.travelBufferMinutes,
                postBufferMinutes = uiState.value.settings.defaultBufferMinutes,
                meetLink = if (location.isBlank()) "https://meet.google.com/new" else null,
                colorId = "7"
            )
            repository.saveEvent(event, accessToken = accessToken, requestGoogleMeet = location.isBlank())
            showSnackbar("Scheduled \"${event.title}\" and queued invites")
        }
    }

    // -------------------- System Integrations & Snackbar --------------------

    fun triggerFocusDnd(enable: Boolean) {
        val status = launcher.toggleFocusDnd(enable)
        showSnackbar(status)
    }

    fun showSnackbar(message: String) {
        _localState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _localState.update { it.copy(snackbarMessage = null) }
    }
}
