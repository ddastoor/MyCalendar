package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CalendarDao {
    @Query("SELECT * FROM calendar_sources ORDER BY isPrimary DESC, name ASC")
    fun observeCalendars(): Flow<List<CalendarSourceEntity>>

    @Query("SELECT COUNT(*) FROM calendar_sources")
    suspend fun getCalendarCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalendars(calendars: List<CalendarSourceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalendar(calendar: CalendarSourceEntity)

    @Query("UPDATE calendar_sources SET isVisible = :isVisible WHERE id = :calendarId")
    suspend fun setCalendarVisibility(calendarId: String, isVisible: Boolean)

    @Query("SELECT * FROM calendar_events WHERE syncState != 'PENDING_DELETE' ORDER BY startEpochMillis ASC")
    fun observeAllEvents(): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events WHERE id = :eventId LIMIT 1")
    suspend fun getEventById(eventId: String): CalendarEventEntity?

    @Query("SELECT * FROM calendar_events WHERE syncState != 'SYNCED'")
    suspend fun getPendingSyncEvents(): List<CalendarEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvent(event: CalendarEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvents(events: List<CalendarEventEntity>)

    @Query("DELETE FROM calendar_sources WHERE id LIKE 'device_cal:%'")
    suspend fun deleteAllDeviceCalendars()

    @Query("DELETE FROM calendar_events WHERE id LIKE 'device_ev_%'")
    suspend fun deleteAllDeviceEvents()

    @Query("DELETE FROM calendar_events WHERE id = :eventId")
    suspend fun deleteEventById(eventId: String)

    @Query("SELECT * FROM prep_checklist_items WHERE eventId = :eventId ORDER BY sortOrder ASC")
    fun observeChecklistForEvent(eventId: String): Flow<List<PrepChecklistEntity>>

    @Query("SELECT * FROM prep_checklist_items ORDER BY sortOrder ASC")
    fun observeAllChecklists(): Flow<List<PrepChecklistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChecklistItem(item: PrepChecklistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChecklistItems(items: List<PrepChecklistEntity>)

    @Query("UPDATE prep_checklist_items SET isDone = :isDone WHERE id = :itemId")
    suspend fun setChecklistItemDone(itemId: String, isDone: Boolean)

    @Query("DELETE FROM prep_checklist_items WHERE id = :itemId")
    suspend fun deleteChecklistItem(itemId: String)

    @Query("DELETE FROM prep_checklist_items WHERE eventId = :eventId")
    suspend fun deleteChecklistForEvent(eventId: String)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM calendar_tasks WHERE syncState != 'PENDING_DELETE' ORDER BY isCompleted ASC, dueEpochMillis ASC")
    fun observeAllTasks(): Flow<List<CalendarTaskEntity>>

    @Query("SELECT * FROM calendar_tasks WHERE syncState != 'SYNCED'")
    suspend fun getPendingSyncTasks(): List<CalendarTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: CalendarTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTasks(tasks: List<CalendarTaskEntity>)

    @Query("DELETE FROM calendar_tasks WHERE id = :taskId")
    suspend fun deleteTaskById(taskId: String)
}

@Dao
interface TemplateDao {
    @Query("SELECT * FROM event_templates ORDER BY name ASC")
    fun observeTemplates(): Flow<List<EventTemplateEntity>>

    @Query("SELECT COUNT(*) FROM event_templates")
    suspend fun getTemplateCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: EventTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplates(templates: List<EventTemplateEntity>)

    @Query("DELETE FROM event_templates WHERE id = :templateId")
    suspend fun deleteTemplateById(templateId: String)
}
