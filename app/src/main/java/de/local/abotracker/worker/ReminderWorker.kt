package de.local.abotracker.worker

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.local.abotracker.MainActivity
import de.local.abotracker.R
import de.local.abotracker.data.AppRepository
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!hasPermission(applicationContext)) return Result.success()

        val repo = AppRepository(applicationContext)
        val settings = repo.loadSettings()
        if (!settings.notificationsEnabled) return Result.success()

        val today = LocalDate.now()
        val log = SentLog(applicationContext, today)
        repo.loadSubscriptions()
            .flatMap { remindersFor(it, settings, today) }
            .filterNot { it.key in log }
            .forEach { reminder ->
                sendNotification(applicationContext, reminder.key, reminder.title, reminder.text)
                log.add(reminder.key)
            }

        return Result.success()
    }

    /** Merkt sich die heute bereits gezeigten Erinnerungen, damit der 12-Stunden-Takt nicht doppelt meldet. */
    private class SentLog(context: Context, today: LocalDate) {
        private val prefs = context.getSharedPreferences("reminder_log", Context.MODE_PRIVATE)
        private val day = today.toString()
        private val sent: MutableSet<String> =
            if (prefs.getString("day", null) == day) prefs.getStringSet("sent", emptySet()).orEmpty().toMutableSet()
            else mutableSetOf()

        operator fun contains(key: String): Boolean = key in sent

        fun add(key: String) {
            sent.add(key)
            prefs.edit().putString("day", day).putStringSet("sent", sent.toSet()).apply()
        }
    }

    companion object {
        const val CHANNEL_ID = "abo_reminders_v1"
        private const val NOTIFICATION_ID = 1
        private const val WORK_NAME = "abo_tracker_periodic_reminders"

        fun hasPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun ensureChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Abo- & Testphasen-Erinnerungen",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Benachrichtigungen für Kündigungsfristen, Testphasen und Abbuchungen"
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }

        @SuppressLint("MissingPermission")
        fun sendNotification(context: Context, tag: String, title: String, text: String) {
            if (!hasPermission(context)) return
            ensureChannel(context)

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(context).notify(tag, NOTIFICATION_ID, notification)
        }

        fun schedule(context: Context) {
            ensureChannel(context)
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
