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
import java.util.Locale
import java.util.UUID

private enum class DateTarget { RENEWAL, TRIAL_END, CONTRACT_START }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubscriptionEditorDialog(
    initial: Subscription?,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSave: (Subscription) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var priceText by remember {
        mutableStateOf(initial?.price?.let { "%.2f".format(Locale.GERMANY, it) } ?: "")
    }
    var cycle by remember { mutableStateOf(initial?.cycle ?: BillingCycle.MONTHLY) }
    var renewalDate by remember { mutableStateOf(initial?.renewalDate ?: LocalDate.now().plusMonths(1)) }
    var noticeDaysText by remember {
        mutableStateOf((initial?.noticePeriodDays ?: settings.defaultNoticePeriodDays).toString())
    }
    var reminderDaysText by remember {
        mutableStateOf((initial?.reminderDaysBefore ?: settings.defaultReminderDaysBefore).toString())
    }
    var categoryId by remember {
        mutableStateOf(initial?.categoryId ?: settings.categories.firstOrNull()?.id ?: "other")
    }
    var status by remember { mutableStateOf(initial?.status ?: SubStatus.ACTIVE) }
    var paymentMethod by remember { mutableStateOf(initial?.paymentMethod ?: "") }
    var cancelUrl by remember { mutableStateOf(initial?.cancelUrl ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var tagsText by remember { mutableStateOf(initial?.tags?.joinToString(", ") ?: "") }
    var autoRollover by remember { mutableStateOf(initial?.autoRollover ?: settings.defaultAutoRollover) }

    // Free Trial
    var trialEndDate by remember { mutableStateOf(initial?.trialEndDate ?: LocalDate.now().plusDays(14)) }
    var trialPriceText by remember {
        mutableStateOf(
            if (initial != null && initial.trialPrice > 0.0) "%.2f".format(Locale.GERMANY, initial.trialPrice)
            else "0,00"
        )
    }

    // Kostenteilung
    var sharedCount by remember { mutableStateOf(initial?.sharedCount ?: 1) }

    // Startdatum
    var contractStartDate by remember { mutableStateOf(initial?.contractStartDate) }

    var activeDateTarget by remember { mutableStateOf<DateTarget?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf(false) }
    var priceError by remember { mutableStateOf(false) }

    val visibleStatuses = if (settings.enableFreeTrials) SubStatus.entries
    else SubStatus.entries.filter { it != SubStatus.TRIAL }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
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
                                val parsedPrice = priceText.replace(",", ".").toDoubleOrNull()
                                val parsedTrialPrice = trialPriceText.replace(",", ".").toDoubleOrNull() ?: 0.0
                                nameError = name.isBlank()
                                priceError = parsedPrice == null || parsedPrice < 0
                                if (!nameError && !priceError) {
                                    val newPrice = parsedPrice!!
                                    val updatedHistory = buildList {
                                        initial?.priceHistory?.let { addAll(it) }
                                        if (settings.enablePriceHistory && initial != null && initial.price != newPrice) {
                                            add(PriceHistoryEntry(LocalDate.now(), initial.price, newPrice))
                                        }
                                    }
                                    val parsedTags = tagsText
                                        .split(",")
                                        .map { it.trim().removePrefix("#") }
                                        .filter { it.isNotEmpty() }
                                        .distinct()

                                    onSave(
                                        Subscription(
                                            id = initial?.id ?: UUID.randomUUID().toString(),
                                            name = name.trim(),
                                            price = newPrice,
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
                                            trialEndDate = if (status == SubStatus.TRIAL) trialEndDate else initial?.trialEndDate,
                                            trialPrice = if (status == SubStatus.TRIAL) parsedTrialPrice.coerceAtLeast(0.0) else 0.0,
                                            sharedCount = sharedCount.coerceAtLeast(1),
                                            contractStartDate = contractStartDate,
                                            priceHistory = updatedHistory
                                        )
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
                    // Schnell-Vorlagen nur bei neuem Abo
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

                    // Status inkl. Free Trial
                    Text("Status", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        visibleStatuses.forEach { item ->
                            FilterChip(
                                selected = status == item,
                                onClick = { status = item },
                                label = { Text(item.label) }
                            )
                        }
                    }

                    // Testphasen-Box
                    if (settings.enableFreeTrials && status == SubStatus.TRIAL) {
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Timer, null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Testphasen-Details (Free Trial)", fontWeight = FontWeight.Bold)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = { activeDateTarget = DateTarget.TRIAL_END },
                                        modifier = Modifier.weight(1f).height(54.dp),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Ende: ${trialEndDate.format(Subscription.DATE_FORMAT)}")
                                    }
                                    OutlinedTextField(
                                        value = trialPriceText,
                                        onValueChange = { trialPriceText = it },
                                        label = { Text("Test-Preis (${settings.currency.symbol})") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(7, 14, 30, 90).forEach { days ->
                                        AssistChip(
                                            onClick = { trialEndDate = LocalDate.now().plusDays(days.toLong()) },
                                            label = { Text("+$days T.") }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; nameError = false },
                        label = { Text("Name *") },
                        placeholder = { Text("z. B. Spotify, Hetzner, Fitnessstudio") },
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
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(renewalDate.format(Subscription.DATE_FORMAT))
                            }
                        }
                    }

                    Text("Zahlungsintervall", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BillingCycle.entries.forEach { item ->
                            FilterChip(
                                selected = cycle == item,
                                onClick = { cycle = item },
                                label = { Text(item.label) }
                            )
                        }
                    }

                    // Kostenteilung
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
                        val parsed = priceText.replace(",", ".").toDoubleOrNull()
                        if (sharedCount > 1 && parsed != null && parsed > 0) {
                            Text(
                                text = "Dein Anteil: ${settings.currency.format(parsed / sharedCount)} / ${cycle.shortLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Text("Kündigungsfrist & Erinnerung", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = noticeDaysText,
                            onValueChange = { noticeDaysText = it.filter(Char::isDigit) },
                            label = { Text("Frist (Tage)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = reminderDaysText,
                            onValueChange = { reminderDaysText = it.filter(Char::isDigit) },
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
                                Text("Vertragsbeginn (optional)", style = MaterialTheme.typography.labelLarge)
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
                                    Text("Datum wählen")
                                }
                            }
                        }
                        initial?.estimatedTotalSpent(useMyShare = settings.useMyShareInTotals)?.let { spent ->
                            Text(
                                text = "Geschätzte Gesamtausgaben bisher: ${settings.currency.format(spent)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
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

                    // Preis-Historie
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
            DateTarget.TRIAL_END -> trialEndDate
            DateTarget.CONTRACT_START -> contractStartDate ?: LocalDate.now()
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
                            DateTarget.TRIAL_END -> trialEndDate = picked
                            DateTarget.CONTRACT_START -> contractStartDate = picked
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
