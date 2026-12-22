package de.local.abotracker.data

import de.local.abotracker.model.AppSettings
import de.local.abotracker.model.BillingCycle
import de.local.abotracker.model.PausePeriod
import de.local.abotracker.model.PriceHistoryEntry
import de.local.abotracker.model.SubStatus
import de.local.abotracker.model.Subscription
import de.local.abotracker.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicReference

class AppRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()
    private lateinit var repo: AppRepository

    private val full = Subscription(
        id = "id-1", name = "Ümläut; \"Test\"", price = 9.99, cycle = BillingCycle.FOUR_WEEKLY,
        renewalDate = LocalDate.of(2026, 1, 31), noticePeriodDays = 14, reminderDaysBefore = 3,
        categoryId = "gaming", paymentMethod = "PayPal", cancelUrl = "https://example.org", notes = "a\nb",
        tags = listOf("x", "y"), status = SubStatus.PAUSED, autoRollover = false,
        trialStartDate = LocalDate.of(2025, 1, 1), trialEndDate = LocalDate.of(2025, 2, 1), trialPrice = 1.5,
        sharedCount = 3, contractStartDate = LocalDate.of(2025, 1, 1),
        priceHistory = listOf(PriceHistoryEntry(LocalDate.of(2025, 6, 1), 8.0, 9.99)),
        pausePeriods = listOf(
            PausePeriod(LocalDate.of(2025, 3, 1), LocalDate.of(2025, 4, 1)),
            PausePeriod(LocalDate.of(2025, 9, 1))
        )
    )

    @Before
    fun setUp() {
        repo = AppRepository(tmp.root)
    }

    @Test
    fun `Speichern und Laden erhaelt alle Felder`() {
        repo.saveSubscriptions(listOf(full))
        assertEquals(listOf(full), AppRepository(tmp.root).loadSubscriptions())

        val settings = AppSettings(themeMode = ThemeMode.AMOLED, monthlyBudgetLimit = 49.9, paymentMethods = emptyList())
        repo.saveSettings(settings)
        assertEquals(settings, repo.loadSettings())
    }

    @Test
    fun `Laden sieht immer den zuletzt angestossenen Speichervorgang`() {
        repeat(50) { i ->
            repo.saveSubscriptions(listOf(full.copy(name = "v$i")))
            assertEquals("v$i", AppRepository(tmp.root).loadSubscriptions().single().name)
        }
    }

    @Test
    fun `unlesbare Datei wird gesichert statt ueberschrieben`() {
        File(tmp.root, "subscriptions.json").writeText("[{\"name\": \"abgeschn")
        assertTrue(repo.loadSubscriptions().isEmpty())
        assertTrue(File(tmp.root, "subscriptions.json.corrupt").readText().contains("abgeschn"))
    }

    @Test
    fun `fehlgeschlagenes Speichern meldet den Fehler und laesst die alten Daten stehen`() {
        repo.saveSubscriptions(listOf(full))
        val error = AtomicReference<Throwable>()
        repo.saveSubscriptions(listOf(full.copy(price = Double.NaN))) { error.set(it) }
        assertEquals(listOf(full), repo.loadSubscriptions())
        assertNotNull(error.get())
    }

    @Test
    fun `Backup laesst sich wieder importieren`() {
        val settings = AppSettings(compactMode = true)
        assertEquals(FullBackup(listOf(full), settings), repo.importBackupJson(repo.exportFullBackupJson(listOf(full), settings)))
    }

    @Test
    fun `fremde JSON-Datei wird abgelehnt statt als leeres Backup zu gelten`() {
        assertThrows(IllegalArgumentException::class.java) { repo.importBackupJson("""{"foo": 1}""") }
    }

    @Test
    fun `doppelte IDs im Import werden eindeutig gemacht`() {
        val subs = repo.importBackupJson("""[{"id":"a","name":"1"},{"id":"a","name":"2"}]""").subscriptions
        assertEquals(listOf("1", "2"), subs.map { it.name })
        assertEquals(2, subs.map { it.id }.toSet().size)
    }

    @Test
    fun `Backup aus Version 1_1 ohne neue Felder bleibt lesbar`() {
        val old = """{"schemaVersion":3,"subscriptions":[{"id":"a","name":"Alt","price":5,"cycle":"MONTHLY",
            "renewalDate":"2026-01-01","status":"ACTIVE","trialEndDate":null}],"settings":{"currency":"CHF"}}"""
        val backup = repo.importBackupJson(old)
        assertEquals("Alt", backup.subscriptions.single().name)
        assertTrue(backup.subscriptions.single().pausePeriods.isEmpty())
        assertEquals(AppSettings().paymentMethods, backup.settings!!.paymentMethods)
    }

    @Test
    fun `CSV maskiert Sonderzeichen und Formeln`() {
        val csv = repo.exportCsv(listOf(full, full.copy(name = "=1+1")), AppSettings())
        val lines = csv.trim().lines()
        assertEquals(3, lines.size)
        assertTrue(lines[1].startsWith("\"Ümläut; \"\"Test\"\"\";9,99;"))
        assertTrue(lines[2].startsWith("'=1+1;"))
        assertFalse(lines[1].contains("a\nb"))
    }
}
