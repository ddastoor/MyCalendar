package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Attendee
import com.example.data.model.CalendarEvent
import com.example.data.model.CalendarSource
import com.example.data.model.EnergyLevel
import com.example.data.model.EventTemplate
import com.example.data.model.EventType
import com.example.data.model.ParsedEventDraft
import com.example.data.model.RecurrenceOption
import com.example.domain.ProductivityEngine
import com.example.ui.AiTaskState
import com.example.ui.theme.EventColorPalette
import com.example.ui.theme.MonoTimeStyle
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private val PREVIEW_DT_FMT = DateTimeFormatter.ofPattern("EEE, MMM d • h:mm a")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddAndTemplatesSheet(
    referenceDate: LocalDate,
    templates: List<EventTemplate>,
    aiParseState: AiTaskState<ParsedEventDraft>,
    onDismiss: () -> Unit,
    onInstantCreate: (ParsedEventDraft) -> Unit,
    onParseWithAi: (String) -> Unit,
    onApplyTemplate: (EventTemplate) -> Unit,
    onOpenFullEditor: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inputText by remember { mutableStateOf("") }
    val liveDraft = remember(inputText, referenceDate) {
        if (inputText.isNotBlank()) ProductivityEngine.parseQuickAddLocal(inputText, referenceDate) else null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("quick_add_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
        ) {
            Text("Quick-Add & Smart Parse", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Type naturally or paste an email/message — instant offline preview or Gemini AI extraction.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("e.g. Coffee with Maya tomorrow 3pm 45m @Blue Bottle") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_add_input")
            )

            if (liveDraft != null) {
                Spacer(modifier = Modifier.height(10.dp))
                val zone = ZoneId.systemDefault()
                val startDt = Instant.ofEpochMilli(liveDraft.startEpochMillis).atZone(zone).toLocalDateTime()
                val durationMin = ((liveDraft.endEpochMillis - liveDraft.startEpochMillis) / 60_000L).toInt()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().testTag("quick_add_live_preview")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Live Preview: ${liveDraft.title}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${startDt.format(PREVIEW_DT_FMT)} (${durationMin}m) • ${liveDraft.energyLevel.label}",
                            style = MonoTimeStyle
                        )
                        if (liveDraft.location.isNotBlank()) {
                            Text("Location: ${liveDraft.location} (+${liveDraft.preBufferMinutes}m travel buffer)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (aiParseState is AiTaskState.Error) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = aiParseState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { liveDraft?.let(onInstantCreate) },
                    enabled = liveDraft != null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_add_instant_save")
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Quick Add")
                }

                FilledTonalButton(
                    onClick = { onParseWithAi(inputText) },
                    enabled = inputText.isNotBlank() && aiParseState !is AiTaskState.Loading,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_add_ai_parse")
                ) {
                    if (aiParseState is AiTaskState.Loading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AI Parse")
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("One-Tap Templates", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = onOpenFullEditor,
                    modifier = Modifier.testTag("open_full_editor_button")
                ) {
                    Text("Full Editor")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                templates.forEach { tpl ->
                    val swatch = EventColorPalette.byId(tpl.colorId)
                    Surface(
                        modifier = Modifier
                            .width(164.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onApplyTemplate(tpl) }
                            .testTag("template_card_${tpl.id}"),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(swatch.color)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tpl.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${tpl.durationMinutes}m • ${tpl.energyLevel.shortLabel}",
                                style = MonoTimeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Buffers: ${tpl.preBufferMinutes}m / ${tpl.postBufferMinutes}m",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventEditorSheet(
    existingEvent: CalendarEvent?,
    draft: ParsedEventDraft?,
    calendars: List<CalendarSource>,
    defaultBufferMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (CalendarEvent, List<String>?, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zone = ZoneId.systemDefault()

    val initialStart = existingEvent?.startDateTime(zone)
        ?: draft?.let { Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).toLocalDateTime() }
        ?: LocalDateTime.of(LocalDate.now(), LocalTime.of(10, 0))
    val initialDuration = existingEvent?.durationMinutes
        ?: draft?.let { ((it.endEpochMillis - it.startEpochMillis) / 60_000L).toInt().coerceAtLeast(15) }
        ?: 60

    var title by remember { mutableStateOf(existingEvent?.title ?: draft?.title.orEmpty()) }
    var description by remember { mutableStateOf(existingEvent?.description ?: draft?.description.orEmpty()) }
    var location by remember { mutableStateOf(existingEvent?.location ?: draft?.location.orEmpty()) }
    var selectedDate by remember { mutableStateOf(initialStart.toLocalDate()) }
    var startHour by remember { mutableIntStateOf(initialStart.hour) }
    var startMinute by remember { mutableIntStateOf((initialStart.minute / 15) * 15) }
    var durationMinutes by remember { mutableIntStateOf(initialDuration) }
    var isAllDay by remember { mutableStateOf(existingEvent?.isAllDay ?: draft?.isAllDay ?: false) }
    var eventType by remember { mutableStateOf(existingEvent?.eventType ?: draft?.eventType ?: EventType.DEFAULT) }
    var energyLevel by remember { mutableStateOf(existingEvent?.energyLevel ?: draft?.energyLevel ?: EnergyLevel.STEADY) }
    var preBuffer by remember { mutableIntStateOf(existingEvent?.preBufferMinutes ?: draft?.preBufferMinutes ?: defaultBufferMinutes) }
    var postBuffer by remember { mutableIntStateOf(existingEvent?.postBufferMinutes ?: draft?.postBufferMinutes ?: defaultBufferMinutes) }
    var colorId by remember { mutableStateOf(existingEvent?.colorId ?: draft?.colorId ?: "7") }
    var recurrence by remember { mutableStateOf(RecurrenceOption.fromRrule(existingEvent?.recurrenceRule ?: draft?.recurrenceRule)) }
    var calendarId by remember { mutableStateOf(existingEvent?.calendarId ?: calendars.firstOrNull { it.isPrimary }?.id ?: "primary") }
    var attendeesRaw by remember {
        mutableStateOf(
            (existingEvent?.attendees ?: draft?.attendees.orEmpty()).joinToString(", ") { it.email }
        )
    }
    var addGoogleMeet by remember { mutableStateOf(!existingEvent?.meetLink.isNullOrBlank()) }
    var prepDocUrl by remember { mutableStateOf(existingEvent?.prepDocUrl.orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("event_editor_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existingEvent != null) "Edit Event" else "New Event",
                    style = MaterialTheme.typography.headlineSmall
                )
                Button(
                    onClick = {
                        val finalTitle = title.trim().ifBlank { eventType.label }
                        val startMs = LocalDateTime.of(selectedDate, LocalTime.of(startHour, startMinute))
                            .atZone(zone).toInstant().toEpochMilli()
                        val endMs = startMs + durationMinutes * 60_000L
                        val attendees = attendeesRaw.split(",", ";")
                            .map { it.trim() }
                            .filter { it.contains("@") }
                            .map { Attendee(name = it.substringBefore("@"), email = it) }

                        val event = CalendarEvent(
                            id = existingEvent?.id ?: UUID.randomUUID().toString(),
                            remoteId = existingEvent?.remoteId,
                            calendarId = calendarId,
                            title = finalTitle,
                            description = description.trim(),
                            location = location.trim(),
                            startEpochMillis = startMs,
                            endEpochMillis = endMs,
                            isAllDay = isAllDay,
                            recurrenceRule = recurrence.rrule,
                            eventType = eventType,
                            colorId = colorId,
                            meetLink = existingEvent?.meetLink ?: if (addGoogleMeet) "https://meet.google.com/new" else null,
                            attendees = attendees,
                            reminderMinutes = existingEvent?.reminderMinutes ?: 10,
                            energyLevel = energyLevel,
                            preBufferMinutes = preBuffer,
                            postBufferMinutes = postBuffer,
                            prepDocUrl = prepDocUrl.trim().takeIf { it.isNotBlank() },
                            prepKeepUrl = existingEvent?.prepKeepUrl,
                            attachments = existingEvent?.attachments.orEmpty()
                        )
                        onSave(event, draft?.checklistItems?.takeIf { existingEvent == null && it.isNotEmpty() }, addGoogleMeet)
                    },
                    modifier = Modifier.testTag("editor_save_button")
                ) {
                    Text("Save")
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Event title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("editor_title_input")
            )

            // Event Type selector
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EventType.entries.forEach { type ->
                    FilterChip(
                        selected = eventType == type,
                        onClick = { eventType = type },
                        label = { Text(type.label) },
                        modifier = Modifier.testTag("editor_type_${type.name}")
                    )
                }
            }

            // Date & Time controls
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("All-day event", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isAllDay, onCheckedChange = { isAllDay = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Date", style = MaterialTheme.typography.labelLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { selectedDate = selectedDate.minusDays(1) }) {
                                Icon(Icons.Default.Remove, contentDescription = "Previous day")
                            }
                            Text(
                                text = selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
                                style = MonoTimeStyle,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(onClick = { selectedDate = selectedDate.plusDays(1) }) {
                                Icon(Icons.Default.Add, contentDescription = "Next day")
                            }
                        }
                    }

                    if (!isAllDay) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Start time", style = MaterialTheme.typography.labelLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = {
                                    val total = (startHour * 60 + startMinute - 15).coerceAtLeast(0)
                                    startHour = total / 60
                                    startMinute = total % 60
                                }) {
                                    Icon(Icons.Default.Remove, contentDescription = "Earlier 15m")
                                }
                                Text(
                                    text = LocalTime.of(startHour, startMinute).format(DateTimeFormatter.ofPattern("h:mm a")),
                                    style = MonoTimeStyle
                                )
                                IconButton(onClick = {
                                    val total = (startHour * 60 + startMinute + 15).coerceAtMost(23 * 60 + 45)
                                    startHour = total / 60
                                    startMinute = total % 60
                                }) {
                                    Icon(Icons.Default.Add, contentDescription = "Later 15m")
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15, 30, 45, 60, 90, 120).forEach { dur ->
                                FilterChip(
                                    selected = durationMinutes == dur,
                                    onClick = { durationMinutes = dur },
                                    label = { Text("${dur}m") }
                                )
                            }
                        }
                    }
                }
            }

            // Recurrence
            Text("Repeat", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RecurrenceOption.entries.forEach { opt ->
                    FilterChip(
                        selected = recurrence == opt,
                        onClick = { recurrence = opt },
                        label = { Text(opt.label) }
                    )
                }
            }

            // Energy Tag & Auto-Buffer Protection
            Text("Energy Level & Auto-Buffer Protection", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EnergyLevel.entries.forEach { lvl ->
                    FilterChip(
                        selected = energyLevel == lvl,
                        onClick = { energyLevel = lvl },
                        label = { Text(lvl.shortLabel) },
                        modifier = Modifier.testTag("editor_energy_${lvl.name}")
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Buffers:", style = MaterialTheme.typography.bodySmall)
                listOf(0, 5, 10, 15, 30).forEach { buf ->
                    FilterChip(
                        selected = preBuffer == buf && postBuffer == buf,
                        onClick = {
                            preBuffer = buf
                            postBuffer = buf
                        },
                        label = { Text("${buf}m") }
                    )
                }
            }

            // Location, Guests, Meet, Notes
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Location (enables Maps ETA)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("editor_location_input")
            )

            OutlinedTextField(
                value = attendeesRaw,
                onValueChange = { attendeesRaw = it },
                label = { Text("Guest emails (comma-separated)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Attach Google Meet video call", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = addGoogleMeet, onCheckedChange = { addGoogleMeet = it })
            }

            OutlinedTextField(
                value = prepDocUrl,
                onValueChange = { prepDocUrl = it },
                label = { Text("Google Doc / Agenda URL (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description / Notes") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            // Calendar Picker
            if (calendars.isNotEmpty()) {
                Text("Calendar", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    calendars.forEach { cal ->
                        FilterChip(
                            selected = calendarId == cal.id,
                            onClick = { calendarId = cal.id },
                            label = { Text(cal.name) }
                        )
                    }
                }
            }

            // 11-Color Google Calendar Swatch Picker
            Text("Event Color", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EventColorPalette.swatches.forEach { swatch ->
                    val selected = colorId == swatch.id
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(swatch.color)
                            .border(
                                width = if (selected) 2.5.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { colorId = swatch.id },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Default.Check, contentDescription = swatch.name, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
