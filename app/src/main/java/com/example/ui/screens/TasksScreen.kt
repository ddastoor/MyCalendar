package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.CalendarTask
import com.example.data.model.SyncState
import com.example.data.model.TaskPriority
import com.example.data.repository.GoogleTaskListInfo
import com.example.ui.theme.MonoTimeStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TASK_DUE_FMT = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun TasksScreen(
    tasks: List<CalendarTask>,
    taskLists: List<GoogleTaskListInfo>,
    selectedTaskListId: String?,
    hasGoogleToken: Boolean,
    isSyncing: Boolean,
    onSelectTaskList: (String?) -> Unit,
    onSyncOrConnectGoogleTasks: () -> Unit,
    onOpenGoogleTasksApp: () -> Unit,
    onCreateTask: (String, String, TaskPriority, Int, LocalDate) -> Unit,
    onToggleTask: (CalendarTask) -> Unit,
    onDeleteTask: (CalendarTask) -> Unit,
    onTimeBlockTask: (CalendarTask) -> Unit,
    modifier: Modifier = Modifier
) {
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var duration by remember { mutableIntStateOf(30) }
    var dueOffsetDays by remember { mutableIntStateOf(0) }

    val filteredTasks = if (selectedTaskListId == null) {
        tasks
    } else {
        tasks.filter { it.taskListId == selectedTaskListId }
    }
    val openTasks = filteredTasks.filter { !it.isCompleted }
    val doneTasks = filteredTasks.filter { it.isCompleted }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("tasks_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (hasGoogleToken) Icons.Default.CloudDone else Icons.Default.TaskAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Google Tasks & Action Queue", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (hasGoogleToken) {
                                    "Two-way synced with Google Tasks (${taskLists.size} list${if (taskLists.size == 1) "" else "s"})"
                                } else {
                                    "Connect Google Tasks for 2-way cloud sync or open the Google Tasks app"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onSyncOrConnectGoogleTasks,
                            enabled = !isSyncing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tasks_sync_google_button")
                        ) {
                            Icon(
                                imageVector = if (hasGoogleToken) Icons.Default.CloudDone else Icons.Default.CloudSync,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                when {
                                    isSyncing -> "Syncing..."
                                    hasGoogleToken -> "Sync Tasks"
                                    else -> "Connect Tasks"
                                }
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenGoogleTasksApp,
                            modifier = Modifier.testTag("open_google_tasks_app_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Google Tasks")
                        }
                    }

                    if (taskLists.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedTaskListId == null,
                                onClick = { onSelectTaskList(null) },
                                label = { Text("All Lists") }
                            )
                            taskLists.forEach { list ->
                                FilterChip(
                                    selected = selectedTaskListId == list.id,
                                    onClick = { onSelectTaskList(list.id) },
                                    label = { Text(list.title) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Add a Google Task to complete or time-block") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_title_input")
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "Due Today", 1 to "Tomorrow", 7 to "Next Week").forEach { (offset, label) ->
                            FilterChip(
                                selected = dueOffsetDays == offset,
                                onClick = { dueOffsetDays = offset },
                                label = { Text(label) }
                            )
                        }
                        TaskPriority.entries.forEach { p ->
                            FilterChip(
                                selected = priority == p,
                                onClick = { priority = p },
                                label = { Text(p.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(15, 30, 60).forEach { m ->
                                FilterChip(
                                    selected = duration == m,
                                    onClick = { duration = m },
                                    label = { Text("${m}m") }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                if (title.isNotBlank()) {
                                    val dueDate = LocalDate.now().plusDays(dueOffsetDays.toLong())
                                    onCreateTask(title, notes, priority, duration, dueDate)
                                    title = ""
                                    notes = ""
                                }
                            },
                            enabled = title.isNotBlank(),
                            modifier = Modifier.testTag("task_add_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }
            }
        }

        if (openTasks.isEmpty() && doneTasks.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No open tasks", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Add tasks above to see them right in your Calendar Agenda, sync with Google Tasks, or time-block them into your next free focus window.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (openTasks.isNotEmpty()) {
            item {
                Text("Open (${openTasks.size})", style = MaterialTheme.typography.labelLarge)
            }
            items(openTasks, key = { it.id }) { task ->
                TaskRowCard(
                    task = task,
                    onToggle = { onToggleTask(task) },
                    onDelete = { onDeleteTask(task) },
                    onTimeBlock = { onTimeBlockTask(task) }
                )
            }
        }

        if (doneTasks.isNotEmpty()) {
            item {
                Text("Completed (${doneTasks.size})", style = MaterialTheme.typography.labelLarge)
            }
            items(doneTasks, key = { it.id }) { task ->
                TaskRowCard(
                    task = task,
                    onToggle = { onToggleTask(task) },
                    onDelete = { onDeleteTask(task) },
                    onTimeBlock = { onTimeBlockTask(task) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun TaskRowCard(
    task: CalendarTask,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onTimeBlock: () -> Unit
) {
    val dueLabel = task.dueEpochMillis?.let {
        val d = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
        "Due ${d.format(TASK_DUE_FMT)}"
    }
    val syncBadge = if (task.syncState == SyncState.SYNCED && task.remoteId != null) {
        "Google Tasks"
    } else null

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = task.isCompleted,
                    onCheckedChange = { onToggle() },
                    modifier = Modifier.testTag("task_checkbox_${task.id}")
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    )
                    if (task.notes.isNotBlank()) {
                        Text(
                            text = task.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val metaParts = buildList {
                        add("${task.priority.label} • ~${task.estimatedMinutes}m")
                        if (dueLabel != null) add(dueLabel)
                        if (task.linkedEventId != null) add("Scheduled")
                        if (syncBadge != null) add(syncBadge)
                    }
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete task", modifier = Modifier.size(18.dp))
                }
            }
            if (!task.isCompleted) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 44.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.Start
                ) {
                    AssistChip(
                        onClick = onTimeBlock,
                        label = { Text(if (task.linkedEventId != null) "Re-block on Calendar" else "Time-Block on Calendar") },
                        leadingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("task_timeblock_${task.id}")
                    )
                }
            }
        }
    }
}
