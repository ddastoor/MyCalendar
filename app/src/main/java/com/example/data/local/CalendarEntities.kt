package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.Attendee
import com.example.data.model.CalendarEvent
import com.example.data.model.CalendarSource
import com.example.data.model.CalendarTask
import com.example.data.model.DriveAttachment
import com.example.data.model.EnergyLevel
import com.example.data.model.EventTemplate
import com.example.data.model.EventType
import com.example.data.model.PrepChecklistItem
import com.example.data.model.RsvpStatus
import com.example.data.model.SyncState
import com.example.data.model.TaskPriority
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "calendar_sources")
data class CalendarSourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val accountEmail: String,
    val colorId: String,
    val isVisible: Boolean,
    val isPrimary: Boolean,
    val timeZone: String
)

@Entity(tableName = "calendar_events")
data class CalendarEventEntity(
    @PrimaryKey val id: String,
    val remoteId: String?,
    val calendarId: String,
    val title: String,
    val description: String,
    val location: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val isAllDay: Boolean,
    val recurrenceRule: String?,
    val eventType: String,
    val colorId: String,
    val meetLink: String?,
    val attendeesJson: String,
    val reminderMinutes: Int,
    val energyLevel: String,
    val preBufferMinutes: Int,
    val postBufferMinutes: Int,
    val prepDocUrl: String?,
    val prepKeepUrl: String?,
    val attachmentsJson: String,
    val syncState: String
)

@Entity(tableName = "prep_checklist_items")
data class PrepChecklistEntity(
    @PrimaryKey val id: String,
    val eventId: String,
    val text: String,
    val isDone: Boolean,
    val sortOrder: Int
)

@Entity(tableName = "calendar_tasks")
data class CalendarTaskEntity(
    @PrimaryKey val id: String,
    val remoteId: String?,
    val taskListId: String,
    val title: String,
    val notes: String,
    val dueEpochMillis: Long?,
    val isCompleted: Boolean,
    val priority: String,
    val estimatedMinutes: Int,
    val linkedEventId: String?,
    val syncState: String
)

@Entity(tableName = "event_templates")
data class EventTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val defaultTitle: String,
    val durationMinutes: Int,
    val eventType: String,
    val colorId: String,
    val energyLevel: String,
    val preBufferMinutes: Int,
    val postBufferMinutes: Int,
    val location: String,
    val defaultMeetLink: Boolean,
    val defaultChecklistJson: String
)

// Mappers

fun CalendarSourceEntity.toDomain() = CalendarSource(
    id = id,
    name = name,
    accountEmail = accountEmail,
    colorId = colorId,
    isVisible = isVisible,
    isPrimary = isPrimary,
    timeZone = timeZone
)

fun CalendarSource.toEntity() = CalendarSourceEntity(
    id = id,
    name = name,
    accountEmail = accountEmail,
    colorId = colorId,
    isVisible = isVisible,
    isPrimary = isPrimary,
    timeZone = timeZone
)

fun CalendarEventEntity.toDomain() = CalendarEvent(
    id = id,
    remoteId = remoteId,
    calendarId = calendarId,
    title = title,
    description = description,
    location = location,
    startEpochMillis = startEpochMillis,
    endEpochMillis = endEpochMillis,
    isAllDay = isAllDay,
    recurrenceRule = recurrenceRule,
    eventType = runCatching { EventType.valueOf(eventType) }.getOrDefault(EventType.DEFAULT),
    colorId = colorId,
    meetLink = meetLink,
    attendees = decodeAttendees(attendeesJson),
    reminderMinutes = reminderMinutes,
    energyLevel = runCatching { EnergyLevel.valueOf(energyLevel) }.getOrDefault(EnergyLevel.STEADY),
    preBufferMinutes = preBufferMinutes,
    postBufferMinutes = postBufferMinutes,
    prepDocUrl = prepDocUrl,
    prepKeepUrl = prepKeepUrl,
    attachments = decodeAttachments(attachmentsJson),
    syncState = runCatching { SyncState.valueOf(syncState) }.getOrDefault(SyncState.SYNCED)
)

fun CalendarEvent.toEntity() = CalendarEventEntity(
    id = id,
    remoteId = remoteId,
    calendarId = calendarId,
    title = title,
    description = description,
    location = location,
    startEpochMillis = startEpochMillis,
    endEpochMillis = endEpochMillis,
    isAllDay = isAllDay,
    recurrenceRule = recurrenceRule,
    eventType = eventType.name,
    colorId = colorId,
    meetLink = meetLink,
    attendeesJson = encodeAttendees(attendees),
    reminderMinutes = reminderMinutes,
    energyLevel = energyLevel.name,
    preBufferMinutes = preBufferMinutes,
    postBufferMinutes = postBufferMinutes,
    prepDocUrl = prepDocUrl,
    prepKeepUrl = prepKeepUrl,
    attachmentsJson = encodeAttachments(attachments),
    syncState = syncState.name
)

fun PrepChecklistEntity.toDomain() = PrepChecklistItem(
    id = id,
    eventId = eventId,
    text = text,
    isDone = isDone,
    sortOrder = sortOrder
)

fun PrepChecklistItem.toEntity() = PrepChecklistEntity(
    id = id,
    eventId = eventId,
    text = text,
    isDone = isDone,
    sortOrder = sortOrder
)

fun CalendarTaskEntity.toDomain() = CalendarTask(
    id = id,
    remoteId = remoteId,
    taskListId = taskListId,
    title = title,
    notes = notes,
    dueEpochMillis = dueEpochMillis,
    isCompleted = isCompleted,
    priority = runCatching { TaskPriority.valueOf(priority) }.getOrDefault(TaskPriority.MEDIUM),
    estimatedMinutes = estimatedMinutes,
    linkedEventId = linkedEventId,
    syncState = runCatching { SyncState.valueOf(syncState) }.getOrDefault(SyncState.SYNCED)
)

fun CalendarTask.toEntity() = CalendarTaskEntity(
    id = id,
    remoteId = remoteId,
    taskListId = taskListId,
    title = title,
    notes = notes,
    dueEpochMillis = dueEpochMillis,
    isCompleted = isCompleted,
    priority = priority.name,
    estimatedMinutes = estimatedMinutes,
    linkedEventId = linkedEventId,
    syncState = syncState.name
)

fun EventTemplateEntity.toDomain() = EventTemplate(
    id = id,
    name = name,
    defaultTitle = defaultTitle,
    durationMinutes = durationMinutes,
    eventType = runCatching { EventType.valueOf(eventType) }.getOrDefault(EventType.DEFAULT),
    colorId = colorId,
    energyLevel = runCatching { EnergyLevel.valueOf(energyLevel) }.getOrDefault(EnergyLevel.STEADY),
    preBufferMinutes = preBufferMinutes,
    postBufferMinutes = postBufferMinutes,
    location = location,
    defaultMeetLink = defaultMeetLink,
    defaultChecklist = decodeStringList(defaultChecklistJson)
)

fun EventTemplate.toEntity() = EventTemplateEntity(
    id = id,
    name = name,
    defaultTitle = defaultTitle,
    durationMinutes = durationMinutes,
    eventType = eventType.name,
    colorId = colorId,
    energyLevel = energyLevel.name,
    preBufferMinutes = preBufferMinutes,
    postBufferMinutes = postBufferMinutes,
    location = location,
    defaultMeetLink = defaultMeetLink,
    defaultChecklistJson = encodeStringList(defaultChecklist)
)

private fun encodeAttendees(list: List<Attendee>): String {
    val array = JSONArray()
    list.forEach { a ->
        array.put(JSONObject().apply {
            put("name", a.name)
            put("email", a.email)
            put("status", a.status.name)
            if (a.phone != null) put("phone", a.phone)
        })
    }
    return array.toString()
}

private fun decodeAttendees(raw: String): List<Attendee> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            Attendee(
                name = obj.optString("name", ""),
                email = obj.optString("email", ""),
                status = runCatching { RsvpStatus.valueOf(obj.optString("status")) }
                    .getOrDefault(RsvpStatus.NEEDS_ACTION),
                phone = obj.optString("phone").takeIf { it.isNotBlank() }
            )
        }
    }.getOrDefault(emptyList())
}

private fun encodeAttachments(list: List<DriveAttachment>): String {
    val array = JSONArray()
    list.forEach { d ->
        array.put(JSONObject().apply {
            put("fileId", d.fileId)
            put("title", d.title)
            put("fileUrl", d.fileUrl)
            put("mimeType", d.mimeType)
        })
    }
    return array.toString()
}

private fun decodeAttachments(raw: String): List<DriveAttachment> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            DriveAttachment(
                fileId = obj.optString("fileId", ""),
                title = obj.optString("title", "Document"),
                fileUrl = obj.optString("fileUrl", ""),
                mimeType = obj.optString("mimeType", "application/vnd.google-apps.document")
            )
        }
    }.getOrDefault(emptyList())
}

private fun encodeStringList(list: List<String>): String {
    val arr = JSONArray()
    list.forEach { arr.put(it) }
    return arr.toString()
}

private fun decodeStringList(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.getString(it) }
    }.getOrDefault(emptyList())
}
