package de.local.abotracker.model

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.abs

enum class BillingCycle(
    val label: String,
    val shortLabel: String,
    private val months: Long,
    private val days: Long,
    private val chargesPerYear: Double
) {
    WEEKLY("Wöchentlich", "Woche", 0, 7, 52.0),
    FOUR_WEEKLY("Alle 4 Wochen", "4 Wo.", 0, 28, 13.0),
    MONTHLY("Monatlich", "Monat", 1, 0, 12.0),
    BI_MONTHLY("Alle 2 Monate", "2 Mon.", 2, 0, 6.0),
    QUARTERLY("Vierteljährlich", "Quartal", 3, 0, 4.0),
    SEMI_ANNUAL("Halbjährlich", "Halbjahr", 6, 0, 2.0),
    YEARLY("Jährlich", "Jahr", 12, 0, 1.0),
    BIENNIAL("Alle 2 Jahre", "2 Jahre", 24, 0, 0.5);

    /**
     * n-ter Termin ab [anchor] (n darf negativ sein). Wird bewusst immer vom Ankerdatum aus berechnet:
     * schrittweises Addieren würde aus dem 31.01. über den 28.02. dauerhaft den 28. machen.
     */
    fun occurrence(anchor: LocalDate, n: Long): LocalDate =
        if (months > 0) anchor.plusMonths(months * n) else anchor.plusDays(days * n)

    /** Index des ersten Termins, der am oder nach [date] liegt (auch negativ, falls [date] vor [anchor] liegt). */
    fun firstIndexOnOrAfter(anchor: LocalDate, date: LocalDate): Long {
        val estimate = if (months > 0) {
            Math.floorDiv(ChronoUnit.MONTHS.between(anchor, date), months)
        } else {
            Math.floorDiv(ChronoUnit.DAYS.between(anchor, date), days)
        }
        var n = estimate - 1
        while (occurrence(anchor, n).isBefore(date)) n++
        return n
    }

    fun firstOnOrAfter(anchor: LocalDate, date: LocalDate): LocalDate =
        occurrence(anchor, firstIndexOnOrAfter(anchor, date))

    /** Alle Termine im Zeitraum [from, to] (beide inklusive), aufsteigend sortiert. */
    fun occurrencesBetween(anchor: LocalDate, from: LocalDate, to: LocalDate): List<LocalDate> {
        if (from.isAfter(to)) return emptyList()
        val result = mutableListOf<LocalDate>()
        var n = firstIndexOnOrAfter(anchor, from)
        var date = occurrence(anchor, n)
        while (!date.isAfter(to)) {
            result.add(date)
            n++
            date = occurrence(anchor, n)
        }
        return result
    }

    fun toMonthly(price: Double): Double = toYearly(price) / 12.0

    fun toYearly(price: Double): Double = price * chargesPerYear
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

    /** Zahlungsrhythmus während der Testphase oder null bei einmaliger Zahlung. */
    fun toCycle(regularCycle: BillingCycle): BillingCycle? = when (this) {
        PER_MONTH -> BillingCycle.MONTHLY
        PER_WEEK -> BillingCycle.WEEKLY
        SAME_AS_CYCLE -> regularCycle
        ONCE -> null
    }
}

data class CustomCategory(
    val id: String,
    val name: String,
    val colorHex: Long
) {
    companion object {
        const val FALLBACK_ID = "other"

        val DEFAULTS = listOf(
            CustomCategory("streaming", "Streaming", 0xFFE53935),
            CustomCategory("software", "Software & KI", 0xFF1E88E5),
            CustomCategory("telecom", "Internet & Mobilfunk", 0xFF00897B),
            CustomCategory("fitness", "Fitness & Gesundheit", 0xFF43A047),
            CustomCategory("gaming", "Gaming", 0xFF8E24AA),
            CustomCategory("finance", "Finanzen & Versicherungen", 0xFFFB8C00),
            CustomCategory("news", "Medien & News", 0xFF6D4C41),
            CustomCategory(FALLBACK_ID, "Sonstiges", 0xFF546E7A)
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

/** Zeitraum, in dem ein Abo pausiert war ([end] exklusiv, null = noch pausiert). */
data class PausePeriod(
    val start: LocalDate,
    val end: LocalDate? = null
) {
    fun contains(date: LocalDate): Boolean = !date.isBefore(start) && (end == null || date.isBefore(end))
}

/** Eine einzelne (vergangene oder erwartete) Abbuchung. */
data class Charge(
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
    val priceHistory: List<PriceHistoryEntry> = emptyList(),
    val pausePeriods: List<PausePeriod> = emptyList()
) {
    private fun shareDivisor(useMyShare: Boolean): Double =
        if (useMyShare && sharedCount > 1) sharedCount.toDouble() else 1.0

    fun effectivePrice(useMyShare: Boolean): Double = price / shareDivisor(useMyShare)

    fun effectiveTrialPrice(useMyShare: Boolean): Double = trialPrice / shareDivisor(useMyShare)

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
            TrialBillingMode.ONCE -> unit / trialDurationMonthsApprox()
            else -> (trialBillingMode.toCycle(cycle) ?: cycle).toMonthly(unit)
        }
    }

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

    fun effectiveRenewalDate(today: LocalDate = LocalDate.now()): LocalDate {
        if (status == SubStatus.TRIAL) {
            return trialEndDate ?: renewalDate
        }
        if (status != SubStatus.ACTIVE || !autoRollover || !renewalDate.isBefore(today)) return renewalDate
        return cycle.firstOnOrAfter(renewalDate, today)
    }

    /**
     * Nächster Abbuchungstermin während eines mehr-monatigen vergünstigten Testabos (vor trialEndDate).
     */
    fun nextPaidTrialChargeDate(today: LocalDate = LocalDate.now()): LocalDate? {
        if (status != SubStatus.TRIAL || trialPrice <= 0.0) return null
        val tEnd = trialEndDate ?: renewalDate
        val tStart = trialStartDate ?: contractStartDate ?: today
        val trialCycle = trialBillingMode.toCycle(cycle)
        val next = when {
            !tStart.isBefore(today) -> tStart
            trialCycle == null -> return null
            else -> trialCycle.firstOnOrAfter(tStart, today)
        }
        return next.takeIf { it.isBefore(tEnd) }
    }

    fun cancellationDeadline(today: LocalDate = LocalDate.now()): LocalDate =
        effectiveRenewalDate(today).minusDays(noticePeriodDays.toLong())

    /**
     * Nächster Kündigungstermin, der tatsächlich noch erreichbar ist. Bei Fristen, die länger als das
     * Zahlungsintervall sind (z. B. monatlich mit 90 Tagen), werden entsprechend viele Intervalle übersprungen.
     */
    fun nextUpcomingDeadline(today: LocalDate = LocalDate.now()): LocalDate {
        val current = cancellationDeadline(today)
        if (status != SubStatus.ACTIVE || !current.isBefore(today)) return current
        val notice = noticePeriodDays.toLong()
        return cycle.firstOnOrAfter(renewalDate, today.plusDays(notice)).minusDays(notice)
    }

    fun daysUntilNextDeadline(today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, nextUpcomingDeadline(today))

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
        val divisor = shareDivisor(useMyShare)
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
     * Ermittelt die voraussichtlichen Abbuchungen dieses Abos im Zeitraum [from, to] (frühestens ab [today]).
     * Unterstützt mehr-monatige vergünstigte Testphasen + nahtlosen Übergang in den Normalpreis.
     */
    fun upcomingCharges(
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
        useMyShare: Boolean,
        includeTrials: Boolean,
        includePaidTrials: Boolean = true
    ): List<Charge> {
        if (status == SubStatus.PAUSED || status == SubStatus.CANCELLED) return emptyList()
        val start = laterOf(from, today)
        if (start.isAfter(to)) return emptyList()
        val unitPrice = effectivePrice(useMyShare)

        if (status == SubStatus.ACTIVE) {
            return regularCharges(renewalDate, start, to) { unitPrice }
        }

        val tEnd = trialEndDate ?: renewalDate
        val duringTrial = if (includePaidTrials) {
            trialCharges(trialStartDate ?: contractStartDate ?: today, tEnd, start, to, useMyShare)
        } else emptyList()
        val afterTrial = if (includeTrials) regularCharges(tEnd, start, to) { unitPrice } else emptyList()
        return duringTrial + afterTrial
    }

    private fun earlierOf(a: LocalDate, b: LocalDate): LocalDate = if (a.isBefore(b)) a else b

    private fun laterOf(a: LocalDate, b: LocalDate): LocalDate = if (a.isAfter(b)) a else b

    /** Reguläre Zahlungen im Zeitraum [from, to], frühestens ab [anchor], zum jeweils von [unitPrice] gelieferten Preis. */
    private fun regularCharges(
        anchor: LocalDate,
        from: LocalDate,
        to: LocalDate,
        unitPrice: (LocalDate) -> Double
    ): List<Charge> =
        cycle.occurrencesBetween(anchor, laterOf(anchor, from), to).map { date ->
            Charge(this, date, unitPrice(date), isTrialCharge = false, isEstimated = false)
        }

    /** Testpreis-Zahlungen im Zeitraum [from, to] ab [tStart], strikt vor [tEnd]. */
    private fun trialCharges(
        tStart: LocalDate,
        tEnd: LocalDate,
        from: LocalDate,
        to: LocalDate,
        useMyShare: Boolean
    ): List<Charge> {
        if (trialPrice <= 0.0) return emptyList()
        val start = laterOf(tStart, from)
        val end = earlierOf(to, tEnd.minusDays(1))
        val trialCycle = trialBillingMode.toCycle(cycle)
        val dates = when {
            start.isAfter(end) -> emptyList()
            trialCycle != null -> trialCycle.occurrencesBetween(tStart, start, end)
            start == tStart -> listOf(tStart)
            else -> emptyList()
        }
        val unit = effectiveTrialPrice(useMyShare)
        return dates.map { Charge(this, it, unit, isTrialCharge = true, isEstimated = false) }
    }

    /**
     * Rekonstruiert alle historischen Abbuchungen dieses Abos im Zeitraum [from, to], aufsteigend nach Datum.
     * Nutzt Vertragsbeginn, Testphasen-Daten, Preis-Historie, Pausen und Kündigungsdatum.
     */
    fun historicalCharges(
        from: LocalDate,
        to: LocalDate,
        today: LocalDate = LocalDate.now(),
        useMyShare: Boolean = true,
        estimateIfNoStartDate: Boolean = true
    ): List<Charge> {
        var stopDate = earlierOf(to, today)
        if (status == SubStatus.CANCELLED) stopDate = earlierOf(stopDate, cancelledDate ?: renewalDate)
        if (from.isAfter(stopDate)) return emptyList()

        val knownStart = contractStartDate ?: trialStartDate.takeIf { status == SubStatus.TRIAL }
        val charges = when {
            knownStart != null -> knownCharges(knownStart, from, stopDate, useMyShare)
            estimateIfNoStartDate -> estimatedCharges(from, stopDate, today, useMyShare)
            else -> emptyList()
        }
        return if (pausePeriods.isEmpty()) charges
        else charges.filterNot { charge -> pausePeriods.any { it.contains(charge.date) } }
    }

    /** Fall 1: Exaktes Startdatum (Vertragsbeginn oder Testphasen-Start) vorhanden. */
    private fun knownCharges(
        knownStart: LocalDate,
        from: LocalDate,
        stopDate: LocalDate,
        useMyShare: Boolean
    ): List<Charge> {
        val historicalPrice = { date: LocalDate -> priceAtDate(date, useMyShare) }
        val hasTrialWindow = status == SubStatus.TRIAL || (trialStartDate != null && trialEndDate != null)
        if (!hasTrialWindow) return regularCharges(knownStart, from, stopDate, historicalPrice)

        val tEnd = trialEndDate ?: renewalDate
        val duringTrial = trialCharges(trialStartDate ?: knownStart, tEnd, from, stopDate, useMyShare)
        // Reguläre Zahlungen ab tEnd (falls inzwischen aktiv oder danach gekündigt)
        val afterTrial = if (status != SubStatus.TRIAL) regularCharges(tEnd, from, stopDate, historicalPrice) else emptyList()
        return duringTrial + afterTrial
    }

    /** Fall 2: Kein Startdatum gesetzt -> rückwärts vom Verlängerungs- bzw. Testende-Datum schätzen. */
    private fun estimatedCharges(
        from: LocalDate,
        stopDate: LocalDate,
        today: LocalDate,
        useMyShare: Boolean
    ): List<Charge> = when (status) {
        SubStatus.TRIAL -> {
            val tEnd = trialEndDate ?: renewalDate
            val trialCycle = trialBillingMode.toCycle(cycle)
            val dates = when {
                trialPrice <= 0.0 -> emptyList()
                trialCycle != null -> trialCycle.occurrencesBetween(tEnd, from, earlierOf(stopDate, tEnd.minusDays(1)))
                else -> listOf(earlierOf(stopDate, tEnd.minusMonths(1))).filterNot { it.isBefore(from) }
            }
            val unit = effectiveTrialPrice(useMyShare)
            dates.map { Charge(this, it, unit, isTrialCharge = true, isEstimated = true) }
        }

        // Pausenbeginn unbekannt -> keine sinnvolle Schätzung möglich
        SubStatus.PAUSED -> if (pausePeriods.isEmpty()) emptyList() else estimatedRegular(from, stopDate, today, useMyShare)

        SubStatus.ACTIVE, SubStatus.CANCELLED -> estimatedRegular(from, stopDate, today, useMyShare)
    }

    private fun estimatedRegular(from: LocalDate, stopDate: LocalDate, today: LocalDate, useMyShare: Boolean): List<Charge> =
        cycle.occurrencesBetween(renewalDate, from, earlierOf(stopDate, effectiveRenewalDate(today))).map { date ->
            Charge(this, date, priceAtDate(date, useMyShare), isTrialCharge = false, isEstimated = true)
        }

    /** Übernimmt ein (Test-)Abo als aktiv. Die erste reguläre Zahlung ist am Ende der Testphase fällig. */
    fun convertedToActive(today: LocalDate = LocalDate.now()): Subscription {
        val end = trialEndDate ?: renewalDate
        return copy(
            status = SubStatus.ACTIVE,
            renewalDate = if (end.isBefore(today)) cycle.firstOnOrAfter(end, today) else end,
            contractStartDate = contractStartDate ?: trialStartDate ?: today
        )
    }

    /** Öffnet bzw. schließt den aktuellen Pausen-Zeitraum passend zum Status. */
    fun withPauseTracking(today: LocalDate = LocalDate.now()): Subscription {
        val open = pausePeriods.any { it.end == null }
        return when {
            status == SubStatus.PAUSED && !open -> copy(pausePeriods = pausePeriods + PausePeriod(today))
            status != SubStatus.PAUSED && open -> copy(
                pausePeriods = pausePeriods
                    .map { if (it.end == null) it.copy(end = today) else it }
                    .filterNot { it.start == it.end }
            )
            else -> this
        }
    }

    /**
     * Setzt einen neuen Preis und protokolliert ihn. Mehrere Änderungen am selben Tag
     * (z. B. Tippfehler korrigiert) werden zu einem Eintrag zusammengefasst.
     */
    fun withPrice(newPrice: Double, today: LocalDate = LocalDate.now(), logHistory: Boolean = true): Subscription {
        // Der Editor zeigt 2 Nachkommastellen -> reine Rundungsdifferenzen sind keine Preisänderung
        if (abs(price - newPrice) < 0.005) return this
        if (!logHistory) return copy(price = newPrice)
        val sameDay = priceHistory.lastOrNull()?.takeIf { it.date == today }
        val base = if (sameDay != null) priceHistory.dropLast(1) else priceHistory
        val oldPrice = sameDay?.oldPrice ?: price
        val history = if (abs(oldPrice - newPrice) < 0.005) base else base + PriceHistoryEntry(today, oldPrice, newPrice)
        return copy(price = newPrice, priceHistory = history)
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
