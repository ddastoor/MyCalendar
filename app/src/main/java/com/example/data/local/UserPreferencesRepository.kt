package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CalendarViewMode
import com.example.data.model.ThemeMode
import com.example.data.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.myCalendarDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "my_calendar_preferences"
)

interface UserPreferencesStore {
    val settingsFlow: Flow<UserSettings>
    suspend fun updateSettings(transform: (UserSettings) -> UserSettings)
}

class UserPreferencesRepository(private val context: Context) : UserPreferencesStore {

    private object Keys {
        val WORKING_START = intPreferencesKey("working_start_hour")
        val WORKING_END = intPreferencesKey("working_end_hour")
        val FOCUS_START = intPreferencesKey("focus_start_hour")
        val FOCUS_END = intPreferencesKey("focus_end_hour")
        val DEFAULT_BUFFER = intPreferencesKey("default_buffer_minutes")
        val DEFAULT_VIEW = stringPreferencesKey("default_view_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")
        val AUTO_FOCUS_DND = booleanPreferencesKey("auto_focus_dnd")
        val CONNECTED_EMAIL = stringPreferencesKey("connected_email")
        val SELECTED_CALENDAR_ACCOUNTS = stringSetPreferencesKey("selected_calendar_accounts")
        val LAST_SYNC = longPreferencesKey("last_sync_epoch_millis")
    }

    override val settingsFlow: Flow<UserSettings> = context.myCalendarDataStore.data.map { prefs ->
        UserSettings(
            workingStartHour = prefs[Keys.WORKING_START] ?: 9,
            workingEndHour = prefs[Keys.WORKING_END] ?: 18,
            focusStartHour = prefs[Keys.FOCUS_START] ?: 9,
            focusEndHour = prefs[Keys.FOCUS_END] ?: 12,
            defaultBufferMinutes = prefs[Keys.DEFAULT_BUFFER] ?: 10,
            defaultViewMode = prefs[Keys.DEFAULT_VIEW]
                ?.let { runCatching { CalendarViewMode.valueOf(it) }.getOrNull() }
                ?: CalendarViewMode.DAY,
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: true,
            autoFocusDnd = prefs[Keys.AUTO_FOCUS_DND] ?: true,
            connectedEmail = prefs[Keys.CONNECTED_EMAIL],
            selectedCalendarAccounts = prefs[Keys.SELECTED_CALENDAR_ACCOUNTS] ?: emptySet(),
            lastSyncEpochMillis = prefs[Keys.LAST_SYNC]
        )
    }

    override suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.myCalendarDataStore.edit { prefs ->
            val current = UserSettings(
                workingStartHour = prefs[Keys.WORKING_START] ?: 9,
                workingEndHour = prefs[Keys.WORKING_END] ?: 18,
                focusStartHour = prefs[Keys.FOCUS_START] ?: 9,
                focusEndHour = prefs[Keys.FOCUS_END] ?: 12,
                defaultBufferMinutes = prefs[Keys.DEFAULT_BUFFER] ?: 10,
                defaultViewMode = prefs[Keys.DEFAULT_VIEW]
                    ?.let { runCatching { CalendarViewMode.valueOf(it) }.getOrNull() }
                    ?: CalendarViewMode.DAY,
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: true,
                autoFocusDnd = prefs[Keys.AUTO_FOCUS_DND] ?: true,
                connectedEmail = prefs[Keys.CONNECTED_EMAIL],
                selectedCalendarAccounts = prefs[Keys.SELECTED_CALENDAR_ACCOUNTS] ?: emptySet(),
                lastSyncEpochMillis = prefs[Keys.LAST_SYNC]
            )
            val updated = transform(current)
            prefs[Keys.WORKING_START] = updated.workingStartHour
            prefs[Keys.WORKING_END] = updated.workingEndHour
            prefs[Keys.FOCUS_START] = updated.focusStartHour
            prefs[Keys.FOCUS_END] = updated.focusEndHour
            prefs[Keys.DEFAULT_BUFFER] = updated.defaultBufferMinutes
            prefs[Keys.DEFAULT_VIEW] = updated.defaultViewMode.name
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.DYNAMIC_COLOR] = updated.dynamicColorEnabled
            prefs[Keys.AUTO_FOCUS_DND] = updated.autoFocusDnd
            if (updated.connectedEmail != null) {
                prefs[Keys.CONNECTED_EMAIL] = updated.connectedEmail
            } else {
                prefs.remove(Keys.CONNECTED_EMAIL)
            }
            prefs[Keys.SELECTED_CALENDAR_ACCOUNTS] = updated.selectedCalendarAccounts
            if (updated.lastSyncEpochMillis != null) {
                prefs[Keys.LAST_SYNC] = updated.lastSyncEpochMillis
            } else {
                prefs.remove(Keys.LAST_SYNC)
            }
        }
    }
}
