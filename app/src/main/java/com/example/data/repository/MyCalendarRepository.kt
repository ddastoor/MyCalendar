package com.example.data.repository

import android.util.Log
import com.example.data.ai.AiCalendarAssistant
import com.example.data.ai.DriveFileInput
import com.example.data.ai.EmailSnippetInput
import com.example.data.local.CalendarDao
import com.example.data.local.DEVICE_CALENDAR_PREFIX
import com.example.data.local.DEVICE_EVENT_REMOTE_PREFIX
import com.example.data.local.DeviceCalendarAccount
import com.example.data.local.DeviceCalendarSyncGateway
import com.example.data.local.MyCalendarDatabase
import com.example.data.local.TaskDao
import com.example.data.local.TemplateDao
import com.example.data.local.UserPreferencesStore
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.model.Attendee
import com.example.data.model.CalendarEvent
import com.example.data.model.CalendarSource
import com.example.data.model.CalendarTask
import com.example.data.model.DriveAttachment
import com.example.data.model.EventTemplate
import com.example.data.model.EventType
import com.example.data.model.OptimalMeetingSuggestion
import com.example.data.model.PrepChecklistItem
import com.example.data.model.RsvpStatus
import com.example.data.model.ScannedWorkspaceItem
import com.example.data.model.SyncState
import com.example.data.model.UserSettings
import com.example.data.remote.FreeBusyItemIdDto
import com.example.data.remote.FreeBusyRequestDto
import com.example.data.remote.GmailApi
import com.example.data.remote.GoogleAttachmentDto
import com.example.data.remote.GoogleAttendeeDto
import com.example.data.remote.GoogleCalendarApi
import com.example.data.remote.GoogleConferenceDataDto
import com.example.data.remote.GoogleCreateConferenceRequestDto
import com.example.data.remote.GoogleDriveApi
import com.example.data.remote.GoogleEventDateTime
import com.example.data.remote.GoogleEventDto
import com.example.data.remote.GoogleTaskDto
import com.example.data.remote.GoogleTasksApi
import com.example.domain.ProductivityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private const val TAG = "MyCalendarRepository"

data class GoogleTaskListInfo(
    val id: String,
    val title: String
)

data class GoogleTasksSyncResult(
    val taskLists: List<GoogleTaskListInfo>,
    val tasksSynced: Int
)

data class SyncSummary(
    val calendarsSynced: Int,
    val eventsSynced: Int,
    val tasksSynced: Int,
    val taskLists: List<GoogleTaskListInfo> = emptyList()
)

class MyCalendarRepository(
    private val calendarDao: CalendarDao,
    private val taskDao: TaskDao,
    private val templateDao: TemplateDao,
    private val preferencesStore: UserPreferencesStore,
    private val calendarApi: GoogleCalendarApi,
    private val tasksApi: GoogleTasksApi,
    private val gmailApi: GmailApi,
    private val driveApi: GoogleDriveApi,
    private val aiAssistant: AiCalendarAssistant,
    private val deviceCalendarSync: DeviceCalendarSyncGateway? = null
) {
    val calendarsFlow: Flow<List<CalendarSource>> =
        calendarDao.observeCalendars().map { list -> list.map { it.toDomain() } }

    val eventsFlow: Flow<List<CalendarEvent>> =
        calendarDao.observeAllEvents().map { list -> list.map { it.toDomain() } }

    val allChecklistsFlow: Flow<List<PrepChecklistItem>> =
        calendarDao.observeAllChecklists().map { list -> list.map { it.toDomain() } }

    val tasksFlow: Flow<List<CalendarTask>> =
        taskDao.observeAllTasks().map { list -> list.map { it.toDomain() } }

    val templatesFlow: Flow<List<EventTemplate>> =
        templateDao.observeTemplates().map { list -> list.map { it.toDomain() } }

    val settingsFlow: Flow<UserSettings> = preferencesStore.settingsFlow

    suspend fun ensureSeededDefaults() {
        if (calendarDao.getCalendarCount() == 0) {
            calendarDao.upsertCalendars(MyCalendarDatabase.defaultCalendars().map { it.toEntity() })
        }
        if (templateDao.getTemplateCount() == 0) {
            templateDao.upsertTemplates(MyCalendarDatabase.defaultTemplates().map { it.toEntity() })
        }
    }

    suspend fun setCalendarVisibility(calendarId: String, isVisible: Boolean) {
        calendarDao.setCalendarVisibility(calendarId, isVisible)
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        preferencesStore.updateSettings(transform)
    }

    suspend fun saveEvent(
        event: CalendarEvent,
        checklistTexts: List<String>? = null,
        accessToken: String? = null,
        requestGoogleMeet: Boolean = false
    ): CalendarEvent {
        val existing = calendarDao.getEventById(event.id)
        val pendingState = if (existing == null || existing.remoteId == null) {
            SyncState.PENDING_CREATE
        } else {
            SyncState.PENDING_UPDATE
        }
        var saved = event.copy(syncState = pendingState)
        calendarDao.upsertEvent(saved.toEntity())

        if (checklistTexts != null) {
            calendarDao.deleteChecklistForEvent(saved.id)
            val items = checklistTexts.mapIndexed { idx, txt ->
                PrepChecklistItem(
                    id = UUID.randomUUID().toString(),
                    eventId = saved.id,
                    text = txt,
                    isDone = false,
                    sortOrder = idx
                ).toEntity()
            }
            if (items.isNotEmpty()) calendarDao.upsertChecklistItems(items)
        }

        if (!accessToken.isNullOrBlank()) {
            runCatching {
                saved = pushSingleEventToGoogle(saved, accessToken, requestGoogleMeet)
                calendarDao.upsertEvent(saved.toEntity())
            }.onFailure { e ->
                Log.w(TAG, "Deferred remote sync for event ${saved.id}", e)
            }
        } else if (deviceCalendarSync?.hasWritePermission() == true) {
            runCatching {
                val primaryDeviceCalId = calendarDao.observeCalendars().first()
                    .firstOrNull { it.id.startsWith(DEVICE_CALENDAR_PREFIX) && it.isPrimary }?.id
                    ?: calendarDao.observeCalendars().first()
                        .firstOrNull { it.id.startsWith(DEVICE_CALENDAR_PREFIX) }?.id
                val deviceRemoteId = withContext(Dispatchers.IO) {
                    deviceCalendarSync?.upsertEvent(saved, primaryDeviceCalId)
                }
                if (!deviceRemoteId.isNullOrBlank()) {
                    saved = saved.copy(
                        remoteId = deviceRemoteId,
                        calendarId = if (saved.calendarId.startsWith(DEVICE_CALENDAR_PREFIX)) {
                            saved.calendarId
                        } else {
                            primaryDeviceCalId ?: saved.calendarId
                        },
                        syncState = SyncState.SYNCED
                    )
                    calendarDao.upsertEvent(saved.toEntity())
                }
            }.onFailure { e ->
                Log.w(TAG, "Deferred device calendar write for event ${saved.id}", e)
            }
        }
        return saved
    }

    suspend fun deleteEvent(event: CalendarEvent, accessToken: String?) {
        if (!accessToken.isNullOrBlank() &&
            !event.remoteId.isNullOrBlank() &&
            !event.remoteId.startsWith(DEVICE_EVENT_REMOTE_PREFIX)
        ) {
            runCatching {
                calendarApi.deleteEvent("Bearer $accessToken", event.calendarId, event.remoteId)
            }.onFailure { Log.w(TAG, "Remote delete failed; removing locally", it) }
        } else if (event.remoteId?.startsWith(DEVICE_EVENT_REMOTE_PREFIX) == true &&
            deviceCalendarSync?.hasWritePermission() == true
        ) {
            runCatching {
                withContext(Dispatchers.IO) {
                    deviceCalendarSync?.deleteEvent(event.remoteId)
                }
            }.onFailure { Log.w(TAG, "Device calendar delete failed; removing locally", it) }
        }
        calendarDao.deleteChecklistForEvent(event.id)
        calendarDao.deleteEventById(event.id)
    }

    suspend fun addChecklistItem(eventId: String, text: String, sortOrder: Int) {
        calendarDao.upsertChecklistItem(
            PrepChecklistItem(
                id = UUID.randomUUID().toString(),
                eventId = eventId,
                text = text.trim(),
                isDone = false,
                sortOrder = sortOrder
            ).toEntity()
        )
    }

    suspend fun toggleChecklistItem(itemId: String, isDone: Boolean) {
        calendarDao.setChecklistItemDone(itemId, isDone)
    }

    suspend fun deleteChecklistItem(itemId: String) {
        calendarDao.deleteChecklistItem(itemId)
    }

    suspend fun saveTask(task: CalendarTask, accessToken: String?): CalendarTask {
        val state = if (task.remoteId == null) SyncState.PENDING_CREATE else SyncState.PENDING_UPDATE
        var saved = task.copy(syncState = state)
        taskDao.upsertTask(saved.toEntity())

        if (!accessToken.isNullOrBlank()) {
            runCatching {
                val dto = GoogleTaskDto(
                    title = saved.title,
                    notes = saved.notes.ifBlank { null },
                    due = saved.dueEpochMillis?.let { Instant.ofEpochMilli(it).toString() },
                    status = if (saved.isCompleted) "completed" else "needsAction"
                )
                val remote = if (saved.remoteId == null) {
                    tasksApi.createTask("Bearer $accessToken", saved.taskListId, dto)
                } else {
                    tasksApi.patchTask("Bearer $accessToken", saved.taskListId, saved.remoteId, dto)
                }
                saved = saved.copy(remoteId = remote.id ?: saved.remoteId, syncState = SyncState.SYNCED)
                taskDao.upsertTask(saved.toEntity())
            }.onFailure { Log.w(TAG, "Deferred remote task sync", it) }
        }
        return saved
    }

    suspend fun deleteTask(task: CalendarTask, accessToken: String?) {
        if (!accessToken.isNullOrBlank() && !task.remoteId.isNullOrBlank()) {
            runCatching {
                tasksApi.deleteTask("Bearer $accessToken", task.taskListId, task.remoteId)
            }
        }
        taskDao.deleteTaskById(task.id)
    }

    suspend fun saveTemplate(template: EventTemplate) {
        templateDao.upsertTemplate(template.toEntity())
    }

    suspend fun deleteTemplate(templateId: String) {
        templateDao.deleteTemplateById(templateId)
    }

    // -------------------- Native Android Google Calendar Provider 2-Way Sync --------------------

    suspend fun discoverDeviceCalendarAccounts(): List<DeviceCalendarAccount> {
        val gateway = deviceCalendarSync ?: return emptyList()
        if (!gateway.hasReadPermission()) return emptyList()
        return withContext(Dispatchers.IO) {
            gateway.discoverAccounts()
        }
    }

    suspend fun syncWithDeviceGoogleCalendar(
        selectedAccounts: Set<String>? = null,
        primaryAccount: String? = null
    ): SyncSummary {
        val gateway = deviceCalendarSync
            ?: return SyncSummary(0, 0, 0)
        if (!gateway.hasReadPermission()) {
            return SyncSummary(0, 0, 0)
        }

        val currentSettings = preferencesStore.settingsFlow.first()
        val effectiveAccounts = selectedAccounts?.takeIf { it.isNotEmpty() }
            ?: currentSettings.selectedCalendarAccounts.takeIf { it.isNotEmpty() }
        val effectivePrimary = primaryAccount
            ?: currentSettings.connectedEmail?.takeIf {
                effectiveAccounts == null || effectiveAccounts.any { acc -> acc.equals(it, ignoreCase = true) }
            }
            ?: effectiveAccounts?.firstOrNull()

        val snapshot = withContext(Dispatchers.IO) {
            gateway.readCalendarsAndEvents(
                allowedAccounts = effectiveAccounts,
                primaryAccount = effectivePrimary,
                daysBack = 60,
                daysAhead = 120
            )
        }

        val existingCalendars = calendarDao.observeCalendars().first().associateBy { it.id }
        val existingEventsById = calendarDao.observeAllEvents().first()
            .map { it.toDomain() }
            .associateBy { it.id }

        val mergedCalendars = snapshot.calendars.map { incoming ->
            val previous = existingCalendars[incoming.id]
            incoming.copy(isVisible = previous?.isVisible ?: incoming.isVisible)
        }

        // Cleanly replace synced device calendars/events so unchecked accounts disappear immediately
        calendarDao.deleteAllDeviceCalendars()
        calendarDao.deleteAllDeviceEvents()

        if (mergedCalendars.isNotEmpty()) {
            val localPlaceholder = existingCalendars["personal_local"]
            if (localPlaceholder != null && localPlaceholder.isPrimary) {
                calendarDao.upsertCalendar(localPlaceholder.copy(isPrimary = false))
            }
            calendarDao.upsertCalendars(mergedCalendars.map { it.toEntity() })
        }

        val mergedEvents = snapshot.events.map { incoming ->
            val prev = existingEventsById[incoming.id]
            if (prev != null) {
                incoming.copy(
                    energyLevel = prev.energyLevel,
                    preBufferMinutes = prev.preBufferMinutes,
                    postBufferMinutes = prev.postBufferMinutes,
                    prepDocUrl = prev.prepDocUrl,
                    prepKeepUrl = prev.prepKeepUrl,
                    attachments = prev.attachments
                )
            } else incoming
        }

        if (mergedEvents.isNotEmpty()) {
            calendarDao.upsertEvents(mergedEvents.map { it.toEntity() })
        }

        val syncedAccountNames = effectiveAccounts
            ?: mergedCalendars.map { it.accountEmail }.filter { it.isNotBlank() }.toSet()
        val displayAccount = effectivePrimary
            ?: snapshot.primaryAccountEmail
            ?: syncedAccountNames.firstOrNull()
            ?: "Phone Google Calendar"

        preferencesStore.updateSettings {
            it.copy(
                connectedEmail = displayAccount,
                selectedCalendarAccounts = syncedAccountNames,
                lastSyncEpochMillis = System.currentTimeMillis()
            )
        }
        return SyncSummary(
            calendarsSynced = mergedCalendars.size,
            eventsSynced = mergedEvents.size,
            tasksSynced = 0
        )
    }

    // -------------------- Real Google Calendar & Tasks API Sync --------------------

    suspend fun syncWithGoogleWorkspace(accessToken: String, accountEmail: String?): SyncSummary {
        val bearer = "Bearer $accessToken"
        val zone = ZoneId.systemDefault()

        // 1. Push pending local events first
        val pendingEvents = calendarDao.getPendingSyncEvents().map { it.toDomain() }
        for (ev in pendingEvents) {
            runCatching {
                val synced = pushSingleEventToGoogle(ev, accessToken, requestGoogleMeet = ev.meetLink == "pending")
                calendarDao.upsertEvent(synced.toEntity())
            }.onFailure { Log.w(TAG, "Failed pushing pending event ${ev.id}", it) }
        }

        // 2. Fetch remote calendars
        val calResponse = calendarApi.listCalendars(bearer)
        val remoteCalendars = calResponse.items.orEmpty().map { item ->
            CalendarSource(
                id = item.id,
                name = item.summary ?: item.id,
                accountEmail = accountEmail ?: "Google Account",
                colorId = item.colorId ?: "7",
                isVisible = item.selected ?: true,
                isPrimary = item.primary ?: false,
                timeZone = item.timeZone ?: zone.id
            )
        }
        if (remoteCalendars.isNotEmpty()) {
            calendarDao.upsertCalendars(remoteCalendars.map { it.toEntity() })
        }

        // 3. Fetch remote events [-30d .. +60d]
        val timeMin = LocalDate.now().minusDays(30).atStartOfDay(zone).toInstant().toString()
        val timeMax = LocalDate.now().plusDays(60).atStartOfDay(zone).toInstant().toString()
        val existingByRemoteId = calendarDao.observeAllEvents().first()
            .map { it.toDomain() }
            .filter { !it.remoteId.isNullOrBlank() }
            .associateBy { it.remoteId!! }

        var eventsCount = 0
        for (cal in remoteCalendars.filter { it.isVisible }.take(6)) {
            val evResp = runCatching {
                calendarApi.listEvents(
                    bearerToken = bearer,
                    calendarId = cal.id,
                    timeMin = timeMin,
                    timeMax = timeMax
                )
            }.getOrNull() ?: continue

            val mapped = evResp.items.orEmpty().mapNotNull { dto ->
                mapGoogleEventToDomain(dto, cal.id, existingByRemoteId[dto.id], zone)
            }
            if (mapped.isNotEmpty()) {
                calendarDao.upsertEvents(mapped.map { it.toEntity() })
                eventsCount += mapped.size
            }
        }

        // 4. Two-way Google Tasks sync (push pending local tasks + pull all Google Task lists)
        val tasksSync = runCatching {
            syncGoogleTasksOnly(accessToken)
        }.onFailure { Log.w(TAG, "Tasks API sync warning", it) }
            .getOrDefault(GoogleTasksSyncResult(emptyList(), 0))

        preferencesStore.updateSettings {
            it.copy(
                connectedEmail = accountEmail ?: remoteCalendars.firstOrNull { c -> c.isPrimary }?.id ?: it.connectedEmail,
                lastSyncEpochMillis = System.currentTimeMillis()
            )
        }
        return SyncSummary(
            calendarsSynced = remoteCalendars.size,
            eventsSynced = eventsCount,
            tasksSynced = tasksSync.tasksSynced,
            taskLists = tasksSync.taskLists
        )
    }

    suspend fun syncGoogleTasksOnly(accessToken: String): GoogleTasksSyncResult {
        val bearer = "Bearer $accessToken"

        // 1. Push pending local tasks first so offline additions/completions sync to Google Tasks
        val pendingTasks = taskDao.getPendingSyncTasks().map { it.toDomain() }
        for (pending in pendingTasks) {
            runCatching {
                val dto = GoogleTaskDto(
                    title = pending.title,
                    notes = pending.notes.ifBlank { null },
                    due = pending.dueEpochMillis?.let { Instant.ofEpochMilli(it).toString() },
                    status = if (pending.isCompleted) "completed" else "needsAction"
                )
                val targetList = pending.taskListId.ifBlank { "@default" }
                val remote = if (pending.remoteId.isNullOrBlank()) {
                    tasksApi.createTask(bearer, targetList, dto)
                } else {
                    tasksApi.patchTask(bearer, targetList, pending.remoteId, dto)
                }
                val synced = pending.copy(
                    remoteId = remote.id ?: pending.remoteId,
                    syncState = SyncState.SYNCED
                )
                taskDao.upsertTask(synced.toEntity())
            }.onFailure { Log.w(TAG, "Failed pushing pending task ${pending.id}", it) }
        }

        // 2. Fetch all Google Task lists & merge tasks while keeping local time-block metadata
        val rawLists = tasksApi.listTaskLists(bearer).items.orEmpty()
        val taskLists = rawLists.map {
            GoogleTaskListInfo(id = it.id, title = it.title?.ifBlank { "My Tasks" } ?: "My Tasks")
        }.ifEmpty { listOf(GoogleTaskListInfo("@default", "My Tasks")) }

        val existingByRemoteId = taskDao.observeAllTasks().first()
            .map { it.toDomain() }
            .filter { !it.remoteId.isNullOrBlank() }
            .associateBy { it.remoteId!! }

        var totalSynced = 0
        for (list in taskLists.take(10)) {
            val remoteTasks = runCatching {
                tasksApi.listTasks(bearer, list.id).items.orEmpty()
            }.getOrDefault(emptyList())

            val domainTasks = remoteTasks.mapNotNull { dto ->
                val title = dto.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val existing = dto.id?.let { existingByRemoteId[it] }
                CalendarTask(
                    id = existing?.id ?: "gtask_${list.id}_${dto.id ?: UUID.randomUUID()}",
                    remoteId = dto.id,
                    taskListId = list.id,
                    title = title,
                    notes = dto.notes.orEmpty(),
                    dueEpochMillis = dto.due?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
                    isCompleted = dto.status == "completed",
                    priority = existing?.priority ?: com.example.data.model.TaskPriority.MEDIUM,
                    estimatedMinutes = existing?.estimatedMinutes ?: 30,
                    linkedEventId = existing?.linkedEventId,
                    syncState = SyncState.SYNCED
                )
            }
            if (domainTasks.isNotEmpty()) {
                taskDao.upsertTasks(domainTasks.map { it.toEntity() })
                totalSynced += domainTasks.size
            }
        }
        return GoogleTasksSyncResult(taskLists = taskLists, tasksSynced = totalSynced)
    }

    private suspend fun pushSingleEventToGoogle(
        event: CalendarEvent,
        accessToken: String,
        requestGoogleMeet: Boolean
    ): CalendarEvent {
        val bearer = "Bearer $accessToken"
        val zone = ZoneId.systemDefault()
        val targetCalendarId = if (event.calendarId == "focus_blocks" || event.calendarId == "personal_local") {
            "primary"
        } else event.calendarId

        val startDto = if (event.isAllDay) {
            GoogleEventDateTime(date = event.startDate(zone).format(DateTimeFormatter.ISO_LOCAL_DATE))
        } else {
            GoogleEventDateTime(
                dateTime = Instant.ofEpochMilli(event.startEpochMillis).atZone(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                timeZone = zone.id
            )
        }
        val endDto = if (event.isAllDay) {
            GoogleEventDateTime(date = event.startDate(zone).plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE))
        } else {
            GoogleEventDateTime(
                dateTime = Instant.ofEpochMilli(event.endEpochMillis).atZone(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                timeZone = zone.id
            )
        }

        val dto = GoogleEventDto(
            summary = event.title,
            description = event.description.ifBlank { null },
            location = event.location.ifBlank { null },
            colorId = event.colorId,
            eventType = when (event.eventType) {
                EventType.FOCUS_TIME -> "focusTime"
                EventType.OUT_OF_OFFICE -> "outOfOffice"
                EventType.WORKING_LOCATION -> "workingLocation"
                EventType.DEFAULT -> "default"
            },
            start = startDto,
            end = endDto,
            recurrence = event.recurrenceRule?.let { listOf(it) },
            attendees = event.attendees.takeIf { it.isNotEmpty() }?.map {
                GoogleAttendeeDto(email = it.email, displayName = it.name)
            },
            attachments = event.attachments.takeIf { it.isNotEmpty() }?.map {
                GoogleAttachmentDto(
                    fileUrl = it.fileUrl,
                    title = it.title,
                    mimeType = it.mimeType,
                    fileId = it.fileId
                )
            },
            conferenceData = if (requestGoogleMeet) {
                GoogleConferenceDataDto(
                    createRequest = GoogleCreateConferenceRequestDto(requestId = UUID.randomUUID().toString())
                )
            } else null
        )

        val remote = if (event.remoteId.isNullOrBlank()) {
            calendarApi.createEvent(bearer, targetCalendarId, body = dto)
        } else {
            calendarApi.updateEvent(bearer, targetCalendarId, event.remoteId, body = dto)
        }

        return event.copy(
            remoteId = remote.id ?: event.remoteId,
            meetLink = remote.hangoutLink ?: event.meetLink,
            syncState = SyncState.SYNCED
        )
    }

    private fun mapGoogleEventToDomain(
        dto: GoogleEventDto,
        calendarId: String,
        existingLocal: CalendarEvent?,
        zone: ZoneId
    ): CalendarEvent? {
        val remoteId = dto.id ?: return null
        val isAllDay = dto.start?.date != null && dto.start.dateTime == null
        val startMs = if (isAllDay) {
            runCatching { LocalDate.parse(dto.start.date).atStartOfDay(zone).toInstant().toEpochMilli() }.getOrNull()
        } else {
            dto.start?.dateTime?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                ?: dto.start?.dateTime?.let {
                    runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
                }
        } ?: return null

        val endMs = if (isAllDay) {
            runCatching { LocalDate.parse(dto.end?.date).atStartOfDay(zone).toInstant().toEpochMilli() }.getOrNull()
                ?: (startMs + 24 * 60 * 60_000L)
        } else {
            dto.end?.dateTime?.let {
                runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
            } ?: (startMs + 60 * 60_000L)
        }

        return CalendarEvent(
            id = existingLocal?.id ?: "gcal_${calendarId}_$remoteId",
            remoteId = remoteId,
            calendarId = calendarId,
            title = dto.summary?.ifBlank { "(No title)" } ?: "(No title)",
            description = dto.description.orEmpty(),
            location = dto.location.orEmpty(),
            startEpochMillis = startMs,
            endEpochMillis = endMs,
            isAllDay = isAllDay,
            recurrenceRule = dto.recurrence?.firstOrNull(),
            eventType = when (dto.eventType) {
                "focusTime" -> EventType.FOCUS_TIME
                "outOfOffice" -> EventType.OUT_OF_OFFICE
                "workingLocation" -> EventType.WORKING_LOCATION
                else -> existingLocal?.eventType ?: EventType.DEFAULT
            },
            colorId = dto.colorId ?: existingLocal?.colorId ?: "7",
            meetLink = dto.hangoutLink ?: existingLocal?.meetLink,
            attendees = dto.attendees.orEmpty().mapNotNull { a ->
                val email = a.email ?: return@mapNotNull null
                Attendee(
                    name = a.displayName ?: email.substringBefore("@"),
                    email = email,
                    status = when (a.responseStatus) {
                        "accepted" -> RsvpStatus.ACCEPTED
                        "tentative" -> RsvpStatus.TENTATIVE
                        "declined" -> RsvpStatus.DECLINED
                        else -> RsvpStatus.NEEDS_ACTION
                    }
                )
            },
            reminderMinutes = existingLocal?.reminderMinutes ?: 10,
            energyLevel = existingLocal?.energyLevel ?: com.example.data.model.EnergyLevel.STEADY,
            preBufferMinutes = existingLocal?.preBufferMinutes ?: 0,
            postBufferMinutes = existingLocal?.postBufferMinutes ?: 0,
            prepDocUrl = existingLocal?.prepDocUrl,
            prepKeepUrl = existingLocal?.prepKeepUrl,
            attachments = dto.attachments.orEmpty().map { att ->
                DriveAttachment(
                    fileId = att.fileId ?: UUID.randomUUID().toString(),
                    title = att.title ?: "Drive Document",
                    fileUrl = att.fileUrl,
                    mimeType = att.mimeType ?: "application/vnd.google-apps.document"
                )
            }.ifEmpty { existingLocal?.attachments.orEmpty() },
            syncState = SyncState.SYNCED
        )
    }

    // -------------------- Gmail & Google Drive Smart Scanner --------------------

    suspend fun scanGmailAndDrive(accessToken: String): List<ScannedWorkspaceItem> {
        val bearer = "Bearer $accessToken"
        val query = "(flight OR boarding OR itinerary OR invoice OR \"amount due\" OR deadline OR milestone) newer_than:60d"

        val msgRefs = gmailApi.listMessages(bearer, query = query, maxResults = 10).messages.orEmpty()
        val emailInputs = msgRefs.mapNotNull { ref ->
            runCatching {
                val detail = gmailApi.getMessage(bearer, ref.id)
                val headers = detail.payload?.headers.orEmpty()
                val subject = headers.firstOrNull { it.name.equals("Subject", true) }?.value ?: "(No subject)"
                val from = headers.firstOrNull { it.name.equals("From", true) }?.value ?: ""
                val date = headers.firstOrNull { it.name.equals("Date", true) }?.value ?: ""
                EmailSnippetInput(
                    id = detail.id,
                    subject = subject,
                    from = from,
                    date = date,
                    snippet = detail.snippet.orEmpty()
                )
            }.getOrNull()
        }

        val driveInputs = runCatching {
            driveApi.listFiles(bearer, pageSize = 20).files.orEmpty().map { f ->
                DriveFileInput(
                    id = f.id,
                    name = f.name ?: "Untitled Document",
                    mimeType = f.mimeType ?: "application/vnd.google-apps.document",
                    webViewLink = f.webViewLink ?: "https://drive.google.com/file/d/${f.id}/view"
                )
            }
        }.getOrDefault(emptyList())

        if (emailInputs.isEmpty() && driveInputs.isEmpty()) return emptyList()
        return aiAssistant.scanWorkspaceEmailsAndDrive(emailInputs, driveInputs, LocalDate.now())
    }

    // -------------------- AI Optimal Meeting Scheduler (Google Calendar FreeBusy + AI) --------------------

    suspend fun findOptimalMeetingTimes(
        title: String,
        durationMinutes: Int,
        location: String,
        participantEmails: List<String>,
        localEvents: List<CalendarEvent>,
        settings: UserSettings,
        accessToken: String?
    ): List<OptimalMeetingSuggestion> {
        val zone = ZoneId.systemDefault()
        val startDate = LocalDate.now()
        val remoteBusyIntervals = mutableListOf<Pair<Long, Long>>()

        if (!accessToken.isNullOrBlank()) {
            val idsToQuery = (listOf("primary") + participantEmails)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            val req = FreeBusyRequestDto(
                timeMin = startDate.atStartOfDay(zone).toInstant().toString(),
                timeMax = startDate.plusDays(5).atStartOfDay(zone).toInstant().toString(),
                timeZone = zone.id,
                items = idsToQuery.map { FreeBusyItemIdDto(it) }
            )
            runCatching {
                val resp = calendarApi.queryFreeBusy("Bearer $accessToken", req)
                resp.calendars.orEmpty().values.forEach { cal ->
                    cal.busy.orEmpty().forEach { period ->
                        val s = runCatching { java.time.OffsetDateTime.parse(period.start).toInstant().toEpochMilli() }.getOrNull()
                        val e = runCatching { java.time.OffsetDateTime.parse(period.end).toInstant().toEpochMilli() }.getOrNull()
                        if (s != null && e != null) remoteBusyIntervals.add(s to e)
                    }
                }
            }.onFailure { Log.w(TAG, "FreeBusy API lookup fallback to local calendar", it) }
        }

        val candidates = ProductivityEngine.computeOptimalMeetingCandidates(
            localEvents = localEvents,
            participantBusyPeriods = remoteBusyIntervals,
            durationMinutes = durationMinutes,
            meetingLocation = location,
            startDate = startDate,
            settings = settings,
            zoneId = zone
        )

        val focusLabel = "${settings.focusStartHour}:00–${settings.focusEndHour}:00"
        return runCatching {
            aiAssistant.rankOptimalMeetingSlots(
                meetingTitle = title.ifBlank { "Team Meeting" },
                durationMinutes = durationMinutes,
                location = location,
                participants = participantEmails,
                candidateSlots = candidates,
                focusWindowLabel = focusLabel
            )
        }.getOrElse { e ->
            Log.w(TAG, "AI ranker fallback to deterministic score", e)
            candidates.take(4)
        }
    }
}
