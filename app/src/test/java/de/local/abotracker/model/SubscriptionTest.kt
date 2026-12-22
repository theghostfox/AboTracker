package de.local.abotracker.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SubscriptionTest {
    private fun d(s: String): LocalDate = LocalDate.parse(s)
    private val today = d("2026-03-10")
    private val far = d("2030-01-01")

    private fun sub(renewal: String, status: SubStatus = SubStatus.ACTIVE) =
        Subscription(id = "a", name = "Test", price = 10.0, renewalDate = d(renewal), status = status, noticePeriodDays = 0)

    private fun Subscription.upcoming(to: LocalDate, trials: Boolean = true) =
        upcomingCharges(today, to, today, useMyShare = false, includeTrials = trials)

    private fun Subscription.history(from: String = "2020-01-01", to: LocalDate = today) =
        historicalCharges(d(from), to, today, useMyShare = false)

    // --- Verlängerung & Fristen

    @Test
    fun `Verlaengerungsdatum wird ohne Monatsende-Drift fortgeschrieben`() {
        assertEquals(d("2026-03-31"), sub("2026-01-31").effectiveRenewalDate(today))
        assertEquals(d("2026-01-31"), sub("2026-01-31").copy(autoRollover = false).effectiveRenewalDate(today))
        assertEquals(today, sub("2026-03-10").effectiveRenewalDate(today))
    }

    @Test
    fun `naechste Frist liegt nie in der Vergangenheit, auch wenn die Frist laenger als das Intervall ist`() {
        val s = sub("2026-03-20").copy(noticePeriodDays = 90)
        assertTrue(s.isCurrentDeadlineMissed(today))
        // Verlängerung am 20.06. minus 90 Tage
        assertEquals(d("2026-03-22"), s.nextUpcomingDeadline(today))
        assertEquals(12L, s.daysUntilNextDeadline(today))
    }

    @Test
    fun `erreichbare Frist bleibt unveraendert`() {
        assertEquals(d("2026-03-13"), sub("2026-03-20").copy(noticePeriodDays = 7).nextUpcomingDeadline(today))
    }

    // --- Vorschau

    @Test
    fun `Vorschau enthaelt alle Termine inklusive heute`() {
        assertEquals(
            listOf("2026-03-10", "2026-04-10", "2026-05-10").map(::d),
            sub("2026-01-10").upcoming(d("2026-05-31")).map { it.date }
        )
    }

    @Test
    fun `Testphase geht in der Vorschau in den Normalpreis ueber`() {
        val trial = sub("2026-05-01", SubStatus.TRIAL).copy(
            trialStartDate = d("2026-02-01"), trialEndDate = d("2026-05-01"), trialPrice = 2.0
        )
        val charges = trial.upcoming(d("2026-06-30"))
        assertEquals(listOf(2.0, 10.0, 10.0), charges.map { it.amount })
        assertEquals(listOf("2026-04-01", "2026-05-01", "2026-06-01").map(::d), charges.map { it.date })
        assertEquals(1, trial.upcoming(d("2026-06-30"), trials = false).size)
    }

    @Test
    fun `einmaliger Testpreis zaehlt nur am Starttag`() {
        val trial = sub("2026-05-01", SubStatus.TRIAL).copy(
            trialStartDate = d("2026-03-15"), trialEndDate = d("2026-05-01"),
            trialPrice = 5.0, trialBillingMode = TrialBillingMode.ONCE
        )
        assertEquals(listOf(5.0), trial.upcoming(d("2026-04-30")).map { it.amount })
        assertEquals(d("2026-03-15"), trial.nextPaidTrialChargeDate(today))
        assertEquals(null, trial.nextPaidTrialChargeDate(d("2026-03-16")))
    }

    @Test
    fun `pausierte und gekuendigte Abos haben keine Vorschau`() {
        assertTrue(sub("2026-03-20", SubStatus.PAUSED).upcoming(far).isEmpty())
        assertTrue(sub("2026-03-20", SubStatus.CANCELLED).upcoming(far).isEmpty())
    }

    @Test
    fun `Uebernehmen vor Testende laesst die erste regulaere Zahlung nicht aus`() {
        val trial = sub("2026-03-15", SubStatus.TRIAL).copy(trialStartDate = d("2026-03-01"), trialEndDate = d("2026-03-15"))
        val active = trial.convertedToActive(today)
        assertEquals(SubStatus.ACTIVE, active.status)
        assertEquals(d("2026-03-01"), active.contractStartDate)
        assertEquals(d("2026-03-15"), active.upcoming(d("2026-03-31")).single().date)
    }

    @Test
    fun `Uebernehmen nach Testende rechnet zum naechsten Termin weiter`() {
        val trial = sub("2026-01-31", SubStatus.TRIAL).copy(trialStartDate = d("2026-01-01"), trialEndDate = d("2026-01-31"))
        assertEquals(d("2026-03-31"), trial.convertedToActive(today).renewalDate)
    }

    // --- Vergangenheit

    @Test
    fun `Historie nutzt Vertragsbeginn und Preisverlauf`() {
        val s = sub("2026-04-05").copy(
            contractStartDate = d("2025-12-05"),
            price = 12.0,
            priceHistory = listOf(PriceHistoryEntry(d("2026-02-01"), 10.0, 12.0))
        )
        assertEquals(listOf(10.0, 10.0, 12.0, 12.0), s.history().map { it.amount })
        assertEquals(44.0, s.totalSpentSinceStart(today, false)!!, 1e-9)
        assertFalse(s.history().any { it.isEstimated })
    }

    @Test
    fun `ohne Startdatum wird rueckwaerts ohne Drift geschaetzt`() {
        val charges = sub("2026-03-31").history(from = "2025-12-01")
        assertEquals(listOf("2025-12-31", "2026-01-31", "2026-02-28").map(::d), charges.map { it.date })
        assertTrue(charges.all { it.isEstimated })
    }

    @Test
    fun `Historie endet mit der Kuendigung`() {
        val s = sub("2026-02-01", SubStatus.CANCELLED).copy(
            contractStartDate = d("2025-11-01"), cancelledDate = d("2026-01-15")
        )
        assertEquals(listOf("2025-11-01", "2025-12-01", "2026-01-01").map(::d), s.history().map { it.date })
    }

    @Test
    fun `waehrend einer Pause faellt nichts an, danach wieder`() {
        val running = sub("2026-04-01").copy(contractStartDate = d("2025-10-01"))
        val paused = running.copy(status = SubStatus.PAUSED).withPauseTracking(d("2025-11-15"))
        assertEquals(listOf("2025-10-01", "2025-11-01").map(::d), paused.history().map { it.date })

        val resumed = paused.copy(status = SubStatus.ACTIVE).withPauseTracking(d("2026-02-01"))
        assertEquals(PausePeriod(d("2025-11-15"), d("2026-02-01")), resumed.pausePeriods.single())
        assertEquals(
            listOf("2025-10-01", "2025-11-01", "2026-02-01", "2026-03-01").map(::d),
            resumed.history().map { it.date }
        )
    }

    // --- Preisverlauf

    @Test
    fun `mehrere Preisaenderungen am selben Tag ergeben einen Eintrag`() {
        val changed = sub("2026-04-01").withPrice(99.0, today).withPrice(12.0, today)
        assertEquals(listOf(PriceHistoryEntry(today, 10.0, 12.0)), changed.priceHistory)
        assertTrue(changed.withPrice(10.0, today).priceHistory.isEmpty())
    }

    @Test
    fun `Rundung im Editor erzeugt keine Preisaenderung`() {
        val s = sub("2026-04-01").copy(price = 9.999)
        assertEquals(s, s.withPrice(10.0, today))
    }

    @Test
    fun `Abos geloeschter Kategorien landen unter Sonstiges, nicht in der zuletzt angelegten`() {
        val settings = AppSettings(categories = CustomCategory.DEFAULTS.drop(1) + CustomCategory("x", "Haustiere", 0))
        assertEquals(CustomCategory.FALLBACK_ID, settings.categoryFor("streaming").id)
    }
}
