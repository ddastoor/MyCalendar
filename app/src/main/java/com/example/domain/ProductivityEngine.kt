package com.example.domain

import com.example.data.model.CalendarEvent
import com.example.data.model.ConflictWarning
import com.example.data.model.DailyAnalyticsPoint
import com.example.data.model.EnergyLevel
import com.example.data.model.EventType
import com.example.data.model.FreeTimeSlot
import com.example.data.model.OptimalMeetingSuggestion
import com.example.data.model.ParsedEventDraft
import com.example.data.model.UserSettings
import com.example.data.model.WeeklyAnalyticsReport
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

object ProductivityEngine {

    /**
     * Expands recurring events (DAILY, WEEKDAYS, WEEKLY, BIWEEKLY, MONTHLY) across [rangeStart..rangeEnd].
     */
    fun expandEventsForRange(
        events: List<CalendarEvent>,
        rangeStart: LocalDate,
        rangeEnd: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<CalendarEvent> {
        val result = mutableListOf<CalendarEvent>()
        val rangeStartMillis = rangeStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val rangeEndMillis = rangeEnd.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        for (event in events) {
            val rrule = event.recurrenceRule
            if (rrule.isNullOrBlank()) {
                if (event.endEpochMillis > rangeStartMillis && event.startEpochMillis < rangeEndMillis) {
                    result.add(event)
                }
                continue
            }

            val durationMs = (event.endEpochMillis - event.startEpochMillis).coerceAtLeast(15 * 60_000L)
            var currentStart = Instant.ofEpochMilli(event.startEpochMillis).atZone(zoneId).toLocalDateTime()
            val limitDate = rangeEnd.plusDays(1)
            var count = 0

            while (currentStart.toLocalDate().isBefore(limitDate) && count < 90) {
                val occStartMs = currentStart.atZone(zoneId).toInstant().toEpochMilli()
                val occEndMs = occStartMs + durationMs
                val matchesWeekdays = !rrule.contains("BYDAY=MO,TU,WE,TH,FR") ||
                    (currentStart.dayOfWeek != DayOfWeek.SATURDAY && currentStart.dayOfWeek != DayOfWeek.SUNDAY)

                if (matchesWeekdays && occEndMs > rangeStartMillis && occStartMs < rangeEndMillis) {
                    val occId = if (count == 0) event.id else "${event.id}__occ_$count"
                    result.add(
                        event.copy(
                            id = occId,
                            startEpochMillis = occStartMs,
                            endEpochMillis = occEndMs
                        )
                    )
                }

                currentStart = when {
                    rrule.contains("FREQ=DAILY") -> currentStart.plusDays(1)
                    rrule.contains("BYDAY=MO,TU,WE,TH,FR") -> currentStart.plusDays(1)
                    rrule.contains("INTERVAL=2") && rrule.contains("FREQ=WEEKLY") -> currentStart.plusWeeks(2)
                    rrule.contains("FREQ=WEEKLY") -> currentStart.plusWeeks(1)
                    rrule.contains("FREQ=MONTHLY") -> currentStart.plusMonths(1)
                    else -> break
                }
                count++
            }
        }
        return result.sortedBy { it.startEpochMillis }
    }

    /**
     * Ultra-fast deterministic Natural Language Quick-Add parser for instant live preview & offline creation.
     * Supports patterns like: "Design Sync tomorrow 2:30pm 45m @Studio B #focus"
     */
    fun parseQuickAddLocal(
        rawInput: String,
        referenceDate: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedEventDraft {
        val text = rawInput.trim()
        val lower = text.lowercase(Locale.US)

        // 1. Date detection
        var targetDate = referenceDate
        when {
            Regex("\\btomorrow\\b").containsMatchIn(lower) -> targetDate = referenceDate.plusDays(1)
            Regex("\\btoday\\b").containsMatchIn(lower) -> targetDate = referenceDate
            Regex("\\bnext week\\b").containsMatchIn(lower) -> targetDate = referenceDate.plusWeeks(1)
            else -> {
                val dayMap = mapOf(
                    "monday" to DayOfWeek.MONDAY, "mon" to DayOfWeek.MONDAY,
                    "tuesday" to DayOfWeek.TUESDAY, "tue" to DayOfWeek.TUESDAY,
                    "wednesday" to DayOfWeek.WEDNESDAY, "wed" to DayOfWeek.WEDNESDAY,
                    "thursday" to DayOfWeek.THURSDAY, "thu" to DayOfWeek.THURSDAY,
                    "friday" to DayOfWeek.FRIDAY, "fri" to DayOfWeek.FRIDAY,
                    "saturday" to DayOfWeek.SATURDAY, "sat" to DayOfWeek.SATURDAY,
                    "sunday" to DayOfWeek.SUNDAY, "sun" to DayOfWeek.SUNDAY
                )
                for ((kw, dow) in dayMap) {
                    if (Regex("\\b$kw\\b").containsMatchIn(lower)) {
                        targetDate = referenceDate.with(TemporalAdjusters.nextOrSame(dow))
                        break
                    }
                }
            }
        }

        // 2. Time detection (e.g., 3pm, 10:30am, 14:00)
        var targetTime = LocalTime.of(10, 0)
        val amPmMatch = Regex("\\b(1[0-2]|0?[1-9])(?::([0-5][0-9]))?\\s?(am|pm)\\b").find(lower)
        val militaryMatch = Regex("\\b([01]?[0-9]|2[0-3]):([0-5][0-9])\\b").find(lower)
        if (amPmMatch != null) {
            var hour = amPmMatch.groupValues[1].toInt()
            val minute = amPmMatch.groupValues[2].toIntOrNull() ?: 0
            val meridiem = amPmMatch.groupValues[3]
            if (meridiem == "pm" && hour < 12) hour += 12
            if (meridiem == "am" && hour == 12) hour = 0
            targetTime = LocalTime.of(hour, minute)
        } else if (militaryMatch != null) {
            targetTime = LocalTime.of(
                militaryMatch.groupValues[1].toInt(),
                militaryMatch.groupValues[2].toInt()
            )
        }

        // 3. Duration detection (e.g. 30m, 45min, 1.5h, 2h)
        var durationMin = 45
        val minMatch = Regex("\\b(\\d{1,3})\\s?(?:m|min|mins|minutes)\\b").find(lower)
        val hrMatch = Regex("\\b(\\d(?:\\.5)?)\\s?(?:h|hr|hrs|hour|hours)\\b").find(lower)
        if (minMatch != null) {
            durationMin = minMatch.groupValues[1].toInt().coerceIn(15, 480)
        } else if (hrMatch != null) {
            durationMin = (hrMatch.groupValues[1].toDouble() * 60).roundToInt().coerceIn(15, 480)
        }

        // 4. Location after @ or "at "
        val locationMatch = Regex("@([^#]+)").find(text)
            ?: Regex("\\bat\\s+([A-Z][\\w\\s&.-]{2,30})").find(text)
        val location = locationMatch?.groupValues?.get(1)?.trim().orEmpty()

        // 5. Event type & energy detection
        val eventType = when {
            lower.contains("focus") || lower.contains("deep work") -> EventType.FOCUS_TIME
            lower.contains("ooo") || lower.contains("out of office") || lower.contains("vacation") -> EventType.OUT_OF_OFFICE
            else -> EventType.DEFAULT
        }
        val energyLevel = when {
            lower.contains("high energy") || lower.contains("peak") || eventType == EventType.FOCUS_TIME -> EnergyLevel.PEAK
            lower.contains("low energy") || lower.contains("errand") -> EnergyLevel.LOW
            else -> EnergyLevel.STEADY
        }

        // 6. Clean title
        var cleanTitle = text
            .replace(Regex("@[^#]+"), "")
            .replace(Regex("#\\w+"), "")
            .replace(Regex("\\b(today|tomorrow|next week)\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(1[0-2]|0?[1-9])(?::[0-5][0-9])?\\s?(am|pm)\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b([01]?[0-9]|2[0-3]):[0-5][0-9]\\b"), "")
            .replace(Regex("\\b\\d{1,3}\\s?(?:m|min|mins|minutes|h|hr|hrs|hour|hours)\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        if (cleanTitle.isBlank()) cleanTitle = text.ifBlank { "New Event" }

        val startMillis = LocalDateTime.of(targetDate, targetTime).atZone(zoneId).toInstant().toEpochMilli()
        val preBuffer = if (location.isNotBlank()) 15 else 0

        return ParsedEventDraft(
            title = cleanTitle,
            location = location,
            startEpochMillis = startMillis,
            endEpochMillis = startMillis + durationMin * 60_000L,
            eventType = eventType,
            energyLevel = energyLevel,
            preBufferMinutes = preBuffer,
            postBufferMinutes = if (eventType == EventType.DEFAULT) 5 else 0,
            colorId = if (eventType == EventType.FOCUS_TIME) "2" else "7"
        )
    }

    /**
     * Detects both hard overlaps and auto-buffer violations across a day's events.
     */
    fun detectConflicts(
        events: List<CalendarEvent>,
        freeSlots: List<FreeTimeSlot>
    ): List<ConflictWarning> {
        val timed = events.filter { !it.isAllDay }.sortedBy { it.startEpochMillis }
        val warnings = mutableListOf<ConflictWarning>()

        for (i in 0 until timed.size - 1) {
            val a = timed[i]
            val b = timed[i + 1]
            val hardOverlap = a.endEpochMillis > b.startEpochMillis
            val bufferOverlap = a.effectiveEndWithBuffer > b.effectiveStartWithBuffer
            if (hardOverlap || bufferOverlap) {
                val matchingSlot = freeSlots.firstOrNull { it.durationMinutes >= b.durationMinutes }
                warnings.add(
                    ConflictWarning(
                        primaryEventId = a.id,
                        secondaryEventId = b.id,
                        primaryTitle = a.title,
                        secondaryTitle = b.title,
                        isBufferViolationOnly = !hardOverlap,
                        suggestedNewStartMillis = matchingSlot?.startEpochMillis,
                        reason = if (hardOverlap) {
                            "Overlaps directly with \"${a.title}\""
                        } else {
                            "Tight transition: cuts into auto-buffer after \"${a.title}\""
                        }
                    )
                )
            }
        }
        return warnings
    }

    /**
     * Smart Free-Slot Finder scanning [startDate..startDate+daysAhead] respecting working hours,
     * auto-buffers, and preferred energy alignment.
     */
    fun findSmartFreeSlots(
        events: List<CalendarEvent>,
        startDate: LocalDate,
        daysAhead: Int = 5,
        minDurationMinutes: Int = 30,
        preferredEnergy: EnergyLevel? = null,
        settings: UserSettings = UserSettings(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<FreeTimeSlot> {
        val expanded = expandEventsForRange(events, startDate, startDate.plusDays(daysAhead.toLong()), zoneId)
        val slots = mutableListOf<FreeTimeSlot>()

        for (offset in 0 until daysAhead) {
            val day = startDate.plusDays(offset.toLong())
            val workStartMs = LocalDateTime.of(day, LocalTime.of(settings.workingStartHour.coerceIn(5, 22), 0))
                .atZone(zoneId).toInstant().toEpochMilli()
            val workEndMs = LocalDateTime.of(day, LocalTime.of(settings.workingEndHour.coerceIn(6, 23), 0))
                .atZone(zoneId).toInstant().toEpochMilli()
            if (workEndMs <= workStartMs) continue

            val busyIntervals = expanded
                .filter { !it.isAllDay && it.effectiveEndWithBuffer > workStartMs && it.effectiveStartWithBuffer < workEndMs }
                .map {
                    maxOf(workStartMs, it.effectiveStartWithBuffer) to minOf(workEndMs, it.effectiveEndWithBuffer)
                }
                .sortedBy { it.first }

            val merged = mutableListOf<Pair<Long, Long>>()
            for (interval in busyIntervals) {
                if (merged.isEmpty() || interval.first > merged.last().second) {
                    merged.add(interval)
                } else {
                    val last = merged.removeAt(merged.lastIndex)
                    merged.add(last.first to maxOf(last.second, interval.second))
                }
            }

            var cursor = workStartMs
            for ((busyStart, busyEnd) in merged) {
                if (busyStart - cursor >= minDurationMinutes * 60_000L) {
                    slots.add(buildSlot(cursor, busyStart, settings, preferredEnergy, zoneId))
                }
                cursor = maxOf(cursor, busyEnd)
            }
            if (workEndMs - cursor >= minDurationMinutes * 60_000L) {
                slots.add(buildSlot(cursor, workEndMs, settings, preferredEnergy, zoneId))
            }
        }

        return slots.sortedByDescending { it.score }
    }

    private fun buildSlot(
        startMs: Long,
        endMs: Long,
        settings: UserSettings,
        preferredEnergy: EnergyLevel?,
        zoneId: ZoneId
    ): FreeTimeSlot {
        val durationMin = ((endMs - startMs) / 60_000L).toInt()
        val startHour = Instant.ofEpochMilli(startMs).atZone(zoneId).hour
        val isFocusWindow = startHour in settings.focusStartHour until settings.focusEndHour
        val recommendedEnergy = when {
            startHour in 8..11 -> EnergyLevel.PEAK
            startHour in 12..15 -> EnergyLevel.STEADY
            else -> EnergyLevel.LOW
        }
        var score = 70
        if (preferredEnergy != null && preferredEnergy == recommendedEnergy) score += 20
        if (durationMin >= 60) score += 10
        if (isFocusWindow && preferredEnergy == EnergyLevel.PEAK) score += 8
        val reason = when {
            isFocusWindow -> "Prime Focus Window (${durationMin}m uninterrupted)"
            recommendedEnergy == EnergyLevel.STEADY -> "Steady afternoon block with buffer margin"
            else -> "Open low-friction window (${durationMin}m)"
        }
        return FreeTimeSlot(
            startEpochMillis = startMs,
            endEpochMillis = endMs,
            durationMinutes = durationMin,
            recommendedEnergy = recommendedEnergy,
            isFocusWindow = isFocusWindow,
            score = score.coerceIn(1, 100),
            reason = reason
        )
    }

    /**
     * Computes candidate optimal meeting times factoring in:
     * 1) Local events + remote Google Calendar FreeBusy intervals of all participants
     * 2) Travel buffer if the meeting or adjacent event has a physical location
     * 3) Preferred Focus Hours protection
     */
    fun computeOptimalMeetingCandidates(
        localEvents: List<CalendarEvent>,
        participantBusyPeriods: List<Pair<Long, Long>>,
        durationMinutes: Int,
        meetingLocation: String,
        startDate: LocalDate,
        settings: UserSettings,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<OptimalMeetingSuggestion> {
        val expanded = expandEventsForRange(localEvents, startDate, startDate.plusDays(4), zoneId)
        val hasPhysicalLocation = meetingLocation.isNotBlank() &&
            !meetingLocation.contains("meet", ignoreCase = true) &&
            !meetingLocation.contains("zoom", ignoreCase = true)
        val requiredTravelBuffer = if (hasPhysicalLocation) 20 else settings.defaultBufferMinutes

        val suggestions = mutableListOf<OptimalMeetingSuggestion>()
        val durationMs = durationMinutes * 60_000L
        val stepMs = 30 * 60_000L

        for (dayOffset in 0..3) {
            val day = startDate.plusDays(dayOffset.toLong())
            if (day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY) continue

            val workStart = LocalDateTime.of(day, LocalTime.of(settings.workingStartHour.coerceIn(7, 20), 0))
                .atZone(zoneId).toInstant().toEpochMilli()
            val workEnd = LocalDateTime.of(day, LocalTime.of(settings.workingEndHour.coerceIn(8, 22), 0))
                .atZone(zoneId).toInstant().toEpochMilli()

            val dayLocalEvents = expanded.filter { !it.isAllDay && it.endEpochMillis > workStart && it.startEpochMillis < workEnd }

            var candidateStart = workStart
            while (candidateStart + durationMs <= workEnd) {
                val candidateEnd = candidateStart + durationMs
                val startHour = Instant.ofEpochMilli(candidateStart).atZone(zoneId).hour
                val endHour = Instant.ofEpochMilli(candidateEnd - 1).atZone(zoneId).hour

                val overlapsLocal = dayLocalEvents.any { ev ->
                    candidateStart < ev.endEpochMillis && candidateEnd > ev.startEpochMillis
                }
                if (!overlapsLocal) {
                    val allParticipantsFree = participantBusyPeriods.none { (bStart, bEnd) ->
                        candidateStart < bEnd && candidateEnd > bStart
                    }

                    // Check adjacent physical location travel gap
                    val prevEvent = dayLocalEvents.lastOrNull { it.endEpochMillis <= candidateStart }
                    val nextEvent = dayLocalEvents.firstOrNull { it.startEpochMillis >= candidateEnd }
                    val needsExtraTravel = hasPhysicalLocation ||
                        (prevEvent != null && prevEvent.location.isNotBlank() && prevEvent.location != meetingLocation) ||
                        (nextEvent != null && nextEvent.location.isNotBlank() && nextEvent.location != meetingLocation)
                    val neededGap = if (needsExtraTravel) maxOf(requiredTravelBuffer, 20) else settings.defaultBufferMinutes

                    val preGapMin = prevEvent?.let { ((candidateStart - it.endEpochMillis) / 60_000L).toInt() } ?: 60
                    val postGapMin = nextEvent?.let { ((it.startEpochMillis - candidateEnd) / 60_000L).toInt() } ?: 60
                    val travelSafe = preGapMin >= neededGap && postGapMin >= neededGap

                    val inFocusHours = (startHour in settings.focusStartHour until settings.focusEndHour) ||
                        (endHour in settings.focusStartHour until settings.focusEndHour)
                    val respectsFocus = !inFocusHours

                    var score = 50
                    if (allParticipantsFree) score += 28 else score -= 35
                    if (respectsFocus) score += 14 else score -= 12
                    if (travelSafe) score += 10 else score -= 10
                    if (dayOffset == 0) score += 2

                    val rationale = buildString {
                        append(if (allParticipantsFree) "All participants free" else "Partial attendee conflict")
                        append(" • ")
                        append(if (respectsFocus) "Protects focus hours" else "Overlaps focus hours")
                        if (needsExtraTravel) {
                            append(if (travelSafe) " • ${neededGap}m travel buffer clear" else " • Tight travel gap")
                        }
                    }

                    if (allParticipantsFree) {
                        suggestions.add(
                            OptimalMeetingSuggestion(
                                id = UUID.randomUUID().toString().take(8),
                                startEpochMillis = candidateStart,
                                endEpochMillis = candidateEnd,
                                score = score.coerceIn(1, 100),
                                travelBufferMinutes = neededGap,
                                respectsFocusHours = respectsFocus,
                                allParticipantsFree = allParticipantsFree,
                                rationale = rationale
                            )
                        )
                    }
                }
                candidateStart += stepMs
            }
        }

        // Deduplicate close 30-min offsets so user gets diverse choices across mornings/afternoons/days
        val picked = mutableListOf<OptimalMeetingSuggestion>()
        for (item in suggestions.sortedByDescending { it.score }) {
            val tooClose = picked.any { kotlin.math.abs(it.startEpochMillis - item.startEpochMillis) < 90 * 60_000L }
            if (!tooClose) {
                picked.add(item)
                if (picked.size >= 6) break
            }
        }
        return picked
    }

    /**
     * Computes weekly time analytics: meeting load, focus hours, fragmentation score, energy alignment, and insights.
     */
    fun computeWeeklyAnalytics(
        events: List<CalendarEvent>,
        referenceDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeeklyAnalyticsReport {
        val weekStart = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)
        val expanded = expandEventsForRange(events, weekStart, weekEnd, zoneId).filter { !it.isAllDay }

        var totalMeetings = 0f
        var totalFocus = 0f
        var totalPersonal = 0f
        var bufferedMeetings = 0
        var meetingsCount = 0
        var peakHours = 0f
        var steadyHours = 0f
        var lowHours = 0f
        var backToBackCount = 0

        val dailyPoints = (0..6).map { offset ->
            val day = weekStart.plusDays(offset.toLong())
            val dayEvents = expanded.filter { it.startDate(zoneId) == day }.sortedBy { it.startEpochMillis }
            var dMeet = 0f
            var dFocus = 0f
            var dPers = 0f

            for (idx in dayEvents.indices) {
                val ev = dayEvents[idx]
                val hrs = ev.durationMinutes / 60f
                when {
                    ev.eventType == EventType.FOCUS_TIME -> {
                        dFocus += hrs
                        totalFocus += hrs
                    }
                    ev.attendees.isNotEmpty() || !ev.meetLink.isNullOrBlank() || ev.calendarId == "primary" -> {
                        dMeet += hrs
                        totalMeetings += hrs
                        meetingsCount++
                        if (ev.preBufferMinutes > 0 || ev.postBufferMinutes > 0) bufferedMeetings++
                    }
                    else -> {
                        dPers += hrs
                        totalPersonal += hrs
                    }
                }
                when (ev.energyLevel) {
                    EnergyLevel.PEAK -> peakHours += hrs
                    EnergyLevel.STEADY -> steadyHours += hrs
                    EnergyLevel.LOW -> lowHours += hrs
                }
                if (idx > 0) {
                    val gapMin = (ev.startEpochMillis - dayEvents[idx - 1].endEpochMillis) / 60_000L
                    if (gapMin in 0..10) backToBackCount++
                }
            }
            DailyAnalyticsPoint(day, dMeet, dFocus, dPers)
        }

        val busiest = dailyPoints.maxByOrNull { it.meetingHours + it.focusHours + it.personalHours }
        val busiestLabel = if (busiest != null && (busiest.meetingHours + busiest.focusHours + busiest.personalHours) > 0f) {
            busiest.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        } else "None yet"

        val totalScheduled = (totalMeetings + totalFocus + totalPersonal).coerceAtLeast(0.1f)
        val meetingRatio = (totalMeetings / totalScheduled)
        val fragmentation = ((meetingRatio * 55f) + (backToBackCount * 12f) - (if (totalFocus >= 4f) 15f else 0f))
            .roundToInt().coerceIn(5, 98)

        val insights = buildList {
            if (totalFocus < 3f) {
                add("Protect at least 2 morning Deep Work sprints to lower your fragmentation score.")
            } else {
                add("Great focus discipline: ${"%.1f".format(totalFocus)}h of protected deep work scheduled.")
            }
            if (backToBackCount > 0) {
                add("$backToBackCount back-to-back transition(s) detected—enable 10m auto-buffers to reduce fatigue.")
            } else {
                add("Zero back-to-back crunches this week—your transitions look healthy.")
            }
            if (meetingsCount > 0) {
                val pct = (bufferedMeetings * 100) / meetingsCount
                add("$pct% of your meetings carry buffer protection.")
            }
        }

        return WeeklyAnalyticsReport(
            weekStart = weekStart,
            totalMeetingHours = totalMeetings,
            totalFocusHours = totalFocus,
            totalPersonalHours = totalPersonal,
            totalBufferedMeetings = bufferedMeetings,
            totalMeetingsCount = meetingsCount,
            fragmentationScore = fragmentation,
            busiestDayLabel = busiestLabel,
            peakHoursUsed = peakHours,
            steadyHoursUsed = steadyHours,
            lowHoursUsed = lowHours,
            dailyPoints = dailyPoints,
            insights = insights
        )
    }
}
