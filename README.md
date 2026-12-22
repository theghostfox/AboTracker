# Abo-Tracker

[![Android](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose%20%2F%20M3-4285F4)](https://developer.android.com/jetpack/compose)
[![Offline](https://img.shields.io/badge/Internet--Berechtigung-Keine-success)](#datenschutz--offline-prinzip)

Eine schlanke, lokal laufende Android-App (Kotlin + Jetpack Compose / Material 3) zum Verwalten von Abonnements, kostenlosen & vergünstigten Testphasen, Kündigungsfristen und historischen Ausgaben – ohne Cloud, ohne Konto und ohne Tracking.

---

## Funktionsumfang

### Abo-Verwaltung & Dashboard
* **Alle relevanten Vertragsdaten:** Name, Preis, Zahlungsintervall (*wöchentlich, alle 4 Wochen, monatlich, alle 2 Monate, vierteljährlich, halbjährlich, jährlich, alle 2 Jahre*), Verlängerungsdatum, Kündigungsfrist in Tagen, Zahlungsmethode, Kündigungs-Link, Tags, Notizen, Vertragsbeginn und Kündigungsdatum.
* **Automatische Fristen-Logik:** Berechnet die Kündigungs-Deadline automatisch, schreibt abgelaufene Verlängerungsdaten aktiver Abos zyklisch fort und zeigt bei verpasster Frist direkt den nächstmöglichen Kündigungstermin an.
* **Pausen:** Pausierte Abos zählen weder in der Vorschau noch in der Historie, solange die Pause läuft.
* **Kosten-Dashboard:** Summiert laufende Fixkosten auf Monat und Jahr (optional zusätzlich Woche & Tag) inkl. optionalem **Monatsbudget-Limit** mit Fortschrittsbalken und Warnung.
* **Kostenteilung (Shared Abos):** Teilt gemeinsame Tarife (z. B. Duo-/Familien-Abos) durch 2–6 Personen und rechnet wahlweise nur den eigenen Anteil oder den Gesamtbetrag.
* **Schnell-Vorlagen:** Vordefinierte Vorlagen für gängige Dienste (z. B. Spotify, Netflix, Prime, ChatGPT, Claude, Fitnessstudio, Mobilfunk) zum schnellen Anlegen.

### Kostenlose & vergünstigte Testabos (Free & Paid Trials)
* **Flexible Laufzeiten:** Start- und Enddatum, Schnellwahl (*7, 14, 30 Tage* sowie *1, 2, 3, 6, 12 Monate*) oder freie Monatsanzahl (1–60 Monate).
* **Vergünstigte Aktionspreise:** Unterstützt neben kostenlosen Testphasen (`0,00 €`) auch vergünstigte Testabos mit wählbarer Abrechnungsart (*pro Monat, einmalig für die Testzeit, pro Woche, wie Normal-Intervall*) – auf Wunsch direkt im Monatsbetrag, Budget und in den Statistiken eingerechnet.
* **Übersicht & Schnellaktionen:** Fortschrittsbalken, Positionsanzeige (z. B. *„Monat 2 von 3“*), Anzeige der nächsten Test-Rate sowie 1-Klick-Buttons direkt auf der Karte (*Übernehmen* / *Gekündigt*).

### Statistiken (Aktuell, Vorschau & Vergangenheit)
* **Aktuell & Vorschau:**
  * Kosten-Überblick (Monat, Jahr, Woche, Tag, Ø pro Abo)
  * Ausgaben nach Kategorie & nach Zahlungsmethode
  * **Nächste 30 Tage:** jede anstehende Abbuchung mit Datum, Betrag und Summe
  * **12-Monats-Abbuchungsvorschau** mit realen Fälligkeiten inkl. Übergängen von Test- auf Normalpreise und markierten Jahresspitzen
  * Top 5 teuerste laufende Abos, Testphasen-Auswertung und Ersparnis-Übersicht (gekündigte & geteilte Abos)
* **Vergangenheit im Detail:**
  * Frei wählbare Zeiträume (*3M, 6M, 12M, Dieses Jahr, Letztes Jahr, Gesamt*)
  * **Aufklappbarer Monatsverlauf** bis auf jede einzelne Abbuchung mit Datum, Betrag und Status (*Testpreis, gekündigt, geschätzt*)
  * Ausgaben-Ranking pro Abo, historische Kategorien-Verteilung, Jahresvergleich und chronologischer **Preisänderungen-Verlauf** (alte Preise werden rückwirkend berücksichtigt)

### Anpassbarkeit & Privatsphäre
* **Design:** System, Hell, Dunkel oder **AMOLED-Schwarz** (`#000000`) + 7 Akzentfarben, kompakte Kartenansicht, eigene Kategorien (14-Farben-Palette) und eigene Zahlungsmethoden.
* **Modular konfigurierbar:** Fast jede Funktion, Karten-Anzeige und jedes Statistik-Modul lässt sich einzeln in den Einstellungen ein- oder ausschalten.
* **Währungen:** `EUR (€)`, `USD ($)`, `CHF`, `GBP (£)`.
* **Privatsphäre:** **Diskret-Modus** (maskiert Beträge als `•••`, Antippen deckt temporär auf) und **Screenshot-Schutz** (`FLAG_SECURE`).
* **Lokale Erinnerungen:** Periodische Offline-Prüfung über Android `WorkManager` (alle 12 Stunden, höchstens eine Meldung pro Anlass und Tag) für Kündigungsfristen, anstehende Abbuchungen (inkl. Testabo-Raten) und ablaufende Testphasen – inklusive Test-Benachrichtigung.
* **Offline-Backup & Export:** Vollständiges `.json`-Backup (Abos, Preis-Historie & Einstellungen) mit Wahl zwischen *Ersetzen* und *Mergen* sowie Excel-kompatibler `.csv`-Export (UTF-8 BOM, Semikolon) über den Android-Dateimanager.

---

## Datenschutz & Offline-Prinzip

* Die `AndroidManifest.xml` fordert **keine `INTERNET`-Berechtigung** an – die App kann technisch keine Daten senden oder empfangen.
* Einzige Berechtigung, die abgefragt wird: `POST_NOTIFICATIONS` (Android 13+) für lokale Erinnerungen. Die Bibliothek `WorkManager` ergänzt automatisch einige technische Berechtigungen (z. B. Start nach Neustart des Geräts) – keine davon erlaubt Netzwerkzugriff.
* Kein Google-Cloud-Backup: Die App-Daten sind vom automatischen Android-Backup ausgeschlossen. Der direkte Umzug auf ein neues Gerät (Android 9+) funktioniert weiterhin; ansonsten das JSON-Backup nutzen.
* Sämtliche Daten liegen ausschließlich als JSON-Dateien im internen App-Speicher (`subscriptions.json` und `settings.json`).
* Optionale Kündigungs-Links werden ausschließlich auf ausdrücklichen Tipp per Android-Intent an den installierten Browser übergeben.

---

## Installation

1. Öffne den Bereich **[Releases](../../releases)** dieses Repositories.
2. Lade die neueste `AboTracker-v*.apk` auf dein Android-Gerät (Android 8.0 / API 26 oder neuer) herunter.
3. Installiere die APK (ggf. *„Apps aus dieser Quelle zulassen“* aktivieren).

---

## Selbst bauen & GitHub Actions

### Lokal mit Gradle / Android Studio
Voraussetzungen: **JDK 17** und **Android SDK (API 35)** bzw. Android Studio.

```bash
gradle assembleDebug
```

Die fertige APK liegt anschließend unter `app/build/outputs/apk/debug/`.

Unit-Tests für Fristen-, Prognose-, Backup- und Erinnerungslogik:

```bash
gradle testDebugUnitTest
```

### Automatischer Release-Build via GitHub Actions
Der Workflow `.github/workflows/build-apk.yml` baut automatisch eine APK bei jedem Push auf `main` (reine `.md`-Änderungen werden ignoriert), bei `v*`-Tags oder per manuellem Start (*workflow_dispatch*) und erstellt ein versioniertes GitHub Release. Vorher laufen die Unit-Tests; in Pull Requests werden nur Tests und Release-Build geprüft, ohne etwas zu veröffentlichen.

Für **signierte Release-APKs** folgende 4 Repository-Secrets unter **Settings → Secrets and variables → Actions** hinterlegen:

| Secret | Beschreibung |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64-kodierte `.keystore`-Datei |
| `KEYSTORE_PASSWORD` | Passwort des Keystores |
| `KEY_ALIAS` | Alias des Schlüssels (z. B. `abotracker`) |
| `KEY_PASSWORD` | Passwort des Schlüssels |

Sind keine Signing-Secrets hinterlegt, baut der Workflow automatisch eine Debug-APK als Fallback. Achtung: Deren Signatur ist bei jedem Build eine andere, ein Update über eine installierte Version ist damit nicht möglich.

---

## Projektstruktur

```text
.
├── .github/workflows/build-apk.yml        # CI/CD: Signierter APK-Build & GitHub Release
├── app/
│   ├── build.gradle.kts
│   ├── src/main/
│   │   ├── AndroidManifest.xml            # Ohne INTERNET-Permission
│   │   ├── java/de/local/abotracker/
│   │   │   ├── MainActivity.kt            # Navigation, SAF Backup/CSV, FLAG_SECURE
│   │   │   ├── data/AppRepository.kt      # Lokale JSON-Persistenz, Backup & CSV
│   │   │   ├── model/
│   │   │   │   ├── Subscription.kt        # Abo-, Testphasen-, Prognose- & Historienlogik
│   │   │   │   ├── AppSettings.kt         # Alle Einstellungen, Themes & Währungen
│   │   │   │   └── Templates.kt           # Schnell-Vorlagen & Demo-Daten
│   │   │   ├── ui/
│   │   │   │   ├── theme/AboTheme.kt      # Light, Dark, AMOLED & Akzentfarben
│   │   │   │   ├── components/            # Wiederverwendbare UI-Bausteine
│   │   │   │   └── screens/
│   │   │   │       ├── SubscriptionsScreen.kt
│   │   │   │       ├── SubscriptionEditorDialog.kt
│   │   │   │       ├── StatisticsScreen.kt
│   │   │   │       └── SettingsScreen.kt
│   │   │   └── worker/
│   │   │       ├── Reminders.kt           # Welche Erinnerung ist wann fällig?
│   │   │       └── ReminderWorker.kt      # Offline-Erinnerungen (WorkManager)
│   │   └── res/                           # Adaptives App-Icon, Strings & Theme
│   └── src/test/                          # Unit-Tests (JVM)
├── build.gradle.kts
└── settings.gradle.kts
```

---

## Tech-Stack

* **Sprache:** Kotlin `2.0.21` (Java 17 Toolchain)
* **UI:** Jetpack Compose (BOM `2024.11.00`), Material 3, Material Icons Extended
* **Hintergrundaufgaben:** AndroidX WorkManager `2.10.0`
* **Build-System:** Gradle `8.10.2`, Android Gradle Plugin `8.7.2`
* **Android-Kompatibilität:** `minSdk 26` (Android 8.0) · `targetSdk 35`

---

## Lizenz

Dieses Projekt steht unter der **MIT-Lizenz** (oder nach Wunsch in der `LICENSE`-Datei anpassbar).
