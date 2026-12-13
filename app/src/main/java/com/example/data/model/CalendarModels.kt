package com.example.data.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

enum class CalendarViewMode(val label: String) {
    SCHEDULE("Schedule"),
    DAY("Day"),
    THREE_DAY("3-Day"),
    WEEK("Week"),
    MONTH("Month")
}

enum class AppDestination(val label: String) {
    CALENDAR("Calendar"),
    TASKS("Tasks"),
    SMART_HUB("AI & Slots"),
    INSIGHTS("Insights")
}

enum class EventType(val label: String) {
    DEFAULT("Event"),
    FOCUS_TIME("Focus Time"),
    OUT_OF_OFFICE("Out of Office"),
    WORKING_LOCATION("Working Location")
}

enum class EnergyLevel(val label: String, val shortLabel: String) {
    PEAK("Peak Focus", "Peak"),
    STEADY("Steady Flow", "Steady"),
    LOW("Low Energy", "Low")
}

enum class RsvpStatus(val label: String) {
    ACCEPTED("Yes"),
    TENTATIVE("Maybe"),
    DECLINED("No"),
    NEEDS_ACTION("Pending")
}

enum class SyncState {
    SYNCED,
    PENDING_CREATE,
    PENDING_UPDATE,
    PENDING_DELETE
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class TaskPriority(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low")
}

enum class RecurrenceOption(val label: String, val rrule: String?) {
    NONE("Does not repeat", null),
    DAILY("Every day", "RRULE:FREQ=DAILY"),
    WEEKDAYS("Every weekday (Mon–Fri)", "RRULE:FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"),
    WEEKLY("Every week", "RRULE:FREQ=WEEKLY"),
    BIWEEKLY("Every 2 weeks", "RRULE:FREQ=WEEKLY;INTERVAL=2"),
    MONTHLY("Every month", "RRULE:FREQ=MONTHLY");

    companion object {
        fun fromRrule(rrule: String?): RecurrenceOption {
            if (rrule.isNullOrBlank()) return NONE
            return entries.firstOrNull { it.rrule == rrule }
                ?: when {
                    rrule.contains("FREQ=DAILY") -> DAILY
                    rrule.contains("BYDAY=MO,TU,WE,TH,FR") -> WEEKDAYS
                    rrule.contains("INTERVAL=2") -> BIWEEKLY
                    rrule.contains("FREQ=WEEKLY") -> WEEKLY
                    rrule.contains("FREQ=MONTHLY") -> MONTHLY
                    else -> NONE
                }
        }
    }
}

data class Attendee(
    val name: String,
    val email: String,
    val status: RsvpStatus = RsvpStatus.NEEDS_ACTION,
    val phone: String? = null
)

data class DriveAttachment(
    val fileId: String,
    val title: String,
    val fileUrl: String,
    val mimeType: String = "application/vnd.google-apps.document"
)

data class CalendarSource(
    val id: String,
    val name: String,
    val accountEmail: String,
    val colorId: String,
    val isVisible: Boolean = true,
    val isPrimary: Boolean = false,
    val timeZone: String = ZoneId.systemDefault().id
)

data class CalendarEvent(
    val id: String,
    val remoteId: String? = null,
    val calendarId: String,
    val title: String,
    val description: String = "",
    val location: String = "",
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val isAllDay: Boolean = false,
    val recurrenceRule: String? = null,
    val eventType: EventType = EventType.DEFAULT,
    val colorId: String = "7",
    val meetLink: String? = null,
    val attendees: List<Attendee> = emptyList(),
    val reminderMinutes: Int = 10,
    val energyLevel: EnergyLevel = EnergyLevel.STEADY,
    val preBufferMinutes: Int = 0,
    val postBufferMinutes: Int = 0,
    val prepDocUrl: String? = null,
    val prepKeepUrl: String? = null,
    val attachments: List<DriveAttachment> = emptyList(),
    val syncState: SyncState = SyncState.SYNCED
) {
    fun startDateTime(zoneId: ZoneId = ZoneId.systemDefault()): LocalDateTime =
        Instant.ofEpochMilli(startEpochMillis).atZone(zoneId).toLocalDateTime()

    fun endDateTime(zoneId: ZoneId = ZoneId.systemDefault()): LocalDateTime =
        Instant.ofEpochMilli(endEpochMillis).atZone(zoneId).toLocalDateTime()

    fun startDate(zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        startDateTime(zoneId).toLocalDate()

    val durationMinutes: Int
        get() = ((endEpochMillis - startEpochMillis) / 60_000L).toInt().coerceAtLeast(15)

    val effectiveStartWithBuffer: Long
        get() = startEpochMillis - preBufferMinutes * 60_000L

    val effectiveEndWithBuffer: Long
        get() = endEpochMillis + postBufferMinutes * 60_000L
}

data class PrepChecklistItem(
    val id: String,
    val eventId: String,
    val text: String,
    val isDone: Boolean = false,
    val sortOrder: Int = 0
)

data class CalendarTask(
    val id: String,
    val remoteId: String? = null,
    val taskListId: String = "@default",
    val title: String,
    val notes: String = "",
    val dueEpochMillis: Long? = null,
    val isCompleted: Boolean = false,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val estimatedMinutes: Int = 30,
    val linkedEventId: String? = null,
    val syncState: SyncState = SyncState.SYNCED
)

data class EventTemplate(
    val id: String,
    val name: String,
    val defaultTitle: String,
    val durationMinutes: Int,
    val eventType: EventType = EventType.DEFAULT,
    val colorId: String = "7",
    val energyLevel: EnergyLevel = EnergyLevel.STEADY,
    val preBufferMinutes: Int = 0,
    val postBufferMinutes: Int = 0,
    val location: String = "",
    val defaultMeetLink: Boolean = false,
    val defaultChecklist: List<String> = emptyList()
)

data class UserSettings(
    val workingStartHour: Int = 9,
    val workingEndHour: Int = 18,
    val focusStartHour: Int = 9,
    val focusEndHour: Int = 12,
    val defaultBufferMinutes: Int = 10,
    val defaultViewMode: CalendarViewMode = CalendarViewMode.DAY,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val autoFocusDnd: Boolean = true,
    val connectedEmail: String? = null,
    val selectedCalendarAccounts: Set<String> = emptySet(),
    val lastSyncEpochMillis: Long? = null
)

data class FreeTimeSlot(
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val durationMinutes: Int,
    val recommendedEnergy: EnergyLevel,
    val isFocusWindow: Boolean,
    val score: Int,
    val reason: String
)

data class ConflictWarning(
    val primaryEventId: String,
    val secondaryEventId: String,
    val primaryTitle: String,
    val secondaryTitle: String,
    val isBufferViolationOnly: Boolean,
    val suggestedNewStartMillis: Long?,
    val reason: String
)

data class DailyAnalyticsPoint(
    val date: LocalDate,
    val meetingHours: Float,
    val focusHours: Float,
    val personalHours: Float
)

data class WeeklyAnalyticsReport(
    val weekStart: LocalDate,
    val totalMeetingHours: Float,
    val totalFocusHours: Float,
    val totalPersonalHours: Float,
    val totalBufferedMeetings: Int,
    val totalMeetingsCount: Int,
    val fragmentationScore: Int, // 0 = super clean, 100 = highly fragmented
    val busiestDayLabel: String,
    val peakHoursUsed: Float,
    val steadyHoursUsed: Float,
    val lowHoursUsed: Float,
    val dailyPoints: List<DailyAnalyticsPoint>,
    val insights: List<String>
)

enum class ScannedItemCategory(val label: String) {
    FLIGHT("Flight"),
    INVOICE("Invoice"),
    DEADLINE("Deadline")
}

data class ScannedWorkspaceItem(
    val id: String,
    val category: ScannedItemCategory,
    val title: String,
    val description: String,
    val location: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val isAllDay: Boolean,
    val sourceEmailSubject: String,
    val attachments: List<DriveAttachment>,
    val isImported: Boolean = false
)

data class OptimalMeetingSuggestion(
    val id: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val score: Int,
    val travelBufferMinutes: Int,
    val respectsFocusHours: Boolean,
    val allParticipantsFree: Boolean,
    val rationale: String
)

data class ParsedEventDraft(
    val title: String,
    val description: String = "",
    val location: String = "",
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val isAllDay: Boolean = false,
    val eventType: EventType = EventType.DEFAULT,
    val energyLevel: EnergyLevel = EnergyLevel.STEADY,
    val preBufferMinutes: Int = 0,
    val postBufferMinutes: Int = 0,
    val attendees: List<Attendee> = emptyList(),
    val recurrenceRule: String? = null,
    val checklistItems: List<String> = emptyList(),
    val colorId: String = "7"
)
