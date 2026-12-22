package de.local.abotracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.local.abotracker.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

private enum class DateTarget { RENEWAL, TRIAL_START, TRIAL_END, CONTRACT_START, CANCELLED_DATE }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubscriptionEditorDialog(
    initial: Subscription?,
    settings: AppSettings,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (Subscription) -> Unit,
    onDelete: (() -> Unit)?
) {
    // rememberSaveable: Eingaben überstehen Rotation und Prozess-Neustart
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var priceText by rememberSaveable {
        mutableStateOf(initial?.price?.let { "%.2f".format(Locale.GERMANY, it) } ?: "")
    }
    var cycle by rememberSaveable { mutableStateOf(initial?.cycle ?: BillingCycle.MONTHLY) }
    var renewalDate by rememberSaveable { mutableStateOf(initial?.renewalDate ?: today.plusMonths(1)) }
    var noticeDaysText by rememberSaveable {
        mutableStateOf((initial?.noticePeriodDays ?: settings.defaultNoticePeriodDays).toString())
    }
    var reminderDaysText by rememberSaveable {
        mutableStateOf((initial?.reminderDaysBefore ?: settings.defaultReminderDaysBefore).toString())
    }
    var categoryId by rememberSaveable {
        mutableStateOf(initial?.categoryId ?: settings.categories.firstOrNull()?.id ?: "other")
    }
    var status by rememberSaveable { mutableStateOf(initial?.status ?: SubStatus.ACTIVE) }
    var paymentMethod by rememberSaveable { mutableStateOf(initial?.paymentMethod ?: "") }
    var cancelUrl by rememberSaveable { mutableStateOf(initial?.cancelUrl ?: "") }
    var notes by rememberSaveable { mutableStateOf(initial?.notes ?: "") }
    var tagsText by rememberSaveable { mutableStateOf(initial?.tags?.joinToString(", ") ?: "") }
    var autoRollover by rememberSaveable { mutableStateOf(initial?.autoRollover ?: settings.defaultAutoRollover) }

    // Testphase (Free & vergünstigt, auch mehr-monatig)
    var trialStartDate by rememberSaveable {
        mutableStateOf(initial?.trialStartDate ?: initial?.contractStartDate ?: today)
    }
    var trialEndDate by rememberSaveable {
        mutableStateOf(initial?.trialEndDate ?: today.plusMonths(1))
    }
    var trialPriceText by rememberSaveable {
        mutableStateOf(
            if (initial != null && initial.trialPrice > 0.0) "%.2f".format(Locale.GERMANY, initial.trialPrice)
            else "0,00"
        )
    }
    var trialBillingMode by rememberSaveable {
        mutableStateOf(initial?.trialBillingMode ?: TrialBillingMode.PER_MONTH)
    }
    var customTrialMonthsText by rememberSaveable {
        mutableStateOf(initial?.trialDurationMonthsExact()?.toString() ?: "")
    }

    // Kostenteilung
    var sharedCount by rememberSaveable { mutableIntStateOf(initial?.sharedCount ?: 1) }

    // Vertragsbeginn & Kündigungsdatum
    var contractStartDate by rememberSaveable {
        mutableStateOf(initial?.contractStartDate ?: if (initial == null && settings.enableContractStartDate) today else null)
    }
    var cancelledDate by rememberSaveable { mutableStateOf(initial?.cancelledDate) }

    var activeDateTarget by rememberSaveable { mutableStateOf<DateTarget?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf(false) }
    var priceError by remember { mutableStateOf(false) }
    val trialDatesInvalid = status == SubStatus.TRIAL && !trialEndDate.isAfter(trialStartDate)
    val trialPriceInvalid = status == SubStatus.TRIAL && trialPriceText.isNotBlank() &&
        CurrencyOption.parseAmount(trialPriceText) == null

    val visibleStatuses = if (settings.enableFreeTrials) SubStatus.entries
    else SubStatus.entries.filter { it != SubStatus.TRIAL }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text(if (initial == null) "Neues Abo" else "Abo bearbeiten") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Schließen")
                        }
                    },
                    actions = {
                        if (onDelete != null) {
                            IconButton(onClick = { showDeleteConfirm = true }) {
                                Icon(Icons.Default.Delete, contentDescription = "Löschen")
                            }
                        }
                        TextButton(
                            onClick = {
                                val parsedPrice = CurrencyOption.parseAmount(priceText)
                                val parsedTrialPrice = CurrencyOption.parseAmount(trialPriceText) ?: 0.0
                                nameError = name.isBlank()
                                priceError = parsedPrice == null
                                if (parsedPrice != null && !nameError && !trialDatesInvalid && !trialPriceInvalid) {
                                    val parsedTags = tagsText
                                        .split(",")
                                        .map { it.trim().removePrefix("#") }
                                        .filter { it.isNotEmpty() }
                                        .distinct()

                                    val finalContractStart = when {
                                        status == SubStatus.TRIAL -> contractStartDate ?: trialStartDate
                                        else -> contractStartDate
                                    }
                                    val finalCancelledDate = when (status) {
                                        SubStatus.CANCELLED -> cancelledDate ?: today
                                        else -> null
                                    }

                                    onSave(
                                        Subscription(
                                            id = initial?.id ?: UUID.randomUUID().toString(),
                                            name = name.trim(),
                                            price = initial?.price ?: parsedPrice,
                                            cycle = cycle,
                                            renewalDate = if (status == SubStatus.TRIAL) trialEndDate else renewalDate,
                                            noticePeriodDays = noticeDaysText.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                            reminderDaysBefore = reminderDaysText.toIntOrNull()?.coerceAtLeast(0) ?: 7,
                                            categoryId = categoryId,
                                            paymentMethod = paymentMethod.trim(),
                                            cancelUrl = cancelUrl.trim(),
                                            notes = notes.trim(),
                                            tags = parsedTags,
                                            status = status,
                                            autoRollover = autoRollover,
                                            trialStartDate = if (status == SubStatus.TRIAL) trialStartDate else initial?.trialStartDate,
                                            trialEndDate = if (status == SubStatus.TRIAL) trialEndDate else initial?.trialEndDate,
                                            trialPrice = if (status == SubStatus.TRIAL) parsedTrialPrice else initial?.trialPrice ?: 0.0,
                                            trialBillingMode = if (status == SubStatus.TRIAL) trialBillingMode else initial?.trialBillingMode ?: TrialBillingMode.PER_MONTH,
                                            sharedCount = sharedCount.coerceAtLeast(1),
                                            contractStartDate = finalContractStart,
                                            cancelledDate = finalCancelledDate,
                                            priceHistory = initial?.priceHistory.orEmpty(),
                                            pausePeriods = initial?.pausePeriods.orEmpty()
                                        )
                                            .withPrice(parsedPrice, today, logHistory = settings.enablePriceHistory)
                                            .withPauseTracking(today)
                                    )
                                }
                            }
                        ) {
                            Text("Speichern", fontWeight = FontWeight.Bold)
                        }
                    }
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (initial == null && settings.showQuickTemplates) {
                        Text("Schnell-Vorlagen", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(SubTemplates.PRESETS) { tpl ->
                                AssistChip(
                                    onClick = {
                                        name = tpl.name
                                        priceText = "%.2f".format(Locale.GERMANY, tpl.price)
                                        cycle = tpl.cycle
                                        noticeDaysText = tpl.noticeDays.toString()
                                        if (settings.categories.any { it.id == tpl.categoryId }) {
                                            categoryId = tpl.categoryId
                                        }
                                        cancelUrl = tpl.cancelUrl
                                        nameError = false
                                        priceError = false
                                    },
                                    label = { Text(tpl.name) }
                                )
                            }
                        }
                    }

                    Text("Status", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        visibleStatuses.forEach { item ->
                            FilterChip(
                                selected = status == item,
                                onClick = {
                                    status = item
                                    if (item == SubStatus.CANCELLED && cancelledDate == null) {
                                        cancelledDate = today
                                    }
                                },
                                label = { Text(item.label) }
                            )
                        }
                    }

                    // Erweiterte Testphasen-Box (kostenlos ODER vergünstigt, Tage ODER mehrere Monate)
                    if (settings.enableFreeTrials && status == SubStatus.TRIAL) {
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Timer, null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Test- / Aktionsphase", fontWeight = FontWeight.Bold)
                                }

                                // Start- & Enddatum
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { activeDateTarget = DateTarget.TRIAL_START },
                                        modifier = Modifier.weight(1f).height(50.dp),
                                        shape = RoundedCornerShape(6.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Start", style = MaterialTheme.typography.labelSmall)
                                            Text(trialStartDate.format(Subscription.DATE_FORMAT), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { activeDateTarget = DateTarget.TRIAL_END },
                                        modifier = Modifier.weight(1f).height(50.dp),
                                        shape = RoundedCornerShape(6.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("Ende", style = MaterialTheme.typography.labelSmall)
                                            Text(trialEndDate.format(Subscription.DATE_FORMAT), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                if (trialDatesInvalid) {
                                    Text(
                                        text = "Das Ende muss nach dem Start liegen.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                // Dauer-Schnellwahl (Tage & mehrere Monate ab Startdatum)
                                Text("Laufzeit ab Startdatum", style = MaterialTheme.typography.labelMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(7, 14, 30).forEach { days ->
                                        AssistChip(
                                            onClick = {
                                                trialEndDate = trialStartDate.plusDays(days.toLong())
                                                customTrialMonthsText = ""
                                            },
                                            label = { Text("$days T.") }
                                        )
                                    }
                                    listOf(1, 2, 3, 6, 12).forEach { months ->
                                        AssistChip(
                                            onClick = {
                                                trialEndDate = trialStartDate.plusMonths(months.toLong())
                                                customTrialMonthsText = months.toString()
                                            },
                                            label = { Text("$months Mon.") }
                                        )
                                    }
                                }

                                // Eigene Anzahl Monate + Test-Preis
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = customTrialMonthsText,
                                        onValueChange = { raw ->
                                            val digits = raw.filter(Char::isDigit).take(2)
                                            customTrialMonthsText = digits
                                            val m = digits.toIntOrNull()
                                            if (m != null && m in 1..60) {
                                                trialEndDate = trialStartDate.plusMonths(m.toLong())
                                            }
                                        },
                                        label = { Text("Dauer (Monate)") },
                                        placeholder = { Text("z. B. 3") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = trialPriceText,
                                        onValueChange = { trialPriceText = it },
                                        label = { Text("Test-Preis (${settings.currency.symbol})") },
                                        placeholder = { Text("0,00") },
                                        isError = trialPriceInvalid,
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                val parsedTp = CurrencyOption.parseAmount(trialPriceText) ?: 0.0
                                if (parsedTp > 0.0) {
                                    Text("Abrechnung des Test-Preises", style = MaterialTheme.typography.labelMedium)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TrialBillingMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = trialBillingMode == mode,
                                                onClick = { trialBillingMode = mode },
                                                label = { Text(mode.label) }
                                            )
                                        }
                                    }
                                }

                                // Live-Zusammenfassung der Testphase
                                val durationDays = ChronoUnit.DAYS.between(trialStartDate, trialEndDate).coerceAtLeast(0)
                                val previewSub = Subscription(
                                    name = name.ifBlank { "Test" },
                                    price = CurrencyOption.parseAmount(priceText) ?: 0.0,
                                    cycle = cycle,
                                    status = SubStatus.TRIAL,
                                    trialStartDate = trialStartDate,
                                    trialEndDate = trialEndDate,
                                    trialPrice = parsedTp,
                                    trialBillingMode = trialBillingMode,
                                    sharedCount = sharedCount
                                )
                                val monthlyTrial = previewSub.trialMonthlyCost(settings.countMyShareOnly)
                                val summaryText = if (parsedTp <= 0.0) {
                                    "Kostenlos für $durationDays Tage (bis ${trialEndDate.format(Subscription.DATE_FORMAT)})"
                                } else {
                                    "Vergünstigt für $durationDays Tage · Monatlich: ${settings.currency.format(monthlyTrial)}/M"
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = summaryText,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; nameError = false },
                        label = { Text("Name *") },
                        placeholder = { Text("z. B. Spotify, Audible, Fitnessstudio") },
                        isError = nameError,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it; priceError = false },
                            label = {
                                Text(
                                    if (status == SubStatus.TRIAL)
                                        "Preis danach (${settings.currency.symbol}) *"
                                    else
                                        "Preis (${settings.currency.symbol}) *"
                                )
                            },
                            placeholder = { Text("9,99") },
                            isError = priceError,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        if (status != SubStatus.TRIAL) {
                            OutlinedButton(
                                onClick = { activeDateTarget = DateTarget.RENEWAL },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp),
                                shape = RoundedCornerShape(4.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text("Verlängerung am", style = MaterialTheme.typography.labelSmall)
                                    Text(renewalDate.format(Subscription.DATE_FORMAT))
                                }
                            }
                        }
                    }

                    Text("Reguläres Zahlungsintervall", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BillingCycle.entries.forEach { item ->
                            FilterChip(
                                selected = cycle == item,
                                onClick = { cycle = item },
                                label = { Text(item.label) }
                            )
                        }
                    }

                    if (settings.enableSharedCosts) {
                        Text("Kostenteilung (Personen)", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 2, 3, 4, 5, 6).forEach { count ->
                                FilterChip(
                                    selected = sharedCount == count,
                                    onClick = { sharedCount = count },
                                    label = {
                                        Text(if (count == 1) "Allein" else "Geteilt durch $count")
                                    }
                                )
                            }
                        }
                        val parsed = CurrencyOption.parseAmount(priceText)
                        if (sharedCount > 1 && parsed != null && parsed > 0) {
                            Text(
                                text = "Dein regulärer Anteil: ${settings.currency.format(parsed / sharedCount)} / ${cycle.shortLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Text("Kündigungsfrist & Erinnerung", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = noticeDaysText,
                            onValueChange = { noticeDaysText = it.filter(Char::isDigit).take(4) },
                            label = { Text("Frist (Tage)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = reminderDaysText,
                            onValueChange = { reminderDaysText = it.filter(Char::isDigit).take(4) },
                            label = { Text("Erinnerung (T. vorher)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1, 7, 14, 30, 90).forEach { days ->
                            AssistChip(
                                onClick = { noticeDaysText = days.toString() },
                                label = { Text(if (days == 0) "Jederzeit" else "$days T.") }
                            )
                        }
                    }

                    Text("Kategorie", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        settings.categories.forEach { cat ->
                            FilterChip(
                                selected = categoryId == cat.id,
                                onClick = { categoryId = cat.id },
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

                    Text("Zahlungsmethode", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = paymentMethod,
                        onValueChange = { paymentMethod = it },
                        label = { Text("Zahlungsmethode (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (settings.paymentMethods.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            settings.paymentMethods.forEach { method ->
                                AssistChip(
                                    onClick = { paymentMethod = method },
                                    label = { Text(method) }
                                )
                            }
                        }
                    }

                    if (settings.enableTags) {
                        OutlinedTextField(
                            value = tagsText,
                            onValueChange = { tagsText = it },
                            label = { Text("Tags (kommagetrennt, optional)") },
                            placeholder = { Text("z. B. Arbeit, Familie, Wichtig") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = cancelUrl,
                        onValueChange = { cancelUrl = it },
                        label = { Text("Kündigungs-Link (optional)") },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notizen (optional)") },
                        placeholder = { Text("z. B. Kundennummer, Tarifdetails, Rabatt bis ...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (settings.enableContractStartDate) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Vertragsbeginn (für Historie)", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = contractStartDate?.format(Subscription.DATE_FORMAT) ?: "Nicht gesetzt",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (contractStartDate != null) {
                                    TextButton(onClick = { contractStartDate = null }) { Text("Leeren") }
                                }
                                OutlinedButton(onClick = { activeDateTarget = DateTarget.CONTRACT_START }) {
                                    Text("Datum")
                                }
                            }
                        }
                        initial?.totalSpentSinceStart(today, settings.countMyShareOnly)?.let { spent ->
                            Text(
                                text = "Bisherige Ausgaben seit Beginn: ${settings.currency.format(spent)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (status == SubStatus.CANCELLED) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Gekündigt / Ende am", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = (cancelledDate ?: today).format(Subscription.DATE_FORMAT),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(onClick = { activeDateTarget = DateTarget.CANCELLED_DATE }) {
                                Text("Datum wählen")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Verlängerungsdatum fortschreiben", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Vergangenes Datum bei aktiven Abos automatisch weiterrechnen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = autoRollover, onCheckedChange = { autoRollover = it })
                    }

                    if (settings.enablePriceHistory && initial != null && initial.priceHistory.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Preis-Verlauf", style = MaterialTheme.typography.labelLarge)
                        initial.priceHistory.reversed().forEach { h ->
                            val diff = h.newPrice - h.oldPrice
                            val sign = if (diff >= 0) "+" else ""
                            Text(
                                text = "${h.date.format(Subscription.DATE_FORMAT)}: ${settings.currency.format(h.oldPrice)} → ${settings.currency.format(h.newPrice)} ($sign${settings.currency.format(diff)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (diff > 0) MaterialTheme.colorScheme.error else Color(0xFF2E7D32)
                            )
                        }
                    }
                }
            }
        }
    }

    activeDateTarget?.let { target ->
        val currentDate = when (target) {
            DateTarget.RENEWAL -> renewalDate
            DateTarget.TRIAL_START -> trialStartDate
            DateTarget.TRIAL_END -> trialEndDate
            DateTarget.CONTRACT_START -> contractStartDate ?: today
            DateTarget.CANCELLED_DATE -> cancelledDate ?: today
        }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = currentDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { activeDateTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        when (target) {
                            DateTarget.RENEWAL -> renewalDate = picked
                            DateTarget.TRIAL_START -> {
                                trialStartDate = picked
                                val m = customTrialMonthsText.toIntOrNull()
                                if (m != null && m in 1..60) {
                                    trialEndDate = picked.plusMonths(m.toLong())
                                } else if (!trialEndDate.isAfter(picked)) {
                                    trialEndDate = picked.plusMonths(1)
                                }
                            }
                            DateTarget.TRIAL_END -> {
                                trialEndDate = picked
                                customTrialMonthsText = ""
                            }
                            DateTarget.CONTRACT_START -> contractStartDate = picked
                            DateTarget.CANCELLED_DATE -> cancelledDate = picked
                        }
                    }
                    activeDateTarget = null
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { activeDateTarget = null }) { Text("Abbrechen") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Abo löschen?") },
            text = { Text("„${initial?.name}“ wird dauerhaft entfernt.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Abbrechen") }
            }
        )
    }
}
