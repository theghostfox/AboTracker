package de.local.abotracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.local.abotracker.model.*
import de.local.abotracker.ui.components.SettingsSectionHeader
import de.local.abotracker.ui.components.SettingsToggleRow
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onExportJson: () -> Unit,
    onImportJsonReplace: () -> Unit,
    onImportJsonMerge: () -> Unit,
    onExportCsv: () -> Unit,
    onTestNotification: () -> Unit,
    onLoadDemoData: () -> Unit,
    onResetAllData: () -> Unit
) {
    var budgetText by rememberSaveable { mutableStateOf(formatBudget(settings.monthlyBudgetLimit)) }
    // Nur bei Änderungen von außen (Import, Zurücksetzen) übernehmen – sonst ließe sich „49,9“ nicht eintippen
    LaunchedEffect(settings.monthlyBudgetLimit) {
        val typed = CurrencyOption.parseAmount(budgetText)
        if (typed != null && typed > 0 && typed != settings.monthlyBudgetLimit) {
            budgetText = formatBudget(settings.monthlyBudgetLimit)
        }
    }
    var newCategoryName by remember { mutableStateOf("") }
    var newCategoryColor by remember { mutableLongStateOf(CustomCategory.PALETTE.first()) }
    var newPaymentMethod by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 40.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Design & Oberfläche
        item {
            SettingsSectionHeader("Design & Oberfläche")
            Text("Farbschema", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { onUpdateSettings(settings.copy(themeMode = mode)) },
                        label = { Text(mode.label) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Akzentfarbe", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentPreset.entries.forEach { preset ->
                    val selected = settings.accentPreset == preset
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(preset.seedHex))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { onUpdateSettings(settings.copy(accentPreset = preset)) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            SettingsToggleRow(
                title = "Kompakte Kartenansicht",
                subtitle = "Mehr Abos gleichzeitig auf dem Bildschirm",
                checked = settings.compactMode,
                onCheckedChange = { onUpdateSettings(settings.copy(compactMode = it)) }
            )
            SettingsToggleRow(
                title = "Kategorie-Farbstreifen",
                subtitle = "Farbige Seitenleiste an jeder Abo-Karte",
                checked = settings.showCategoryColorBar,
                onCheckedChange = { onUpdateSettings(settings.copy(showCategoryColorBar = it)) }
            )
            SettingsToggleRow(
                title = "Fortschrittsbalken bei Testphasen",
                subtitle = "Zeigt den zeitlichen Verlauf mehr-monatiger Testabos",
                checked = settings.showTrialProgressOnCard,
                enabled = settings.enableFreeTrials,
                onCheckedChange = { onUpdateSettings(settings.copy(showTrialProgressOnCard = it)) }
            )
            SettingsToggleRow(
                title = "Monats-Umrechnung auf Karte",
                subtitle = "Bei Jahres-/Quartalsabos zusätzlich „≈ €/Monat“ anzeigen",
                checked = settings.showMonthlyEquivalentOnCard,
                onCheckedChange = { onUpdateSettings(settings.copy(showMonthlyEquivalentOnCard = it)) }
            )
            SettingsToggleRow(
                title = "Notizen-Vorschau auf Karte",
                checked = settings.showNotesPreviewOnCard,
                onCheckedChange = { onUpdateSettings(settings.copy(showNotesPreviewOnCard = it)) }
            )
            SettingsToggleRow(
                title = "Kündigungs-Link-Button auf Karte",
                checked = settings.showCancelLinkButton,
                onCheckedChange = { onUpdateSettings(settings.copy(showCancelLinkButton = it)) }
            )
            SettingsToggleRow(
                title = "Suchleiste anzeigen",
                checked = settings.showSearchBar,
                onCheckedChange = { onUpdateSettings(settings.copy(showSearchBar = it)) }
            )
            SettingsToggleRow(
                title = "Kategorie-Filterleiste anzeigen",
                checked = settings.showCategoryFilterRow,
                onCheckedChange = { onUpdateSettings(settings.copy(showCategoryFilterRow = it)) }
            )
            SettingsToggleRow(
                title = "Schnell-Vorlagen im Editor",
                subtitle = "Bekannte Dienste mit 1 Klick vorbefüllen",
                checked = settings.showQuickTemplates,
                onCheckedChange = { onUpdateSettings(settings.copy(showQuickTemplates = it)) }
            )
            HorizontalDivider()
        }

        // 2. Funktionen & Berechnungen
        item {
            SettingsSectionHeader("Funktionen & Berechnungen")
            Text("Währung", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CurrencyOption.entries.forEach { cur ->
                    FilterChip(
                        selected = settings.currency == cur,
                        onClick = { onUpdateSettings(settings.copy(currency = cur)) },
                        label = { Text(cur.label) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            SettingsToggleRow(
                title = "Testphasen-Modus (Free & Aktions-Abos)",
                subtitle = "Kostenlose & vergünstigte Testphasen separat tracken",
                checked = settings.enableFreeTrials,
                onCheckedChange = { onUpdateSettings(settings.copy(enableFreeTrials = it)) }
            )
            SettingsToggleRow(
                title = "Vergünstigte Testabos in Monatsbetrag einrechnen",
                subtitle = "Testabos mit Preis > 0 € zählen sofort im Dashboard & Budget mit",
                checked = settings.includePaidTrialsInTotals,
                enabled = settings.enableFreeTrials,
                onCheckedChange = { onUpdateSettings(settings.copy(includePaidTrialsInTotals = it)) }
            )
            SettingsToggleRow(
                title = "Testphasen in 12-Monats-Prognose fortführen",
                subtitle = "Rechnet nach Ablauf der Testphase mit dem Normalpreis weiter",
                checked = settings.includeTrialsInForecast,
                enabled = settings.enableFreeTrials,
                onCheckedChange = { onUpdateSettings(settings.copy(includeTrialsInForecast = it)) }
            )
            SettingsToggleRow(
                title = "Kostenteilung (Shared Abos)",
                subtitle = "Abos durch 2–6 Personen teilen (z. B. Familien-Tarife)",
                checked = settings.enableSharedCosts,
                onCheckedChange = { onUpdateSettings(settings.copy(enableSharedCosts = it)) }
            )
            SettingsToggleRow(
                title = "Nur meinen Anteil in Summen rechnen",
                subtitle = "Aus = voller Gesamtbetrag wird angezeigt",
                checked = settings.useMyShareInTotals,
                enabled = settings.enableSharedCosts,
                onCheckedChange = { onUpdateSettings(settings.copy(useMyShareInTotals = it)) }
            )
            SettingsToggleRow(
                title = "Monatliches Budget-Limit",
                subtitle = "Fortschrittsbalken & Warnung im Dashboard",
                checked = settings.enableBudgetLimit,
                onCheckedChange = { onUpdateSettings(settings.copy(enableBudgetLimit = it)) }
            )
            if (settings.enableBudgetLimit) {
                OutlinedTextField(
                    value = budgetText,
                    onValueChange = { raw ->
                        budgetText = raw.filter { it.isDigit() || it == '.' || it == ',' }
                        CurrencyOption.parseAmount(budgetText)?.let { v ->
                            if (v > 0) onUpdateSettings(settings.copy(monthlyBudgetLimit = v))
                        }
                    },
                    label = { Text("Monats-Limit (${settings.currency.symbol})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                )
            }

            SettingsToggleRow(
                title = "Jahreskosten im Dashboard anzeigen",
                checked = settings.showYearlyCost,
                onCheckedChange = { onUpdateSettings(settings.copy(showYearlyCost = it)) }
            )
            SettingsToggleRow(
                title = "Wochenkosten im Dashboard anzeigen",
                checked = settings.showWeeklyCost,
                onCheckedChange = { onUpdateSettings(settings.copy(showWeeklyCost = it)) }
            )
            SettingsToggleRow(
                title = "Tageskosten im Dashboard anzeigen",
                checked = settings.showDailyCost,
                onCheckedChange = { onUpdateSettings(settings.copy(showDailyCost = it)) }
            )
            SettingsToggleRow(
                title = "Ersparnis gekündigter Abos im Dashboard",
                checked = settings.showSavingsFromCancelled,
                onCheckedChange = { onUpdateSettings(settings.copy(showSavingsFromCancelled = it)) }
            )
            SettingsToggleRow(
                title = "Preis-Verlauf automatisch protokollieren",
                subtitle = "Speichert alte Preise bei Preiserhöhungen für die Historie",
                checked = settings.enablePriceHistory,
                onCheckedChange = { onUpdateSettings(settings.copy(enablePriceHistory = it)) }
            )
            SettingsToggleRow(
                title = "Tags aktivieren",
                subtitle = "Eigene Schlagwörter pro Abo (z. B. #Arbeit, #Familie)",
                checked = settings.enableTags,
                onCheckedChange = { onUpdateSettings(settings.copy(enableTags = it)) }
            )
            SettingsToggleRow(
                title = "Vertragsbeginn im Editor anzeigen",
                subtitle = "Für exakte Vergangenheits-Statistiken & Gesamtkosten",
                checked = settings.enableContractStartDate,
                onCheckedChange = { onUpdateSettings(settings.copy(enableContractStartDate = it)) }
            )
            SettingsToggleRow(
                title = "Standard: Automatisches Fortschreiben",
                subtitle = "Für neu angelegte Abos voraktivieren",
                checked = settings.defaultAutoRollover,
                onCheckedChange = { onUpdateSettings(settings.copy(defaultAutoRollover = it)) }
            )
            HorizontalDivider()
        }

        // 3. Statistik-Module (Aktuell & Vorschau)
        item {
            SettingsSectionHeader("Statistik-Module: Aktuell & Vorschau")
            SettingsToggleRow(
                title = "Ausgaben nach Kategorie",
                checked = settings.statsShowCategoryBreakdown,
                onCheckedChange = { onUpdateSettings(settings.copy(statsShowCategoryBreakdown = it)) }
            )
            SettingsToggleRow(
                title = "Nächste Abbuchungen (30 Tage)",
                checked = settings.statsShowUpcoming,
                onCheckedChange = { onUpdateSettings(settings.copy(statsShowUpcoming = it)) }
            )
            SettingsToggleRow(
                title = "12-Monats-Abbuchungsvorschau",
                checked = settings.statsShowMonthlyForecast,
                onCheckedChange = { onUpdateSettings(settings.copy(statsShowMonthlyForecast = it)) }
            )
            SettingsToggleRow(
                title = "Verteilung nach Zahlungsmethode",
                checked = settings.statsShowPaymentBreakdown,
                onCheckedChange = { onUpdateSettings(settings.copy(statsShowPaymentBreakdown = it)) }
            )
            SettingsToggleRow(
                title = "Top 5 teuerste Abos",
                checked = settings.statsShowTopExpensive,
                onCheckedChange = { onUpdateSettings(settings.copy(statsShowTopExpensive = it)) }
            )
            SettingsToggleRow(
                title = "Ersparnis-Übersicht (gekündigt & geteilt)",
                checked = settings.statsShowSavingsCard,
                onCheckedChange = { onUpdateSettings(settings.copy(statsShowSavingsCard = it)) }
            )
            SettingsToggleRow(
                title = "Testphasen-Auswertung",
                checked = settings.statsShowTrialSummary,
                enabled = settings.enableFreeTrials,
                onCheckedChange = { onUpdateSettings(settings.copy(statsShowTrialSummary = it)) }
            )
            HorizontalDivider()
        }

        // 4. Statistik-Module (Vergangenheit)
        item {
            SettingsSectionHeader("Statistik-Module: Vergangenheit")
            SettingsToggleRow(
                title = "Vergangenheits-Statistik aktivieren",
                subtitle = "Eigener Bereich für historische Ausgaben & Zeiträume",
                checked = settings.statsShowPastHistoryTab,
                onCheckedChange = { onUpdateSettings(settings.copy(statsShowPastHistoryTab = it)) }
            )
            SettingsToggleRow(
                title = "Abos ohne Startdatum rückwärts schätzen",
                subtitle = "Aus = nur Abos mit explizitem Startdatum zählen in der Historie",
                checked = settings.pastStatsEstimateWithoutStartDate,
                enabled = settings.statsShowPastHistoryTab,
                onCheckedChange = { onUpdateSettings(settings.copy(pastStatsEstimateWithoutStartDate = it)) }
            )
            SettingsToggleRow(
                title = "Monatsverlauf (mit Einzelabbuchungen)",
                checked = settings.statsPastShowMonthlyChart,
                enabled = settings.statsShowPastHistoryTab,
                onCheckedChange = { onUpdateSettings(settings.copy(statsPastShowMonthlyChart = it)) }
            )
            SettingsToggleRow(
                title = "Ausgaben-Ranking pro Abo",
                checked = settings.statsPastShowSubRanking,
                enabled = settings.statsShowPastHistoryTab,
                onCheckedChange = { onUpdateSettings(settings.copy(statsPastShowSubRanking = it)) }
            )
            SettingsToggleRow(
                title = "Kategorien-Verteilung (Vergangenheit)",
                checked = settings.statsPastShowCategoryBreakdown,
                enabled = settings.statsShowPastHistoryTab,
                onCheckedChange = { onUpdateSettings(settings.copy(statsPastShowCategoryBreakdown = it)) }
            )
            SettingsToggleRow(
                title = "Jahresvergleich",
                checked = settings.statsPastShowYearlyComparison,
                enabled = settings.statsShowPastHistoryTab,
                onCheckedChange = { onUpdateSettings(settings.copy(statsPastShowYearlyComparison = it)) }
            )
            SettingsToggleRow(
                title = "Preisänderungen-Verlauf",
                checked = settings.statsPastShowPriceChanges,
                enabled = settings.statsShowPastHistoryTab,
                onCheckedChange = { onUpdateSettings(settings.copy(statsPastShowPriceChanges = it)) }
            )
            HorizontalDivider()
        }

        // 5. Erinnerungen & Standard-Fristen
        item {
            SettingsSectionHeader("Erinnerungen & Fristen")
            SettingsToggleRow(
                title = "Lokale Erinnerungen aktivieren",
                subtitle = "Läuft 100 % offline über Android WorkManager",
                checked = settings.notificationsEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(notificationsEnabled = it)) }
            )
            SettingsToggleRow(
                title = "Vor Kündigungsfrist erinnern",
                checked = settings.notifyOnDeadline,
                enabled = settings.notificationsEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(notifyOnDeadline = it)) }
            )
            SettingsToggleRow(
                title = "Vor Abbuchung erinnern",
                subtitle = "Gilt auch für Raten vergünstigter Testabos",
                checked = settings.notifyOnRenewal,
                enabled = settings.notificationsEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(notifyOnRenewal = it)) }
            )
            SettingsToggleRow(
                title = "Vor Ablauf von Testphasen erinnern",
                checked = settings.notifyOnTrialEnd,
                enabled = settings.notificationsEnabled && settings.enableFreeTrials,
                onCheckedChange = { onUpdateSettings(settings.copy(notifyOnTrialEnd = it)) }
            )

            Spacer(Modifier.height(6.dp))
            Text("Standard-Kündigungsfrist für neue Abos", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 1, 7, 14, 30, 90).forEach { d ->
                    FilterChip(
                        selected = settings.defaultNoticePeriodDays == d,
                        onClick = { onUpdateSettings(settings.copy(defaultNoticePeriodDays = d)) },
                        label = { Text(if (d == 0) "0 T." else "$d T.") }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text("Testphasen-Vorwarnung (Tage vorher)", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 2, 3, 5, 7).forEach { d ->
                    FilterChip(
                        selected = settings.trialNotifyDaysBefore == d,
                        onClick = { onUpdateSettings(settings.copy(trialNotifyDaysBefore = d)) },
                        label = { Text("$d T.") }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text("Gelbe Warn-Schwelle für Frist-Badges", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(7, 14, 21, 30).forEach { d ->
                    FilterChip(
                        selected = settings.warningDeadlineDays == d,
                        onClick = { onUpdateSettings(settings.copy(warningDeadlineDays = d)) },
                        label = { Text("$d T.") }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = onTestNotification, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.NotificationsActive, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Test-Benachrichtigung sofort senden")
            }
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
        }

        // 6. Privatsphäre & Sicherheit
        item {
            SettingsSectionHeader("Privatsphäre & Sicherheit")
            SettingsToggleRow(
                title = "Diskret-Modus (Preise ausblenden)",
                subtitle = "Zeigt ••• statt Beträgen (Antippen im Dashboard deckt kurz auf)",
                checked = settings.privacyModeBlurPrices,
                onCheckedChange = { onUpdateSettings(settings.copy(privacyModeBlurPrices = it)) }
            )
            SettingsToggleRow(
                title = "Screenshot-Schutz (FLAG_SECURE)",
                subtitle = "Verhindert Screenshots & App-Switcher-Vorschau",
                checked = settings.blockScreenshots,
                onCheckedChange = { onUpdateSettings(settings.copy(blockScreenshots = it)) }
            )
            HorizontalDivider()
        }

        // 7. Eigene Kategorien verwalten
        item {
            SettingsSectionHeader("Eigene Kategorien")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                settings.categories.forEach { cat ->
                    InputChip(
                        selected = false,
                        onClick = {},
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(cat.colorHex))
                            )
                        },
                        label = { Text(cat.name) },
                        trailingIcon = if (settings.categories.size > 1) {
                            {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Entfernen",
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable {
                                            onUpdateSettings(
                                                settings.copy(categories = settings.categories.filterNot { it.id == cat.id })
                                            )
                                        }
                                )
                            }
                        } else null
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text("Neue Kategorie") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val trimmed = newCategoryName.trim()
                        if (trimmed.isNotEmpty()) {
                            val newCat = CustomCategory(
                                id = UUID.randomUUID().toString(),
                                name = trimmed,
                                colorHex = newCategoryColor
                            )
                            onUpdateSettings(settings.copy(categories = settings.categories + newCat))
                            newCategoryName = ""
                        }
                    }
                ) { Text("Hinzufügen") }
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CustomCategory.PALETTE.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (newCategoryColor == hex) 2.5.dp else 0.dp,
                                color = if (newCategoryColor == hex) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { newCategoryColor = hex }
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(top = 10.dp))
        }

        // 8. Eigene Zahlungsmethoden
        item {
            SettingsSectionHeader("Schnellauswahl Zahlungsmethoden")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                settings.paymentMethods.forEach { method ->
                    InputChip(
                        selected = false,
                        onClick = {},
                        label = { Text(method) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Entfernen",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable {
                                        onUpdateSettings(
                                            settings.copy(paymentMethods = settings.paymentMethods.filterNot { it == method })
                                        )
                                    }
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newPaymentMethod,
                    onValueChange = { newPaymentMethod = it },
                    label = { Text("Neue Zahlungsart") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val trimmed = newPaymentMethod.trim()
                        if (trimmed.isNotEmpty() && trimmed !in settings.paymentMethods) {
                            onUpdateSettings(settings.copy(paymentMethods = settings.paymentMethods + trimmed))
                            newPaymentMethod = ""
                        }
                    }
                ) { Text("Hinzufügen") }
            }
            HorizontalDivider(modifier = Modifier.padding(top = 10.dp))
        }

        // 9. Backup, Export & Daten
        item {
            SettingsSectionHeader("Offline-Backup & Export")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onExportJson, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FileUpload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Komplett-Backup exportieren (.json)")
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onImportJsonReplace, modifier = Modifier.weight(1f)) {
                        Text("Import (Ersetzen)")
                    }
                    OutlinedButton(onClick = onImportJsonMerge, modifier = Modifier.weight(1f)) {
                        Text("Import (Mergen)")
                    }
                }
                OutlinedButton(onClick = onExportCsv, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.TableView, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Als Tabelle exportieren (.csv)")
                }
                OutlinedButton(onClick = onLoadDemoData, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Star, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Beispiel-Abos hinzufügen")
                }
                TextButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.RestartAlt, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Alle Daten zurücksetzen", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Alles zurücksetzen?") },
            text = { Text("Alle Abos werden gelöscht und die Einstellungen auf Standard zurückgesetzt. Tipp: Vorher ein JSON-Backup exportieren!") },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onResetAllData()
                }) { Text("Zurücksetzen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Abbrechen") }
            }
        )
    }
}

private fun formatBudget(value: Double): String =
    if (value % 1.0 == 0.0) "%.0f".format(Locale.GERMANY, value) else "%.2f".format(Locale.GERMANY, value)
