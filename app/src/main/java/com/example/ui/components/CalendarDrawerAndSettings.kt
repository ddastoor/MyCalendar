package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CalendarViewDay
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.DeviceCalendarAccount
import com.example.data.model.CalendarSource
import com.example.data.model.CalendarViewMode
import com.example.data.model.ThemeMode
import com.example.data.model.UserSettings
import com.example.ui.OAuthSigningDiagnostic
import com.example.ui.theme.EventColorPalette
import com.example.ui.theme.MonoTimeStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun CalendarNavigationDrawerContent(
    activeViewMode: CalendarViewMode,
    calendars: List<CalendarSource>,
    settings: UserSettings,
    isCalendarConnected: Boolean,
    hasActiveGoogleToken: Boolean,
    isSyncing: Boolean,
    onSelectViewMode: (CalendarViewMode) -> Unit,
    onToggleCalendarVisibility: (String, Boolean) -> Unit,
    onConnectOrSyncCalendar: () -> Unit,
    onConnectGoogleWorkspace: () -> Unit,
    onOpenSettings: () -> Unit
) {
    ModalDrawerSheet(modifier = Modifier.testTag("calendar_nav_drawer")) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "MyCalendar",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.testTag("drawer_version_badge")
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Google Calendar & Workspace Connection Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    val accountSummary = when {
                        settings.selectedCalendarAccounts.size > 1 ->
                            "${settings.selectedCalendarAccounts.size} accounts (${settings.connectedEmail ?: settings.selectedCalendarAccounts.first()})"
                        settings.connectedEmail != null -> settings.connectedEmail
                        else -> "Choose which Google account(s) to sync"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isCalendarConnected) Icons.Default.CloudDone else Icons.Default.CloudSync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    hasActiveGoogleToken -> "Google Workspace Connected"
                                    isCalendarConnected -> "Google Calendar Connected"
                                    else -> "Connect Google Calendar"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = accountSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (settings.lastSyncEpochMillis != null) {
                        val syncStr = Instant.ofEpochMilli(settings.lastSyncEpochMillis)
                            .atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))
                        Text(
                            text = "Last synced: $syncStr",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onConnectOrSyncCalendar,
                        enabled = !isSyncing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_google_sync_button")
                    ) {
                        Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            when {
                                isSyncing -> "Syncing..."
                                isCalendarConnected -> "Choose / Sync Accounts"
                                else -> "Choose Google Account"
                            }
                        )
                    }
                    if (!hasActiveGoogleToken) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onConnectGoogleWorkspace,
                            enabled = !isSyncing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_workspace_oauth_button")
                        ) {
                            Text("Connect Gmail, Drive & Tasks")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Calendar Views",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
            )

            val viewItems = listOf(
                CalendarViewMode.SCHEDULE to Icons.Default.ViewAgenda,
                CalendarViewMode.DAY to Icons.Default.CalendarToday,
                CalendarViewMode.THREE_DAY to Icons.Default.CalendarViewDay,
                CalendarViewMode.WEEK to Icons.Default.CalendarViewWeek,
                CalendarViewMode.MONTH to Icons.Default.CalendarMonth
            )

            viewItems.forEach { (mode, icon) ->
                NavigationDrawerItem(
                    icon = { Icon(icon, contentDescription = null) },
                    label = { Text(mode.label) },
                    selected = activeViewMode == mode,
                    onClick = { onSelectViewMode(mode) },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_view_${mode.name}")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Calendars",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
            )

            calendars.forEach { cal ->
                val swatch = EventColorPalette.byId(cal.colorId)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleCalendarVisibility(cal.id, !cal.isVisible) }
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("calendar_toggle_${cal.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = cal.isVisible,
                        onCheckedChange = { onToggleCalendarVisibility(cal.id, it) }
                    )
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(swatch.color)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cal.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            cal.accountEmail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(modifier = Modifier.height(8.dp))

            NavigationDrawerItem(
                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                label = { Text("Working Hours & Preferences") },
                selected = false,
                onClick = onOpenSettings,
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("drawer_settings_item")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsModalSheet(
    settings: UserSettings,
    onDismiss: () -> Unit,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("settings_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("MyCalendar", style = MaterialTheme.typography.headlineSmall)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = "Preferences & Working Hours",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text("Appearance & Pixel Material You", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                        label = { Text(mode.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Material You Dynamic Color", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Adapts to wallpaper on Pixel & Android 12+ phones",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.dynamicColorEnabled,
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(dynamicColorEnabled = enabled) } }
                )
            }

            HorizontalDivider()

            Text("Working Hours & Preferred Focus Window", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(8 to 17, 9 to 18, 10 to 19).forEach { (start, end) ->
                    FilterChip(
                        selected = settings.workingStartHour == start && settings.workingEndHour == end,
                        onClick = { onUpdateSettings { it.copy(workingStartHour = start, workingEndHour = end) } },
                        label = { Text("${start}:00 – ${end}:00") }
                    )
                }
            }

            Text("Protected Focus Hours (AI avoids booking meetings here)", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(8 to 11, 9 to 12, 13 to 16).forEach { (start, end) ->
                    FilterChip(
                        selected = settings.focusStartHour == start && settings.focusEndHour == end,
                        onClick = { onUpdateSettings { it.copy(focusStartHour = start, focusEndHour = end) } },
                        label = { Text("${start}:00 – ${end}:00") }
                    )
                }
            }

            Text("Default Auto-Buffer Padding", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 5, 10, 15).forEach { mins ->
                    FilterChip(
                        selected = settings.defaultBufferMinutes == mins,
                        onClick = { onUpdateSettings { it.copy(defaultBufferMinutes = mins) } },
                        label = { Text("${mins}m") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun GoogleAccountPickerDialog(
    accounts: List<DeviceCalendarAccount>,
    currentlySelected: Set<String>,
    currentPrimary: String?,
    onDismiss: () -> Unit,
    onConfirm: (selectedAccounts: Set<String>, primaryAccount: String?) -> Unit
) {
    val initialSelected = remember(accounts, currentlySelected) {
        if (currentlySelected.isNotEmpty()) {
            currentlySelected.filter { sel ->
                accounts.any { it.accountName.equals(sel, ignoreCase = true) }
            }.toSet().ifEmpty { accounts.map { it.accountName }.toSet() }
        } else {
            accounts.map { it.accountName }.toSet()
        }
    }
    var selected by remember(initialSelected) { mutableStateOf(initialSelected) }
    var primary by remember(currentPrimary, initialSelected) {
        mutableStateOf(
            currentPrimary?.takeIf { p -> initialSelected.any { it.equals(p, ignoreCase = true) } }
                ?: initialSelected.firstOrNull()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("account_picker_dialog"),
        icon = { Icon(Icons.Default.ManageAccounts, contentDescription = null) },
        title = { Text("Choose Calendar Accounts") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Select one or more Google accounts on this phone to sync with MyCalendar:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                accounts.forEach { account ->
                    val isChecked = selected.any { it.equals(account.accountName, ignoreCase = true) }
                    val isDefault = primary?.equals(account.accountName, ignoreCase = true) == true
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isChecked) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val next = if (isChecked) {
                                    selected.filterNot { it.equals(account.accountName, ignoreCase = true) }.toSet()
                                } else {
                                    selected + account.accountName
                                }
                                selected = next
                                if (primary == null || next.none { it.equals(primary, ignoreCase = true) }) {
                                    primary = next.firstOrNull()
                                }
                            }
                            .testTag("account_row_${account.accountName}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    val next = if (checked) {
                                        selected + account.accountName
                                    } else {
                                        selected.filterNot { it.equals(account.accountName, ignoreCase = true) }.toSet()
                                    }
                                    selected = next
                                    if (primary == null || next.none { it.equals(primary, ignoreCase = true) }) {
                                        primary = next.firstOrNull()
                                    }
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.accountName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = buildString {
                                        append(if (account.isGoogle) "Google" else "Device")
                                        append(" • ${account.calendarCount} calendar")
                                        if (account.calendarCount != 1) append("s")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isChecked) {
                                FilterChip(
                                    selected = isDefault,
                                    onClick = { primary = account.accountName },
                                    label = { Text(if (isDefault) "Default" else "Set default") },
                                    modifier = Modifier.testTag("account_default_${account.accountName}")
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selected, primary) },
                enabled = selected.isNotEmpty(),
                modifier = Modifier.testTag("account_picker_confirm_button")
            ) {
                Text("Sync Selected (${selected.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun OAuthSigningDiagnosticDialog(
    diagnostic: OAuthSigningDiagnostic,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("oauth_signing_diagnostic_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text("APK Signing Key Mismatch (Code ${diagnostic.statusCode})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Google Play Services blocked Gmail, Drive & Tasks OAuth because this APK was signed with a temporary GitHub Actions key instead of the registered OAuth key.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "How to enable Gmail, Drive & Tasks:",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "1. Add DEBUG_KEYSTORE_BASE64 (from AI Studio's debug.keystore.base64 file) to your GitHub repo's Settings → Secrets → Actions and re-run the release workflow; OR\n2. Install the APK directly from AI Studio's Generate APK menu.",
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("This APK SHA-1:", style = MaterialTheme.typography.labelSmall)
                        Text(diagnostic.actualSha1, style = MonoTimeStyle)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Registered OAuth SHA-1:", style = MaterialTheme.typography.labelSmall)
                        Text(diagnostic.expectedSha1, style = MonoTimeStyle)
                    }
                }
            }
        },
        confirmButton = {
            FilledTonalButton(onClick = onDismiss) {
                Text("Got it")
            }
        }
    )
}

