package de.local.abotracker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import de.local.abotracker.data.AppRepository
import de.local.abotracker.model.*
import de.local.abotracker.ui.screens.SettingsScreen
import de.local.abotracker.ui.screens.StatisticsScreen
import de.local.abotracker.ui.screens.SubscriptionEditorDialog
import de.local.abotracker.ui.screens.SubscriptionsScreen
import de.local.abotracker.ui.theme.AboTrackerTheme
import de.local.abotracker.worker.ReminderWorker
import java.time.LocalDate

private enum class MainTab(val label: String) {
    SUBSCRIPTIONS("Abos"),
    STATISTICS("Statistik"),
    SETTINGS("Einstellungen")
}

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReminderWorker.schedule(this)

        setContent {
            val context = LocalContext.current
            val repo = remember { AppRepository(context) }

            var subscriptions by remember { mutableStateOf(repo.loadSubscriptions()) }
            var settings by remember { mutableStateOf(repo.loadSettings()) }
            var activeTab by remember { mutableStateOf(MainTab.SUBSCRIPTIONS) }
            var sortOption by remember { mutableStateOf(settings.defaultSort) }
            var privacyRevealed by remember { mutableStateOf(false) }

            var showSortMenu by remember { mutableStateOf(false) }
            var editingSub by remember { mutableStateOf<Subscription?>(null) }
            var showEditor by remember { mutableStateOf(false) }
            var importMergeMode by remember { mutableStateOf(false) }

            LaunchedEffect(settings.blockScreenshots) {
                if (settings.blockScreenshots) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            fun saveSubs(updated: List<Subscription>) {
                subscriptions = updated
                repo.saveSubscriptions(updated)
            }

            fun saveSettings(updated: AppSettings) {
                settings = updated
                repo.saveSettings(updated)
            }

            val notificationPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (!granted) {
                    Toast.makeText(context, "Benachrichtigungen deaktiviert", Toast.LENGTH_SHORT).show()
                }
            }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    settings.notificationsEnabled &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            val exportJsonLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(repo.exportFullBackupJson(subscriptions, settings).toByteArray())
                        }
                    }.onSuccess {
                        Toast.makeText(context, "JSON-Backup gespeichert", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "Export fehlgeschlagen", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val exportCsvLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("text/csv")
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                            it.write(repo.exportCsv(subscriptions, settings).toByteArray())
                        }
                    }.onSuccess {
                        Toast.makeText(context, "CSV-Tabelle gespeichert", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "CSV-Export fehlgeschlagen", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val importJsonLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        val raw = context.contentResolver.openInputStream(uri)
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            ?: error("Datei leer")
                        val backup = repo.importBackupJson(raw)
                        if (importMergeMode) {
                            val existingIds = subscriptions.map { it.id }.toSet()
                            val merged = subscriptions + backup.subscriptions.filterNot { it.id in existingIds }
                            saveSubs(merged)
                        } else {
                            saveSubs(backup.subscriptions)
                            backup.settings?.let {
                                saveSettings(it)
                                sortOption = it.defaultSort
                            }
                        }
                        backup.subscriptions.size
                    }.onSuccess { count ->
                        val modeLabel = if (importMergeMode) "zusammengeführt" else "importiert"
                        Toast.makeText(context, "$count Abos $modeLabel", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "Import fehlgeschlagen (ungültiges JSON)", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            AboTrackerTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                title = {
                                    Text(
                                        text = when (activeTab) {
                                            MainTab.SUBSCRIPTIONS -> "Abo-Tracker"
                                            MainTab.STATISTICS -> "Statistiken"
                                            MainTab.SETTINGS -> "Einstellungen"
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                actions = {
                                    if (settings.privacyModeBlurPrices && activeTab != MainTab.SETTINGS) {
                                        IconButton(onClick = { privacyRevealed = !privacyRevealed }) {
                                            Icon(
                                                if (privacyRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = "Preise ein-/ausblenden"
                                            )
                                        }
                                    }
                                    if (activeTab == MainTab.SUBSCRIPTIONS) {
                                        Box {
                                            IconButton(onClick = { showSortMenu = true }) {
                                                Icon(Icons.Default.Sort, contentDescription = "Sortieren")
                                            }
                                            DropdownMenu(
                                                expanded = showSortMenu,
                                                onDismissRequest = { showSortMenu = false }
                                            ) {
                                                SortOption.entries.forEach { opt ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                opt.label,
                                                                fontWeight = if (opt == sortOption) FontWeight.Bold else FontWeight.Normal
                                                            )
                                                        },
                                                        onClick = {
                                                            sortOption = opt
                                                            saveSettings(settings.copy(defaultSort = opt))
                                                            showSortMenu = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                        },
                        floatingActionButton = {
                            if (activeTab == MainTab.SUBSCRIPTIONS) {
                                FloatingActionButton(
                                    onClick = {
                                        editingSub = null
                                        showEditor = true
                                    }
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Abo hinzufügen")
                                }
                            }
                        },
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = activeTab == MainTab.SUBSCRIPTIONS,
                                    onClick = { activeTab = MainTab.SUBSCRIPTIONS },
                                    icon = { Icon(Icons.Default.CreditCard, null) },
                                    label = { Text(MainTab.SUBSCRIPTIONS.label) }
                                )
                                NavigationBarItem(
                                    selected = activeTab == MainTab.STATISTICS,
                                    onClick = { activeTab = MainTab.STATISTICS },
                                    icon = { Icon(Icons.Default.BarChart, null) },
                                    label = { Text(MainTab.STATISTICS.label) }
                                )
                                NavigationBarItem(
                                    selected = activeTab == MainTab.SETTINGS,
                                    onClick = { activeTab = MainTab.SETTINGS },
                                    icon = { Icon(Icons.Default.Settings, null) },
                                    label = { Text(MainTab.SETTINGS.label) }
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (activeTab) {
                                MainTab.SUBSCRIPTIONS -> SubscriptionsScreen(
                                    subscriptions = subscriptions,
                                    settings = settings,
                                    sortOption = sortOption,
                                    privacyRevealed = privacyRevealed,
                                    onTogglePrivacyReveal = { privacyRevealed = !privacyRevealed },
                                    onAddClick = {
                                        editingSub = null
                                        showEditor = true
                                    },
                                    onEditClick = { sub ->
                                        editingSub = sub
                                        showEditor = true
                                    },
                                    onQuickConvertTrial = { sub ->
                                        val endDate = sub.trialEndDate ?: LocalDate.now()
                                        val nextDate = sub.cycle.advance(endDate)
                                        val updated = subscriptions.map {
                                            if (it.id == sub.id) {
                                                it.copy(
                                                    status = SubStatus.ACTIVE,
                                                    renewalDate = nextDate,
                                                    contractStartDate = it.contractStartDate ?: it.trialStartDate ?: LocalDate.now()
                                                )
                                            } else it
                                        }
                                        saveSubs(updated)
                                        Toast.makeText(context, "„${sub.name}“ ist jetzt aktiv", Toast.LENGTH_SHORT).show()
                                    },
                                    onQuickMarkCancelled = { sub ->
                                        val updated = subscriptions.map {
                                            if (it.id == sub.id) {
                                                it.copy(
                                                    status = SubStatus.CANCELLED,
                                                    cancelledDate = LocalDate.now()
                                                )
                                            } else it
                                        }
                                        saveSubs(updated)
                                        Toast.makeText(context, "„${sub.name}“ als gekündigt markiert", Toast.LENGTH_SHORT).show()
                                    },
                                    onOpenCancelUrl = { url ->
                                        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
                                        }.onFailure {
                                            Toast.makeText(context, "Link konnte nicht geöffnet werden", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )

                                MainTab.STATISTICS -> StatisticsScreen(
                                    subscriptions = subscriptions,
                                    settings = settings,
                                    privacyRevealed = privacyRevealed,
                                    onEnableContractStartDate = {
                                        saveSettings(settings.copy(enableContractStartDate = true))
                                        Toast.makeText(context, "Startdatum-Feld im Editor aktiviert", Toast.LENGTH_SHORT).show()
                                    }
                                )

                                MainTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    onUpdateSettings = { saveSettings(it) },
                                    onExportJson = {
                                        exportJsonLauncher.launch("abo-tracker-backup-${LocalDate.now()}.json")
                                    },
                                    onImportJsonReplace = {
                                        importMergeMode = false
                                        importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    onImportJsonMerge = {
                                        importMergeMode = true
                                        importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    onExportCsv = {
                                        exportCsvLauncher.launch("abo-tracker-${LocalDate.now()}.csv")
                                    },
                                    onTestNotification = {
                                        if (!ReminderWorker.hasPermission(context) &&
                                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                                        ) {
                                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            ReminderWorker.sendNotification(
                                                context,
                                                999_999,
                                                "Abo-Tracker Test",
                                                "Offline-Erinnerungen funktionieren einwandfrei!"
                                            )
                                            Toast.makeText(context, "Test-Benachrichtigung gesendet", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onLoadDemoData = {
                                        saveSubs(subscriptions + SubTemplates.createDemoSubscriptions())
                                        Toast.makeText(context, "Beispiel-Abos hinzugefügt", Toast.LENGTH_SHORT).show()
                                        activeTab = MainTab.SUBSCRIPTIONS
                                    },
                                    onResetAllData = {
                                        saveSubs(emptyList())
                                        saveSettings(AppSettings())
                                        Toast.makeText(context, "Alle Daten zurückgesetzt", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }

                    if (showEditor) {
                        SubscriptionEditorDialog(
                            initial = editingSub,
                            settings = settings,
                            onDismiss = { showEditor = false },
                            onSave = { saved ->
                                val updated = if (subscriptions.any { it.id == saved.id }) {
                                    subscriptions.map { if (it.id == saved.id) saved else it }
                                } else {
                                    subscriptions + saved
                                }
                                saveSubs(updated)
                                showEditor = false
                            },
                            onDelete = editingSub?.let { target ->
                                {
                                    saveSubs(subscriptions.filterNot { it.id == target.id })
                                    showEditor = false
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
