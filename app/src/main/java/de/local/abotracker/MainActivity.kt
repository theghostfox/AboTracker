package de.local.abotracker

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import de.local.abotracker.data.AppRepository
import de.local.abotracker.data.FullBackup
import de.local.abotracker.model.*
import de.local.abotracker.ui.screens.SettingsScreen
import de.local.abotracker.ui.screens.StatisticsScreen
import de.local.abotracker.ui.screens.SubscriptionEditorDialog
import de.local.abotracker.ui.screens.SubscriptionsScreen
import de.local.abotracker.ui.theme.AboTrackerTheme
import de.local.abotracker.worker.ReminderWorker
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class MainTab(val label: String) {
    SUBSCRIPTIONS("Abos"),
    STATISTICS("Statistik"),
    SETTINGS("Einstellungen")
}

class MainActivity : ComponentActivity() {
    /** Wird bei jeder Rückkehr aktualisiert, damit Fristen nach Mitternacht nicht veraltet sind. */
    private var today by mutableStateOf(LocalDate.now())

    override fun onResume() {
        super.onResume()
        today = LocalDate.now()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        ReminderWorker.schedule(this)

        setContent {
            val context = LocalContext.current
            val repo = remember { AppRepository(context) }

            var subscriptions by remember { mutableStateOf(repo.loadSubscriptions()) }
            var settings by remember { mutableStateOf(repo.loadSettings()) }
            val scope = rememberCoroutineScope()
            var activeTab by rememberSaveable { mutableStateOf(MainTab.SUBSCRIPTIONS) }
            var privacyRevealed by remember { mutableStateOf(false) }

            var showSortMenu by remember { mutableStateOf(false) }
            // Saveable: Rotation bzw. ein Prozess-Neustart während der Dateiauswahl darf weder Eingaben
            // verwerfen noch aus „Mergen“ unbemerkt „Ersetzen“ machen.
            var editingId by rememberSaveable { mutableStateOf<String?>(null) }
            var showEditor by rememberSaveable { mutableStateOf(false) }
            var importMergeMode by rememberSaveable { mutableStateOf(false) }
            var pendingReplace by remember { mutableStateOf<FullBackup?>(null) }
            val screenStates = rememberSaveableStateHolder()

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

            fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

            val onSaveError: (Throwable) -> Unit = {
                runOnUiThread { toast("Speichern fehlgeschlagen – ist der Gerätespeicher voll?") }
            }

            fun saveSubs(updated: List<Subscription>) {
                subscriptions = updated
                repo.saveSubscriptions(updated, onSaveError)
            }

            fun saveSettings(updated: AppSettings) {
                settings = updated
                repo.saveSettings(updated, onSaveError)
            }

            fun openEditor(id: String?) {
                editingId = id
                showEditor = true
            }

            val notificationPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (!granted) toast("Benachrichtigungen deaktiviert")
            }

            LaunchedEffect(settings.notificationsEnabled) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    settings.notificationsEnabled &&
                    !ReminderWorker.hasPermission(context)
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            fun export(uri: Uri, successText: String, content: () -> String) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            // "wt" kürzt vorhandene Dateien; mit "w" blieben beim Überschreiben Reste am Ende stehen
                            val stream = contentResolver.openOutputStream(uri, "wt") ?: error("Datei nicht beschreibbar")
                            stream.use { it.write(content().toByteArray()) }
                        }
                    }
                    toast(if (result.isSuccess) successText else "Export fehlgeschlagen")
                }
            }

            val exportJsonLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    export(uri, "JSON-Backup gespeichert") { repo.exportFullBackupJson(subscriptions, settings) }
                }
            }

            val exportCsvLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("text/csv")
            ) { uri ->
                if (uri != null) {
                    // UTF-8-BOM, damit Excel Umlaute korrekt erkennt
                    export(uri, "CSV-Tabelle gespeichert") { "\uFEFF" + repo.exportCsv(subscriptions, settings) }
                }
            }

            fun replaceWith(backup: FullBackup) {
                saveSubs(backup.subscriptions)
                backup.settings?.let { saveSettings(it) }
                toast("${backup.subscriptions.size} Abos importiert")
            }

            fun mergeWith(backup: FullBackup) {
                val existingIds = subscriptions.map { it.id }.toSet()
                val added = backup.subscriptions.filterNot { it.id in existingIds }
                // Eigene Kategorien der neuen Abos mit übernehmen, sonst landen diese unter „Sonstiges“
                val neededIds = added.map { it.categoryId }.toSet() - settings.categories.map { it.id }.toSet()
                val newCategories = backup.settings?.categories.orEmpty().filter { it.id in neededIds }
                if (newCategories.isNotEmpty()) {
                    saveSettings(settings.copy(categories = settings.categories + newCategories))
                }
                saveSubs(subscriptions + added)
                toast("${added.size} neue Abos hinzugefügt")
            }

            val importJsonLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        val backup = withContext(Dispatchers.IO) {
                            runCatching {
                                val stream = contentResolver.openInputStream(uri) ?: error("Datei leer")
                                repo.importBackupJson(stream.bufferedReader().use { it.readText() })
                            }.getOrNull()
                        }
                        when {
                            backup == null -> toast("Import fehlgeschlagen (kein gültiges Abo-Tracker-Backup)")
                            importMergeMode -> mergeWith(backup)
                            subscriptions.isEmpty() -> replaceWith(backup)
                            else -> pendingReplace = backup
                        }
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
                                                                fontWeight = if (opt == settings.defaultSort) FontWeight.Bold else FontWeight.Normal
                                                            )
                                                        },
                                                        onClick = {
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
                                    onClick = { openEditor(null) }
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
                                .consumeWindowInsets(innerPadding)
                                .imePadding()
                        ) {
                            // Bewahrt Filter, Suche und Scrollposition beim Tab-Wechsel
                            screenStates.SaveableStateProvider(activeTab.name) {
                                when (activeTab) {
                                    MainTab.SUBSCRIPTIONS -> SubscriptionsScreen(
                                        subscriptions = subscriptions,
                                        settings = settings,
                                        today = today,
                                        privacyRevealed = privacyRevealed,
                                        onTogglePrivacyReveal = { privacyRevealed = !privacyRevealed },
                                        onAddClick = { openEditor(null) },
                                        onEditClick = { sub -> openEditor(sub.id) },
                                        onQuickConvertTrial = { sub ->
                                            saveSubs(subscriptions.map { if (it.id == sub.id) it.convertedToActive(today) else it })
                                            toast("„${sub.name}“ ist jetzt aktiv")
                                        },
                                        onQuickMarkCancelled = { sub ->
                                            val updated = subscriptions.map {
                                                if (it.id == sub.id) {
                                                    it.copy(
                                                        status = SubStatus.CANCELLED,
                                                        cancelledDate = today
                                                    )
                                                } else it
                                            }
                                            saveSubs(updated)
                                            toast("„${sub.name}“ als gekündigt markiert")
                                        },
                                        onOpenCancelUrl = { url ->
                                            val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
                                            }.onFailure {
                                                toast("Link konnte nicht geöffnet werden")
                                            }
                                        }
                                    )

                                    MainTab.STATISTICS -> StatisticsScreen(
                                        subscriptions = subscriptions,
                                        settings = settings,
                                        today = today,
                                        privacyRevealed = privacyRevealed,
                                        onEnableContractStartDate = {
                                            saveSettings(settings.copy(enableContractStartDate = true))
                                            toast("Startdatum-Feld im Editor aktiviert")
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
                                                    "test",
                                                    "Abo-Tracker Test",
                                                    "Offline-Erinnerungen funktionieren einwandfrei!"
                                                )
                                                toast("Test-Benachrichtigung gesendet")
                                            }
                                        },
                                        onLoadDemoData = {
                                            saveSubs(subscriptions + SubTemplates.createDemoSubscriptions())
                                            toast("Beispiel-Abos hinzugefügt")
                                            activeTab = MainTab.SUBSCRIPTIONS
                                        },
                                        onResetAllData = {
                                            saveSubs(emptyList())
                                            saveSettings(AppSettings())
                                            toast("Alle Daten zurückgesetzt")
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (showEditor) {
                        val editingSub = editingId?.let { id -> subscriptions.firstOrNull { it.id == id } }
                        SubscriptionEditorDialog(
                            initial = editingSub,
                            settings = settings,
                            today = today,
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

                    pendingReplace?.let { backup ->
                        AlertDialog(
                            onDismissRequest = { pendingReplace = null },
                            title = { Text("Alle Abos ersetzen?") },
                            text = {
                                Text(
                                    "Das Backup enthält ${backup.subscriptions.size} Abo(s). Deine aktuellen " +
                                        "${subscriptions.size} Abo(s) werden dadurch gelöscht" +
                                        if (backup.settings != null) " und die Einstellungen überschrieben." else "."
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    pendingReplace = null
                                    replaceWith(backup)
                                }) { Text("Ersetzen", color = MaterialTheme.colorScheme.error) }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingReplace = null }) { Text("Abbrechen") }
                            }
                        )
                    }
                }
            }
        }
    }
}
