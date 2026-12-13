package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.AiConflictResolution
import com.example.data.model.ConflictWarning
import com.example.data.model.EnergyLevel
import com.example.data.model.FreeTimeSlot
import com.example.data.model.OptimalMeetingSuggestion
import com.example.data.model.ScannedItemCategory
import com.example.data.model.ScannedWorkspaceItem
import com.example.ui.AiTaskState
import com.example.ui.theme.MonoTimeStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val SLOT_FMT = DateTimeFormatter.ofPattern("EEE, MMM d • h:mm a")
private val END_FMT = DateTimeFormatter.ofPattern("h:mm a")

@Composable
fun SmartHubScreen(
    briefingState: AiTaskState<String>,
    conflicts: List<ConflictWarning>,
    aiConflictState: AiTaskState<List<AiConflictResolution>>,
    freeSlots: List<FreeTimeSlot>,
    durationFilter: Int,
    energyFilter: EnergyLevel?,
    workspaceScanState: AiTaskState<List<ScannedWorkspaceItem>>,
    optimalMeetingState: AiTaskState<List<OptimalMeetingSuggestion>>,
    hasGoogleToken: Boolean,
    onGenerateBriefing: () -> Unit,
    onRunConflictResolver: () -> Unit,
    onApplyConflictQuickFix: (ConflictWarning) -> Unit,
    onUpdateFreeSlotFilter: (Int?, EnergyLevel?, Boolean) -> Unit,
    onBookFreeSlot: (FreeTimeSlot) -> Unit,
    onScanGmailAndDrive: () -> Unit,
    onImportScannedItem: (ScannedWorkspaceItem) -> Unit,
    onFindOptimalMeetingTimes: (String, Int, String, String) -> Unit,
    onBookOptimalMeeting: (String, String, String, OptimalMeetingSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    val zone = ZoneId.systemDefault()
    var meetingTitle by remember { mutableStateOf("") }
    var meetingParticipants by remember { mutableStateOf("") }
    var meetingLocation by remember { mutableStateOf("") }
    var meetingDuration by remember { mutableIntStateOf(45) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("smart_hub_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Gemini AI Daily Briefing Hero Banner
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth().testTag("ai_briefing_card")
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_briefing_banner_1797180937701),
                            contentDescription = "AI Daily Briefing horizon banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "AI Daily Briefing",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = "Smart pacing, focus protection & prep tips",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }
                            FilledTonalButton(
                                onClick = onGenerateBriefing,
                                enabled = briefingState !is AiTaskState.Loading,
                                modifier = Modifier.testTag("generate_briefing_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (briefingState is AiTaskState.Success) "Refresh" else "Brief Me")
                            }
                        }
                    }

                    Column(modifier = Modifier.padding(16.dp)) {
                        when (briefingState) {
                            is AiTaskState.Idle -> {
                                Text(
                                    text = "Tap Brief Me for a live executive summary of your day's meetings, buffers, and open tasks.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            is AiTaskState.Loading -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Analyzing your schedule...", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            is AiTaskState.Streaming -> {
                                Text(text = briefingState.partialText, style = MaterialTheme.typography.bodyMedium)
                            }
                            is AiTaskState.Success -> {
                                Text(text = briefingState.data, style = MaterialTheme.typography.bodyMedium)
                            }
                            is AiTaskState.Error -> {
                                Text(
                                    text = briefingState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. AI Optimal Meeting Scheduler (Google Calendar FreeBusy + Travel + Focus Hours)
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().testTag("ai_meeting_scheduler_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("AI Meeting Scheduler", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Balances participant FreeBusy availability, travel time & focus hours",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = meetingTitle,
                        onValueChange = { meetingTitle = it },
                        label = { Text("Meeting title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("scheduler_title_input")
                    )
                    OutlinedTextField(
                        value = meetingParticipants,
                        onValueChange = { meetingParticipants = it },
                        label = { Text("Participant emails (comma-separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("scheduler_participants_input")
                    )
                    OutlinedTextField(
                        value = meetingLocation,
                        onValueChange = { meetingLocation = it },
                        label = { Text("Location (leave blank for Google Meet)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(30, 45, 60).forEach { mins ->
                                FilterChip(
                                    selected = meetingDuration == mins,
                                    onClick = { meetingDuration = mins },
                                    label = { Text("${mins}m") }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                onFindOptimalMeetingTimes(
                                    meetingTitle,
                                    meetingDuration,
                                    meetingLocation,
                                    meetingParticipants
                                )
                            },
                            enabled = optimalMeetingState !is AiTaskState.Loading,
                            modifier = Modifier.testTag("find_optimal_times_button")
                        ) {
                            if (optimalMeetingState is AiTaskState.Loading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Find Times")
                        }
                    }

                    when (optimalMeetingState) {
                        is AiTaskState.Error -> {
                            Text(optimalMeetingState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        is AiTaskState.Success -> {
                            if (optimalMeetingState.data.isEmpty()) {
                                Text("No conflict-free slots found in the next 4 workdays.", style = MaterialTheme.typography.bodySmall)
                            } else {
                                optimalMeetingState.data.forEach { slot ->
                                    val startStr = Instant.ofEpochMilli(slot.startEpochMillis).atZone(zone).format(SLOT_FMT)
                                    val endStr = Instant.ofEpochMilli(slot.endEpochMillis).atZone(zone).format(END_FMT)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        modifier = Modifier.fillMaxWidth().testTag("optimal_slot_${slot.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("$startStr – $endStr", style = MonoTimeStyle, fontWeight = FontWeight.SemiBold)
                                                Text(slot.rationale, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    "Match ${slot.score}% • ${slot.travelBufferMinutes}m buffer",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            FilledTonalButton(
                                                onClick = {
                                                    onBookOptimalMeeting(
                                                        meetingTitle.ifBlank { "Team Meeting" },
                                                        meetingLocation,
                                                        meetingParticipants,
                                                        slot
                                                    )
                                                },
                                                modifier = Modifier.testTag("book_optimal_slot_${slot.id}")
                                            ) {
                                                Text("Book")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        // 3. Gmail & Google Drive Smart Auto-Scanner
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().testTag("workspace_scanner_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Mail, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Gmail & Drive Auto-Scanner", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Detects flights, invoices & deadlines and attaches Drive docs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = onScanGmailAndDrive,
                            enabled = workspaceScanState !is AiTaskState.Loading,
                            modifier = Modifier.testTag("scan_gmail_drive_button")
                        ) {
                            if (workspaceScanState is AiTaskState.Loading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Scan")
                            }
                        }
                    }

                    if (!hasGoogleToken && workspaceScanState is AiTaskState.Idle) {
                        Text(
                            text = "Connect your Google account from the top bar to scan your live Gmail messages and Drive files.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    when (workspaceScanState) {
                        is AiTaskState.Error -> {
                            Text(workspaceScanState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        is AiTaskState.Success -> {
                            workspaceScanState.data.forEach { item ->
                                val catIcon = when (item.category) {
                                    ScannedItemCategory.FLIGHT -> Icons.Default.FlightTakeoff
                                    ScannedItemCategory.INVOICE -> Icons.AutoMirrored.Filled.ReceiptLong
                                    ScannedItemCategory.DEADLINE -> Icons.Default.Schedule
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(catIcon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(item.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                            AssistChip(onClick = {}, label = { Text(item.category.label) })
                                        }
                                        Text(
                                            text = Instant.ofEpochMilli(item.startEpochMillis).atZone(zone).format(SLOT_FMT),
                                            style = MonoTimeStyle
                                        )
                                        if (item.description.isNotBlank()) {
                                            Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (item.attachments.isNotEmpty()) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.secondary)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Attaches: ${item.attachments.joinToString { it.title }}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            Button(
                                                onClick = { onImportScannedItem(item) },
                                                enabled = !item.isImported,
                                                modifier = Modifier.testTag("import_scanned_${item.id}")
                                            ) {
                                                if (item.isImported) {
                                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Added")
                                                } else {
                                                    Text("Add & Attach")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        // 4. Conflict & Buffer Violations Alert Card
        if (conflicts.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().testTag("conflict_alerts_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Conflicts & Buffer Alerts (${conflicts.size})", style = MaterialTheme.typography.titleMedium)
                            }
                            AssistChip(
                                onClick = onRunConflictResolver,
                                label = { Text("AI Resolve") },
                                modifier = Modifier.testTag("ai_resolve_conflicts_button")
                            )
                        }

                        conflicts.forEach { warn ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(warn.secondaryTitle, style = MaterialTheme.typography.titleSmall)
                                        Text(warn.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (warn.suggestedNewStartMillis != null) {
                                        FilledTonalButton(onClick = { onApplyConflictQuickFix(warn) }) {
                                            Text("Auto-Shift")
                                        }
                                    }
                                }
                            }
                        }

                        if (aiConflictState is AiTaskState.Success) {
                            aiConflictState.data.forEach { res ->
                                Text("AI Tip: ${res.recommendedAction}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        // 5. Smart Free-Slot Finder
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Smart Free-Slot Finder", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 60, 90).forEach { mins ->
                        FilterChip(
                            selected = durationFilter == mins,
                            onClick = { onUpdateFreeSlotFilter(mins, null, false) },
                            label = { Text("${mins}m+") },
                            modifier = Modifier.testTag("slot_filter_${mins}m")
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = energyFilter == null,
                        onClick = { onUpdateFreeSlotFilter(null, null, true) },
                        label = { Text("Any Energy") }
                    )
                    EnergyLevel.entries.forEach { lvl ->
                        FilterChip(
                            selected = energyFilter == lvl,
                            onClick = { onUpdateFreeSlotFilter(null, lvl, false) },
                            label = { Text(lvl.shortLabel) }
                        )
                    }
                }
            }
        }

        items(freeSlots.take(8), key = { "${it.startEpochMillis}_${it.endEpochMillis}" }) { slot ->
            val startStr = Instant.ofEpochMilli(slot.startEpochMillis).atZone(zone).format(SLOT_FMT)
            val endStr = Instant.ofEpochMilli(slot.endEpochMillis).atZone(zone).format(END_FMT)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth().testTag("free_slot_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("$startStr – $endStr", style = MonoTimeStyle, fontWeight = FontWeight.SemiBold)
                            EnergyBadgePill(energyLevel = slot.recommendedEnergy)
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(slot.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(
                        onClick = { onBookFreeSlot(slot) },
                        modifier = Modifier.testTag("book_free_slot_button")
                    ) {
                        Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Book")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}
