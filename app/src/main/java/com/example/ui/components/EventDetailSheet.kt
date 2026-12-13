package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.CalendarEvent
import com.example.data.model.FreeTimeSlot
import com.example.data.model.PrepChecklistItem
import com.example.domain.AppIntegrationLauncher
import com.example.ui.screens.EnergyBadgePill
import com.example.ui.theme.EventColorPalette
import com.example.ui.theme.MonoTimeStyle
import java.time.format.DateTimeFormatter

private val DETAIL_DATE_FMT = DateTimeFormatter.ofPattern("EEEE, MMM d • h:mm a")
private val DETAIL_END_FMT = DateTimeFormatter.ofPattern("h:mm a")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventDetailSheet(
    event: CalendarEvent,
    checklist: List<PrepChecklistItem>,
    nextFreeSlot: FreeTimeSlot?,
    launcher: AppIntegrationLauncher,
    onDismiss: () -> Unit,
    onEdit: (CalendarEvent) -> Unit,
    onDelete: (CalendarEvent) -> Unit,
    onReschedule: (CalendarEvent, Long, String) -> Unit,
    onAddChecklist: (String, String) -> Unit,
    onToggleChecklist: (String, Boolean) -> Unit,
    onDeleteChecklist: (String) -> Unit,
    onTriggerFocusDnd: (Boolean) -> Unit,
    onFeedbackMessage: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val swatch = EventColorPalette.byId(event.colorId)
    var showRunningLatePanel by remember { mutableStateOf(false) }
    var lateMinutes by remember { mutableIntStateOf(10) }
    var newChecklistText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("event_detail_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .testTag("event_detail_content")
        ) {
            // Header row with swatch, title, edit, delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(swatch.color)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = event.eventType.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        EnergyBadgePill(energyLevel = event.energyLevel)
                    }
                }
                IconButton(
                    onClick = { onEdit(event) },
                    modifier = Modifier.testTag("detail_edit_button")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit event")
                }
                IconButton(
                    onClick = { onDelete(event) },
                    modifier = Modifier.testTag("detail_delete_button")
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete event",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Time & Buffer summary
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (event.isAllDay) {
                                "${event.startDate().format(DateTimeFormatter.ofPattern("EEEE, MMM d"))} • All day"
                            } else {
                                "${event.startDateTime().format(DETAIL_DATE_FMT)} – ${event.endDateTime().format(DETAIL_END_FMT)}"
                            },
                            style = MonoTimeStyle
                        )
                    }
                    if (event.preBufferMinutes > 0 || event.postBufferMinutes > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Auto-Buffer: ${event.preBufferMinutes}m before • ${event.postBufferMinutes}m after",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    if (event.location.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = event.location, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (event.description.isNotBlank()) {
                        Text(
                            text = event.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Power Action Chips — Google Suite & Default Android App Integrations
            Text("Quick Launch & Ecosystem Actions", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        val launched = launcher.launchMeet(event.meetLink ?: "https://meet.google.com/new")
                        if (!launched) onFeedbackMessage("Opened Google Meet link")
                    },
                    modifier = Modifier.testTag("action_join_meet")
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (event.meetLink != null) "Join Meet" else "Start Meet")
                }

                if (event.location.isNotBlank()) {
                    FilledTonalButton(
                        onClick = {
                            launcher.launchMapsDirections(event.location)
                            onFeedbackMessage("Opening Google Maps directions")
                        },
                        modifier = Modifier.testTag("action_maps_directions")
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Maps ETA")
                    }
                }

                FilledTonalButton(
                    onClick = { showRunningLatePanel = !showRunningLatePanel },
                    modifier = Modifier.testTag("action_running_late")
                ) {
                    Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Running Late")
                }

                AssistChip(
                    onClick = {
                        launcher.launchSetPreEventAlarm(event, minutesBefore = 15)
                        onFeedbackMessage("Launching Android Clock alarm for 15m prior")
                    },
                    label = { Text("Clock Alarm") },
                    leadingIcon = { Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("action_set_alarm")
                )

                AssistChip(
                    onClick = { onTriggerFocusDnd(true) },
                    label = { Text("Focus DND") },
                    leadingIcon = { Icon(Icons.Default.DoNotDisturbOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("action_focus_dnd")
                )
            }

            // Expandable Running-Late Ping Panel
            if (showRunningLatePanel) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth().testTag("running_late_panel")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Running Late Ping", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 15, 20).forEach { mins ->
                                AssistChip(
                                    onClick = { lateMinutes = mins },
                                    label = { Text("+${mins}m") }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    launcher.launchRunningLateSms(
                                        phoneNumber = event.attendees.firstOrNull { !it.phone.isNullOrBlank() }?.phone,
                                        eventTitle = event.title,
                                        etaMinutes = lateMinutes
                                    )
                                    onFeedbackMessage("Drafted SMS: Running ${lateMinutes}m late")
                                },
                                modifier = Modifier.testTag("running_late_sms_button")
                            ) {
                                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Messages")
                            }
                            FilledTonalButton(
                                onClick = {
                                    launcher.launchRunningLateEmail(
                                        emails = event.attendees.map { it.email },
                                        eventTitle = event.title,
                                        etaMinutes = lateMinutes
                                    )
                                    onFeedbackMessage("Drafted Gmail update to guests")
                                },
                                modifier = Modifier.testTag("running_late_email_button")
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gmail")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // One-Tap Snooze & Reschedule Bar
            Text("One-Tap Snooze & Reschedule", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = { onReschedule(event, event.startEpochMillis + 15 * 60_000L, "+15 min") },
                    label = { Text("+15 min") },
                    leadingIcon = { Icon(Icons.Default.Snooze, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("reschedule_plus_15m")
                )
                AssistChip(
                    onClick = { onReschedule(event, event.startEpochMillis + 60 * 60_000L, "+1 hour") },
                    label = { Text("+1 hour") },
                    modifier = Modifier.testTag("reschedule_plus_1h")
                )
                AssistChip(
                    onClick = { onReschedule(event, event.startEpochMillis + 24 * 60 * 60_000L, "Tomorrow") },
                    label = { Text("Tomorrow") },
                    modifier = Modifier.testTag("reschedule_tomorrow")
                )
                if (nextFreeSlot != null) {
                    AssistChip(
                        onClick = { onReschedule(event, nextFreeSlot.startEpochMillis, "Next Free Slot") },
                        label = { Text("Next Free Slot") },
                        modifier = Modifier.testTag("reschedule_next_free")
                    )
                }
            }

            // Attendees
            if (event.attendees.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Guests (${event.attendees.size})", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                event.attendees.forEach { guest ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(guest.name.ifBlank { guest.email }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("${guest.email} • ${guest.status.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { launcher.launchRunningLateEmail(listOf(guest.email), event.title, 0) }) {
                            Icon(Icons.Default.Email, contentDescription = "Email ${guest.name}")
                        }
                        if (!guest.phone.isNullOrBlank()) {
                            IconButton(onClick = { launcher.launchDialer(guest.phone) }) {
                                Icon(Icons.Default.Call, contentDescription = "Call ${guest.name}")
                            }
                        }
                    }
                }
            }

            // Google Docs, Keep & Drive Attachments
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))
            Text("Meeting Notes & Drive Attachments", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = {
                        launcher.launchDocumentUrl(event.prepDocUrl ?: "https://docs.google.com/document/create")
                    },
                    label = { Text(if (event.prepDocUrl != null) "Open Doc" else "New Google Doc") },
                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("action_open_docs")
                )
                AssistChip(
                    onClick = {
                        val body = buildString {
                            append("Agenda for ${event.title}\n")
                            checklist.forEach { append("- [${if (it.isDone) "x" else " "}] ${it.text}\n") }
                        }
                        if (!event.prepKeepUrl.isNullOrBlank()) {
                            launcher.launchDocumentUrl(event.prepKeepUrl)
                        } else {
                            launcher.launchCreateKeepNote(event.title, body)
                        }
                    },
                    label = { Text("Google Keep") },
                    leadingIcon = { Icon(Icons.Default.NoteAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("action_open_keep")
                )
            }

            if (event.attachments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                event.attachments.forEach { att ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { launcher.launchDocumentUrl(att.fileUrl) },
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(att.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Meeting Prep Checklist
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))
            Text("Meeting Prep Checklist", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))

            checklist.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = item.isDone,
                        onCheckedChange = { onToggleChecklist(item.id, it) },
                        modifier = Modifier.testTag("checklist_checkbox_${item.id}")
                    )
                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onDeleteChecklist(item.id) }) {
                        Icon(Icons.Default.Close, contentDescription = "Remove checklist item", modifier = Modifier.size(18.dp))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newChecklistText,
                    onValueChange = { newChecklistText = it },
                    placeholder = { Text("Add agenda or prep item...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("checklist_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (newChecklistText.isNotBlank()) {
                            onAddChecklist(event.id, newChecklistText)
                            newChecklistText = ""
                        }
                    },
                    modifier = Modifier.testTag("checklist_add_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add prep item")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
