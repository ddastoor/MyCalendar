package com.example.domain

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import com.example.data.model.CalendarEvent
import java.time.Instant
import java.time.ZoneId

interface AppIntegrationLauncher {
    fun launchMeet(url: String): Boolean
    fun launchMapsDirections(location: String): Boolean
    fun launchRunningLateSms(phoneNumber: String?, eventTitle: String, etaMinutes: Int): Boolean
    fun launchRunningLateEmail(emails: List<String>, eventTitle: String, etaMinutes: Int): Boolean
    fun launchDialer(phoneNumber: String): Boolean
    fun launchDocumentUrl(url: String): Boolean
    fun launchCreateKeepNote(title: String, body: String): Boolean
    fun launchGoogleTasksApp(): Boolean
    fun launchSetPreEventAlarm(event: CalendarEvent, minutesBefore: Int): Boolean
    fun toggleFocusDnd(enable: Boolean): String
}

class AndroidAppIntegrationLauncher(private val context: Context) : AppIntegrationLauncher {

    private fun safeStartActivity(intent: Intent): Boolean {
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    override fun launchMeet(url: String): Boolean {
        val target = if (url.startsWith("http")) url else "https://meet.google.com/new"
        return safeStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
    }

    override fun launchMapsDirections(location: String): Boolean {
        val encoded = Uri.encode(location)
        val mapsUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$encoded")
        return safeStartActivity(Intent(Intent.ACTION_VIEW, mapsUri))
    }

    override fun launchRunningLateSms(
        phoneNumber: String?,
        eventTitle: String,
        etaMinutes: Int
    ): Boolean {
        val smsUri = Uri.parse("smsto:${phoneNumber.orEmpty()}")
        val intent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
            putExtra("sms_body", "Hi! Running about $etaMinutes minutes late for \"$eventTitle\". On my way!")
        }
        return safeStartActivity(intent)
    }

    override fun launchRunningLateEmail(
        emails: List<String>,
        eventTitle: String,
        etaMinutes: Int
    ): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            if (emails.isNotEmpty()) {
                putExtra(Intent.EXTRA_EMAIL, emails.toTypedArray())
            }
            putExtra(Intent.EXTRA_SUBJECT, "Running ~$etaMinutes min late: $eventTitle")
            putExtra(
                Intent.EXTRA_TEXT,
                "Hi everyone,\n\nI'm running about $etaMinutes minutes late for \"$eventTitle\". Please feel free to start and I'll join right away!\n"
            )
        }
        return safeStartActivity(intent)
    }

    override fun launchDialer(phoneNumber: String): Boolean {
        return safeStartActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber")))
    }

    override fun launchDocumentUrl(url: String): Boolean {
        val target = if (url.startsWith("http")) url else "https://docs.google.com/document/create"
        return safeStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
    }

    override fun launchCreateKeepNote(title: String, body: String): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Meeting Notes: $title")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return safeStartActivity(Intent.createChooser(intent, "Open in Google Keep or Notes"))
    }

    override fun launchGoogleTasksApp(): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.tasks")
        if (launchIntent != null && safeStartActivity(launchIntent)) {
            return true
        }
        return safeStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tasks.google.com/")))
    }

    override fun launchSetPreEventAlarm(event: CalendarEvent, minutesBefore: Int): Boolean {
        val alarmMillis = (event.startEpochMillis - minutesBefore * 60_000L)
            .coerceAtLeast(System.currentTimeMillis() + 60_000L)
        val alarmTime = Instant.ofEpochMilli(alarmMillis).atZone(ZoneId.systemDefault()).toLocalTime()
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, alarmTime.hour)
            putExtra(AlarmClock.EXTRA_MINUTES, alarmTime.minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, "${event.title} (in ${minutesBefore}m)")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        return safeStartActivity(intent)
    }

    override fun toggleFocusDnd(enable: Boolean): String {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null && nm.isNotificationPolicyAccessGranted) {
            return runCatching {
                nm.setInterruptionFilter(
                    if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    else NotificationManager.INTERRUPTION_FILTER_ALL
                )
                if (enable) "Focus Do Not Disturb enabled" else "Do Not Disturb turned off"
            }.getOrElse {
                openDndSettings()
                "Opened Do Not Disturb settings"
            }
        }
        openDndSettings()
        return "Grant Do Not Disturb access in System Settings to auto-silence focus blocks"
    }

    private fun openDndSettings() {
        val policyIntent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        if (!safeStartActivity(policyIntent)) {
            safeStartActivity(Intent("android.settings.ZEN_MODE_SETTINGS"))
        }
    }
}
