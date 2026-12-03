package de.local.abotracker.model

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

enum class BillingCycle(val label: String, val shortLabel: String) {
    WEEKLY("Wöchentlich", "Woche"),
    MONTHLY("Monatlich", "Monat"),
    BI_MONTHLY("Alle 2 Monate", "2 Mon."),
    QUARTERLY("Vierteljährlich", "Quartal"),
    SEMI_ANNUAL("Halbjährlich", "Halbjahr"),
    YEARLY("Jährlich", "Jahr");

    fun advance(date: LocalDate): LocalDate = when (this) {
        WEEKLY -> date.plusWeeks(1)
        MONTHLY -> date.plusMonths(1)
        BI_MONTHLY -> date.plusMonths(2)
        QUARTERLY -> date.plusMonths(3)
        SEMI_ANNUAL -> date.plusMonths(6)
        YEARLY -> date.plusYears(1)
    }

    fun toMonthly(price: Double): Double = when (this) {
        WEEKLY -> price * 52.0 / 12.0
        MONTHLY -> price
        BI_MONTHLY -> price / 2.0
        QUARTERLY -> price / 3.0
        SEMI_ANNUAL -> price / 6.0
        YEARLY -> price / 12.0
    }

    fun toYearly(price: Double): Double = when (this) {
        WEEKLY -> price * 52.0
        MONTHLY -> price * 12.0
        BI_MONTHLY -> price * 6.0
        QUARTERLY -> price * 4.0
        SEMI_ANNUAL -> price * 2.0
        YEARLY -> price
    }
}

enum class SubStatus(val label: String) {
    ACTIVE("Aktiv"),
    TRIAL("Testphase"),
    PAUSED("Pausiert"),
    CANCELLED("Gekündigt")
}

data class CustomCategory(
    val id: String,
    val name: String,
    val colorHex: Long
) {
    companion object {
        val DEFAULTS = listOf(
            CustomCategory("streaming", "Streaming", 0xFFE53935),
            CustomCategory("software", "Software & KI", 0xFF1E88E5),
            CustomCategory("telecom", "Internet & Mobilfunk", 0xFF00897B),
            CustomCategory("fitness", "Fitness & Gesundheit", 0xFF43A047),
            CustomCategory("gaming", "Gaming", 0xFF8E24AA),
            CustomCategory("finance", "Finanzen & Versicherungen", 0xFFFB8C00),
            CustomCategory("news", "Medien & News", 0xFF6D4C41),
            CustomCategory("other", "Sonstiges", 0xFF546E7A)
        )

        val PALETTE = listOf(
            0xFFE53935L, 0xFFD81B60L, 0xFF8E24AAL, 0xFF5E35B1L,
            0xFF1E88E5L, 0xFF039BE5L, 0xFF00897BL, 0xFF43A047L,
            0xFF7CB342L, 0xFFFB8C00L, 0xFFF4511EL, 0xFF6D4C41L,
            0xFF546E7AL, 0xFF3949ABL
        )
    }
}

data class PriceHistoryEntry(
    val date: LocalDate,
    val oldPrice: Double,
    val newPrice: Double
)

data class Subscription(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val price: Double,
    val cycle: BillingCycle = BillingCycle.MONTHLY,
    val renewalDate: LocalDate = LocalDate.now().plusMonths(1),
    val noticePeriodDays: Int = 30,
    val reminderDaysBefore: Int = 7,
    val categoryId: String = "other",
    val paymentMethod: String = "",
    val cancelUrl: String = "",
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val status: SubStatus = SubStatus.ACTIVE,
    val autoRollover: Boolean = true,
    // Free Trial / Testphase
    val trialEndDate: LocalDate? = null,
    val trialPrice: Double = 0.0,
    // Kostenteilung (1 = allein, 2 = 50/50, 4 = 1/4 usw.)
    val sharedCount: Int = 1,
    // Optionales Startdatum & Preis-Historie
    val contractStartDate: LocalDate? = null,
    val priceHistory: List<PriceHistoryEntry> = emptyList()
) {
    fun effectivePrice(useMyShare: Boolean): Double {
        val divisor = if (useMyShare && sharedCount > 1) sharedCount.toDouble() else 1.0
        return price / divisor
    }

    fun monthlyCost(useMyShare: Boolean): Double = cycle.toMonthly(effectivePrice(useMyShare))

    fun yearlyCost(useMyShare: Boolean): Double = cycle.toYearly(effectivePrice(useMyShare))

    fun dailyCost(useMyShare: Boolean): Double = yearlyCost(useMyShare) / 365.0

    fun weeklyCost(useMyShare: Boolean): Double = yearlyCost(useMyShare) / 52.0

    fun effectiveRenewalDate(today: LocalDate = LocalDate.now()): LocalDate {
        if (status == SubStatus.TRIAL) {
            return trialEndDate ?: renewalDate
        }
        if (status != SubStatus.ACTIVE || !autoRollover) return renewalDate
        var date = renewalDate
        var guard = 0
        while (date.isBefore(today) && guard < 1000) {
            date = cycle.advance(date)
            guard++
        }
        return date
    }

    fun cancellationDeadline(today: LocalDate = LocalDate.now()): LocalDate {
        val base = effectiveRenewalDate(today)
        return base.minusDays(noticePeriodDays.toLong())
    }

    fun nextUpcomingDeadline(today: LocalDate = LocalDate.now()): LocalDate {
        val current = cancellationDeadline(today)
        return if (current.isBefore(today) && status == SubStatus.ACTIVE) {
            cycle.advance(effectiveRenewalDate(today)).minusDays(noticePeriodDays.toLong())
        } else {
            current
        }
    }

    fun daysUntilRenewal(today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, effectiveRenewalDate(today))

    fun daysUntilDeadline(today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, cancellationDeadline(today))

    fun daysUntilTrialEnd(today: LocalDate = LocalDate.now()): Long? {
        if (status != SubStatus.TRIAL) return null
        val end = trialEndDate ?: renewalDate
        return ChronoUnit.DAYS.between(today, end)
    }

    fun isCurrentDeadlineMissed(today: LocalDate = LocalDate.now()): Boolean =
        (status == SubStatus.ACTIVE || status == SubStatus.TRIAL) && daysUntilDeadline(today) < 0

    /**
     * Berechnet die voraussichtlichen Abbuchungen dieses Abos in einem bestimmten Monat (Jahr/Monat).
     */
    fun projectedChargeInMonth(
        month: YearMonth,
        today: LocalDate,
        useMyShare: Boolean,
        includeTrials: Boolean
    ): Double {
        if (status == SubStatus.PAUSED || status == SubStatus.CANCELLED) return 0.0
        if (status == SubStatus.TRIAL && !includeTrials) return 0.0

        val startOfMonth = month.atDay(1)
        val endOfMonth = month.atEndOfMonth()
        val unitPrice = effectivePrice(useMyShare)

        var cursor = effectiveRenewalDate(today)
        var total = 0.0
        var guard = 0
        while (!cursor.isAfter(endOfMonth) && guard < 1000) {
            if (!cursor.isBefore(startOfMonth)) {
                total += unitPrice
            }
            cursor = cycle.advance(cursor)
            guard++
        }
        return total
    }

    /**
     * Grobe Schätzung der Gesamtausgaben seit Vertragsbeginn.
     */
    fun estimatedTotalSpent(today: LocalDate = LocalDate.now(), useMyShare: Boolean = true): Double? {
        val start = contractStartDate ?: return null
        if (start.isAfter(today)) return 0.0
        val days = ChronoUnit.DAYS.between(start, today).coerceAtLeast(0)
        return (days / 365.0) * yearlyCost(useMyShare)
    }

    companion object {
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    }
}
