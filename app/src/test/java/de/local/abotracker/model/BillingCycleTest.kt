package de.local.abotracker.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BillingCycleTest {
    private fun d(s: String): LocalDate = LocalDate.parse(s)

    @Test
    fun `Monatsende driftet nicht auf den 28sten`() {
        assertEquals(
            listOf("2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30").map(::d),
            BillingCycle.MONTHLY.occurrencesBetween(d("2026-01-31"), d("2026-01-01"), d("2026-04-30"))
        )
    }

    @Test
    fun `Schaltjahr-Abo kehrt auf den 29 Februar zurueck`() {
        assertEquals(d("2028-02-29"), BillingCycle.YEARLY.firstOnOrAfter(d("2024-02-29"), d("2027-06-01")))
    }

    @Test
    fun `erster Termin ist fuer alle Intervalle und Datumsabstaende korrekt`() {
        val anchors = listOf("2024-02-29", "2025-01-31", "2025-03-31", "2025-06-15", "2025-12-30").map(::d)
        for (cycle in BillingCycle.entries) for (anchor in anchors) for (offset in -900L..900L) {
            val date = anchor.plusDays(offset)
            val n = cycle.firstIndexOnOrAfter(anchor, date)
            val label = "$cycle $anchor -> $date"
            assertFalse(label, cycle.occurrence(anchor, n).isBefore(date))
            assertTrue(label, cycle.occurrence(anchor, n - 1).isBefore(date))
        }
    }

    @Test
    fun `Umrechnung auf Jahr und Monat`() {
        assertEquals(520.0, BillingCycle.WEEKLY.toYearly(10.0), 1e-9)
        assertEquals(130.0, BillingCycle.FOUR_WEEKLY.toYearly(10.0), 1e-9)
        assertEquals(10.0, BillingCycle.MONTHLY.toMonthly(10.0), 1e-9)
        assertEquals(10.0, BillingCycle.QUARTERLY.toMonthly(30.0), 1e-9)
        assertEquals(5.0, BillingCycle.BIENNIAL.toMonthly(120.0), 1e-9)
    }

    @Test
    fun `Betraege werden robust gelesen`() {
        assertEquals(9.99, CurrencyOption.parseAmount("9,99")!!, 1e-9)
        assertEquals(9.99, CurrencyOption.parseAmount(" 9.99 ")!!, 1e-9)
        assertEquals(1234.56, CurrencyOption.parseAmount("1.234,56")!!, 1e-9)
        assertEquals(1234.56, CurrencyOption.parseAmount("1,234.56")!!, 1e-9)
        listOf("", "NaN", "Infinity", "-5", "abc", "1,2,3").forEach { assertEquals(it, null, CurrencyOption.parseAmount(it)) }
    }
}
