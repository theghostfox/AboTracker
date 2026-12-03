package de.local.abotracker.data

import android.content.Context
import de.local.abotracker.model.AccentPreset
import de.local.abotracker.model.AppSettings
import de.local.abotracker.model.BillingCycle
import de.local.abotracker.model.CurrencyOption
import de.local.abotracker.model.CustomCategory
import de.local.abotracker.model.PriceHistoryEntry
import de.local.abotracker.model.SortOption
import de.local.abotracker.model.SubStatus
import de.local.abotracker.model.Subscription
import de.local.abotracker.model.ThemeMode
import de.local.abotracker.model.TrialBillingMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

data class FullBackup(
    val subscriptions: List<Subscription>,
    val settings: AppSettings?
)

class AppRepository(context: Context) {

    private val subsFile = File(context.filesDir, "subscriptions.json")
    private val settingsFile = File(context.filesDir, "settings.json")

    fun loadSubscriptions(): List<Subscription> {
        if (!subsFile.exists()) return emptyList()
        return runCatching { parseSubscriptionsArray(JSONArray(subsFile.readText())) }
            .getOrDefault(emptyList())
    }

    fun saveSubscriptions(items: List<Subscription>) {
        subsFile.writeText(subscriptionsToJsonArray(items).toString(2))
    }

    fun loadSettings(): AppSettings {
        if (!settingsFile.exists()) return AppSettings()
        return runCatching { parseSettingsObject(JSONObject(settingsFile.readText())) }
            .getOrDefault(AppSettings())
    }

    fun saveSettings(settings: AppSettings) {
        settingsFile.writeText(settingsToJsonObject(settings).toString(2))
    }

    fun exportFullBackupJson(items: List<Subscription>, settings: AppSettings): String {
        val root = JSONObject().apply {
            put("schemaVersion", 3)
            put("exportedAt", LocalDate.now().toString())
            put("subscriptions", subscriptionsToJsonArray(items))
            put("settings", settingsToJsonObject(settings))
        }
        return root.toString(2)
    }

    fun importBackupJson(raw: String): FullBackup {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("[")) {
            FullBackup(parseSubscriptionsArray(JSONArray(trimmed)), null)
        } else {
            val root = JSONObject(trimmed)
            val subs = root.optJSONArray("subscriptions")?.let { parseSubscriptionsArray(it) } ?: emptyList()
            val settings = root.optJSONObject("settings")?.let { parseSettingsObject(it) }
            FullBackup(subs, settings)
        }
    }

    fun exportCsv(items: List<Subscription>, settings: AppSettings): String {
        val sb = StringBuilder()
        sb.appendLine("Name;Preis;Testpreis;Test-Abrechnung;Mein Anteil;Intervall;Aktuell Monatlich;Jährlich;Status;Startdatum;Nächste Verlängerung;Kündigungsfrist (Tage);Kündigungs-Deadline;Kategorie;Zahlungsmethode;Geteilt durch;Tags;Kündigungs-Link;Notizen")
        val today = LocalDate.now()
        val useShare = settings.enableSharedCosts && settings.useMyShareInTotals
        items.forEach { s ->
            val catName = settings.categoryFor(s.categoryId).name
            val fields = listOf(
                s.name,
                "%.2f".format(Locale.GERMANY, s.price),
                if (s.status == SubStatus.TRIAL) "%.2f".format(Locale.GERMANY, s.trialPrice) else "",
                if (s.status == SubStatus.TRIAL) s.trialBillingMode.label else "",
                "%.2f".format(Locale.GERMANY, s.effectivePrice(true)),
                s.cycle.label,
                "%.2f".format(Locale.GERMANY, s.currentMonthlyCost(useShare, settings.includePaidTrialsInTotals)),
                "%.2f".format(Locale.GERMANY, s.currentYearlyCost(useShare, settings.includePaidTrialsInTotals)),
                s.status.label,
                s.contractStartDate?.format(Subscription.DATE_FORMAT) ?: "",
                s.effectiveRenewalDate(today).format(Subscription.DATE_FORMAT),
                s.noticePeriodDays.toString(),
                s.cancellationDeadline(today).format(Subscription.DATE_FORMAT),
                catName,
                s.paymentMethod,
                s.sharedCount.toString(),
                s.tags.joinToString(", "),
                s.cancelUrl,
                s.notes.replace("\r\n", " ").replace("\n", " ")
            )
            sb.appendLine(fields.joinToString(";") { escapeCsv(it) })
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(";") || clean.contains("\"") || clean.contains("\n")) {
            "\"$clean\""
        } else {
            clean
        }
    }

    private fun subscriptionsToJsonArray(items: List<Subscription>): JSONArray {
        val arr = JSONArray()
        items.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("price", s.price)
                put("cycle", s.cycle.name)
                put("renewalDate", s.renewalDate.toString())
                put("noticePeriodDays", s.noticePeriodDays)
                put("reminderDaysBefore", s.reminderDaysBefore)
                put("categoryId", s.categoryId)
                put("paymentMethod", s.paymentMethod)
                put("cancelUrl", s.cancelUrl)
                put("notes", s.notes)
                put("tags", JSONArray(s.tags))
                put("status", s.status.name)
                put("autoRollover", s.autoRollover)
                put("trialStartDate", s.trialStartDate?.toString() ?: JSONObject.NULL)
                put("trialEndDate", s.trialEndDate?.toString() ?: JSONObject.NULL)
                put("trialPrice", s.trialPrice)
                put("trialBillingMode", s.trialBillingMode.name)
                put("sharedCount", s.sharedCount)
                put("contractStartDate", s.contractStartDate?.toString() ?: JSONObject.NULL)
                put("cancelledDate", s.cancelledDate?.toString() ?: JSONObject.NULL)
                put("priceHistory", JSONArray().apply {
                    s.priceHistory.forEach { entry ->
                        put(JSONObject().apply {
                            put("date", entry.date.toString())
                            put("oldPrice", entry.oldPrice)
                            put("newPrice", entry.newPrice)
                        })
                    }
                })
            })
        }
        return arr
    }

    private fun parseSubscriptionsArray(arr: JSONArray): List<Subscription> {
        val list = mutableListOf<Subscription>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val tags = mutableListOf<String>()
            o.optJSONArray("tags")?.let { tArr ->
                for (j in 0 until tArr.length()) {
                    val t = tArr.optString(j).trim()
                    if (t.isNotEmpty()) tags.add(t)
                }
            }

            val history = mutableListOf<PriceHistoryEntry>()
            o.optJSONArray("priceHistory")?.let { hArr ->
                for (j in 0 until hArr.length()) {
                    val ho = hArr.getJSONObject(j)
                    val d = runCatching { LocalDate.parse(ho.optString("date")) }.getOrNull()
                    if (d != null) {
                        history.add(
                            PriceHistoryEntry(
                                date = d,
                                oldPrice = ho.optDouble("oldPrice", 0.0),
                                newPrice = ho.optDouble("newPrice", 0.0)
                            )
                        )
                    }
                }
            }

            val trialStart = parseOptionalDate(o, "trialStartDate")
            val trialEnd = parseOptionalDate(o, "trialEndDate")
            val startDate = parseOptionalDate(o, "contractStartDate")
            val cancelledDate = parseOptionalDate(o, "cancelledDate")

            list.add(
                Subscription(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    name = o.optString("name", "Unbenannt"),
                    price = o.optDouble("price", 0.0),
                    cycle = enumOrDefault(o.optString("cycle"), BillingCycle.MONTHLY),
                    renewalDate = runCatching { LocalDate.parse(o.optString("renewalDate")) }
                        .getOrDefault(LocalDate.now().plusMonths(1)),
                    noticePeriodDays = o.optInt("noticePeriodDays", 30).coerceAtLeast(0),
                    reminderDaysBefore = o.optInt("reminderDaysBefore", 7).coerceAtLeast(0),
                    categoryId = o.optString("categoryId").ifBlank {
                        o.optString("category", "other").lowercase()
                    },
                    paymentMethod = o.optString("paymentMethod", ""),
                    cancelUrl = o.optString("cancelUrl", ""),
                    notes = o.optString("notes", ""),
                    tags = tags,
                    status = enumOrDefault(o.optString("status"), SubStatus.ACTIVE),
                    autoRollover = o.optBoolean("autoRollover", true),
                    trialStartDate = trialStart,
                    trialEndDate = trialEnd,
                    trialPrice = o.optDouble("trialPrice", 0.0).coerceAtLeast(0.0),
                    trialBillingMode = enumOrDefault(o.optString("trialBillingMode"), TrialBillingMode.PER_MONTH),
                    sharedCount = o.optInt("sharedCount", 1).coerceAtLeast(1),
                    contractStartDate = startDate,
                    cancelledDate = cancelledDate,
                    priceHistory = history
                )
            )
        }
        return list
    }

    private fun parseOptionalDate(o: JSONObject, key: String): LocalDate? {
        if (!o.has(key) || o.isNull(key)) return null
        val raw = o.optString(key, "").trim()
        if (raw.isEmpty() || raw == "null") return null
        return runCatching { LocalDate.parse(raw) }.getOrNull()
    }

    private fun settingsToJsonObject(s: AppSettings): JSONObject = JSONObject().apply {
        put("themeMode", s.themeMode.name)
        put("accentPreset", s.accentPreset.name)
        put("compactMode", s.compactMode)
        put("showCategoryColorBar", s.showCategoryColorBar)
        put("showMonthlyEquivalentOnCard", s.showMonthlyEquivalentOnCard)
        put("showNotesPreviewOnCard", s.showNotesPreviewOnCard)
        put("showCancelLinkButton", s.showCancelLinkButton)
        put("showSearchBar", s.showSearchBar)
        put("showCategoryFilterRow", s.showCategoryFilterRow)
        put("showQuickTemplates", s.showQuickTemplates)
        put("showTrialProgressOnCard", s.showTrialProgressOnCard)

        put("currency", s.currency.name)
        put("showDailyCost", s.showDailyCost)
        put("showWeeklyCost", s.showWeeklyCost)
        put("showYearlyCost", s.showYearlyCost)
        put("enableBudgetLimit", s.enableBudgetLimit)
        put("monthlyBudgetLimit", s.monthlyBudgetLimit)
        put("enableFreeTrials", s.enableFreeTrials)
        put("includePaidTrialsInTotals", s.includePaidTrialsInTotals)
        put("includeTrialsInForecast", s.includeTrialsInForecast)
        put("enableSharedCosts", s.enableSharedCosts)
        put("useMyShareInTotals", s.useMyShareInTotals)
        put("enablePriceHistory", s.enablePriceHistory)
        put("enableTags", s.enableTags)
        put("enableContractStartDate", s.enableContractStartDate)
        put("showSavingsFromCancelled", s.showSavingsFromCancelled)
        put("defaultAutoRollover", s.defaultAutoRollover)

        put("statsShowCategoryBreakdown", s.statsShowCategoryBreakdown)
        put("statsShowMonthlyForecast", s.statsShowMonthlyForecast)
        put("statsShowPaymentBreakdown", s.statsShowPaymentBreakdown)
        put("statsShowTopExpensive", s.statsShowTopExpensive)
        put("statsShowSavingsCard", s.statsShowSavingsCard)
        put("statsShowTrialSummary", s.statsShowTrialSummary)

        put("statsShowPastHistoryTab", s.statsShowPastHistoryTab)
        put("pastStatsEstimateWithoutStartDate", s.pastStatsEstimateWithoutStartDate)
        put("statsPastShowMonthlyChart", s.statsPastShowMonthlyChart)
        put("statsPastShowSubRanking", s.statsPastShowSubRanking)
        put("statsPastShowCategoryBreakdown", s.statsPastShowCategoryBreakdown)
        put("statsPastShowYearlyComparison", s.statsPastShowYearlyComparison)
        put("statsPastShowPriceChanges", s.statsPastShowPriceChanges)

        put("notificationsEnabled", s.notificationsEnabled)
        put("notifyOnDeadline", s.notifyOnDeadline)
        put("notifyOnRenewal", s.notifyOnRenewal)
        put("renewalNotifyDaysBefore", s.renewalNotifyDaysBefore)
        put("notifyOnTrialEnd", s.notifyOnTrialEnd)
        put("trialNotifyDaysBefore", s.trialNotifyDaysBefore)
        put("defaultNoticePeriodDays", s.defaultNoticePeriodDays)
        put("defaultReminderDaysBefore", s.defaultReminderDaysBefore)
        put("urgentDeadlineDays", s.urgentDeadlineDays)
        put("warningDeadlineDays", s.warningDeadlineDays)

        put("privacyModeBlurPrices", s.privacyModeBlurPrices)
        put("blockScreenshots", s.blockScreenshots)
        put("defaultSort", s.defaultSort.name)

        put("categories", JSONArray().apply {
            s.categories.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("colorHex", c.colorHex)
                })
            }
        })
        put("paymentMethods", JSONArray(s.paymentMethods))
    }

    private fun parseSettingsObject(o: JSONObject): AppSettings {
        val d = AppSettings()
        val categories = mutableListOf<CustomCategory>()
        o.optJSONArray("categories")?.let { arr ->
            for (i in 0 until arr.length()) {
                val co = arr.getJSONObject(i)
                val id = co.optString("id").ifBlank { UUID.randomUUID().toString() }
                val name = co.optString("name").ifBlank { "Kategorie" }
                val color = co.optLong("colorHex", 0xFF546E7A)
                categories.add(CustomCategory(id, name, color))
            }
        }
        val methods = mutableListOf<String>()
        o.optJSONArray("paymentMethods")?.let { arr ->
            for (i in 0 until arr.length()) {
                val m = arr.optString(i).trim()
                if (m.isNotEmpty()) methods.add(m)
            }
        }

        return AppSettings(
            themeMode = enumOrDefault(o.optString("themeMode"), d.themeMode),
            accentPreset = enumOrDefault(o.optString("accentPreset"), d.accentPreset),
            compactMode = o.optBoolean("compactMode", d.compactMode),
            showCategoryColorBar = o.optBoolean("showCategoryColorBar", d.showCategoryColorBar),
            showMonthlyEquivalentOnCard = o.optBoolean("showMonthlyEquivalentOnCard", d.showMonthlyEquivalentOnCard),
            showNotesPreviewOnCard = o.optBoolean("showNotesPreviewOnCard", d.showNotesPreviewOnCard),
            showCancelLinkButton = o.optBoolean("showCancelLinkButton", d.showCancelLinkButton),
            showSearchBar = o.optBoolean("showSearchBar", d.showSearchBar),
            showCategoryFilterRow = o.optBoolean("showCategoryFilterRow", d.showCategoryFilterRow),
            showQuickTemplates = o.optBoolean("showQuickTemplates", d.showQuickTemplates),
            showTrialProgressOnCard = o.optBoolean("showTrialProgressOnCard", d.showTrialProgressOnCard),

            currency = enumOrDefault(o.optString("currency"), d.currency),
            showDailyCost = o.optBoolean("showDailyCost", d.showDailyCost),
            showWeeklyCost = o.optBoolean("showWeeklyCost", d.showWeeklyCost),
            showYearlyCost = o.optBoolean("showYearlyCost", d.showYearlyCost),
            enableBudgetLimit = o.optBoolean("enableBudgetLimit", d.enableBudgetLimit),
            monthlyBudgetLimit = o.optDouble("monthlyBudgetLimit", d.monthlyBudgetLimit),
            enableFreeTrials = o.optBoolean("enableFreeTrials", d.enableFreeTrials),
            includePaidTrialsInTotals = o.optBoolean("includePaidTrialsInTotals", d.includePaidTrialsInTotals),
            includeTrialsInForecast = o.optBoolean("includeTrialsInForecast", d.includeTrialsInForecast),
            enableSharedCosts = o.optBoolean("enableSharedCosts", d.enableSharedCosts),
            useMyShareInTotals = o.optBoolean("useMyShareInTotals", d.useMyShareInTotals),
            enablePriceHistory = o.optBoolean("enablePriceHistory", d.enablePriceHistory),
            enableTags = o.optBoolean("enableTags", d.enableTags),
            enableContractStartDate = o.optBoolean("enableContractStartDate", d.enableContractStartDate),
            showSavingsFromCancelled = o.optBoolean("showSavingsFromCancelled", d.showSavingsFromCancelled),
            defaultAutoRollover = o.optBoolean("defaultAutoRollover", d.defaultAutoRollover),

            statsShowCategoryBreakdown = o.optBoolean("statsShowCategoryBreakdown", d.statsShowCategoryBreakdown),
            statsShowMonthlyForecast = o.optBoolean("statsShowMonthlyForecast", d.statsShowMonthlyForecast),
            statsShowPaymentBreakdown = o.optBoolean("statsShowPaymentBreakdown", d.statsShowPaymentBreakdown),
            statsShowTopExpensive = o.optBoolean("statsShowTopExpensive", d.statsShowTopExpensive),
            statsShowSavingsCard = o.optBoolean("statsShowSavingsCard", d.statsShowSavingsCard),
            statsShowTrialSummary = o.optBoolean("statsShowTrialSummary", d.statsShowTrialSummary),

            statsShowPastHistoryTab = o.optBoolean("statsShowPastHistoryTab", d.statsShowPastHistoryTab),
            pastStatsEstimateWithoutStartDate = o.optBoolean("pastStatsEstimateWithoutStartDate", d.pastStatsEstimateWithoutStartDate),
            statsPastShowMonthlyChart = o.optBoolean("statsPastShowMonthlyChart", d.statsPastShowMonthlyChart),
            statsPastShowSubRanking = o.optBoolean("statsPastShowSubRanking", d.statsPastShowSubRanking),
            statsPastShowCategoryBreakdown = o.optBoolean("statsPastShowCategoryBreakdown", d.statsPastShowCategoryBreakdown),
            statsPastShowYearlyComparison = o.optBoolean("statsPastShowYearlyComparison", d.statsPastShowYearlyComparison),
            statsPastShowPriceChanges = o.optBoolean("statsPastShowPriceChanges", d.statsPastShowPriceChanges),

            notificationsEnabled = o.optBoolean("notificationsEnabled", d.notificationsEnabled),
            notifyOnDeadline = o.optBoolean("notifyOnDeadline", d.notifyOnDeadline),
            notifyOnRenewal = o.optBoolean("notifyOnRenewal", d.notifyOnRenewal),
            renewalNotifyDaysBefore = o.optInt("renewalNotifyDaysBefore", d.renewalNotifyDaysBefore),
            notifyOnTrialEnd = o.optBoolean("notifyOnTrialEnd", d.notifyOnTrialEnd),
            trialNotifyDaysBefore = o.optInt("trialNotifyDaysBefore", d.trialNotifyDaysBefore),
            defaultNoticePeriodDays = o.optInt("defaultNoticePeriodDays", d.defaultNoticePeriodDays),
            defaultReminderDaysBefore = o.optInt("defaultReminderDaysBefore", d.defaultReminderDaysBefore),
            urgentDeadlineDays = o.optInt("urgentDeadlineDays", d.urgentDeadlineDays),
            warningDeadlineDays = o.optInt("warningDeadlineDays", d.warningDeadlineDays),

            privacyModeBlurPrices = o.optBoolean("privacyModeBlurPrices", d.privacyModeBlurPrices),
            blockScreenshots = o.optBoolean("blockScreenshots", d.blockScreenshots),
            defaultSort = enumOrDefault(o.optString("defaultSort"), d.defaultSort),

            categories = if (categories.isNotEmpty()) categories else CustomCategory.DEFAULTS,
            paymentMethods = if (methods.isNotEmpty()) methods else AppSettings.DEFAULT_PAYMENT_METHODS
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T =
        runCatching { enumValueOf<T>(name) }.getOrDefault(default)
}
