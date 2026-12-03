package de.local.abotracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.local.abotracker.model.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private enum class StatsSubTab(val label: String) {
    OVERVIEW("Aktuell & Vorschau"),
    PAST("Vergangenheit")
}

private enum class PastRange(val label: String) {
    MONTHS_3("3 Monate"),
    MONTHS_6("6 Monate"),
    MONTHS_12("12 Monate"),
    THIS_YEAR("Dieses Jahr"),
    LAST_YEAR("Letztes Jahr"),
    ALL_TIME("Gesamt")
}

@Composable
fun StatisticsScreen(
    subscriptions: List<Subscription>,
    settings: AppSettings,
    privacyRevealed: Boolean,
    onEnableContractStartDate: () -> Unit
) {
    var selectedSubTab by remember { mutableStateOf(StatsSubTab.OVERVIEW) }
    val showPastTab = settings.statsShowPastHistoryTab
    if (!showPastTab && selectedSubTab == StatsSubTab.PAST) {
        selectedSubTab = StatsSubTab.OVERVIEW
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (showPastTab) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatsSubTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedSubTab == tab,
                        onClick = { selectedSubTab = tab },
                        label = { Text(tab.label) },
                        leadingIcon = {
                            Icon(
                                if (tab == StatsSubTab.OVERVIEW) Icons.Default.TrendingUp else Icons.Default.History,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        when (selectedSubTab) {
            StatsSubTab.OVERVIEW -> CurrentAndForecastStats(
                subscriptions = subscriptions,
                settings = settings,
                privacyRevealed = privacyRevealed
            )

            StatsSubTab.PAST -> PastDetailStatistics(
                subscriptions = subscriptions,
                settings = settings,
                privacyRevealed = privacyRevealed,
                onEnableContractStartDate = onEnableContractStartDate
            )
        }
    }
}

@Composable
private fun CurrentAndForecastStats(
    subscriptions: List<Subscription>,
    settings: AppSettings,
    privacyRevealed: Boolean
) {
    val today = LocalDate.now()
    val masked = settings.privacyModeBlurPrices && !privacyRevealed
    val useShare = settings.enableSharedCosts && settings.useMyShareInTotals
    val includePaidTrials = settings.enableFreeTrials && settings.includePaidTrialsInTotals
    val cur = settings.currency

    val activeSubs = remember(subscriptions) { subscriptions.filter { it.status == SubStatus.ACTIVE } }
    val trialSubs = remember(subscriptions) { subscriptions.filter { it.status == SubStatus.TRIAL } }
    val paidTrialSubs = remember(trialSubs) { trialSubs.filter { it.trialPrice > 0.0 } }
    val cancelledSubs = remember(subscriptions) { subscriptions.filter { it.status == SubStatus.CANCELLED } }

    val countedSubs = remember(activeSubs, paidTrialSubs, includePaidTrials) {
        if (includePaidTrials) activeSubs + paidTrialSubs else activeSubs
    }

    val totalMonthly = countedSubs.sumOf { it.currentMonthlyCost(useShare, includePaidTrials) }
    val totalYearly = totalMonthly * 12.0
    val avgMonthly = if (countedSubs.isNotEmpty()) totalMonthly / countedSubs.size else 0.0

    val sharedSavingsYearly = if (settings.enableSharedCosts) {
        countedSubs.sumOf {
            it.currentYearlyCost(false, includePaidTrials) - it.currentYearlyCost(true, includePaidTrials)
        }
    } else 0.0

    val cancelledSavingsYearly = cancelledSubs.sumOf { it.yearlyCost(useShare) }

    val categoryStats = remember(countedSubs, settings.categories, useShare, includePaidTrials) {
        countedSubs
            .groupBy { it.categoryId }
            .map { (catId, list) ->
                val cat = settings.categoryFor(catId)
                Triple(cat, list.sumOf { it.currentMonthlyCost(useShare, includePaidTrials) }, list.size)
            }
            .sortedByDescending { it.second }
    }

    val paymentStats = remember(countedSubs, useShare, includePaidTrials) {
        countedSubs
            .groupBy { it.paymentMethod.ifBlank { "Nicht angegeben" } }
            .map { (method, list) ->
                Triple(method, list.sumOf { it.currentMonthlyCost(useShare, includePaidTrials) }, list.size)
            }
            .sortedByDescending { it.second }
    }

    val forecastMonths = remember(subscriptions, useShare, settings.includeTrialsInForecast, includePaidTrials) {
        val currentYm = YearMonth.from(today)
        (0 until 12).map { offset ->
            val ym = currentYm.plusMonths(offset.toLong())
            val amount = subscriptions.sumOf {
                it.projectedChargeInMonth(ym, today, useShare, settings.includeTrialsInForecast, includePaidTrials)
            }
            ym to amount
        }
    }
    val forecastTotal12M = forecastMonths.sumOf { it.second }

    val topExpensive = remember(countedSubs, useShare, includePaidTrials) {
        countedSubs.sortedByDescending { it.currentMonthlyCost(useShare, includePaidTrials) }.take(5)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Aktueller Kosten-Überblick", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricColumn("Monatlich", cur.format(totalMonthly, masked))
                        MetricColumn("Jährlich", cur.format(totalYearly, masked))
                        MetricColumn("Ø pro Abo", cur.format(avgMonthly, masked))
                    }
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricColumn("Laufend", "${countedSubs.size}")
                        MetricColumn("Täglich", cur.format(totalYearly / 365.0, masked))
                        MetricColumn("Wöchentlich", cur.format(totalYearly / 52.0, masked))
                    }
                }
            }
        }

        if (settings.enableFreeTrials && settings.statsShowTrialSummary && trialSubs.isNotEmpty()) {
            val currentTrialMonthly = trialSubs.sumOf { it.trialMonthlyCost(useShare) }
            val afterTrialMonthly = trialSubs.sumOf { it.monthlyCost(useShare) }
            val diffMonthly = (afterTrialMonthly - currentTrialMonthly).coerceAtLeast(0.0)
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Timer, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Laufende Testphasen (${trialSubs.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        if (currentTrialMonthly > 0.0) {
                            Text(
                                text = "Aktuell im Testpreis: ${cur.format(currentTrialMonthly, masked)} / Monat",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "Nach Ablauf (falls nicht gekündigt): ${cur.format(afterTrialMonthly, masked)} / Monat (+${cur.format(diffMonthly, masked)}/M bzw. +${cur.format(diffMonthly * 12, masked)}/Jahr).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (settings.statsShowSavingsCard && (cancelledSavingsYearly > 0.0 || sharedSavingsYearly > 0.0)) {
            item {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Savings, null, tint = Color(0xFF15803D))
                            Text("Deine Ersparnis", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        if (cancelledSavingsYearly > 0.0) {
                            Text(
                                text = "Durch ${cancelledSubs.size} gekündigte Abo(s): ${cur.format(cancelledSavingsYearly, masked)} / Jahr",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (sharedSavingsYearly > 0.0) {
                            Text(
                                text = "Durch Kostenteilung: ${cur.format(sharedSavingsYearly, masked)} / Jahr",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        if (settings.statsShowCategoryBreakdown) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Ausgaben nach Kategorie", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (categoryStats.isEmpty()) {
                            Text("Keine laufenden Kosten vorhanden.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            categoryStats.forEach { (cat, monthly, count) ->
                                val pct = if (totalMonthly > 0) (monthly / totalMonthly).toFloat() else 0f
                                CategoryProgressRow(
                                    name = "${cat.name} ($count)",
                                    colorHex = cat.colorHex,
                                    amountText = "${cur.format(monthly, masked)} (${(pct * 100).toInt()}%)",
                                    progress = pct
                                )
                            }
                        }
                    }
                }
            }
        }

        if (settings.statsShowMonthlyForecast) {
            val maxMonth = forecastMonths.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("12-Monats-Abbuchungsvorschau", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = cur.format(forecastTotal12M, masked),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "Reale Fälligkeiten inkl. Testpreis-Übergängen & Jahresspitzen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        forecastMonths.forEach { (ym, amount) ->
                            val ratio = (amount / maxMonth).toFloat().coerceIn(0f, 1f)
                            val monthName = ym.month.getDisplayName(TextStyle.SHORT, Locale.GERMANY)
                            val isPeak = amount >= maxMonth * 0.85 && amount > totalMonthly * 1.25
                            MonthlyBarRow(
                                label = "$monthName ${ym.year % 100}",
                                amountText = cur.format(amount, masked),
                                ratio = ratio,
                                highlightError = isPeak
                            )
                        }
                    }
                }
            }
        }

        if (settings.statsShowPaymentBreakdown && paymentStats.isNotEmpty()) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Nach Zahlungsmethode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        paymentStats.forEach { (method, monthly, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("$method ($count)", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${cur.format(monthly, masked)} / Monat",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (settings.statsShowTopExpensive && topExpensive.isNotEmpty()) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Teuerste laufende Abos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        topExpensive.forEachIndexed { index, sub ->
                            val mCost = sub.currentMonthlyCost(useShare, includePaidTrials)
                            val tagSuffix = if (sub.status == SubStatus.TRIAL) " (Test)" else ""
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}. ${sub.name}$tagSuffix",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${cur.format(mCost, masked)}/M (${cur.format(mCost * 12, masked)}/J)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PastDetailStatistics(
    subscriptions: List<Subscription>,
    settings: AppSettings,
    privacyRevealed: Boolean,
    onEnableContractStartDate: () -> Unit
) {
    val today = LocalDate.now()
    val masked = settings.privacyModeBlurPrices && !privacyRevealed
    val useShare = settings.enableSharedCosts && settings.useMyShareInTotals
    val cur = settings.currency

    var selectedRange by remember { mutableStateOf(PastRange.MONTHS_12) }
    var expandedMonth by remember { mutableStateOf<YearMonth?>(null) }

    val earliestStart = remember(subscriptions) {
        subscriptions
            .mapNotNull { it.contractStartDate ?: it.trialStartDate }
            .minByOrNull { it.toEpochDay() }
            ?: today.minusMonths(11).withDayOfMonth(1)
    }

    val (fromDate, toDate) = remember(selectedRange, earliestStart, today) {
        when (selectedRange) {
            PastRange.MONTHS_3 -> today.minusMonths(2).withDayOfMonth(1) to today
            PastRange.MONTHS_6 -> today.minusMonths(5).withDayOfMonth(1) to today
            PastRange.MONTHS_12 -> today.minusMonths(11).withDayOfMonth(1) to today
            PastRange.THIS_YEAR -> LocalDate.of(today.year, 1, 1) to today
            PastRange.LAST_YEAR -> LocalDate.of(today.year - 1, 1, 1) to LocalDate.of(today.year - 1, 12, 31)
            PastRange.ALL_TIME -> earliestStart to today
        }
    }

    val charges = remember(subscriptions, fromDate, toDate, useShare, settings.pastStatsEstimateWithoutStartDate) {
        subscriptions.flatMap { sub ->
            sub.historicalCharges(
                from = fromDate,
                to = toDate,
                today = today,
                useMyShare = useShare,
                estimateIfNoStartDate = settings.pastStatsEstimateWithoutStartDate
            )
        }.sortedByDescending { it.date }
    }

    val allTimeCharges = remember(subscriptions, earliestStart, useShare, settings.pastStatsEstimateWithoutStartDate) {
        val twoYearsAgo = today.minusYears(2).withDayOfMonth(1)
        val allFrom = if (earliestStart.isBefore(twoYearsAgo)) earliestStart else twoYearsAgo
        subscriptions.flatMap { sub ->
            sub.historicalCharges(
                from = allFrom,
                to = today,
                today = today,
                useMyShare = useShare,
                estimateIfNoStartDate = settings.pastStatsEstimateWithoutStartDate
            )
        }
    }

    val totalSpentInRange = charges.sumOf { it.amount }
    val allTimeSpent = allTimeCharges.sumOf { it.amount }
    val missingStartCount = remember(subscriptions) {
        subscriptions.count { it.contractStartDate == null && (it.status != SubStatus.TRIAL || it.trialStartDate == null) }
    }

    // Alle Monate im gewählten Zeitraum aufbauen
    val monthsList = remember(fromDate, toDate, charges) {
        val startYm = YearMonth.from(fromDate)
        val endYm = YearMonth.from(toDate)
        val grouped = charges.groupBy { YearMonth.from(it.date) }
        val list = mutableListOf<Pair<YearMonth, List<HistoricalCharge>>>()
        var cursor = endYm
        var guard = 0
        while (!cursor.isBefore(startYm) && guard < 120) {
            list.add(cursor to (grouped[cursor] ?: emptyList()))
            cursor = cursor.minusMonths(1)
            guard++
        }
        list
    }

    val monthTotals = monthsList.map { it.first to it.second.sumOf { c -> c.amount } }
    val avgPerMonth = if (monthTotals.isNotEmpty()) totalSpentInRange / monthTotals.size else 0.0
    val maxMonthEntry = monthTotals.maxByOrNull { it.second }
    val minMonthEntry = monthTotals.filter { it.second > 0.0 }.minByOrNull { it.second }

    val perSubStats = remember(charges) {
        charges
            .groupBy { it.subscription.id }
            .map { (_, list) ->
                Triple(list.first().subscription, list.sumOf { it.amount }, list.size)
            }
            .sortedByDescending { it.second }
    }

    val pastCategoryStats = remember(charges, settings.categories) {
        charges
            .groupBy { it.subscription.categoryId }
            .map { (catId, list) ->
                val cat = settings.categoryFor(catId)
                Triple(cat, list.sumOf { it.amount }, list.size)
            }
            .sortedByDescending { it.second }
    }

    val yearlyStats = remember(allTimeCharges) {
        allTimeCharges
            .groupBy { it.date.year }
            .map { (year, list) ->
                val monthsActive = list.map { it.date.monthValue }.distinct().size.coerceAtLeast(1)
                Triple(year, list.sumOf { it.amount }, list.sumOf { it.amount } / monthsActive)
            }
            .sortedByDescending { it.first }
    }

    val priceChangeEvents = remember(subscriptions) {
        subscriptions.flatMap { sub ->
            sub.priceHistory.map { entry -> sub to entry }
        }.sortedByDescending { it.second.date }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Zeitraum-Auswahl
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PastRange.entries) { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = {
                            selectedRange = range
                            expandedMonth = null
                        },
                        label = { Text(range.label) }
                    )
                }
            }
        }

        // Hinweis, falls Abos ohne Startdatum vorhanden sind
        if (missingStartCount > 0) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val hintText = if (settings.pastStatsEstimateWithoutStartDate) {
                            "$missingStartCount Abo(s) haben noch kein Startdatum und werden rückwärts geschätzt. Trage im Abo-Editor den Vertragsbeginn ein für 100 % exakte Zahlen."
                        } else {
                            "$missingStartCount Abo(s) ohne Startdatum sind aktuell ausgeblendet. Trage ein Startdatum ein oder aktiviere „Rückwärts schätzen“ in den Einstellungen."
                        }
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (!settings.enableContractStartDate) {
                            TextButton(
                                onClick = onEnableContractStartDate,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Startdatum-Feld im Editor jetzt aktivieren")
                            }
                        }
                    }
                }
            }
        }

        // Vergangenheits-KPI-Karte
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ausgaben (${selectedRange.label})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${charges.size} Abbuchungen",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${fromDate.format(Subscription.DATE_FORMAT)} – ${toDate.format(Subscription.DATE_FORMAT)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricColumn("Gesamt", cur.format(totalSpentInRange, masked))
                        MetricColumn("Ø / Monat", cur.format(avgPerMonth, masked))
                        MetricColumn("Gesamt (Alle)", cur.format(allTimeSpent, masked))
                    }
                    if (maxMonthEntry != null && maxMonthEntry.second > 0.0) {
                        HorizontalDivider()
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            val maxLabel = "${maxMonthEntry.first.month.getDisplayName(TextStyle.SHORT, Locale.GERMANY)} ${maxMonthEntry.first.year % 100}"
                            MetricColumn("Teuerster Monat ($maxLabel)", cur.format(maxMonthEntry.second, masked))
                            if (minMonthEntry != null && minMonthEntry.first != maxMonthEntry.first) {
                                val minLabel = "${minMonthEntry.first.month.getDisplayName(TextStyle.SHORT, Locale.GERMANY)} ${minMonthEntry.first.year % 100}"
                                MetricColumn("Günstigster ($minLabel)", cur.format(minMonthEntry.second, masked))
                            }
                        }
                    }
                }
            }
        }

        // Monatsverlauf (interaktiv aufklappbar!)
        if (settings.statsPastShowMonthlyChart) {
            val maxMonth = monthTotals.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Monatsverlauf im Detail", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Tippe auf einen Monat, um alle einzelnen Abbuchungen anzuzeigen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (monthsList.isEmpty() || totalSpentInRange <= 0.0) {
                            Text(
                                text = "Keine Abbuchungen in diesem Zeitraum gefunden.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            monthsList.forEach { (ym, monthCharges) ->
                                val sum = monthCharges.sumOf { it.amount }
                                val ratio = (sum / maxMonth).toFloat().coerceIn(0f, 1f)
                                val monthName = ym.month.getDisplayName(TextStyle.SHORT, Locale.GERMANY)
                                val isExpanded = expandedMonth == ym
                                val isPeak = sum >= maxMonth * 0.9 && sum > avgPerMonth * 1.25

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = monthCharges.isNotEmpty()) {
                                            expandedMonth = if (isExpanded) null else ym
                                        }
                                        .padding(vertical = 4.dp)
                                ) {
                                    MonthlyBarRow(
                                        label = "$monthName ${ym.year % 100}",
                                        amountText = cur.format(sum, masked),
                                        ratio = ratio,
                                        highlightError = isPeak,
                                        trailingExpandable = monthCharges.isNotEmpty(),
                                        expanded = isExpanded
                                    )

                                    if (isExpanded) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                monthCharges.sortedBy { it.date }.forEach { ch ->
                                                    val badges = buildList {
                                                        if (ch.isTrialCharge) add("Testpreis")
                                                        if (ch.subscription.status == SubStatus.CANCELLED) add("gekündigt")
                                                        if (ch.isEstimated) add("geschätzt")
                                                    }.joinToString(" · ")
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                            Text(
                                                                text = ch.subscription.name,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            val metaLine = buildString {
                                                                append(ch.date.format(Subscription.DATE_FORMAT))
                                                                if (badges.isNotEmpty()) append(" · $badges")
                                                            }
                                                            Text(
                                                                text = metaLine,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                        Text(
                                                            text = cur.format(ch.amount, masked),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Ausgaben pro Abo in der Vergangenheit (Ranking)
        if (settings.statsPastShowSubRanking && perSubStats.isNotEmpty()) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Ausgaben pro Abo (${selectedRange.label})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        perSubStats.forEachIndexed { idx, (sub, sum, count) ->
                            val pct = if (totalSpentInRange > 0) (sum / totalSpentInRange).toFloat() else 0f
                            val cat = settings.categoryFor(sub.categoryId)
                            val statusHint = when (sub.status) {
                                SubStatus.CANCELLED -> " · gekündigt"
                                SubStatus.TRIAL -> " · Testphase"
                                SubStatus.PAUSED -> " · pausiert"
                                else -> ""
                            }
                            CategoryProgressRow(
                                name = "${idx + 1}. ${sub.name} ($count×$statusHint)",
                                colorHex = cat.colorHex,
                                amountText = "${cur.format(sum, masked)} (${(pct * 100).toInt()}%)",
                                progress = pct
                            )
                        }
                    }
                }
            }
        }

        // Kategorien-Verteilung (Vergangenheit)
        if (settings.statsPastShowCategoryBreakdown && pastCategoryStats.isNotEmpty()) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Kategorien (${selectedRange.label})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        pastCategoryStats.forEach { (cat, sum, count) ->
                            val pct = if (totalSpentInRange > 0) (sum / totalSpentInRange).toFloat() else 0f
                            CategoryProgressRow(
                                name = "${cat.name} ($count×)",
                                colorHex = cat.colorHex,
                                amountText = "${cur.format(sum, masked)} (${(pct * 100).toInt()}%)",
                                progress = pct
                            )
                        }
                    }
                }
            }
        }

        // Jahresvergleich
        if (settings.statsPastShowYearlyComparison && yearlyStats.isNotEmpty()) {
            val maxYear = yearlyStats.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Jahresvergleich", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        yearlyStats.forEach { (year, sum, avgM) ->
                            val ratio = (sum / maxYear).toFloat().coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (year == today.year) "$year (bisher)" else "$year",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${cur.format(sum, masked)} (Ø ${cur.format(avgM, masked)}/M)",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Preiserhöhungs- & Änderungsverlauf
        if (settings.statsPastShowPriceChanges && priceChangeEvents.isNotEmpty()) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Preisänderungen-Verlauf", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        priceChangeEvents.forEach { (sub, entry) ->
                            val diff = entry.newPrice - entry.oldPrice
                            val sign = if (diff >= 0) "+" else ""
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(sub.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "${entry.date.format(Subscription.DATE_FORMAT)}: ${cur.format(entry.oldPrice, masked)} → ${cur.format(entry.newPrice, masked)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "$sign${cur.format(diff, masked)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (diff > 0) MaterialTheme.colorScheme.error else Color(0xFF15803D)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricColumn(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CategoryProgressRow(
    name: String,
    colorHex: Long,
    amountText: String,
    progress: Float
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(colorHex))
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = amountText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = Color(colorHex)
        )
    }
}

@Composable
private fun MonthlyBarRow(
    label: String,
    amountText: String,
    ratio: Float,
    highlightError: Boolean,
    trailingExpandable: Boolean = false,
    expanded: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(56.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(5.dp))
                    .background(
                        if (highlightError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                    )
            )
        }
        Text(
            text = amountText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (highlightError) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.width(74.dp)
        )
        if (trailingExpandable) {
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
