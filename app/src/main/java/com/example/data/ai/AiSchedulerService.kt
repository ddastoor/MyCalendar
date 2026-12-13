package com.example.data.ai

import android.util.Log
import com.example.data.model.Attendee
import com.example.data.model.CalendarEvent
import com.example.data.model.CalendarTask
import com.example.data.model.DriveAttachment
import com.example.data.model.EnergyLevel
import com.example.data.model.EventType
import com.example.data.model.FreeTimeSlot
import com.example.data.model.OptimalMeetingSuggestion
import com.example.data.model.ParsedEventDraft
import com.example.data.model.ScannedItemCategory
import com.example.data.model.ScannedWorkspaceItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private const val TAG = "AiSchedulerService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class EmailSnippetInput(
    val id: String,
    val subject: String,
    val from: String,
    val date: String,
    val snippet: String
)

data class DriveFileInput(
    val id: String,
    val name: String,
    val mimeType: String,
    val webViewLink: String
)

data class AiConflictResolution(
    val conflictSummary: String,
    val recommendedAction: String,
    val eventTitleToMove: String,
    val suggestedDateIso: String,
    val suggestedStartTime24: String
)

interface AiCalendarAssistant {
    fun streamDailyBriefing(
        date: LocalDate,
        events: List<CalendarEvent>,
        tasks: List<CalendarTask>
    ): Flow<String>

    suspend fun parseNaturalLanguageEvent(
        input: String,
        referenceDate: LocalDate
    ): ParsedEventDraft

    suspend fun resolveConflicts(
        events: List<CalendarEvent>,
        freeSlots: List<FreeTimeSlot>
    ): List<AiConflictResolution>

    suspend fun scanWorkspaceEmailsAndDrive(
        emails: List<EmailSnippetInput>,
        driveFiles: List<DriveFileInput>,
        referenceDate: LocalDate
    ): List<ScannedWorkspaceItem>

    suspend fun rankOptimalMeetingSlots(
        meetingTitle: String,
        durationMinutes: Int,
        location: String,
        participants: List<String>,
        candidateSlots: List<OptimalMeetingSuggestion>,
        focusWindowLabel: String
    ): List<OptimalMeetingSuggestion>
}

class FirebaseAiSchedulerService : AiCalendarAssistant {

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // ---- 1. Daily Briefing (Streaming text) ----
    private fun createTextModel(name: String, level: ThinkingLevel) = Firebase.ai.generativeModel(
        modelName = name,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig { thinkingLevel = level }
            maxOutputTokens = 2048
        }
    )

    private val primaryTextModel by lazy { createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackTextModel by lazy { createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    override fun streamDailyBriefing(
        date: LocalDate,
        events: List<CalendarEvent>,
        tasks: List<CalendarTask>
    ): Flow<String> = flow {
        val zone = ZoneId.systemDefault()
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        val eventsDesc = if (events.isEmpty()) {
            "No scheduled events yet."
        } else {
            events.joinToString("\n") { ev ->
                val start = Instant.ofEpochMilli(ev.startEpochMillis).atZone(zone).format(timeFmt)
                val end = Instant.ofEpochMilli(ev.endEpochMillis).atZone(zone).format(timeFmt)
                "- $start-$end: ${ev.title} [type=${ev.eventType.label}, energy=${ev.energyLevel.shortLabel}, buffer=${ev.preBufferMinutes}m/${ev.postBufferMinutes}m, loc=${ev.location.ifBlank { "none" }}]"
            }
        }
        val tasksDesc = if (tasks.isEmpty()) {
            "No open tasks."
        } else {
            tasks.filter { !it.isCompleted }.take(8).joinToString("\n") { t ->
                "- ${t.title} (${t.priority.label}, ~${t.estimatedMinutes}m)"
            }
        }

        val prompt = """
            You are MyCalendar's concise executive time coach.
            Today is $date.
            Schedule:
            $eventsDesc

            Open Tasks:
            $tasksDesc

            Write a crisp, encouraging Daily Briefing in 4 short bullet points covering:
            1) Day pacing & busiest stretch
            2) Focus protection or buffer tip
            3) Top meeting prep priority
            4) Best task to time-block today
            Keep total response under 120 words. Plain clean text with bullets.
        """.trimIndent()

        val accumulated = StringBuilder()
        var succeededPrimary = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                primaryTextModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
            succeededPrimary = true
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Briefing primary timed out, switching to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Briefing primary transient failure, switching to fallback", e)
        }

        if (!succeededPrimary) {
            accumulated.clear()
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackTextModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
        }
    }

    // ---- 2. Natural Language / Email to Event Parser (Structured JSON) ----
    private val parsedEventSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Concise event title"),
            "description" to Schema.string("Helpful summary or notes"),
            "location" to Schema.string("Physical address, room, or empty string"),
            "dateIso" to Schema.string("Event date in YYYY-MM-DD format"),
            "startTime24" to Schema.string("Start time in HH:mm 24-hour format"),
            "durationMinutes" to Schema.integer("Duration in minutes"),
            "isAllDay" to Schema.boolean("True if all-day event"),
            "eventType" to Schema.enumeration(listOf("DEFAULT", "FOCUS_TIME", "OUT_OF_OFFICE", "WORKING_LOCATION")),
            "energyLevel" to Schema.enumeration(listOf("PEAK", "STEADY", "LOW")),
            "preBufferMinutes" to Schema.integer("Recommended pre-event buffer minutes (0 to 30)"),
            "postBufferMinutes" to Schema.integer("Recommended post-event buffer minutes (0 to 30)"),
            "attendeeEmails" to Schema.array(Schema.string(), "Email addresses mentioned"),
            "recurrenceRule" to Schema.string("Optional RFC5545 RRULE like RRULE:FREQ=WEEKLY or empty string"),
            "checklistItems" to Schema.array(Schema.string(), "Up to 3 smart preparation checklist items")
        ),
        optionalProperties = listOf("description", "location", "attendeeEmails", "recurrenceRule", "checklistItems")
    )

    private fun createJsonModel(name: String, level: ThinkingLevel, schema: Schema, maxTokens: Int = 4096) =
        Firebase.ai.generativeModel(
            modelName = name,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryParseModel by lazy { createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, parsedEventSchema) }
    private val fallbackParseModel by lazy { createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, parsedEventSchema) }

    override suspend fun parseNaturalLanguageEvent(
        input: String,
        referenceDate: LocalDate
    ): ParsedEventDraft {
        val prompt = """
            Parse the following natural language text or pasted email into a structured calendar event.
            Reference today's date: $referenceDate (${referenceDate.dayOfWeek}).
            If no time is specified, default to 10:00 for 45 minutes.
            Infer sensible preBufferMinutes if travel or location is mentioned (e.g., 15).
            Input:
            "$input"
        """.trimIndent()

        val rawJson = runWithFallback(primaryParseModel, fallbackParseModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        val json = JSONObject(rawJson)
        val zone = ZoneId.systemDefault()
        val parsedDate = runCatching { LocalDate.parse(json.optString("dateIso")) }
            .getOrDefault(referenceDate)
        val parsedTime = runCatching { LocalTime.parse(json.optString("startTime24")) }
            .getOrDefault(LocalTime.of(10, 0))
        val duration = json.optInt("durationMinutes", 45).coerceIn(15, 480)
        val startMillis = LocalDateTime.of(parsedDate, parsedTime).atZone(zone).toInstant().toEpochMilli()
        val endMillis = startMillis + duration * 60_000L

        val emailsArr = json.optJSONArray("attendeeEmails")
        val attendees = if (emailsArr != null) {
            (0 until emailsArr.length()).mapNotNull { idx ->
                val email = emailsArr.optString(idx).trim()
                if (email.contains("@")) Attendee(name = email.substringBefore("@"), email = email) else null
            }
        } else emptyList()

        val checklistArr = json.optJSONArray("checklistItems")
        val checklist = if (checklistArr != null) {
            (0 until checklistArr.length()).mapNotNull { idx ->
                checklistArr.optString(idx).trim().takeIf { it.isNotBlank() }
            }
        } else emptyList()

        val eventType = runCatching { EventType.valueOf(json.optString("eventType", "DEFAULT")) }
            .getOrDefault(EventType.DEFAULT)
        val energyLevel = runCatching { EnergyLevel.valueOf(json.optString("energyLevel", "STEADY")) }
            .getOrDefault(EnergyLevel.STEADY)

        return ParsedEventDraft(
            title = json.optString("title").ifBlank { input.take(40) },
            description = json.optString("description", ""),
            location = json.optString("location", ""),
            startEpochMillis = startMillis,
            endEpochMillis = endMillis,
            isAllDay = json.optBoolean("isAllDay", false),
            eventType = eventType,
            energyLevel = energyLevel,
            preBufferMinutes = json.optInt("preBufferMinutes", 0).coerceIn(0, 60),
            postBufferMinutes = json.optInt("postBufferMinutes", 0).coerceIn(0, 60),
            attendees = attendees,
            recurrenceRule = json.optString("recurrenceRule").takeIf { it.startsWith("RRULE:") },
            checklistItems = checklist,
            colorId = when (eventType) {
                EventType.FOCUS_TIME -> "2"
                EventType.OUT_OF_OFFICE -> "8"
                EventType.WORKING_LOCATION -> "5"
                EventType.DEFAULT -> "7"
            }
        )
    }

    // ---- 3. Conflict Resolver (Structured JSON) ----
    private val conflictSchema = Schema.obj(
        properties = mapOf(
            "resolutions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "conflictSummary" to Schema.string("Short description of the overlap or tight transition"),
                        "recommendedAction" to Schema.string("Clear 1-sentence suggestion"),
                        "eventTitleToMove" to Schema.string("Exact title of the event to shift"),
                        "suggestedDateIso" to Schema.string("YYYY-MM-DD"),
                        "suggestedStartTime24" to Schema.string("HH:mm")
                    )
                )
            )
        )
    )

    private val primaryConflictModel by lazy { createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, conflictSchema) }
    private val fallbackConflictModel by lazy { createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, conflictSchema) }

    override suspend fun resolveConflicts(
        events: List<CalendarEvent>,
        freeSlots: List<FreeTimeSlot>
    ): List<AiConflictResolution> {
        val zone = ZoneId.systemDefault()
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val evSummary = events.take(20).joinToString("\n") {
            "- ${it.title}: ${Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).format(fmt)} to ${Instant.ofEpochMilli(it.endEpochMillis).atZone(zone).format(fmt)} (preBuf=${it.preBufferMinutes}m, postBuf=${it.postBufferMinutes}m, type=${it.eventType.name})"
        }
        val slotsSummary = freeSlots.take(10).joinToString("\n") {
            "- ${Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).format(fmt)} (${it.durationMinutes}m, ${it.recommendedEnergy.shortLabel})"
        }
        val prompt = """
            Review these calendar events for overlaps, back-to-back fatigue, or buffer violations, and propose concrete moves using the available free slots.
            Events:
            $evSummary

            Available Free Slots:
            $slotsSummary

            Return up to 3 actionable conflict resolutions.
        """.trimIndent()

        val rawJson = runWithFallback(primaryConflictModel, fallbackConflictModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }

        val arr = JSONObject(rawJson).optJSONArray("resolutions") ?: return emptyList()
        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            AiConflictResolution(
                conflictSummary = obj.optString("conflictSummary"),
                recommendedAction = obj.optString("recommendedAction"),
                eventTitleToMove = obj.optString("eventTitleToMove"),
                suggestedDateIso = obj.optString("suggestedDateIso"),
                suggestedStartTime24 = obj.optString("suggestedStartTime24")
            )
        }
    }

    // ---- 4. Gmail & Google Drive Smart Scanner (Structured JSON) ----
    private val scannerSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "category" to Schema.enumeration(listOf("FLIGHT", "INVOICE", "DEADLINE")),
                        "title" to Schema.string("Clear event title e.g. Flight UA 412 SFO -> JFK or Invoice Due: Acme"),
                        "description" to Schema.string("Key details like confirmation code, amount, or deliverables"),
                        "location" to Schema.string("Airport/address or empty string"),
                        "dateIso" to Schema.string("YYYY-MM-DD"),
                        "startTime24" to Schema.string("HH:mm"),
                        "durationMinutes" to Schema.integer("Duration in minutes"),
                        "isAllDay" to Schema.boolean("True for invoice due dates or all-day deadlines"),
                        "sourceEmailSubject" to Schema.string("Subject of matching email"),
                        "matchedDriveFileIds" to Schema.array(Schema.string(), "IDs of relevant Drive files to attach")
                    ),
                    optionalProperties = listOf("location", "matchedDriveFileIds")
                )
            )
        )
    )

    private val primaryScannerModel by lazy { createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, scannerSchema, maxTokens = 6144) }
    private val fallbackScannerModel by lazy { createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, scannerSchema, maxTokens = 6144) }

    override suspend fun scanWorkspaceEmailsAndDrive(
        emails: List<EmailSnippetInput>,
        driveFiles: List<DriveFileInput>,
        referenceDate: LocalDate
    ): List<ScannedWorkspaceItem> {
        if (emails.isEmpty() && driveFiles.isEmpty()) return emptyList()
        val emailText = emails.joinToString("\n") { e ->
            "[Email id=${e.id}] Subject: ${e.subject} | From: ${e.from} | Date: ${e.date} | Snippet: ${e.snippet}"
        }
        val driveText = driveFiles.joinToString("\n") { f ->
            "[Drive id=${f.id}] Name: ${f.name} | Type: ${f.mimeType}"
        }

        val prompt = """
            Scan these Gmail messages and Google Drive files to detect actionable calendar items in 3 categories:
            1) FLIGHT (flight confirmations, itineraries, boarding times)
            2) INVOICE (bills, payment due dates, invoices)
            3) DEADLINE (project milestones, proposal submissions, deliverables)

            Match any relevant Google Drive file IDs to attach directly to the calendar invite.
            Reference date: $referenceDate.

            Gmail Messages:
            $emailText

            Google Drive Files:
            $driveText
        """.trimIndent()

        val rawJson = runWithFallback(primaryScannerModel, fallbackScannerModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }

        val driveMap = driveFiles.associateBy { it.id }
        val zone = ZoneId.systemDefault()
        val arr = JSONObject(rawJson).optJSONArray("items") ?: return emptyList()

        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            val date = runCatching { LocalDate.parse(obj.optString("dateIso")) }.getOrDefault(referenceDate.plusDays(1))
            val time = runCatching { LocalTime.parse(obj.optString("startTime24")) }.getOrDefault(LocalTime.of(9, 0))
            val duration = obj.optInt("durationMinutes", 60).coerceIn(15, 720)
            val startMillis = LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
            val endMillis = startMillis + duration * 60_000L
            val fileIdsArr = obj.optJSONArray("matchedDriveFileIds")
            val attachments = if (fileIdsArr != null) {
                (0 until fileIdsArr.length()).mapNotNull { fIdx ->
                    val fId = fileIdsArr.optString(fIdx)
                    driveMap[fId]?.let { df ->
                        DriveAttachment(
                            fileId = df.id,
                            title = df.name,
                            fileUrl = df.webViewLink,
                            mimeType = df.mimeType
                        )
                    }
                }
            } else emptyList()

            ScannedWorkspaceItem(
                id = UUID.randomUUID().toString(),
                category = runCatching { ScannedItemCategory.valueOf(obj.optString("category", "DEADLINE")) }
                    .getOrDefault(ScannedItemCategory.DEADLINE),
                title = obj.optString("title", "Detected Event"),
                description = obj.optString("description", ""),
                location = obj.optString("location", ""),
                startEpochMillis = startMillis,
                endEpochMillis = endMillis,
                isAllDay = obj.optBoolean("isAllDay", false),
                sourceEmailSubject = obj.optString("sourceEmailSubject", "Workspace Scan"),
                attachments = attachments
            )
        }
    }

    // ---- 5. AI Meeting Scheduler Ranker (Structured JSON) ----
    private val meetingRankerSchema = Schema.obj(
        properties = mapOf(
            "rankedSlots" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "slotId" to Schema.string("ID of the candidate slot"),
                        "score" to Schema.integer("Optimality score 0-100"),
                        "rationale" to Schema.string("Concise 1-sentence reason referencing availability, travel time, and focus hours")
                    )
                )
            )
        )
    )

    private val primaryRankerModel by lazy { createJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, meetingRankerSchema) }
    private val fallbackRankerModel by lazy { createJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, meetingRankerSchema) }

    override suspend fun rankOptimalMeetingSlots(
        meetingTitle: String,
        durationMinutes: Int,
        location: String,
        participants: List<String>,
        candidateSlots: List<OptimalMeetingSuggestion>,
        focusWindowLabel: String
    ): List<OptimalMeetingSuggestion> {
        if (candidateSlots.isEmpty()) return emptyList()
        val zone = ZoneId.systemDefault()
        val fmt = DateTimeFormatter.ofPattern("EEE MMM d, HH:mm")
        val slotText = candidateSlots.joinToString("\n") { s ->
            val startStr = Instant.ofEpochMilli(s.startEpochMillis).atZone(zone).format(fmt)
            "- slotId=${s.id} | $startStr (${durationMinutes}m) | allFree=${s.allParticipantsFree} | travelBuf=${s.travelBufferMinutes}m | respectsFocus=${s.respectsFocusHours} | baseScore=${s.score}"
        }
        val prompt = """
            Rank these candidate meeting times for "$meetingTitle" ($durationMinutes min, location="${location.ifBlank { "Google Meet" }}").
            Participants: ${participants.joinToString(", ").ifBlank { "Organizer only" }}.
            Preferred Focus Hours to protect: $focusWindowLabel.
            Candidates:
            $slotText

            Return the top 4 slots ordered best-first with crisp rationales that explain participant availability, travel padding, and focus-hour protection.
        """.trimIndent()

        val rawJson = runWithFallback(primaryRankerModel, fallbackRankerModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }

        val byId = candidateSlots.associateBy { it.id }
        val arr = JSONObject(rawJson).optJSONArray("rankedSlots") ?: return candidateSlots
        val ranked = (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.getJSONObject(idx)
            val base = byId[obj.optString("slotId")] ?: return@mapNotNull null
            base.copy(
                score = obj.optInt("score", base.score).coerceIn(1, 100),
                rationale = obj.optString("rationale").ifBlank { base.rationale }
            )
        }
        return ranked.ifEmpty { candidateSlots }
    }
}
