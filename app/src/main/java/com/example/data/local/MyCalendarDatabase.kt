package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.CalendarSource
import com.example.data.model.EnergyLevel
import com.example.data.model.EventTemplate
import com.example.data.model.EventType

@Database(
    entities = [
        CalendarSourceEntity::class,
        CalendarEventEntity::class,
        PrepChecklistEntity::class,
        CalendarTaskEntity::class,
        EventTemplateEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MyCalendarDatabase : RoomDatabase() {
    abstract fun calendarDao(): CalendarDao
    abstract fun taskDao(): TaskDao
    abstract fun templateDao(): TemplateDao

    companion object {
        @Volatile
        private var instance: MyCalendarDatabase? = null

        fun getInstance(context: Context): MyCalendarDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MyCalendarDatabase::class.java,
                    "my_calendar_db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }

        fun createInMemory(context: Context): MyCalendarDatabase =
            Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                MyCalendarDatabase::class.java
            ).allowMainThreadQueries().build()

        fun defaultCalendars(): List<CalendarSource> = listOf(
            CalendarSource(
                id = "primary",
                name = "Primary Calendar",
                accountEmail = "On-device (Connect Google to sync)",
                colorId = "7",
                isVisible = true,
                isPrimary = true
            ),
            CalendarSource(
                id = "focus_blocks",
                name = "Focus & Deep Work",
                accountEmail = "MyCalendar Protection",
                colorId = "2",
                isVisible = true,
                isPrimary = false
            ),
            CalendarSource(
                id = "personal_local",
                name = "Personal & Errands",
                accountEmail = "MyCalendar",
                colorId = "3",
                isVisible = true,
                isPrimary = false
            )
        )

        fun defaultTemplates(): List<EventTemplate> = listOf(
            EventTemplate(
                id = "tpl_deep_work",
                name = "Deep Work Sprint",
                defaultTitle = "Deep Work Sprint",
                durationMinutes = 90,
                eventType = EventType.FOCUS_TIME,
                colorId = "2",
                energyLevel = EnergyLevel.PEAK,
                preBufferMinutes = 5,
                postBufferMinutes = 10,
                defaultChecklist = listOf(
                    "Silence notifications & enable Focus DND",
                    "Write 1-sentence sprint goal",
                    "Close unrelated browser tabs"
                )
            ),
            EventTemplate(
                id = "tpl_one_on_one",
                name = "1:1 Sync",
                defaultTitle = "1:1 Check-in",
                durationMinutes = 30,
                eventType = EventType.DEFAULT,
                colorId = "7",
                energyLevel = EnergyLevel.STEADY,
                preBufferMinutes = 5,
                postBufferMinutes = 5,
                defaultMeetLink = true,
                defaultChecklist = listOf(
                    "Review shared Google Doc agenda",
                    "List 2 blockers & 2 wins"
                )
            ),
            EventTemplate(
                id = "tpl_client_pitch",
                name = "Project Review",
                defaultTitle = "Project Milestone Review",
                durationMinutes = 60,
                eventType = EventType.DEFAULT,
                colorId = "9",
                energyLevel = EnergyLevel.PEAK,
                preBufferMinutes = 10,
                postBufferMinutes = 15,
                defaultMeetLink = true,
                defaultChecklist = listOf(
                    "Attach latest Drive slide deck",
                    "Test audio & screen share",
                    "Confirm action owners"
                )
            ),
            EventTemplate(
                id = "tpl_errand",
                name = "In-Person Appointment",
                defaultTitle = "Appointment",
                durationMinutes = 45,
                eventType = EventType.DEFAULT,
                colorId = "6",
                energyLevel = EnergyLevel.LOW,
                preBufferMinutes = 20,
                postBufferMinutes = 15,
                defaultChecklist = listOf(
                    "Check Google Maps traffic 20 min before",
                    "Bring ID / confirmation email"
                )
            ),
            EventTemplate(
                id = "tpl_workout",
                name = "Workout & Recharge",
                defaultTitle = "Workout Session",
                durationMinutes = 60,
                eventType = EventType.DEFAULT,
                colorId = "10",
                energyLevel = EnergyLevel.STEADY,
                preBufferMinutes = 10,
                postBufferMinutes = 15,
                defaultChecklist = listOf(
                    "Fill water bottle",
                    "Charge headphones"
                )
            ),
            EventTemplate(
                id = "tpl_ooo",
                name = "Out of Office",
                defaultTitle = "Out of Office",
                durationMinutes = 480,
                eventType = EventType.OUT_OF_OFFICE,
                colorId = "8",
                energyLevel = EnergyLevel.LOW,
                defaultChecklist = listOf(
                    "Set Gmail auto-responder",
                    "Hand off urgent deadlines"
                )
            )
        )
    }
}
