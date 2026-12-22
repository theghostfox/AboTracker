package de.local.abotracker.worker

import de.local.abotracker.model.AppSettings
import de.local.abotracker.model.SubStatus
import de.local.abotracker.model.Subscription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RemindersTest {
    private val today = LocalDate.of(2026, 3, 10)
    private val settings = AppSettings()
    private fun keys(sub: Subscription, s: AppSettings = settings) = remindersFor(sub, s, today).map { it.key }

    private val active = Subscription(
        id = "a", name = "Abo", price = 10.0, renewalDate = today.plusDays(20), noticePeriodDays = 14, reminderDaysBefore = 7
    )
    private val trial = Subscription(
        id = "t", name = "Test", price = 10.0, status = SubStatus.TRIAL, noticePeriodDays = 1, reminderDaysBefore = 3,
        trialStartDate = today.minusDays(10), trialEndDate = today.plusDays(10), renewalDate = today.plusDays(10)
    )

    @Test
    fun `Frist und Abbuchung`() {
        assertEquals(listOf("a:deadline"), keys(active))
        assertEquals(listOf("a:renewal"), keys(active.copy(renewalDate = today.plusDays(2))))
        assertTrue(keys(active.copy(renewalDate = today.plusDays(100))).isEmpty())
    }

    @Test
    fun `monatlich mit 30 Tagen Frist wird rechtzeitig erinnert`() {
        // Aktuelle Frist ist verpasst, die nächste (05.05. minus 30 Tage) zählt
        val sub = active.copy(renewalDate = LocalDate.of(2026, 4, 5), noticePeriodDays = 30)
        val day = LocalDate.of(2026, 3, 30)
        assertEquals(listOf("a:deadline"), remindersFor(sub, settings, day).map { it.key })
    }

    @Test
    fun `Testphase mit langer Kuendigungsfrist warnt vor der Frist statt erst vor dem Ende`() {
        assertTrue(keys(trial).isEmpty())
        val reminder = remindersFor(trial.copy(noticePeriodDays = 7), settings, today).single()
        assertEquals("t:trialEnd", reminder.key)
        assertTrue(reminder.text, reminder.text.contains("Kündigen bis 13.03.2026"))
    }

    @Test
    fun `Diskret-Modus zeigt keine Betraege`() {
        val sub = active.copy(renewalDate = today.plusDays(1))
        assertTrue(remindersFor(sub, settings, today).single().text.contains("10,00"))
        assertFalse(remindersFor(sub, settings.copy(privacyModeBlurPrices = true), today).single().text.contains("10,00"))
    }

    @Test
    fun `gekuendigte und pausierte Abos erinnern nicht`() {
        val due = active.copy(renewalDate = today)
        assertTrue(keys(due.copy(status = SubStatus.CANCELLED)).isEmpty())
        assertTrue(keys(due.copy(status = SubStatus.PAUSED)).isEmpty())
    }
}
