package de.local.abotracker.model

import java.text.NumberFormat
import java.util.Locale

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Hell"),
    DARK("Dunkel"),
    AMOLED("AMOLED-Schwarz")
}

enum class AccentPreset(val label: String, val seedHex: Long) {
    BLUE("Blau", 0xFF2563EB),
    EMERALD("Smaragd", 0xFF059669),
    VIOLET("Violett", 0xFF7C3AED),
    AMBER("Bernstein", 0xFFD97706),
    ROSE("Koralle", 0xFFE11D48),
    TEAL("Petrol", 0xFF0D9488),
    MONO("Graphit", 0xFF475569)
}

enum class CurrencyOption(val code: String, val symbol: String, val label: String) {
    EUR("EUR", "€", "Euro (€)"),
    USD("USD", "$", "US-Dollar ($)"),
    CHF("CHF", "CHF", "Schweizer Franken (CHF)"),
    GBP("GBP", "£", "Britisches Pfund (£)");

    fun format(amount: Double, masked: Boolean = false): String {
        if (masked) return "••• $symbol"
        val number = NUMBER_FORMAT.get()!!.format(amount)
        return when (this) {
            USD -> "$$number"
            GBP -> "£$number"
            EUR -> "$number €"
            CHF -> "$number CHF"
        }
    }

    companion object {
        // NumberFormat ist teuer zu erzeugen und nicht threadsicher (UI + ReminderWorker)
        private val NUMBER_FORMAT = ThreadLocal.withInitial {
            NumberFormat.getNumberInstance(Locale.GERMANY).apply {
                minimumFractionDigits = 2
                maximumFractionDigits = 2
            }
        }

        private val AMOUNT_PATTERN = Regex("""\d+(\.\d*)?|\.\d+""")

        /**
         * Liest einen eingegebenen Betrag („9,99“, „9.99“, „1.234,56“). Liefert null für alles, was
         * keine nicht-negative Zahl ist – insbesondere auch „NaN“/„Infinity“, die sich nicht als JSON speichern lassen.
         */
        fun parseAmount(raw: String): Double? {
            val text = raw.filterNot { it.isWhitespace() }
            val normalized = when {
                ',' in text && '.' in text ->
                    if (text.lastIndexOf(',') > text.lastIndexOf('.')) text.replace(".", "").replace(',', '.')
                    else text.replace(",", "")
                else -> text.replace(',', '.')
            }
            return if (AMOUNT_PATTERN.matches(normalized)) normalized.toDoubleOrNull() else null
        }
    }
}

enum class SortOption(val label: String) {
    DEADLINE("Kündigungsfrist"),
    RENEWAL("Nächste Abbuchung"),
    PRICE_DESC("Preis (höchster zuerst)"),
    PRICE_ASC("Preis (niedrigster zuerst)"),
    NAME("Name (A–Z)")
}

data class AppSettings(
    // Design & Darstellung
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPreset: AccentPreset = AccentPreset.BLUE,
    val compactMode: Boolean = false,
    val showCategoryColorBar: Boolean = true,
    val showMonthlyEquivalentOnCard: Boolean = true,
    val showNotesPreviewOnCard: Boolean = true,
    val showCancelLinkButton: Boolean = true,
    val showSearchBar: Boolean = true,
    val showCategoryFilterRow: Boolean = true,
    val showQuickTemplates: Boolean = true,
    val showTrialProgressOnCard: Boolean = true,

    // Dashboard & Berechnung
    val currency: CurrencyOption = CurrencyOption.EUR,
    val showDailyCost: Boolean = false,
    val showWeeklyCost: Boolean = false,
    val showYearlyCost: Boolean = true,
    val enableBudgetLimit: Boolean = false,
    val monthlyBudgetLimit: Double = 100.0,
    val enableFreeTrials: Boolean = true,
    val includePaidTrialsInTotals: Boolean = true,
    val includeTrialsInForecast: Boolean = true,
    val enableSharedCosts: Boolean = true,
    val useMyShareInTotals: Boolean = true,
    val enablePriceHistory: Boolean = true,
    val enableTags: Boolean = true,
    val enableContractStartDate: Boolean = true,
    val showSavingsFromCancelled: Boolean = true,
    val defaultAutoRollover: Boolean = true,

    // Statistik-Module (Aktuell & Vorschau)
    val statsShowCategoryBreakdown: Boolean = true,
    val statsShowUpcoming: Boolean = true,
    val statsShowMonthlyForecast: Boolean = true,
    val statsShowPaymentBreakdown: Boolean = true,
    val statsShowTopExpensive: Boolean = true,
    val statsShowSavingsCard: Boolean = true,
    val statsShowTrialSummary: Boolean = true,

    // Statistik-Module (Vergangenheit im Detail)
    val statsShowPastHistoryTab: Boolean = true,
    val pastStatsEstimateWithoutStartDate: Boolean = true,
    val statsPastShowMonthlyChart: Boolean = true,
    val statsPastShowSubRanking: Boolean = true,
    val statsPastShowCategoryBreakdown: Boolean = true,
    val statsPastShowYearlyComparison: Boolean = true,
    val statsPastShowPriceChanges: Boolean = true,

    // Erinnerungen & Fristen
    val notificationsEnabled: Boolean = true,
    val notifyOnDeadline: Boolean = true,
    val notifyOnRenewal: Boolean = true,
    val renewalNotifyDaysBefore: Int = 2,
    val notifyOnTrialEnd: Boolean = true,
    val trialNotifyDaysBefore: Int = 3,
    val defaultNoticePeriodDays: Int = 30,
    val defaultReminderDaysBefore: Int = 7,
    val urgentDeadlineDays: Int = 3,
    val warningDeadlineDays: Int = 14,

    // Privatsphäre & Sicherheit
    val privacyModeBlurPrices: Boolean = false,
    val blockScreenshots: Boolean = false,

    // Sortierung merken
    val defaultSort: SortOption = SortOption.DEADLINE,

    // Eigene Kategorien & Zahlungsmethoden
    val categories: List<CustomCategory> = CustomCategory.DEFAULTS,
    val paymentMethods: List<String> = DEFAULT_PAYMENT_METHODS
) {
    /** true, wenn Summen nur den eigenen Anteil geteilter Abos enthalten sollen. */
    val countMyShareOnly: Boolean get() = enableSharedCosts && useMyShareInTotals

    /** true, wenn vergünstigte Testabos in Summen mitzählen. */
    val countPaidTrials: Boolean get() = enableFreeTrials && includePaidTrialsInTotals

    /** Kategorie zur ID; Abos gelöschter Kategorien landen unter „Sonstiges“. */
    fun categoryFor(id: String): CustomCategory =
        categories.firstOrNull { it.id == id }
            ?: categories.firstOrNull { it.id == CustomCategory.FALLBACK_ID }
            ?: categories.lastOrNull()
            ?: CustomCategory.DEFAULTS.last()

    companion object {
        val DEFAULT_PAYMENT_METHODS = listOf(
            "SEPA-Lastschrift",
            "PayPal",
            "Kreditkarte",
            "Google Pay",
            "Überweisung",
            "Klarna"
        )
    }
}
