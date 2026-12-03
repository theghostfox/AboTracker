package de.local.abotracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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

@Composable
fun StatisticsScreen(
    subscriptions: List<Subscription>,
    settings: AppSettings,
    privacyRevealed: Boolean
) {
    val today = LocalDate.now()
    val masked = settings.privacyModeBlurPrices && !privacyRevealed
    val useShare = settings.enableSharedCosts && settings.useMyShareInTotals
    val cur = settings.currency

    val activeSubs = remember(subscriptions) { subscriptions.filter { it.status == SubStatus.ACTIVE } }
    val trialSubs = remember(subscriptions) { subscriptions.filter { it.status == SubStatus.TRIAL } }
    val cancelledSubs = remember(subscriptions) { subscriptions.filter { it.status == SubStatus.CANCELLED } }

    val totalMonthly = activeSubs.sumOf { it.monthlyCost(useShare) }
    val totalYearly = activeSubs.sumOf { it.yearlyCost(useShare) }
    val avgMonthly = if (activeSubs.isNotEmpty()) totalMonthly / activeSubs.size else 0.0

    val sharedSavingsYearly = if (settings.enableSharedCosts) {
        activeSubs.sumOf { it.yearlyCost(false) - it.yearlyCost(true) }
    } else 0.0

    val cancelledSavingsYearly = cancelledSubs.sumOf { it.yearlyCost(useShare) }

    val categoryStats = remember(activeSubs, settings.categories, useShare) {
        activeSubs
            .groupBy { it.categoryId }
            .map { (catId, list) ->
                val cat = settings.categoryFor(catId)
                Triple(cat, list.sumOf { it.monthlyCost(useShare) }, list.size)
            }
            .sortedByDescending { it.second }
    }

    val paymentStats = remember(activeSubs, useShare) {
        activeSubs
            .groupBy { it.paymentMethod.ifBlank { "Nicht angegeben" } }
            .map { (method, list) -> Triple(method, list.sumOf { it.monthlyCost(useShare) }, list.size) }
            .sortedByDescending { it.second }
    }

    val forecastMonths = remember(subscriptions, useShare, settings.includeTrialsInForecast) {
        val currentYm = YearMonth.from(today)
        (0 until 12).map { offset ->
            val ym = currentYm.plusMonths(offset.toLong())
            val amount = subscriptions.sumOf {
                it.projectedChargeInMonth(ym, today, useShare, settings.includeTrialsInForecast)
            }
            ym to amount
        }
    }

    val topExpensive = remember(activeSubs, useShare) {
        activeSubs.sortedByDescending { it.monthlyCost(useShare) }.take(5)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Kennzahlen-Übersicht
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Kosten-Überblick", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricColumn("Monatlich", cur.format(totalMonthly, masked))
                        MetricColumn("Jährlich", cur.format(totalYearly, masked))
                        MetricColumn("Ø pro Abo", cur.format(avgMonthly, masked))
                    }
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricColumn("Aktiv", "${activeSubs.size}")
                        MetricColumn("Täglich", cur.format(totalYearly / 365.0, masked))
                        MetricColumn("Wöchentlich", cur.format(totalYearly / 52.0, masked))
                    }
                }
            }
        }

        // Testphasen-Risiko
        if (settings.enableFreeTrials && settings.statsShowTrialSummary && trialSubs.isNotEmpty()) {
            val potentialMonthly = trialSubs.sumOf { it.monthlyCost(useShare) }
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Timer, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Laufende Testphasen (${trialSubs.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "Falls nicht gekündigt, kommen ${cur.format(potentialMonthly, masked)} / Monat (${cur.format(potentialMonthly * 12, masked)} / Jahr) hinzu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Ersparnis-Karte (Gekündigt + Kostenteilung)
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

        // Kategorien-Verteilung
        if (settings.statsShowCategoryBreakdown) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Ausgaben nach Kategorie", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (categoryStats.isEmpty()) {
                            Text("Keine aktiven Abos vorhanden.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            categoryStats.forEach { (cat, monthly, count) ->
                                val pct = if (totalMonthly > 0) (monthly / totalMonthly).toFloat() else 0f
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(cat.colorHex))
                                            )
                                            Text("${cat.name} ($count)", style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Text(
                                            text = "${cur.format(monthly, masked)} (${(pct * 100).toInt()}%)",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { pct.coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = Color(cat.colorHex)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 12-Monats-Cashflow-Vorschau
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
                            Icon(Icons.Default.TrendingUp, null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Text(
                            text = "Zeigt reale Fälligkeiten (inkl. Jahres- & Quartalsspitzen).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        forecastMonths.forEach { (ym, amount) ->
                            val ratio = (amount / maxMonth).toFloat().coerceIn(0f, 1f)
                            val monthName = ym.month.getDisplayName(TextStyle.SHORT, Locale.GERMANY)
                            val isPeak = amount >= maxMonth * 0.85 && amount > totalMonthly * 1.25
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "$monthName ${ym.year % 100}",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.width(58.dp)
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
                                            .fillMaxWidth(ratio)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(
                                                if (isPeak) MaterialTheme.colorScheme.error
                                                else MaterialTheme.colorScheme.primary
                                            )
                                    )
                                }
                                Text(
                                    text = cur.format(amount, masked),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.width(78.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Zahlungsmethoden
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

        // Top 5 teuerste Abos
        if (settings.statsShowTopExpensive && topExpensive.isNotEmpty()) {
            item {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Teuerste aktive Abos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        topExpensive.forEachIndexed { index, sub ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}. ${sub.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${cur.format(sub.monthlyCost(useShare), masked)}/M (${cur.format(sub.yearlyCost(useShare), masked)}/J)",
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
private fun MetricColumn(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
