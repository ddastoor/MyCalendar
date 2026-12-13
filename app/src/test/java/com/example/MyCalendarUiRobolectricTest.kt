package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiCalendarAssistant
import com.example.data.ai.AiConflictResolution
import com.example.data.ai.DriveFileInput
import com.example.data.ai.EmailSnippetInput
import com.example.data.local.DEVICE_CALENDAR_PREFIX
import com.example.data.local.DEVICE_EVENT_REMOTE_PREFIX
import com.example.data.local.DeviceCalendarAccount
import com.example.data.local.DeviceCalendarSnapshot
import com.example.data.local.DeviceCalendarSyncGateway
import com.example.data.local.MyCalendarDatabase
import com.example.data.local.UserPreferencesStore
import com.example.data.model.CalendarEvent
import com.example.data.model.CalendarSource
import com.example.data.model.CalendarTask
import com.example.data.model.DriveAttachment
import com.example.data.model.FreeTimeSlot
import com.example.data.model.OptimalMeetingSuggestion
import com.example.data.model.ParsedEventDraft
import com.example.data.model.ScannedItemCategory
import com.example.data.model.ScannedWorkspaceItem
import com.example.data.model.UserSettings
import com.example.data.remote.GoogleApiFactory
import com.example.data.repository.MyCalendarRepository
import com.example.domain.AppIntegrationLauncher
import com.example.ui.MyCalendarApp
import com.example.ui.MyCalendarViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class MyCalendarUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: MyCalendarDatabase
    private lateinit var spyLauncher: SpyIntegrationLauncher
    private lateinit var viewModel: MyCalendarViewModel

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = MyCalendarDatabase.createInMemory(context)
        spyLauncher = SpyIntegrationLauncher()
        val fakeAi = FakeAiAssistant()
        val fakeDeviceCalendar = FakeDeviceCalendarSyncGateway()
        val repo = MyCalendarRepository(
            calendarDao = db.calendarDao(),
            taskDao = db.taskDao(),
            templateDao = db.templateDao(),
            preferencesStore = InMemoryPrefsStore(),
            calendarApi = GoogleApiFactory.calendarApi,
            tasksApi = GoogleApiFactory.tasksApi,
            gmailApi = GoogleApiFactory.gmailApi,
            driveApi = GoogleApiFactory.driveApi,
            aiAssistant = fakeAi,
            deviceCalendarSync = fakeDeviceCalendar
        )
        viewModel = MyCalendarViewModel(repo, fakeAi, spyLauncher)
        composeTestRule.setContent {
            MyCalendarApp(
                viewModel = viewModel,
                onRequestGoogleAuthorization = {},
                onConnectOrSyncCalendar = {
                    viewModel.onDeviceCalendarPermissionChanged(
                        granted = true,
                        triggerSync = false,
                        promptAccountPicker = true
                    )
                }
            )
        }
        composeTestRule.waitForIdle()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `cuj1 switch across all 5 calendar views and toggle mini month`() {
        composeTestRule.onNodeWithTag("app_title_version", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("MyCalendar v${BuildConfig.VERSION_NAME}", useUnmergedTree = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("view_chip_SCHEDULE").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("view_chip_DAY").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("time_grid_view_1").assertIsDisplayed()

        composeTestRule.onNodeWithTag("view_chip_THREE_DAY").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("time_grid_view_3").assertIsDisplayed()

        composeTestRule.onNodeWithTag("view_chip_WEEK").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("time_grid_view_7").assertIsDisplayed()

        composeTestRule.onNodeWithTag("view_chip_MONTH").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("month_grid_view").assertIsDisplayed()

        composeTestRule.onNodeWithTag("month_dropdown_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mini_month_calendar").assertIsDisplayed()
    }

    @Test
    fun `cuj2 create event via quick add nlp and verify agenda display and detail integrations`() {
        composeTestRule.onNodeWithTag("view_chip_SCHEDULE").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("calendar_main_fab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fab_quick_add").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("quick_add_input")
            .performTextInput("Product Launch Sync today 3pm 60m @Mission Cafe")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_add_live_preview").assertIsDisplayed()

        composeTestRule.onNodeWithTag("quick_add_instant_save").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("editor_save_button").performClick()
        composeTestRule.waitUntil(3_000) {
            composeTestRule.onAllNodesWithTag("editor_save_button").fetchSemanticsNodes().isEmpty() &&
                composeTestRule.onAllNodesWithText("Product Launch Sync").fetchSemanticsNodes().isNotEmpty()
        }

        // Event should appear in Schedule view (exact title distinguishes card from "Saved ..." Snackbar)
        composeTestRule.onNodeWithText("Product Launch Sync").assertIsDisplayed()

        // Open event detail & test Meeting Prep Hub + Integrations
        composeTestRule.onNodeWithText("Product Launch Sync").performClick()
        composeTestRule.waitUntil(3_000) {
            composeTestRule.onAllNodesWithTag("event_detail_content").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("event_detail_content").assertIsDisplayed()

        composeTestRule.onNodeWithTag("action_join_meet").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("action_maps_directions").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("action_set_alarm").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("action_running_late").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("running_late_sms_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertTrue(spyLauncher.meetLaunched)
        assertTrue(spyLauncher.mapsLaunched)
        assertTrue(spyLauncher.alarmLaunched)
        assertTrue(spyLauncher.smsLaunched)

        // Add checklist item
        composeTestRule.onNodeWithTag("checklist_input").performScrollTo().performTextInput("Review launch deck")
        composeTestRule.onNodeWithTag("checklist_add_button").performClick()
        composeTestRule.waitUntil(3_000) {
            composeTestRule.onAllNodesWithText("Review launch deck").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Review launch deck").assertIsDisplayed()
    }

    @Test
    fun `cuj3 tasks creation time blocking and insights dashboard`() {
        composeTestRule.onNodeWithTag("nav_tab_TASKS").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tasks_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("open_google_tasks_app_button").performClick()
        assertTrue(spyLauncher.googleTasksLaunched)

        composeTestRule.onNodeWithTag("task_title_input").performTextInput("Finalize Q4 OKRs")
        composeTestRule.onNodeWithTag("task_add_button").performClick()
        composeTestRule.waitUntil(3_000) {
            composeTestRule.onAllNodesWithText("Finalize Q4 OKRs").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Finalize Q4 OKRs").assertIsDisplayed()

        // Navigate to AI & Slots Hub and test AI Daily Briefing + Optimal Meeting Scheduler
        composeTestRule.onNodeWithTag("nav_tab_SMART_HUB").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("smart_hub_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("generate_briefing_button").performClick()
        composeTestRule.waitUntil(3_000) {
            composeTestRule.onAllNodesWithText("Morning focus looks strong", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Morning focus looks strong", substring = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("smart_hub_screen")
            .performScrollToNode(hasTestTag("ai_meeting_scheduler_card"))
        composeTestRule.onNodeWithTag("scheduler_title_input").performTextInput("Design Architecture Sync")
        composeTestRule.onNodeWithTag("scheduler_participants_input").performTextInput("alex@example.com")
        composeTestRule.onNodeWithTag("find_optimal_times_button").performClick()
        composeTestRule.waitUntil(3_000) {
            composeTestRule.onAllNodesWithText("Optimal slot", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onAllNodesWithText("Optimal slot", substring = true).onFirst().assertExists()

        // Navigate to Insights screen
        composeTestRule.onNodeWithTag("nav_tab_INSIGHTS").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("insights_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("metric_meeting_load").assertIsDisplayed()
        composeTestRule.onNodeWithTag("metric_focus_hours").assertIsDisplayed()
        composeTestRule.onNodeWithTag("insights_screen")
            .performScrollToNode(hasTestTag("weekly_stacked_chart"))
        composeTestRule.onNodeWithTag("weekly_stacked_chart").assertIsDisplayed()
    }

    @Test
    fun `cuj4 connect opens multi account picker and syncs only selected accounts`() {
        composeTestRule.onNodeWithTag("view_chip_SCHEDULE").performClick()
        composeTestRule.waitForIdle()

        // Tapping Connect opens the Google Account Picker showing both accounts on the phone
        composeTestRule.onNodeWithTag("top_google_sync_button").performClick()
        composeTestRule.waitUntil(3_000) {
            composeTestRule.onAllNodesWithTag("account_picker_dialog").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("account_picker_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("account_row_dinshaw77@gmail.com").assertIsDisplayed()
        composeTestRule.onNodeWithTag("account_row_work@company.com").assertIsDisplayed()

        // Uncheck personal account so ONLY work@company.com is synced
        composeTestRule.onNodeWithTag("account_row_dinshaw77@gmail.com").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("account_picker_confirm_button").performClick()

        composeTestRule.waitUntil(3_000) {
            composeTestRule.onAllNodesWithText("Work Quarterly Review").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Work Quarterly Review").assertIsDisplayed()
        assertTrue(
            composeTestRule.onAllNodesWithText("Personal Dentist Visit").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `cuj5 oauth signing mismatch displays actionable diagnostic dialog`() {
        viewModel.showOAuthSigningDiagnostic(
            statusCode = 8,
            actualSha1 = "11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44",
            expectedSha1 = "E2:A7:EB:C7:6C:16:7B:32:1D:A1:F4:76:23:DE:91:30:3F:C2:A7:89"
        )
        composeTestRule.waitUntil(3_000) {
            composeTestRule.onAllNodesWithTag("oauth_signing_diagnostic_dialog").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("oauth_signing_diagnostic_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("DEBUG_KEYSTORE_BASE64", substring = true).assertIsDisplayed()
    }
}

private class FakeDeviceCalendarSyncGateway : DeviceCalendarSyncGateway {
    override fun hasReadPermission(): Boolean = true
    override fun hasWritePermission(): Boolean = true

    override fun discoverAccounts(): List<DeviceCalendarAccount> = listOf(
        DeviceCalendarAccount("dinshaw77@gmail.com", "com.google", calendarCount = 2, isGoogle = true),
        DeviceCalendarAccount("work@company.com", "com.google", calendarCount = 1, isGoogle = true)
    )

    override fun readCalendarsAndEvents(
        allowedAccounts: Set<String>?,
        primaryAccount: String?,
        daysBack: Long,
        daysAhead: Long
    ): DeviceCalendarSnapshot {
        val zone = ZoneId.systemDefault()
        val cal1 = CalendarSource(
            id = "${DEVICE_CALENDAR_PREFIX}1",
            name = "Personal Google Calendar",
            accountEmail = "dinshaw77@gmail.com",
            colorId = "7",
            isVisible = true,
            isPrimary = primaryAccount == null || primaryAccount.equals("dinshaw77@gmail.com", true)
        )
        val cal2 = CalendarSource(
            id = "${DEVICE_CALENDAR_PREFIX}2",
            name = "Work Google Calendar",
            accountEmail = "work@company.com",
            colorId = "9",
            isVisible = true,
            isPrimary = primaryAccount?.equals("work@company.com", true) == true
        )
        val allCals = listOf(cal1, cal2).filter { cal ->
            allowedAccounts == null || allowedAccounts.isEmpty() ||
                allowedAccounts.any { it.equals(cal.accountEmail, ignoreCase = true) }
        }
        val calIds = allCals.map { it.id }.toSet()

        val start1 = LocalDateTime.of(LocalDate.now(), LocalTime.of(10, 0))
            .atZone(zone).toInstant().toEpochMilli()
        val start2 = LocalDateTime.of(LocalDate.now(), LocalTime.of(14, 0))
            .atZone(zone).toInstant().toEpochMilli()

        val allEvents = listOf(
            CalendarEvent(
                id = "device_ev_101",
                remoteId = "${DEVICE_EVENT_REMOTE_PREFIX}101",
                calendarId = cal1.id,
                title = "Personal Dentist Visit",
                description = "From dinshaw77@gmail.com",
                startEpochMillis = start1,
                endEpochMillis = start1 + 45 * 60_000L
            ),
            CalendarEvent(
                id = "device_ev_202",
                remoteId = "${DEVICE_EVENT_REMOTE_PREFIX}202",
                calendarId = cal2.id,
                title = "Work Quarterly Review",
                description = "From work@company.com",
                startEpochMillis = start2,
                endEpochMillis = start2 + 60 * 60_000L
            )
        ).filter { it.calendarId in calIds }

        return DeviceCalendarSnapshot(
            calendars = allCals,
            events = allEvents,
            primaryAccountEmail = primaryAccount ?: allCals.firstOrNull()?.accountEmail
        )
    }

    override fun upsertEvent(event: CalendarEvent, defaultCalendarId: String?): String =
        "${DEVICE_EVENT_REMOTE_PREFIX}999"

    override fun deleteEvent(remoteId: String): Boolean = true
}

private class InMemoryPrefsStore : UserPreferencesStore {
    private val flow = MutableStateFlow(UserSettings())
    override val settingsFlow: Flow<UserSettings> = flow
    override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        flow.update(transform)
    }
}

private class SpyIntegrationLauncher : AppIntegrationLauncher {
    var meetLaunched = false
    var mapsLaunched = false
    var smsLaunched = false
    var emailLaunched = false
    var alarmLaunched = false
    var dndToggled = false
    var googleTasksLaunched = false

    override fun launchMeet(url: String): Boolean { meetLaunched = true; return true }
    override fun launchMapsDirections(location: String): Boolean { mapsLaunched = true; return true }
    override fun launchRunningLateSms(phoneNumber: String?, eventTitle: String, etaMinutes: Int): Boolean { smsLaunched = true; return true }
    override fun launchRunningLateEmail(emails: List<String>, eventTitle: String, etaMinutes: Int): Boolean { emailLaunched = true; return true }
    override fun launchDialer(phoneNumber: String): Boolean = true
    override fun launchDocumentUrl(url: String): Boolean = true
    override fun launchCreateKeepNote(title: String, body: String): Boolean = true
    override fun launchGoogleTasksApp(): Boolean { googleTasksLaunched = true; return true }
    override fun launchSetPreEventAlarm(event: CalendarEvent, minutesBefore: Int): Boolean { alarmLaunched = true; return true }
    override fun toggleFocusDnd(enable: Boolean): String { dndToggled = true; return "Focus DND enabled" }
}

private class FakeAiAssistant : AiCalendarAssistant {
    override fun streamDailyBriefing(
        date: LocalDate,
        events: List<CalendarEvent>,
        tasks: List<CalendarTask>
    ): Flow<String> = flowOf("• Morning focus looks strong with open deep-work windows.")

    override suspend fun parseNaturalLanguageEvent(input: String, referenceDate: LocalDate): ParsedEventDraft {
        val start = LocalDateTime.of(referenceDate, LocalTime.of(15, 0))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return ParsedEventDraft(
            title = input.take(30),
            startEpochMillis = start,
            endEpochMillis = start + 60 * 60_000L
        )
    }

    override suspend fun resolveConflicts(
        events: List<CalendarEvent>,
        freeSlots: List<FreeTimeSlot>
    ): List<AiConflictResolution> = emptyList()

    override suspend fun scanWorkspaceEmailsAndDrive(
        emails: List<EmailSnippetInput>,
        driveFiles: List<DriveFileInput>,
        referenceDate: LocalDate
    ): List<ScannedWorkspaceItem> {
        val start = LocalDateTime.of(referenceDate.plusDays(1), LocalTime.of(10, 0))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return listOf(
            ScannedWorkspaceItem(
                id = "scan_1",
                category = ScannedItemCategory.FLIGHT,
                title = "Flight UA 412 SFO -> JFK",
                description = "Confirmation #ABC123",
                location = "SFO Terminal 3",
                startEpochMillis = start,
                endEpochMillis = start + 300 * 60_000L,
                isAllDay = false,
                sourceEmailSubject = "United Flight Confirmation",
                attachments = listOf(DriveAttachment("d1", "Itinerary.pdf", "https://drive.google.com/file/d/d1"))
            )
        )
    }

    override suspend fun rankOptimalMeetingSlots(
        meetingTitle: String,
        durationMinutes: Int,
        location: String,
        participants: List<String>,
        candidateSlots: List<OptimalMeetingSuggestion>,
        focusWindowLabel: String
    ): List<OptimalMeetingSuggestion> = candidateSlots.take(3).map {
        it.copy(rationale = "Optimal slot protecting focus hours and travel time")
    }
}
