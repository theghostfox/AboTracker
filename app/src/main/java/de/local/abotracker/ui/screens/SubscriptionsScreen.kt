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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.local.abotracker.model.*
import java.time.LocalDate

@Composable
fun SubscriptionsScreen(
    subscriptions: List<Subscription>,
    settings: AppSettings,
    today: LocalDate,
    privacyRevealed: Boolean,
    onTogglePrivacyReveal: () -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (Subscription) -> Unit,
    onQuickConvertTrial: (Subscription) -> Unit,
    onQuickMarkCancelled: (Subscription) -> Unit,
    onOpenCancelUrl: (String) -> Unit
) {
    val sortOption = settings.defaultSort
    val masked = settings.privacyModeBlurPrices && !privacyRevealed
    val useShare = settings.countMyShareOnly
    val includePaidTrials = settings.countPaidTrials

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedStatus by rememberSaveable { mutableStateOf<SubStatus?>(null) }
    var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }

    val visibleSubs = remember(subscriptions, settings.enableFreeTrials) {
        if (settings.enableFreeTrials) subscriptions else subscriptions.filter { it.status != SubStatus.TRIAL }
    }
    val visibleCategories = remember(visibleSubs, settings.categories) {
        val usedIds = visibleSubs.map { settings.categoryFor(it.categoryId).id }.toSet()
        settings.categories.filter { it.id in usedIds }
    }
    // Filter ohne sichtbaren Chip ignorieren – er ließe sich sonst nicht mehr abwählen
    val statusFilter = selectedStatus?.takeIf { settings.enableFreeTrials || it != SubStatus.TRIAL }
    val categoryFilterId = selectedCategoryId?.takeIf { id ->
        settings.showCategoryFilterRow && visibleCategories.size > 1 && visibleCategories.any { it.id == id }
    }

    val activeSubs = remember(subscriptions) { subscriptions.filter { it.status == SubStatus.ACTIVE } }
    val trialSubs = remember(subscriptions, settings.enableFreeTrials) {
        if (settings.enableFreeTrials) subscriptions.filter { it.status == SubStatus.TRIAL } else emptyList()
    }
    val paidTrialSubs = remember(trialSubs) { trialSubs.filter { it.trialPrice > 0.0 } }
    val cancelledSubs = remember(subscriptions) { subscriptions.filter { it.status == SubStatus.CANCELLED } }

    val paidTrialMonthly = remember(paidTrialSubs, useShare, includePaidTrials) {
        if (includePaidTrials) paidTrialSubs.sumOf { it.trialMonthlyCost(useShare) } else 0.0
    }
    val totalMonthly = remember(subscriptions, useShare, includePaidTrials) {
        subscriptions.sumOf { it.currentMonthlyCost(useShare, includePaidTrials) }
    }
    val totalYearly = totalMonthly * 12.0

    val urgentDeadlines = remember(activeSubs, today, settings.warningDeadlineDays) {
        activeSubs.count { it.daysUntilNextDeadline(today) in 0..settings.warningDeadlineDays.toLong() }
    }
    val urgentTrials = remember(trialSubs, today, settings.trialNotifyDaysBefore) {
        trialSubs.count { (it.daysUntilTrialEnd(today) ?: Long.MAX_VALUE) in 0..maxOf(settings.trialNotifyDaysBefore, 7).toLong() }
    }

    val displayed = remember(
        visibleSubs, searchQuery, statusFilter, categoryFilterId,
        sortOption, useShare, settings.categories, today
    ) {
        val query = searchQuery.trim()
        visibleSubs
            .filter { statusFilter == null || it.status == statusFilter }
            .filter { categoryFilterId == null || settings.categoryFor(it.categoryId).id == categoryFilterId }
            .filter { sub ->
                query.isEmpty() ||
                    sub.name.contains(query, ignoreCase = true) ||
                    sub.notes.contains(query, ignoreCase = true) ||
                    sub.paymentMethod.contains(query, ignoreCase = true) ||
                    sub.tags.any { it.contains(query, ignoreCase = true) } ||
                    settings.categoryFor(sub.categoryId).name.contains(query, ignoreCase = true)
            }
            .sortedWith(subscriptionComparator(sortOption, useShare, today))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 92.dp),
        verticalArrangement = Arrangement.spacedBy(if (settings.compactMode) 8.dp else 12.dp)
    ) {
        item {
            DashboardCard(
                settings = settings,
                masked = masked,
                totalMonthly = totalMonthly,
                totalYearly = totalYearly,
                totalWeekly = totalYearly / 52.0,
                totalDaily = totalYearly / 365.0,
                paidTrialMonthly = paidTrialMonthly,
                activeCount = activeSubs.size,
                paidTrialCount = if (includePaidTrials) paidTrialSubs.size else 0,
                trialCount = trialSubs.size,
                urgentDeadlines = urgentDeadlines,
                urgentTrials = urgentTrials,
                savedMonthly = cancelledSubs.sumOf { it.monthlyCost(useShare) },
                onClickPrivacy = onTogglePrivacyReveal
            )
        }

        if (settings.showSearchBar && subscriptions.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Suchen (Name, Tag, Zahlungsart, Notiz)...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Leeren")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            val visibleStatuses = if (settings.enableFreeTrials) SubStatus.entries
            else SubStatus.entries.filter { it != SubStatus.TRIAL }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { selectedStatus = null },
                        label = { Text("Alle (${visibleSubs.size})") }
                    )
                }
                items(visibleStatuses) { st ->
                    val count = subscriptions.count { it.status == st }
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { selectedStatus = if (statusFilter == st) null else st },
                        label = { Text("${st.label} ($count)") }
                    )
                }
            }
        }

        if (settings.showCategoryFilterRow && visibleCategories.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(visibleCategories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = categoryFilterId == cat.id,
                            onClick = {
                                selectedCategoryId = if (categoryFilterId == cat.id) null else cat.id
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(cat.colorHex))
                                )
                            },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }
        }

        if (displayed.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.CreditCard,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (subscriptions.isEmpty())
                                "Noch keine Abos eingetragen"
                            else
                                "Keine Treffer für diesen Filter",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (subscriptions.isEmpty()) {
                            Text(
                                text = "Tippe auf +, um dein erstes Abo oder eine Testphase anzulegen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onAddClick) {
                                Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Erstes Abo anlegen")
                            }
                        }
                    }
                }
            }
        } else {
            items(displayed, key = { it.id }) { sub ->
                SubscriptionItemCard(
                    sub = sub,
                    settings = settings,
                    masked = masked,
                    today = today,
                    onClick = { onEditClick(sub) },
                    onConvertTrial = { onQuickConvertTrial(sub) },
                    onMarkCancelled = { onQuickMarkCancelled(sub) },
                    onOpenCancelUrl = onOpenCancelUrl
                )
            }
        }
    }
}

/** Gekündigte und pausierte Abos stehen immer hinten – ihre Termine sind nicht mehr relevant. */
private fun subscriptionComparator(sort: SortOption, useShare: Boolean, today: LocalDate): Comparator<Subscription> {
    val inactiveLast = compareBy<Subscription> { it.status == SubStatus.CANCELLED || it.status == SubStatus.PAUSED }
    fun price(sub: Subscription) = sub.currentMonthlyCost(useShare, includePaidTrials = true)
    return when (sort) {
        SortOption.DEADLINE -> inactiveLast.thenBy { it.nextUpcomingDeadline(today) }
        SortOption.RENEWAL -> inactiveLast.thenBy { it.nextPaidTrialChargeDate(today) ?: it.effectiveRenewalDate(today) }
        SortOption.PRICE_DESC -> inactiveLast.thenByDescending { price(it) }
        SortOption.PRICE_ASC -> inactiveLast.thenBy { price(it) }
        SortOption.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
    }
}

@Composable
private fun DashboardCard(
    settings: AppSettings,
    masked: Boolean,
    totalMonthly: Double,
    totalYearly: Double,
    totalWeekly: Double,
    totalDaily: Double,
    paidTrialMonthly: Double,
    activeCount: Int,
    paidTrialCount: Int,
    trialCount: Int,
    urgentDeadlines: Int,
    urgentTrials: Int,
    savedMonthly: Double,
    onClickPrivacy: () -> Unit
) {
    val cur = settings.currency
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.clickable(enabled = settings.privacyModeBlurPrices) { onClickPrivacy() }
                ) {
                    val countDesc = if (paidTrialCount > 0) {
                        "$activeCount aktiv + $paidTrialCount Testabo"
                    } else {
                        "$activeCount aktiv"
                    }
                    Text(
                        text = if (settings.countMyShareOnly)
                            "Mein Monatsanteil ($countDesc)"
                        else
                            "Monatliche Fixkosten ($countDesc)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = cur.format(totalMonthly, masked),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (settings.showYearlyCost) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Pro Jahr",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = cur.format(totalYearly, masked),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            val subMetrics = buildList {
                if (paidTrialMonthly > 0.0) add("davon Testabos: ${cur.format(paidTrialMonthly, masked)}/M")
                if (settings.showDailyCost) add("Tag: ${cur.format(totalDaily, masked)}")
                if (settings.showWeeklyCost) add("Woche: ${cur.format(totalWeekly, masked)}")
                if (settings.enableFreeTrials && trialCount > 0 && paidTrialCount == 0) add("$trialCount Testphase(n)")
                if (settings.showSavingsFromCancelled && savedMonthly > 0.0) {
                    add("Gespart: ${cur.format(savedMonthly, masked)}/M")
                }
            }
            if (subMetrics.isNotEmpty()) {
                Text(
                    text = subMetrics.joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (settings.enableBudgetLimit && settings.monthlyBudgetLimit > 0) {
                val ratio = (totalMonthly / settings.monthlyBudgetLimit).toFloat().coerceIn(0f, 1f)
                val exceeded = totalMonthly > settings.monthlyBudgetLimit
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (exceeded) "Budget überschritten!" else "Monatsbudget",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (exceeded) FontWeight.Bold else FontWeight.Medium,
                            color = if (exceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${cur.format(totalMonthly, masked)} / ${cur.format(settings.monthlyBudgetLimit, masked)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (exceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (exceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (urgentTrials > 0) {
                Surface(
                    color = Color(0xFFEDE9FE),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            tint = Color(0xFF5B21B6),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "$urgentTrials Testphase(n) laufen bald ab – rechtzeitig kündigen!",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF4C1D95)
                        )
                    }
                }
            }

            if (urgentDeadlines > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "$urgentDeadlines Kündigungsfrist(en) in den nächsten ${settings.warningDeadlineDays} Tagen",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubscriptionItemCard(
    sub: Subscription,
    settings: AppSettings,
    masked: Boolean,
    today: LocalDate,
    onClick: () -> Unit,
    onConvertTrial: () -> Unit,
    onMarkCancelled: () -> Unit,
    onOpenCancelUrl: (String) -> Unit
) {
    val category = settings.categoryFor(sub.categoryId)
    val useShare = settings.countMyShareOnly
    val renewal = sub.effectiveRenewalDate(today)
    val deadline = sub.cancellationDeadline(today)
    val daysToDeadline = sub.daysUntilDeadline(today)
    val missed = sub.isCurrentDeadlineMissed(today)
    val cur = settings.currency

    val (badgeBg, badgeFg, badgeText) = when (sub.status) {
        SubStatus.TRIAL -> {
            val dLeft = sub.daysUntilTrialEnd(today) ?: 0L
            val monthPos = sub.trialMonthPositionLabel(today)
            val prefix = if (monthPos != null) "$monthPos · " else ""
            val label = when {
                dLeft < 0 -> "Testphase abgelaufen (${renewal.format(Subscription.DATE_FORMAT)})"
                dLeft == 0L -> "Testphase endet HEUTE! Danach ${cur.format(sub.effectivePrice(useShare), masked)}"
                dLeft == 1L -> "Testphase endet MORGEN! Danach ${cur.format(sub.effectivePrice(useShare), masked)}"
                else -> "${prefix}noch $dLeft T. (bis ${renewal.format(Subscription.DATE_FORMAT)})"
            }
            val bg = if (dLeft <= settings.trialNotifyDaysBefore) MaterialTheme.colorScheme.errorContainer else Color(0xFFEDE9FE)
            val fg = if (dLeft <= settings.trialNotifyDaysBefore) MaterialTheme.colorScheme.onErrorContainer else Color(0xFF4C1D95)
            Triple(bg, fg, label)
        }

        SubStatus.CANCELLED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Gekündigt · bis ${(sub.cancelledDate ?: renewal).format(Subscription.DATE_FORMAT)}"
        )

        SubStatus.PAUSED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Pausiert"
        )

        SubStatus.ACTIVE -> {
            val label = when {
                missed -> "Frist verpasst · Nächste: ${sub.nextUpcomingDeadline(today).format(Subscription.DATE_FORMAT)} (in ${sub.daysUntilNextDeadline(today)} T.)"
                daysToDeadline == 0L -> "Kündigungsfrist HEUTE!"
                daysToDeadline == 1L -> "Kündigungsfrist MORGEN (${deadline.format(Subscription.DATE_FORMAT)})"
                else -> "Kündigen bis ${deadline.format(Subscription.DATE_FORMAT)} (in $daysToDeadline T.)"
            }
            when {
                missed || daysToDeadline <= settings.urgentDeadlineDays -> Triple(
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                    label
                )
                daysToDeadline <= settings.warningDeadlineDays -> Triple(
                    Color(0xFFFFF3CD),
                    Color(0xFF664D03),
                    label
                )
                else -> Triple(
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                    label
                )
            }
        }
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            if (settings.showCategoryColorBar) {
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .fillMaxHeight()
                        .background(Color(category.colorHex))
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(if (settings.compactMode) 10.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (settings.compactMode) 4.dp else 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = sub.name,
                            style = if (settings.compactMode) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildList {
                            add(category.name)
                            if (sub.paymentMethod.isNotBlank()) add(sub.paymentMethod)
                            if (settings.enableSharedCosts && sub.sharedCount > 1) add("1/${sub.sharedCount} Anteil")
                        }.joinToString(" · ")
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        val displayPrice = if (sub.status == SubStatus.TRIAL) {
                            if (sub.trialPrice <= 0.0) {
                                "Gratis"
                            } else {
                                val tp = cur.format(sub.effectiveTrialPrice(useShare), masked)
                                when (sub.trialBillingMode) {
                                    TrialBillingMode.ONCE -> "$tp einmalig"
                                    TrialBillingMode.SAME_AS_CYCLE -> "$tp / ${sub.cycle.shortLabel}"
                                    else -> "$tp / ${sub.trialBillingMode.shortLabel}"
                                }
                            }
                        } else {
                            "${cur.format(sub.effectivePrice(useShare), masked)} / ${sub.cycle.shortLabel}"
                        }

                        Text(
                            text = displayPrice,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        if (sub.status == SubStatus.TRIAL) {
                            if (sub.trialPrice > 0.0 && sub.trialBillingMode == TrialBillingMode.ONCE && settings.showMonthlyEquivalentOnCard) {
                                Text(
                                    text = "≈ ${cur.format(sub.trialMonthlyCost(useShare), masked)}/M · danach ${cur.format(sub.effectivePrice(useShare), masked)}/${sub.cycle.shortLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    text = "danach ${cur.format(sub.effectivePrice(useShare), masked)}/${sub.cycle.shortLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (settings.showMonthlyEquivalentOnCard && sub.cycle != BillingCycle.MONTHLY) {
                            Text(
                                text = "≈ ${cur.format(sub.monthlyCost(useShare), masked)} / Monat",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (!settings.compactMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val dateInfo = if (sub.status == SubStatus.TRIAL) {
                            val nextTrialPay = sub.nextPaidTrialChargeDate(today)
                            if (nextTrialPay != null && sub.trialBillingMode != TrialBillingMode.ONCE) {
                                "Nächste Rate: ${nextTrialPay.format(Subscription.DATE_FORMAT)} · Ende: ${renewal.format(Subscription.DATE_FORMAT)}"
                            } else {
                                "Test-Ende: ${renewal.format(Subscription.DATE_FORMAT)} · Frist: ${sub.noticePeriodDays} T."
                            }
                        } else {
                            "Verlängerung: ${renewal.format(Subscription.DATE_FORMAT)} · Frist: ${sub.noticePeriodDays} T."
                        }
                        Text(
                            text = dateInfo,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (settings.showCancelLinkButton && sub.cancelUrl.isNotBlank()) {
                            IconButton(
                                onClick = { onOpenCancelUrl(sub.cancelUrl) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.OpenInNew,
                                    contentDescription = "Kündigungsseite öffnen",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Fortschrittsbalken für mehr-monatige / laufende Testphasen
                if (sub.status == SubStatus.TRIAL && settings.showTrialProgressOnCard && !settings.compactMode) {
                    sub.trialProgress(today)?.let { progress ->
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Color(0xFF7C3AED)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = badgeFg
                    )
                }

                if (sub.status == SubStatus.TRIAL && !settings.compactMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onConvertTrial,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("Übernehmen", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = onMarkCancelled,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("Gekündigt", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (settings.enableTags && sub.tags.isNotEmpty() && !settings.compactMode) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sub.tags.forEach { tag ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (settings.showNotesPreviewOnCard && sub.notes.isNotBlank() && !settings.compactMode) {
                    Text(
                        text = sub.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
