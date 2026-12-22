package de.local.abotracker.worker

import de.local.abotracker.model.AppSettings
import de.local.abotracker.model.SubStatus
import de.local.abotracker.model.Subscription
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** [key] identifiziert Abo + Art der Erinnerung und dient zugleich als Benachrichtigungs-Tag. */
data class Reminder(val key: String, val title: String, val text: String)

/** Ermittelt alle Erinnerungen, die für [sub] am Tag [today] fällig sind (ohne Android-Abhängigkeiten). */
fun remindersFor(sub: Subscription, settings: AppSettings, today: LocalDate): List<Reminder> = when (sub.status) {
    SubStatus.ACTIVE -> listOfNotNull(
        deadlineReminder(sub, today).takeIf { settings.notifyOnDeadline },
        renewalReminder(sub, settings, today).takeIf { settings.notifyOnRenewal }
    )

    SubStatus.TRIAL -> if (!settings.enableFreeTrials) emptyList() else listOfNotNull(
        trialEndReminder(sub, settings, today).takeIf { settings.notifyOnTrialEnd },
        trialChargeReminder(sub, settings, today).takeIf { settings.notifyOnRenewal }
    )

    SubStatus.PAUSED, SubStatus.CANCELLED -> emptyList()
}

private fun deadlineReminder(sub: Subscription, today: LocalDate): Reminder? {
    val deadline = sub.nextUpcomingDeadline(today)
    val days = ChronoUnit.DAYS.between(today, deadline)
    if (days !in 0..sub.reminderDaysBefore.toLong()) return null
    val date = deadline.format(Subscription.DATE_FORMAT)
    return Reminder(
        key = "${sub.id}:deadline",
        title = "Kündigungsfrist: ${sub.name}",
        text = when (days) {
            0L -> "Heute letzte Chance zur Kündigung ($date)!"
            1L -> "Noch 1 Tag bis zur Kündigungsfrist ($date)."
            else -> "Noch $days Tage bis zur Kündigungsfrist ($date)."
        }
    )
}

private fun renewalReminder(sub: Subscription, settings: AppSettings, today: LocalDate): Reminder? {
    val days = sub.daysUntilRenewal(today)
    if (days !in 0..settings.renewalNotifyDaysBefore.toLong()) return null
    val price = settings.formatPrice(sub.effectivePrice(settings.countMyShareOnly))
    return Reminder(
        key = "${sub.id}:renewal",
        title = "Abbuchung bald: ${sub.name}",
        text = "${relativeDay(days)} werden $price fällig."
    )
}

private fun trialEndReminder(sub: Subscription, settings: AppSettings, today: LocalDate): Reminder? {
    val daysLeft = sub.daysUntilTrialEnd(today) ?: return null
    val daysToDeadline = sub.daysUntilDeadline(today)
    val threshold = maxOf(sub.reminderDaysBefore, settings.trialNotifyDaysBefore).toLong()
    // Auch vor der Kündigungsfrist warnen – bei z. B. 7 Tagen Frist käme eine Warnung kurz vor Testende zu spät
    if (daysLeft !in 0..threshold && daysToDeadline !in 0..threshold) return null

    val end = sub.effectiveRenewalDate(today).format(Subscription.DATE_FORMAT)
    val price = settings.formatPrice(sub.effectivePrice(settings.countMyShareOnly))
    val text = buildString {
        append(
            when (daysLeft) {
                0L -> "Testphase endet HEUTE ($end)!"
                1L -> "Testphase endet MORGEN ($end)!"
                else -> "Testphase endet in $daysLeft Tagen ($end)."
            }
        )
        if (daysToDeadline >= 0 && sub.noticePeriodDays > 0) {
            append(" Kündigen bis ${sub.cancellationDeadline(today).format(Subscription.DATE_FORMAT)}.")
        }
        append(" Danach $price / ${sub.cycle.shortLabel}.")
    }
    return Reminder("${sub.id}:trialEnd", "Testphase läuft ab: ${sub.name}", text)
}

/** Zwischen-Abbuchung bei mehr-monatigen vergünstigten Testabos. */
private fun trialChargeReminder(sub: Subscription, settings: AppSettings, today: LocalDate): Reminder? {
    val next = sub.nextPaidTrialChargeDate(today) ?: return null
    val days = ChronoUnit.DAYS.between(today, next)
    if (days !in 0..settings.renewalNotifyDaysBefore.toLong()) return null
    val price = settings.formatPrice(sub.effectiveTrialPrice(settings.countMyShareOnly))
    return Reminder(
        key = "${sub.id}:trialCharge",
        title = "Testabo-Abbuchung: ${sub.name}",
        text = "${relativeDay(days)} werden $price (Testpreis) fällig."
    )
}

/** Im Diskret-Modus dürfen Beträge auch nicht in Benachrichtigungen auftauchen. */
private fun AppSettings.formatPrice(amount: Double): String =
    currency.format(amount, masked = privacyModeBlurPrices)

private fun relativeDay(days: Long): String = when (days) {
    0L -> "Heute"
    1L -> "Morgen"
    else -> "In $days Tagen"
}
