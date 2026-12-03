# Abo-Tracker (Offline Android App)

Schlanke, **100 % offline** arbeitende Android-App (Kotlin + Jetpack Compose) zum Verwalten von Abonnements, kostenlosen Testphasen (Free Trials), Kündigungsfristen und monatlichen Fixkosten – ganz ohne Internet-Berechtigung, Cloud oder Tracking.

## Features
- **100 % Offline:** Bewusst keine `INTERNET`-Berechtigung im Manifest.
- **Vollständige Abo-Verwaltung:** Name, Preis, Intervall (wöchentlich bis jährlich), Verlängerungsdatum, Kündigungsfrist in Tagen, automatische Deadline-Berechnung & automatisches Fortschreiben.
- **Free Trials (Testphasen-Modus):** Eigener Testphasen-Status mit Ablaufdatum, Preis danach, direkter 1-Klick-Übernahme oder Kündigung und vorgezogener Warnung.
- **Statistiken:** Ausgaben nach Kategorie, 12-Monats-Abbuchungsvorschau (inkl. Jahresspitzen), Verteilung nach Zahlungsmethode, Top-5-Abos, Testphasen-Risiko und Ersparnis-Tracker (gekündigte & geteilte Abos).
- **Maximal anpassbar:** Fast jedes Feature lässt sich einzeln ein- und ausschalten:
  - System / Hell / Dunkel / **AMOLED-Schwarz** + 7 Akzentfarben
  - Kompakte Kartenansicht, Tages-/Wochenkosten, Monatsbudget-Limit
  - Kostenteilung (Shared Abos z. B. 1/2, 1/4), Preis-Historie, Tags, Vertragsbeginn
  - Eigene Kategorien (mit freier Farbwahl) & eigene Zahlungsmethoden
  - Diskret-Modus (Preise ausblenden) & Screenshot-Schutz (`FLAG_SECURE`)
  - Vollständiges JSON-Backup (Ersetzen oder Zusammenführen) & CSV-Export

## Signierte APK via GitHub Actions bauen

1. Repository auf GitHub erstellen und den Inhalt dieses Ordners hochladen.
2. Optional für signierte Release-APKs einen Keystore lokal erzeugen:
   ```bash
   keytool -genkey -v -keystore release.keystore -alias abotracker -keyalg RSA -keysize 2048 -validity 10000
   ```
3. Keystore in Base64 umwandeln (PowerShell unter Windows):
   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("release.keystore")) | Set-Clipboard
   ```
4. Unter **Settings → Secrets and variables → Actions** im GitHub-Repo folgende 4 Secrets anlegen:
   - `KEYSTORE_BASE64` (der kopierte Base64-String)
   - `KEYSTORE_PASSWORD` (Keystore-Passwort)
   - `KEY_ALIAS` (`abotracker`)
   - `KEY_PASSWORD` (Key-Passwort, meist identisch mit `KEYSTORE_PASSWORD`)
5. Bei jedem Push auf `main` (außer reine `.md`-Änderungen) oder manuellem Start unter **Actions** wird automatisch eine versionierte APK gebaut und unter **Releases** bereitgestellt. Ohne Secrets wird automatisch eine Debug-APK als Fallback gebaut.
