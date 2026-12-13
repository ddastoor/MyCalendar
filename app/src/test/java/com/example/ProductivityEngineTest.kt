package com.example

import com.example.data.model.CalendarEvent
import com.example.data.model.EnergyLevel
import com.example.data.model.EventType
import com.example.data.model.UserSettings
import com.example.domain.ProductivityEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

class ProductivityEngineTest {

    private val zone = ZoneId.of("UTC")

    private fun epoch(date: LocalDate, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `parseQuickAddLocal parses natural language date time duration location and focus`() {
        val ref = LocalDate.of(2026, 12, 14) // Monday
        val draft = ProductivityEngine.parseQuickAddLocal(
            rawInput = "Deep work architecture review tomorrow 2:30pm 90m @Design Studio",
            referenceDate = ref,
            zoneId = zone
        )

        assertEquals(LocalDate.of(2026, 12, 15), draft.startEpochMillis.let {
            java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate()
        })
        assertEquals(14, java.time.Instant.ofEpochMilli(draft.startEpochMillis).atZone(zone).hour)
        assertEquals(30, java.time.Instant.ofEpochMilli(draft.startEpochMillis).atZone(zone).minute)
        assertEquals(90, ((draft.endEpochMillis - draft.startEpochMillis) / 60_000L).toInt())
        assertEquals("Design Studio", draft.location)
        assertEquals(EventType.FOCUS_TIME, draft.eventType)
        assertEquals(EnergyLevel.PEAK, draft.energyLevel)
        assertEquals(15, draft.preBufferMinutes)
    }

    @Test
    fun `expandEventsForRange expands weekday recurrence excluding weekends`() {
        val monday = LocalDate.of(2026, 12, 14)
        val standup = CalendarEvent(
            id = "ev_standup",
            calendarId = "primary",
            title = "Daily Standup",
            startEpochMillis = epoch(monday, 9, 30),
            endEpochMillis = epoch(monday, 10, 0),
            recurrenceRule = "RRULE:FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
        )

        val expanded = ProductivityEngine.expandEventsForRange(
            events = listOf(standup),
            rangeStart = monday,
            rangeEnd = monday.plusDays(6),
            zoneId = zone
        )

        assertEquals(5, expanded.size)
        assertTrue(expanded.none { it.startDate(zone).dayOfWeek == DayOfWeek.SATURDAY })
        assertTrue(expanded.none { it.startDate(zone).dayOfWeek == DayOfWeek.SUNDAY })
    }

    @Test
    fun `detectConflicts flags both hard overlaps and auto-buffer violations`() {
        val day = LocalDate.of(2026, 12, 14)
        val e1 = CalendarEvent(
            id = "1",
            calendarId = "primary",
            title = "Product Sync",
            startEpochMillis = epoch(day, 10, 0),
            endEpochMillis = epoch(day, 11, 0),
            postBufferMinutes = 15
        )
        val e2 = CalendarEvent(
            id = "2",
            calendarId = "primary",
            title = "Client Call",
            startEpochMillis = epoch(day, 11, 5),
            endEpochMillis = epoch(day, 12, 0),
            preBufferMinutes = 10
        )

        val warnings = ProductivityEngine.detectConflicts(listOf(e1, e2), emptyList())
        assertEquals(1, warnings.size)
        assertTrue(warnings.first().isBufferViolationOnly)
        assertEquals("Client Call", warnings.first().secondaryTitle)
    }

    @Test
    fun `computeOptimalMeetingCandidates respects participant busy slots travel time and focus hours`() {
        val monday = LocalDate.of(2026, 12, 14)
        val settings = UserSettings(
            workingStartHour = 9,
            workingEndHour = 17,
            focusStartHour = 9,
            focusEndHour = 12,
            defaultBufferMinutes = 10
        )
        val localEvent = CalendarEvent(
            id = "local_1",
            calendarId = "primary",
            title = "Office Standup",
            location = "Downtown HQ",
            startEpochMillis = epoch(monday, 13, 0),
            endEpochMillis = epoch(monday, 14, 0)
        )
        // Participant busy 14:00 - 15:00 on Monday
        val remoteBusy = listOf(epoch(monday, 14, 0) to epoch(monday, 15, 0))

        val candidates = ProductivityEngine.computeOptimalMeetingCandidates(
            localEvents = listOf(localEvent),
            participantBusyPeriods = remoteBusy,
            durationMinutes = 45,
            meetingLocation = "Westside Cafe",
            startDate = monday,
            settings = settings,
            zoneId = zone
        )

        assertTrue(candidates.isNotEmpty())
        assertTrue(candidates.all { it.allParticipantsFree })
        assertTrue(candidates.all { it.travelBufferMinutes >= 20 })
        // Top candidate should respect focus hours (outside 9-12)
        assertTrue(candidates.first().respectsFocusHours)
        // No candidate should overlap remote busy period 14:00-15:00 on Monday
        assertFalse(candidates.any { it.startEpochMillis < epoch(monday, 15, 0) && it.endEpochMillis > epoch(monday, 14, 0) })
    }

    @Test
    fun `computeWeeklyAnalytics calculates meeting hours focus hours and energy totals`() {
        val monday = LocalDate.of(2026, 12, 14).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val focus = CalendarEvent(
            id = "f1",
            calendarId = "focus_blocks",
            title = "Deep Work",
            startEpochMillis = epoch(monday, 9, 0),
            endEpochMillis = epoch(monday, 11, 0),
            eventType = EventType.FOCUS_TIME,
            energyLevel = EnergyLevel.PEAK
        )
        val meeting = CalendarEvent(
            id = "m1",
            calendarId = "primary",
            title = "Roadmap Review",
            startEpochMillis = epoch(monday, 14, 0),
            endEpochMillis = epoch(monday, 15, 30),
            eventType = EventType.DEFAULT,
            energyLevel = EnergyLevel.STEADY,
            preBufferMinutes = 10
        )

        val report = ProductivityEngine.computeWeeklyAnalytics(listOf(focus, meeting), monday, zone)
        assertEquals(2.0f, report.totalFocusHours, 0.01f)
        assertEquals(1.5f, report.totalMeetingHours, 0.01f)
        assertEquals(2.0f, report.peakHoursUsed, 0.01f)
        assertEquals(1.5f, report.steadyHoursUsed, 0.01f)
        assertEquals(1, report.totalBufferedMeetings)
        assertEquals(7, report.dailyPoints.size)
    }
}
