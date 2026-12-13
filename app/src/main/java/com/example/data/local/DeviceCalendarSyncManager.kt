package com.example.data.local

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.Attendee
import com.example.data.model.CalendarEvent
import com.example.data.model.CalendarSource
import com.example.data.model.EnergyLevel
import com.example.data.model.EventType
import com.example.data.model.RsvpStatus
import com.example.data.model.SyncState
import com.example.ui.theme.EventColorPalette
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

private const val TAG = "DeviceCalendarSync"
const val DEVICE_CALENDAR_PREFIX = "device_cal:"
const val DEVICE_EVENT_REMOTE_PREFIX = "device:"

data class DeviceCalendarAccount(
    val accountName: String,
    val accountType: String,
    val calendarCount: Int,
    val isGoogle: Boolean
)

data class DeviceCalendarSnapshot(
    val calendars: List<CalendarSource>,
    val events: List<CalendarEvent>,
    val primaryAccountEmail: String?
)

interface DeviceCalendarSyncGateway {
    fun hasReadPermission(): Boolean
    fun hasWritePermission(): Boolean
    fun discoverAccounts(): List<DeviceCalendarAccount>
    fun readCalendarsAndEvents(
        allowedAccounts: Set<String>? = null,
        primaryAccount: String? = null,
        daysBack: Long = 60,
        daysAhead: Long = 120
    ): DeviceCalendarSnapshot

    fun upsertEvent(event: CalendarEvent, defaultCalendarId: String?): String?
    fun deleteEvent(remoteId: String): Boolean
}

class AndroidDeviceCalendarSyncManager(
    private val context: Context
) : DeviceCalendarSyncGateway {

    override fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    override fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    override fun discoverAccounts(): List<DeviceCalendarAccount> {
        if (!hasReadPermission()) return emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.DELETED
        )
        val countsByAccount = linkedMapOf<String, Pair<String, Int>>()
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                "${CalendarContract.Calendars.DELETED} != 1",
                null,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars.ACCOUNT_NAME} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val accountName = cursor.getString(0)?.trim().orEmpty()
                    val accountType = cursor.getString(1)?.trim().orEmpty()
                    if (accountName.isBlank()) continue
                    val prev = countsByAccount[accountName]
                    countsByAccount[accountName] = accountType to ((prev?.second ?: 0) + 1)
                }
            }
        }.onFailure { Log.e(TAG, "Failed discovering calendar accounts", it) }

        return countsByAccount.entries
            .map { (name, pair) ->
                val (type, count) = pair
                DeviceCalendarAccount(
                    accountName = name,
                    accountType = type,
                    calendarCount = count,
                    isGoogle = type.equals("com.google", ignoreCase = true)
                )
            }
            .sortedWith(compareByDescending<DeviceCalendarAccount> { it.isGoogle }.thenBy { it.accountName.lowercase() })
    }

    override fun readCalendarsAndEvents(
        allowedAccounts: Set<String>?,
        primaryAccount: String?,
        daysBack: Long,
        daysAhead: Long
    ): DeviceCalendarSnapshot {
        if (!hasReadPermission()) {
            return DeviceCalendarSnapshot(emptyList(), emptyList(), null)
        }
        val resolver = context.contentResolver
        val zone = ZoneId.systemDefault()
        val allowedNormalized = allowedAccounts
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }

        val calendars = mutableListOf<CalendarSource>()
        val rawCalendarMeta = mutableMapOf<Long, CalendarSource>()
        var primaryGoogleEmail: String? = null
        var primaryAssigned = false

        val calProjection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.OWNER_ACCOUNT,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.VISIBLE,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_TIME_ZONE
        )

        val selection = if (allowedNormalized != null) {
            "${CalendarContract.Calendars.DELETED} != 1"
        } else {
            "${CalendarContract.Calendars.DELETED} != 1 AND ${CalendarContract.Calendars.VISIBLE} = 1"
        }

        runCatching {
            resolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                calProjection,
                selection,
                null,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars._ID} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val calId = cursor.getLong(0)
                    val displayName = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: "Calendar"
                    val accountName = cursor.getString(2)?.trim().orEmpty()
                    val accountType = cursor.getString(3)?.trim().orEmpty()
                    val ownerAccount = cursor.getString(4)?.trim().orEmpty()
                    val colorInt = cursor.getInt(5)
                    val isVisibleOnDevice = cursor.getInt(6) == 1
                    val isPrimaryFlag = cursor.getInt(7) == 1
                    val tz = cursor.getString(8)?.takeIf { it.isNotBlank() } ?: zone.id

                    if (allowedNormalized != null && accountName.lowercase() !in allowedNormalized) {
                        continue
                    }

                    val isGoogleAccount = accountType.equals("com.google", ignoreCase = true)
                    val matchesChosenPrimary = primaryAccount != null &&
                        accountName.equals(primaryAccount, ignoreCase = true)
                    val looksPrimaryForAccount = isPrimaryFlag ||
                        (accountName.isNotBlank() && accountName.equals(ownerAccount, ignoreCase = true))

                    val isPrimary = !primaryAssigned && when {
                        primaryAccount != null -> matchesChosenPrimary && looksPrimaryForAccount
                        else -> (isGoogleAccount && looksPrimaryForAccount) || isPrimaryFlag
                    }
                    if (isPrimary) {
                        primaryAssigned = true
                        if (accountName.isNotBlank()) primaryGoogleEmail = accountName
                    } else if (primaryGoogleEmail == null && accountName.isNotBlank()) {
                        primaryGoogleEmail = accountName
                    }

                    val source = CalendarSource(
                        id = "$DEVICE_CALENDAR_PREFIX$calId",
                        name = displayName,
                        accountEmail = accountName.ifBlank { "Device Calendar" },
                        colorId = nearestPaletteColorId(colorInt),
                        isVisible = if (allowedNormalized != null) true else isVisibleOnDevice,
                        isPrimary = isPrimary,
                        timeZone = tz
                    )
                    calendars.add(source)
                    rawCalendarMeta[calId] = source
                }
            }
        }.onFailure { Log.e(TAG, "Failed querying Android CalendarContract.Calendars", it) }

        if (calendars.isNotEmpty() && calendars.none { it.isPrimary }) {
            val preferredIdx = if (primaryAccount != null) {
                calendars.indexOfFirst { it.accountEmail.equals(primaryAccount, ignoreCase = true) }
                    .takeIf { it >= 0 } ?: 0
            } else 0
            val promoted = calendars[preferredIdx].copy(isPrimary = true)
            calendars[preferredIdx] = promoted
            val rawId = promoted.id.removePrefix(DEVICE_CALENDAR_PREFIX).toLongOrNull()
            if (rawId != null) rawCalendarMeta[rawId] = promoted
            primaryGoogleEmail = promoted.accountEmail
        }

        val startMillis = LocalDate.now().minusDays(daysBack).atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = LocalDate.now().plusDays(daysAhead).atStartOfDay(zone).toInstant().toEpochMilli()

        val instancesUri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply {
            ContentUris.appendId(this, startMillis)
            ContentUris.appendId(this, endMillis)
        }.build()

        val instProjection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.RRULE,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.AVAILABILITY
        )

        val events = mutableListOf<CalendarEvent>()
        val seenInstanceKeys = HashSet<String>()
        val attendeesCache = mutableMapOf<Long, List<Attendee>>()

        runCatching {
            resolver.query(
                instancesUri,
                instProjection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val eventId = cursor.getLong(0)
                    val calId = cursor.getLong(1)
                    val calSource = rawCalendarMeta[calId] ?: continue
                    val title = cursor.getString(2)?.takeIf { it.isNotBlank() } ?: "(No title)"
                    val description = cursor.getString(3).orEmpty()
                    val location = cursor.getString(4).orEmpty()
                    val beginMs = cursor.getLong(5)
                    val rawEndMs = cursor.getLong(6)
                    val isAllDay = cursor.getInt(7) == 1
                    val rrule = cursor.getString(8)?.takeIf { it.isNotBlank() }
                    val displayColor = cursor.getInt(9)

                    val endMs = if (rawEndMs > beginMs) rawEndMs else beginMs + 60 * 60_000L
                    val isRecurring = rrule != null
                    val uniqueId = if (isRecurring) "device_ev_${eventId}_$beginMs" else "device_ev_$eventId"
                    if (!seenInstanceKeys.add(uniqueId)) continue

                    val attendees = attendeesCache.getOrPut(eventId) {
                        queryAttendees(eventId)
                    }
                    val meetLink = extractMeetingLink(description, location)
                    val lowerTitle = title.lowercase()
                    val eventType = when {
                        lowerTitle.contains("out of office") || lowerTitle.startsWith("ooo") -> EventType.OUT_OF_OFFICE
                        lowerTitle.contains("focus time") || lowerTitle.contains("deep work") -> EventType.FOCUS_TIME
                        else -> EventType.DEFAULT
                    }

                    events.add(
                        CalendarEvent(
                            id = uniqueId,
                            remoteId = "$DEVICE_EVENT_REMOTE_PREFIX$eventId",
                            calendarId = calSource.id,
                            title = title,
                            description = description,
                            location = location,
                            startEpochMillis = beginMs,
                            endEpochMillis = endMs,
                            isAllDay = isAllDay,
                            recurrenceRule = null,
                            eventType = eventType,
                            colorId = if (displayColor != 0) nearestPaletteColorId(displayColor) else calSource.colorId,
                            meetLink = meetLink,
                            attendees = attendees,
                            reminderMinutes = 10,
                            energyLevel = if (eventType == EventType.FOCUS_TIME) EnergyLevel.PEAK else EnergyLevel.STEADY,
                            syncState = SyncState.SYNCED
                        )
                    )
                }
            }
        }.onFailure { Log.e(TAG, "Failed querying Android CalendarContract.Instances", it) }

        return DeviceCalendarSnapshot(
            calendars = calendars,
            events = events,
            primaryAccountEmail = primaryGoogleEmail
        )
    }

    override fun upsertEvent(event: CalendarEvent, defaultCalendarId: String?): String? {
        if (!hasWritePermission()) return null
        val resolver = context.contentResolver
        val targetCalId = event.calendarId.removePrefix(DEVICE_CALENDAR_PREFIX).toLongOrNull()
            ?: defaultCalendarId?.removePrefix(DEVICE_CALENDAR_PREFIX)?.toLongOrNull()
            ?: findPrimaryDeviceCalendarId()
            ?: return null

        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, targetCalId)
            put(CalendarContract.Events.TITLE, event.title)
            put(CalendarContract.Events.DESCRIPTION, event.description)
            put(CalendarContract.Events.EVENT_LOCATION, event.location)
            put(CalendarContract.Events.DTSTART, event.startEpochMillis)
            put(CalendarContract.Events.DTEND, event.endEpochMillis)
            put(CalendarContract.Events.ALL_DAY, if (event.isAllDay) 1 else 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, ZoneId.systemDefault().id)
            if (!event.recurrenceRule.isNullOrBlank()) {
                put(CalendarContract.Events.RRULE, event.recurrenceRule.removePrefix("RRULE:"))
            }
        }

        val existingDeviceId = event.remoteId
            ?.takeIf { it.startsWith(DEVICE_EVENT_REMOTE_PREFIX) }
            ?.removePrefix(DEVICE_EVENT_REMOTE_PREFIX)
            ?.toLongOrNull()

        return runCatching {
            if (existingDeviceId != null) {
                val updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingDeviceId)
                val updatedRows = resolver.update(updateUri, values, null, null)
                if (updatedRows > 0) "$DEVICE_EVENT_REMOTE_PREFIX$existingDeviceId" else null
            } else {
                val insertedUri = resolver.insert(CalendarContract.Events.CONTENT_URI, values)
                val newId = insertedUri?.lastPathSegment?.toLongOrNull() ?: return@runCatching null
                event.attendees.forEach { attendee ->
                    val attValues = ContentValues().apply {
                        put(CalendarContract.Attendees.EVENT_ID, newId)
                        put(CalendarContract.Attendees.ATTENDEE_NAME, attendee.name)
                        put(CalendarContract.Attendees.ATTENDEE_EMAIL, attendee.email)
                        put(CalendarContract.Attendees.ATTENDEE_TYPE, CalendarContract.Attendees.TYPE_REQUIRED)
                        put(CalendarContract.Attendees.ATTENDEE_RELATIONSHIP, CalendarContract.Attendees.RELATIONSHIP_ATTENDEE)
                    }
                    runCatching { resolver.insert(CalendarContract.Attendees.CONTENT_URI, attValues) }
                }
                "$DEVICE_EVENT_REMOTE_PREFIX$newId"
            }
        }.onFailure {
            Log.e(TAG, "Failed writing event to Android CalendarContract", it)
        }.getOrNull()
    }

    override fun deleteEvent(remoteId: String): Boolean {
        if (!hasWritePermission()) return false
        val deviceId = remoteId
            .takeIf { it.startsWith(DEVICE_EVENT_REMOTE_PREFIX) }
            ?.removePrefix(DEVICE_EVENT_REMOTE_PREFIX)
            ?.toLongOrNull() ?: return false
        return runCatching {
            val deleteUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, deviceId)
            context.contentResolver.delete(deleteUri, null, null) > 0
        }.getOrDefault(false)
    }

    private fun findPrimaryDeviceCalendarId(): Long? {
        if (!hasReadPermission()) return null
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.IS_PRIMARY
        )
        return runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                "${CalendarContract.Calendars.DELETED} != 1",
                null,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars._ID} ASC"
            )?.use { cursor ->
                var fallbackId: Long? = null
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val accountType = cursor.getString(1).orEmpty()
                    val isPrimary = cursor.getInt(2) == 1
                    if (fallbackId == null) fallbackId = id
                    if (accountType.equals("com.google", ignoreCase = true) && isPrimary) {
                        return@use id
                    }
                }
                fallbackId
            }
        }.getOrNull()
    }

    private fun queryAttendees(eventId: Long): List<Attendee> {
        val list = mutableListOf<Attendee>()
        val projection = arrayOf(
            CalendarContract.Attendees.ATTENDEE_NAME,
            CalendarContract.Attendees.ATTENDEE_EMAIL,
            CalendarContract.Attendees.ATTENDEE_STATUS
        )
        runCatching {
            context.contentResolver.query(
                CalendarContract.Attendees.CONTENT_URI,
                projection,
                "${CalendarContract.Attendees.EVENT_ID} = ?",
                arrayOf(eventId.toString()),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val email = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    val name = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")
                    val statusInt = cursor.getInt(2)
                    val status = when (statusInt) {
                        CalendarContract.Attendees.ATTENDEE_STATUS_ACCEPTED -> RsvpStatus.ACCEPTED
                        CalendarContract.Attendees.ATTENDEE_STATUS_TENTATIVE -> RsvpStatus.TENTATIVE
                        CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED -> RsvpStatus.DECLINED
                        else -> RsvpStatus.NEEDS_ACTION
                    }
                    list.add(Attendee(name = name, email = email, status = status))
                }
            }
        }
        return list
    }

    private fun extractMeetingLink(description: String, location: String): String? {
        val combined = "$location\n$description"
        val regex = Regex("""https://(meet\.google\.com|zoom\.us|teams\.microsoft\.com)/[^\s<>"')]+""")
        return regex.find(combined)?.value
    }

    private fun nearestPaletteColorId(argb: Int): String {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        var bestId = "7"
        var bestDist = Int.MAX_VALUE
        EventColorPalette.swatches.forEach { swatch ->
            val cr = (swatch.color.red * 255).toInt()
            val cg = (swatch.color.green * 255).toInt()
            val cb = (swatch.color.blue * 255).toInt()
            val dist = abs(r - cr) + abs(g - cg) + abs(b - cb)
            if (dist < bestDist) {
                bestDist = dist
                bestId = swatch.id
            }
        }
        return bestId
    }
}
