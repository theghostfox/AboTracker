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
import de.local.abotracker.data.AppRepository
import de.local.abotracker.model.SubStatus
import de.local.abotracker.model.Subscription
import java.time.LocalDate
import java.time.temporal.ChronoUnit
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

        ensureChannel(applicationContext)
        val today = LocalDate.now()
        val useShare = settings.enableSharedCosts && settings.useMyShareInTotals

        repo.loadSubscriptions().forEach { sub ->
            when (sub.status) {
                SubStatus.TRIAL -> {
                    if (settings.enableFreeTrials && settings.notifyOnTrialEnd) {
                        val daysLeft = sub.daysUntilTrialEnd(today)
                        if (daysLeft != null) {
                            val threshold = maxOf(sub.reminderDaysBefore, settings.trialNotifyDaysBefore).toLong()
                            if (daysLeft in 0..threshold) {
                                val endStr = sub.effectiveRenewalDate(today).format(Subscription.DATE_FORMAT)
                                val afterPrice = settings.currency.format(sub.effectivePrice(useShare))
                                val text = when (daysLeft) {
                                    0L -> "Testphase endet HEUTE ($endStr)! Danach $afterPrice / ${sub.cycle.shortLabel}."
                                    1L -> "Testphase endet MORGEN ($endStr)! Danach $afterPrice / ${sub.cycle.shortLabel}."
                                    else -> "Testphase endet in $daysLeft Tagen ($endStr). Danach $afterPrice."
                                }
                                sendNotification(
                                    applicationContext,
                                    sub.id.hashCode() + 200_000,
                                    "Testphase läuft ab: ${sub.name}",
                                    text
                                )
                            }
                        }
                    }

                    // Zwischen-Abbuchung bei mehr-monatigen vergünstigten Testabos
                    if (settings.enableFreeTrials && settings.notifyOnRenewal && sub.trialPrice > 0.0) {
                        val nextCharge = sub.nextPaidTrialChargeDate(today)
                        if (nextCharge != null) {
                            val daysToCharge = ChronoUnit.DAYS.between(today, nextCharge)
                            if (daysToCharge in 0..settings.renewalNotifyDaysBefore.toLong()) {
                                val trialPriceText = settings.currency.format(sub.effectiveTrialPrice(useShare))
                                val whenStr = when (daysToCharge) {
                                    0L -> "Heute"
                                    1L -> "Morgen"
                                    else -> "In $daysToCharge Tagen"
                                }
                                sendNotification(
                                    applicationContext,
                                    sub.id.hashCode() + 300_000,
                                    "Testabo-Abbuchung: ${sub.name}",
                                    "$whenStr werden $trialPriceText (Testpreis) fällig."
                                )
                            }
                        }
                    }
                }

                SubStatus.ACTIVE -> {
                    if (settings.notifyOnDeadline) {
                        val daysToDeadline = sub.daysUntilDeadline(today)
                        if (daysToDeadline in 0..sub.reminderDaysBefore.toLong()) {
                            val deadlineStr = sub.cancellationDeadline(today).format(Subscription.DATE_FORMAT)
                            val text = when (daysToDeadline) {
                                0L -> "Heute letzte Chance zur Kündigung ($deadlineStr)!"
                                1L -> "Noch 1 Tag bis zur Kündigungsfrist ($deadlineStr)."
                                else -> "Noch $daysToDeadline Tage bis zur Kündigungsfrist ($deadlineStr)."
                            }
                            sendNotification(
                                applicationContext,
                                sub.id.hashCode(),
                                "Kündigungsfrist: ${sub.name}",
                                text
                            )
                        }
                    }

                    if (settings.notifyOnRenewal) {
                        val daysToRenewal = sub.daysUntilRenewal(today)
                        if (daysToRenewal in 0..settings.renewalNotifyDaysBefore.toLong()) {
                            val priceText = settings.currency.format(sub.effectivePrice(useShare))
                            val whenStr = when (daysToRenewal) {
                                0L -> "Heute"
                                1L -> "Morgen"
                                else -> "In $daysToRenewal Tagen"
                            }
                            sendNotification(
                                applicationContext,
                                sub.id.hashCode() + 100_000,
                                "Abbuchung bald: ${sub.name}",
                                "$whenStr werden $priceText fällig."
                            )
                        }
                    }
                }

                else -> Unit
            }
        }

        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "abo_reminders_v1"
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
        fun sendNotification(context: Context, id: Int, title: String, text: String) {
            if (!hasPermission(context)) return
            ensureChannel(context)

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(context).notify(id, notification)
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
