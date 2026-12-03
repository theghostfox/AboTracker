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

    fun retreat(date: LocalDate): LocalDate = when (this) {
        WEEKLY -> date.minusWeeks(1)
        MONTHLY -> date.minusMonths(1)
        BI_MONTHLY -> date.minusMonths(2)
        QUARTERLY -> date.minusMonths(3)
        SEMI_ANNUAL -> date.minusMonths(6)
        YEARLY -> date.minusYears(1)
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

enum class TrialBillingMode(val label: String, val shortLabel: String) {
    PER_MONTH("Pro Monat", "Monat"),
    ONCE("Einmalig für Testzeit", "einmalig"),
    PER_WEEK("Pro Woche", "Woche"),
    SAME_AS_CYCLE("Wie Normal-Intervall", "Zyklus");

    fun advance(date: LocalDate, regularCycle: BillingCycle): LocalDate = when (this) {
        PER_MONTH -> date.plusMonths(1)
        PER_WEEK -> date.plusWeeks(1)
        SAME_AS_CYCLE -> regularCycle.advance(date)
        ONCE -> date.plusYears(100)
    }

    fun retreat(date: LocalDate, regularCycle: BillingCycle): LocalDate = when (this) {
        PER_MONTH -> date.minusMonths(1)
        PER_WEEK -> date.minusWeeks(1)
        SAME_AS_CYCLE -> regularCycle.retreat(date)
        ONCE -> date.minusYears(100)
    }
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

data class HistoricalCharge(
    val subscription: Subscription,
    val date: LocalDate,
    val amount: Double,
    val isTrialCharge: Boolean,
    val isEstimated: Boolean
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
    // Free / vergünstigte Testphase (auch mehr-monatig)
    val trialStartDate: LocalDate? = null,
    val trialEndDate: LocalDate? = null,
    val trialPrice: Double = 0.0,
    val trialBillingMode: TrialBillingMode = TrialBillingMode.PER_MONTH,
    // Kostenteilung (1 = allein, 2 = 50/50, ...)
    val sharedCount: Int = 1,
    // Start- & Kündigungsdatum sowie Preis-Historie
    val contractStartDate: LocalDate? = null,
    val cancelledDate: LocalDate? = null,
    val priceHistory: List<PriceHistoryEntry> = emptyList()
) {
    fun effectivePrice(useMyShare: Boolean): Double {
        val divisor = if (useMyShare && sharedCount > 1) sharedCount.toDouble() else 1.0
        return price / divisor
    }

    fun effectiveTrialPrice(useMyShare: Boolean): Double {
        val divisor = if (useMyShare && sharedCount > 1) sharedCount.toDouble() else 1.0
        return trialPrice / divisor
    }

    fun isPaidTrial(): Boolean = status == SubStatus.TRIAL && trialPrice > 0.0

    fun trialDurationDays(): Long? {
        val start = trialStartDate ?: contractStartDate ?: return null
        val end = trialEndDate ?: renewalDate
        val days = ChronoUnit.DAYS.between(start, end)
        return if (days > 0) days else null
    }

    fun trialDurationMonthsExact(): Int? {
        val start = trialStartDate ?: contractStartDate ?: return null
        val end = trialEndDate ?: renewalDate
        if (!end.isAfter(start)) return null
        for (m in 1..60) {
            if (start.plusMonths(m.toLong()) == end) return m
        }
        return null
    }

    fun trialDurationMonthsApprox(): Double {
        trialDurationMonthsExact()?.let { return it.toDouble() }
        val days = trialDurationDays() ?: return 1.0
        return (days / 30.4375).coerceAtLeast(0.1)
    }

    fun trialProgress(today: LocalDate = LocalDate.now()): Float? {
        if (status != SubStatus.TRIAL) return null
        val start = trialStartDate ?: contractStartDate ?: return null
        val end = trialEndDate ?: renewalDate
        val total = ChronoUnit.DAYS.between(start, end)
        if (total <= 0) return null
        val elapsed = ChronoUnit.DAYS.between(start, today).coerceIn(0, total)
        return elapsed.toFloat() / total.toFloat()
    }

    fun trialMonthPositionLabel(today: LocalDate = LocalDate.now()): String? {
        val totalMonths = trialDurationMonthsExact() ?: return null
        if (totalMonths < 2) return null
        val start = trialStartDate ?: contractStartDate ?: return null
        val elapsedMonths = ChronoUnit.MONTHS.between(start, today).toInt().coerceIn(0, totalMonths - 1)
        return "Monat ${elapsedMonths + 1} von $totalMonths"
    }

    fun trialMonthlyCost(useMyShare: Boolean): Double {
        if (trialPrice <= 0.0) return 0.0
        val unit = effectiveTrialPrice(useMyShare)
        return when (trialBillingMode) {
            TrialBillingMode.PER_MONTH -> unit
            TrialBillingMode.PER_WEEK -> unit * 52.0 / 12.0
            TrialBillingMode.SAME_AS_CYCLE -> cycle.toMonthly(unit)
            TrialBillingMode.ONCE -> unit / trialDurationMonthsApprox()
        }
    }

    fun trialYearlyCost(useMyShare: Boolean): Double = trialMonthlyCost(useMyShare) * 12.0

    fun monthlyCost(useMyShare: Boolean): Double = cycle.toMonthly(effectivePrice(useMyShare))

    fun yearlyCost(useMyShare: Boolean): Double = cycle.toYearly(effectivePrice(useMyShare))

    /**
     * Aktuelle monatliche Belastung: berücksichtigt aktive Abos und optional vergünstigte Testabos.
     */
    fun currentMonthlyCost(useMyShare: Boolean, includePaidTrials: Boolean): Double = when (status) {
        SubStatus.ACTIVE -> monthlyCost(useMyShare)
        SubStatus.TRIAL -> if (includePaidTrials && trialPrice > 0.0) trialMonthlyCost(useMyShare) else 0.0
        SubStatus.PAUSED, SubStatus.CANCELLED -> 0.0
    }

    fun currentYearlyCost(useMyShare: Boolean, includePaidTrials: Boolean): Double =
        currentMonthlyCost(useMyShare, includePaidTrials) * 12.0

    fun currentDailyCost(useMyShare: Boolean, includePaidTrials: Boolean): Double =
        currentYearlyCost(useMyShare, includePaidTrials) / 365.0

    fun currentWeeklyCost(useMyShare: Boolean, includePaidTrials: Boolean): Double =
        currentYearlyCost(useMyShare, includePaidTrials) / 52.0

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

    /**
     * Nächster Abbuchungstermin während eines mehr-monatigen vergünstigten Testabos (vor trialEndDate).
     */
    fun nextPaidTrialChargeDate(today: LocalDate = LocalDate.now()): LocalDate? {
        if (status != SubStatus.TRIAL || trialPrice <= 0.0) return null
        val tEnd = trialEndDate ?: renewalDate
        val tStart = trialStartDate ?: contractStartDate ?: today
        if (trialBillingMode == TrialBillingMode.ONCE) {
            return if (!tStart.isBefore(today) && tStart.isBefore(tEnd)) tStart else null
        }
        var cursor = tStart
        var guard = 0
        while (cursor.isBefore(today) && cursor.isBefore(tEnd) && guard < 500) {
            cursor = trialBillingMode.advance(cursor, cycle)
            guard++
        }
        return if (cursor.isBefore(tEnd)) cursor else null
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
     * Rekonstruiert den regulären Einzelpreis an einem historischen Datum anhand der Preis-Historie.
     */
    fun priceAtDate(date: LocalDate, useMyShare: Boolean): Double {
        val divisor = if (useMyShare && sharedCount > 1) sharedCount.toDouble() else 1.0
        if (priceHistory.isEmpty()) return price / divisor
        val sorted = priceHistory.sortedBy { it.date }
        var historicalPrice = sorted.first().oldPrice
        for (entry in sorted) {
            if (!date.isBefore(entry.date)) {
                historicalPrice = entry.newPrice
            } else {
                break
            }
        }
        return historicalPrice / divisor
    }

    /**
     * Berechnet die voraussichtlichen Abbuchungen dieses Abos in einem zukünftigen/aktuellen Monat.
     * Unterstützt mehr-monatige vergünstigte Testphasen + nahtlosen Übergang in den Normalpreis.
     */
    fun projectedChargeInMonth(
        month: YearMonth,
        today: LocalDate,
        useMyShare: Boolean,
        includeTrials: Boolean,
        includePaidTrials: Boolean = true
    ): Double {
        if (status == SubStatus.PAUSED || status == SubStatus.CANCELLED) return 0.0

        val startOfMonth = month.atDay(1)
        val endOfMonth = month.atEndOfMonth()
        val effectiveStart = if (startOfMonth.isBefore(today)) today else startOfMonth
        if (effectiveStart.isAfter(endOfMonth)) return 0.0

        var total = 0.0

        if (status == SubStatus.TRIAL) {
            val tEnd = trialEndDate ?: renewalDate
            // 1. Zahlungen während der Testphase (vor tEnd)
            if (includePaidTrials && trialPrice > 0.0) {
                val unitTrial = effectiveTrialPrice(useMyShare)
                val tStart = trialStartDate ?: contractStartDate ?: today
                if (trialBillingMode == TrialBillingMode.ONCE) {
                    if (!tStart.isBefore(effectiveStart) && !tStart.isAfter(endOfMonth) && tStart.isBefore(tEnd)) {
                        total += unitTrial
                    }
                } else {
                    var cursor = tStart
                    var guard = 0
                    while (cursor.isBefore(tEnd) && !cursor.isAfter(endOfMonth) && guard < 500) {
                        if (!cursor.isBefore(effectiveStart)) {
                            total += unitTrial
                        }
                        cursor = trialBillingMode.advance(cursor, cycle)
                        guard++
                    }
                }
            }
            // 2. Reguläre Zahlungen nach Ende der Testphase (ab tEnd)
            if (includeTrials) {
                val unitRegular = effectivePrice(useMyShare)
                var cursor = tEnd
                var guard = 0
                while (!cursor.isAfter(endOfMonth) && guard < 1000) {
                    if (!cursor.isBefore(effectiveStart)) {
                        total += unitRegular
                    }
                    cursor = cycle.advance(cursor)
                    guard++
                }
            }
            return total
        }

        // Aktives Abo
        val unitPrice = effectivePrice(useMyShare)
        var cursor = effectiveRenewalDate(today)
        var guard = 0
        while (!cursor.isAfter(endOfMonth) && guard < 1000) {
            if (!cursor.isBefore(effectiveStart)) {
                total += unitPrice
            }
            cursor = cycle.advance(cursor)
            guard++
        }
        return total
    }

    private fun earlierOf(a: LocalDate, b: LocalDate): LocalDate = if (a.isBefore(b)) a else b

    /**
     * Rekonstruiert alle historischen Abbuchungen dieses Abos im Zeitraum [from, to].
     * Nutzt Vertragsbeginn, Testphasen-Daten, Preis-Historie und Kündigungsdatum.
     */
    fun historicalCharges(
        from: LocalDate,
        to: LocalDate,
        today: LocalDate = LocalDate.now(),
        useMyShare: Boolean = true,
        estimateIfNoStartDate: Boolean = true
    ): List<HistoricalCharge> {
        val upperLimit = earlierOf(to, today)
        if (from.isAfter(upperLimit)) return emptyList()

        val stopDate = when (status) {
            SubStatus.CANCELLED -> {
                val endRef = cancelledDate ?: renewalDate
                earlierOf(upperLimit, endRef)
            }
            else -> upperLimit
        }
        if (from.isAfter(stopDate)) return emptyList()

        val result = mutableListOf<HistoricalCharge>()

        // Fall 1: Exaktes Startdatum (Vertragsbeginn oder Testphasen-Start) vorhanden
        val knownStart = contractStartDate ?: if (status == SubStatus.TRIAL) trialStartDate else null
        if (knownStart != null) {
            if (knownStart.isAfter(stopDate)) return emptyList()

            val hasTrialWindow = (trialStartDate != null || status == SubStatus.TRIAL) &&
                (trialEndDate != null || status == SubStatus.TRIAL)

            if (hasTrialWindow) {
                val tStart = trialStartDate ?: knownStart
                val tEnd = trialEndDate ?: renewalDate

                // 1a. Zahlungen während der Testphase (strikt vor tEnd)
                if (trialPrice > 0.0 && !tStart.isAfter(stopDate)) {
                    val unitTrial = effectiveTrialPrice(useMyShare)
                    if (trialBillingMode == TrialBillingMode.ONCE) {
                        if (!tStart.isBefore(from) && !tStart.isAfter(stopDate)) {
                            result.add(HistoricalCharge(this, tStart, unitTrial, isTrialCharge = true, isEstimated = false))
                        }
                    } else {
                        var cursor = tStart
                        var guard = 0
                        while (cursor.isBefore(tEnd) && !cursor.isAfter(stopDate) && guard < 1000) {
                            if (!cursor.isBefore(from)) {
                                result.add(HistoricalCharge(this, cursor, unitTrial, isTrialCharge = true, isEstimated = false))
                            }
                            cursor = trialBillingMode.advance(cursor, cycle)
                            guard++
                        }
                    }
                }

                // 1b. Reguläre Zahlungen ab tEnd (falls inzwischen aktiv oder danach gekündigt)
                if (status != SubStatus.TRIAL && !tEnd.isAfter(stopDate)) {
                    var cursor = tEnd
                    var guard = 0
                    while (!cursor.isAfter(stopDate) && guard < 1000) {
                        if (!cursor.isBefore(from)) {
                            result.add(
                                HistoricalCharge(
                                    subscription = this,
                                    date = cursor,
                                    amount = priceAtDate(cursor, useMyShare),
                                    isTrialCharge = false,
                                    isEstimated = false
                                )
                            )
                        }
                        cursor = cycle.advance(cursor)
                        guard++
                    }
                }
            } else {
                // Reguläres Abo ab knownStart
                var cursor: LocalDate = knownStart
                var guard = 0
                while (!cursor.isAfter(stopDate) && guard < 1000) {
                    if (!cursor.isBefore(from)) {
                        result.add(
                            HistoricalCharge(
                                subscription = this,
                                date = cursor,
                                amount = priceAtDate(cursor, useMyShare),
                                isTrialCharge = false,
                                isEstimated = false
                            )
                        )
                    }
                    cursor = cycle.advance(cursor)
                    guard++
                }
            }
            return result
        }

        // Fall 2: Kein Startdatum gesetzt -> optional rückwärts vom Verlängerungsdatum schätzen
        if (!estimateIfNoStartDate) return emptyList()

        if (status == SubStatus.TRIAL) {
            if (trialPrice <= 0.0) return emptyList()
            val tEnd = trialEndDate ?: renewalDate
            val unitTrial = effectiveTrialPrice(useMyShare)
            if (trialBillingMode == TrialBillingMode.ONCE) {
                val approxDate = earlierOf(stopDate, tEnd.minusMonths(1))
                if (!approxDate.isBefore(from) && !approxDate.isAfter(stopDate)) {
                    result.add(HistoricalCharge(this, approxDate, unitTrial, isTrialCharge = true, isEstimated = true))
                }
            } else {
                var cursor = trialBillingMode.retreat(tEnd, cycle)
                var guard = 0
                while (!cursor.isBefore(from) && guard < 500) {
                    if (!cursor.isAfter(stopDate)) {
                        result.add(HistoricalCharge(this, cursor, unitTrial, isTrialCharge = true, isEstimated = true))
                    }
                    cursor = trialBillingMode.retreat(cursor, cycle)
                    guard++
                }
            }
            return result.sortedBy { it.date }
        }

        if (status == SubStatus.PAUSED) return emptyList()

        // Rückwärts vom nächsten Verlängerungsdatum gehen
        var cursor = effectiveRenewalDate(today)
        var guard = 0
        while (cursor.isAfter(stopDate) && guard < 1000) {
            cursor = cycle.retreat(cursor)
            guard++
        }
        while (!cursor.isBefore(from) && guard < 2000) {
            if (!cursor.isAfter(stopDate)) {
                result.add(
                    HistoricalCharge(
                        subscription = this,
                        date = cursor,
                        amount = priceAtDate(cursor, useMyShare),
                        isTrialCharge = false,
                        isEstimated = true
                    )
                )
            }
            cursor = cycle.retreat(cursor)
            guard++
        }

        return result.sortedBy { it.date }
    }

    /**
     * Exakte Gesamtausgaben seit Vertragsbeginn (oder null falls kein Startdatum gesetzt).
     */
    fun totalSpentSinceStart(today: LocalDate = LocalDate.now(), useMyShare: Boolean = true): Double? {
        val start = (contractStartDate ?: if (status == SubStatus.TRIAL) trialStartDate else null) ?: return null
        if (start.isAfter(today)) return 0.0
        return historicalCharges(
            from = start,
            to = today,
            today = today,
            useMyShare = useMyShare,
            estimateIfNoStartDate = false
        ).sumOf { it.amount }
    }

    companion object {
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    }
}
