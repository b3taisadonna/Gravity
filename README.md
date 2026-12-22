# 🪐 Gravity — Android-Browser mit echten Firefox-Erweiterungen

**Gravity** ist ein Android-Browser auf Basis von **GeckoView** (Gecko + SpiderMonkey, wie in Firefox) mit wählbarer **System-WebView**-Engine (Blink + V8). Er unterstützt echte **Firefox-WebExtensions** (`.xpi`), bietet eine Opera-Neon-artige Seitenleiste mit Tasks und Tabs, Werbeblocker, lokales DNS-Sinkhole-VPN, eine KI-Chat-Seitenleiste („Buffy“) und eine Fernbedienungs-Bedienung für Android TV.

**Aktuelle Version:** `0.4.28` (versionCode 33, Debug-Build)  
**Paketname:** `com.gravity.browser`  
**Repository:** https://github.com/b3taisadonna/Gravity

---

## 📥 Download — Release v0.4.28

Alle Dateien liegen im GitHub-Release **v0.4.28**:

**Release-Seite:** https://github.com/b3taisadonna/Gravity/releases/tag/v0.4.28

| Datei | Passend für | Größe | Direkter Download |
|---|---|---|---|
| `Gravity-v0.4.28-universal-debug.apk` | **Alle Geräte:** arm64-v8a, armeabi-v7a, x86, x86_64 (Handys, Tablets, TV-Sticks, Emulatoren) | ca. 297 MB | [Herunterladen](https://github.com/b3taisadonna/Gravity/releases/download/v0.4.28/Gravity-v0.4.28-universal-debug.apk) |

**Hinweise zur APK**
- Die Universal-APK ist ein **Debug-Build**, mit dem Android-Debug-Schlüssel signiert und enthält die nativen Bibliotheken **aller vier ABIs** (arm64-v8a, armeabi-v7a, x86, x86_64).
- Mindestversion: **Android 7.0 (API 24)**, Ziel-API 34.
- Installation per Sideload erlauben oder per ADB: `adb install -r Gravity-v0.4.28-universal-debug.apk`.
- Ein Update über eine ältere Gravity-Version ist mit `adb install -r` bzw. „Installieren“ möglich; Einstellungen, Tabs und Erweiterungen bleiben erhalten (bei Engine-/Popup-Änderungen ggf. App neu starten).

Ältere Release: [v0.4.27](https://github.com/b3taisadonna/Gravity/releases/tag/v0.4.27), [v0.4.26](https://github.com/b3taisadonna/Gravity/releases/tag/v0.4.26), [v1.0.0](https://github.com/b3taisadonna/Gravity/releases/tag/v1.0.0) (erster Prototyp, nicht mehr empfohlen).

---

## ✨ Funktionen

### Browser-Engines
- **Gecko + SpiderMonkey (Standard):** Mozilla GeckoView `133.0.20241209150345` rendert HTML/CSS und führt JavaScript aus. Nötig für echte Firefox-Erweiterungen.
- **System-WebView (Blink + V8):** wahlweise in den Einstellungen umschaltbar. Leichter, aber ohne echte WebExtensions-Laufzeit.
- Pro Tab: Desktop-Modus und User-Agent wählbar; Standard-User-Agent und Desktop-Standard in den Einstellungen.
- Engine-Wechsel lädt Tabs neu.

### Firefox-Erweiterungen (echte WebExtensions)
Die Erweiterungsverwaltung läuft über den **GeckoView `WebExtensionController`**. Erweiterungen laufen mit ihren eigenen Hintergrundskripten, Content-Skripten und Popups wie in Firefox.

**Installationswege**
1. **Über Mozilla Add-ons:** Seitenleiste → Erweiterungen → **„Mozilla Firefox Add-ons öffnen“**. Auf `addons.mozilla.org` eine Erweiterung öffnen und **„Zu Firefox hinzufügen“** tippen. Gravity zeigt einen Bestätigungsdialog („Firefox-Erweiterung (.xpi)“, Dateiname, Installieren/Abbrechen) und installiert danach über die Download-URL.
2. **Über eine `.xpi`-Datei:** Erweiterung als `.xpi` in den Downloads/Speicher legen → Erweiterungen → **„.XPI-Datei installieren“** → Datei im Android-Dateiauswahl-Dialog wählen. Die Datei wird in den App-Speicher kopiert und lokal installiert.
3. **Migration alter Installationen:** Frühere entpackte `.xpi`-Ordner aus `XpiManager` werden beim ersten Start nach Möglichkeit als Archiv in Gecko übernommen.

**Verwaltung**
- Der Dialog **Erweiterungen** listet alle installierten WebExtensions mit **echtem Erweiterungs-Icon**, Name, Version, Beschreibung, **Ein/Aus-Schalter**, **ÖFFNEN**-Aktion und Papierkorb (Deinstallieren mit Bestätigung). (Seit v0.4.28: aufgeräumtes Zeilenlayout, Popup öffnet nach dem Schließen des Dialogs und liegt nicht mehr dahinter.)
- **ÖFFNEN** bzw. Tippen auf die Zeile öffnet das Popup der Erweiterung; hat sie kein Popup, wird die Optionsseite geöffnet, sonst erscheint ein Hinweis.
- Ein-/Ausschalten geht über `WebExtensionController.enable/disable`; Deinstallieren über `uninstall`.
- Legacy-Skripte/Erweiterungen (WebView-Modus: `ExtensionManager`, `XpiManager`, `WebExtensionBridge`) bleiben für den WebView-Modus bzw. alte Daten erhalten.

**Popup-Darstellung**
- Popups erscheinen als Overlay-Karte oben rechts über der Seite, mit eigenem GeckoView und Schließen-Knopf (X).
- Die Karte wird an den Bildschirm angepasst; auf dem Handy ist sie zentriert/oben rechts, auf dem TV füllt sie die verfügbare Höhe.
- **Proton Pass:** Das Popup ist ein festes Desktop-Popup ohne Viewport-Meta-Tag. Gravity setzt in einer Gecko-Konfigurationsdatei `browser.viewport.desktopWidth: 600`. Dadurch nutzt Proton Pass sein schmales Layout (Seitenleiste ausgeblendet, Namen in der Liste sichtbar). Die Karte hält das Verhältnis 600 × 430 ein.
- **Schriftgröße:** `fontSizeFactor` bleibt bewusst auf `1.0f`. Eine frühere Erhöhung auf `1.3` führte in libxul zu Abstürzen (SIGSEGV).
- **Toolbar-Knopf (Puzzle):** Ist genau eine Erweiterung mit Aktion vorhanden, öffnet er direkt deren Popup. Bei mehreren erscheint eine Auswahlliste; ein aktives Popup wird darüber geschlossen.
- Button-Klick läuft über `WebExtension.Action.click()` → `ActionDelegate.onTogglePopup/onOpenPopup`.

**Getestete Erweiterungen (Stand 0.4.28)**
- **Proton Pass** `v1.46.0` (ID `78272b6fa58f4a1abaac99321d503a20@proton.me`): Installation auf TV und Handy, Popup lesbar, Anmeldung/Registrierung, Inline-Autofill, Popup-Eintrag zeigt Details; Icon in der Liste.
- **uBlock Origin** `v1.78.0` (ID `uBlock0@raymondhill.net`): über Mozilla Add-ons installiert, Popup zeigt Blockierzähler (spiegel.de: 5 blockierte Anfragen), Dashboard öffnet in neuem Tab; Icon in der Liste.
- **Dark Reader** `v4.9.138` (ID `addon@darkreader.org`): über Mozilla Add-ons installiert, Popup mit Reglern, example.com wurde automatisch dunkel; Icon in der Liste.
- Weitere bereits im Test installierte Erweiterungen: Sidebar for Proton Pass, ProtonMail Launcher, Proton Docs as Task.

**Bekannte Grenzen bei Erweiterungen**
- Nur **signierte** `.xpi`-Dateien von Mozilla/AMO werden von GeckoView akzeptiert.
- Nicht alle Firefox-APIs sind in GeckoView verfügbar. uBlock Origin meldet z. B. Manifest-Warnungen zu `menus`, `publicSuffix`, `commands` und `data_collection_permissions`; die Erweiterung läuft trotzdem.
- Nach Installation über die **.xpi-Dateiauswahl** aktualisiert sich die Liste im noch offenen Erweiterungsdialog nicht automatisch. Dialog schließen und neu öffnen zeigt die neue Erweiterung.
- Schwere Erweiterungsseiten (z. B. Proton-Registrierung) können auf Geräten mit ~1 GB RAM den Browser durch Androids Low-Memory-Killer beenden (siehe Einschränkungen).

### Oberfläche & Navigation
- **Titelleiste:** Markenlogo, horizontal scrollbare Tab-Leiste, „+“ für neuen Tab.
- **Werkzeugleiste:** Zurück, Vorwärts, Neu laden, Adress-/Suchleiste (Pill-Form), Neuer-Tab-Knopf, Erweiterungs-Knopf (Puzzle, nur bei installierten Aktionen), Favorit (Herz), Menü (⋮), KI-Knopf.
- **Seitenleiste (Opera-Neon-Stil):** Tasks/Arbeitsbereiche, Speed Dial/Home, SoundCloud-Panel, Buffy-KI-Chat, Favoriten, Verlauf, Erweiterungen, Einstellungen, Menü. Einige Werkzeuge lassen sich in den Einstellungen/„Seitenleiste einrichten“ ein-/ausblenden.
- **Tasks & Arbeitsbereiche:** Jeder Task speichert eigene Tabs, Notizen und Quellen. Anlegen, umbenennen, löschen und wechseln über das Task-Panel; aktive Task wird in `block_browser_tasks.xml` gespeichert.
- **Speed Dial Startseite:** Schnellzugriffe (Google, YouTube, Wikipedia, GitHub, Reddit, DuckDuckGo), eigene Kacheln hinzufügen, zuletzt besuchte Seiten. Adress-/Suchfeld auf der Startseite.
- **Tabs:** Mehrere Tabs, Tab-Übersicht, Schließen per ✕; Tab-Inhalte werden pro Task gespeichert.
- **Designs (6):** Neon (Standard), Hell, Dunkel, Mitternachtsblau, Wald, Hoher Kontrast. Umschalten in Einstellungen → Darstellung → Design; Activity wird neu erstellt.

### Suche, Startseite & Datenschutz
- **Suchmaschinen:** Google, DuckDuckGo, Bing, Ecosia.
- **Startseite:** standardmäßig Speed Dial (`gravity://start`), eigene URL möglich.
- **JavaScript** und **DOM-Speicher** in Einstellungen ein-/ausschaltbar.
- **Browserdaten löschen:** Cookies, WebStorage, Gecko-Daten (über `StorageController.clearData(ALL)`), Verlauf und WebView-Cache.
- **Werbeblocker:** In-Page-Tracker-Blocker (`AdBlockManager`), in Gecko über `useTrackingProtection` aktiv.
- **Lokales DNS-Sinkhole-VPN (`AdBlockVpnService`):** Android-`VpnService`, der als lokaler DNS-Resolver läuft und Werbe-/Tracking-Domains blockiert. Kein externer Server, kein Standort-/Anonymitäts-VPN; IPv4/UDP/53, keine DNS-over-HTTPS/TCP-Auflösung.

### Buffy KI-Chat
- Eingebauter Chat in der rechten Seitenleiste (auch über den „AI“-Knopf in der Werkzeugleiste).
- Standardmäßig **kostenlos ohne Konto und API-Schlüssel** über Kilo Gateway (`kilo-auto/free`), mit OVHcloud-Endpunkt (`gpt-oss-120b`) als Ausweichdienst bei Ausfall/Rate-Limit.
- In den Einstellungen eigene API-Adresse, Modell und optionaler API-Schlüssel sowie KI-Webseite konfigurierbar.
- Hinweis: KI-Antworten können falsch sein.

### Seitenzoom (Auflösung) (v0.4.28)
- Im Browser-Menü als **„Seitenzoom (100 %)“** und in den Einstellungen unter Darstellung als **„Seitenzoom (Auflösung)“**.
- Werte: 50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200 %. Wirkt sofort auf offene Tabs und neue Tabs, bleibt gespeichert, gilt für Gecko und WebView.
- Technik: `ViewZoomController` legt die Seite mit kleinerem/größerem Darstellungsbereich aus und skaliert sie auf die Elternfläche; Touch-Eingaben werden von Android automatisch zurückgerechnet.

### Externes Debugging (USB & WLAN) (v0.4.28)
- Schalter **„Externes Debugging aktivieren“** in den Entwicklertools.
- Aktiviert WebView-Debugging (`chrome://inspect` in Chrome/Edge) und Gecko-Remote-Debugging (`about:debugging` in Firefox).
- Dialog zeigt Anleitung für USB und WLAN sowie die aktuelle Geräte-IP für `adb connect <IP>:<Port>`.

### Entwicklertools & User-Agent
- **User-Agent-Modi:** Automatisch (Firefox für Add-ons), Firefox Desktop, Firefox Mobil, Standard Mobil, Standard Desktop, sowie Desktop-Website-Schalter.
- **Mozilla Add-ons** direkt aus den Entwicklertools öffnen.
- **Seite öffnen mit…** (externe App), **.xpi installieren**, **JavaScript-Konsole** (Logs leeren, JS ausführen), **Seitenquelltext anzeigen**.
- Erweiterte UA-/Desktop-Einstellungen auch in den Einstellungen.

### Android TV & Fernbedienung
- Automatische Erkennung des TV-Modus (`UI_MODE_TYPE_TELEVISION`).
- **Fokusrahmen** für alle fokussierbaren Ansichten (`TvFocus`), GeckoView/WebView werden dabei übersprungen.
- **Startfokus** auf `sidebarHomeButton`; Tab-Leiste und leerer Fokus werden auf die Seitenleiste umgelenkt.
- **Toolbar-Fokus:** `addressBar` → DPAD_RIGHT wechselt am Textende auf `extensionButton` (falls sichtbar), sonst `favoriteButton`; DPAD_LEFT auf `reloadButton`. `tabBarAddButton`/`tabAddButton` → rechts auf `extensionButton`.
- **Seitenleiste ↔ Seite:** DPAD_RIGHT aus der Seitenleiste fokussiert die Webseite, DPAD_LEFT aus der Webseite zurück auf die Seitenleiste.
- **Erweiterungsdialog:** Fokus startet auf „Mozilla Firefox Add-ons öffnen“.
- **Popup auf TV:** Overlay/Karte nicht fokussierbar (`FOCUS_AFTER_DESCENDANTS`), Fokus auf Popup-GeckoView (Fallback Schließen-Knopf). Im Popup:
  - DPAD_DOWN / DPAD_RIGHT → `TAB`
  - DPAD_UP / DPAD_LEFT → `Shift+TAB`
  - DPAD_CENTER / ENTER → `ENTER`
  - BACK schließt das Popup; auf dem Schließen-Knopf führt jede Richtung zurück ins Popup.
- **Getestet auf TV:** Fokusweg Startseite → 6× UP → Tab-Plus → RIGHT → Puzzle-Knopf → OK öffnet Proton-Pass-Popup. Popup lesbar; DOWN + OK aktivierte „Mit Proton anmelden“ und öffnete `account.proton.me/pass` in neuem Tab. BACK schließt das Popup.

### Einstellungen
- Browser-Engine (Gecko/WebView), Suchmaschine, Startseite, Desktop-Website, Design, JavaScript, DOM-Speicher, Browserdaten löschen, Erweiterungen verwalten, Buffy (API-Schlüssel, API-Adresse, Modell, KI-Webseite), Über Gravity (Version).
- Seitenleisten-Werkzeuge ein-/ausblenden über das Seitenleisten-Panel.

---

## 🏗️ Projektstruktur & Architektur

```
app/src/main/java/com/blockbrowser/app/
├── MainActivity.kt              # UI, Tabs, Tasks, Erweiterungsdialog, Popup-Overlay, TV-D-pad
├── SettingsActivity.kt          # Vollbild-Einstellungen
├── browser/
│   ├── EnginePage.kt            # gemeinsame Schnittstelle für Gecko/WebView-Tabs
│   ├── GeckoEnginePage.kt       # GeckoRuntime, GeckoSession, GeckoView, Downloads/XPI-Abfang, UA
│   ├── WebViewEnginePage.kt     # WebView-Engine
│   ├── BlockingWebViewClient.kt # WebView-Tracking-Blocker
│   ├── AdBlockManager.kt        # Tracking-Protection-Schalter
│   └── BrowserTab.kt            # Tab-Datenmodell
├── extensions/
│   ├── GeckoExtensions.kt       # echte WebExtensions: installieren, aktivieren, Popups, Prompts
│   ├── XpiManager.kt            # Legacy-XPI-Ordner/Archive, Hilfsfunktionen
│   ├── ExtensionManager.kt      # integrierte Skripte (WebView)
│   └── WebExtensionBridge.kt    # Legacy-Bridge/Polyfill (WebView)
├── data/
│   ├── DownloadsManager.kt      # Downloads, Dateinamen, Speichern
│   ├── FavoritesManager.kt      # Favoriten
│   ├── HistoryManager.kt        # Verlauf
│   ├── SpeedDialManager.kt      # Speed-Dial-Kacheln
│   └── TaskManager.kt           # Tasks/Arbeitsbereiche mit Tabs, Notizen, Quellen
├── devtools/
│   ├── UserAgentManager.kt      # UA-Modi und -Strings
│   └── DevToolsManager.kt       # Konsolen-Logs
├── settings/SettingsManager.kt  # Einstellungen, Engine-/Suchmaschinen-Enums
├── theme/ThemeManager.kt        # 6 Designs
├── ui/
│   ├── SidebarPanelController.kt
│   ├── StartPageController.kt
│   ├── TaskPanelController.kt
│   ├── BuffyChatController.kt
│   └── TvFocus.kt               # Fokusrahmen für TV/Fernbedienung
└── vpn/AdBlockVpnService.kt     # lokaler DNS-Sinkhole-VPN-Dienst
```

**Wichtige technische Details**
- Eine gemeinsame `GeckoRuntime` pro App-Prozess; Gecko-Config wird in `filesDir/geckoview-config.yaml` erzeugt (`browser.viewport.desktopWidth: 600`).
- Popup-Sessions laufen mit `VIEWPORT_MODE_MOBILE`, `USER_AGENT_MODE_MOBILE` und `BACKEND_TEXTURE_VIEW`, damit sie über anderen GeckoViews zuverlässig gezeichnet werden (kein weißer Bildschirm).
- Der Popup-Inhalt wird über `GeckoExtensions.onPopupRequested/onPopupClosed` an `MainActivity` gemeldet.
- Erweiterungs-Berechtigungen: `PromptDelegate` erteilt Installations-/Update-/ optionale Berechtigungen für signierte Erweiterungen automatisch (`PermissionPromptResponse(true, false)` / `allow()`).
- Tab-Sessions werden bei `GeckoExtensions.registerSession` registriert, damit `tabs.*`-APIs funktionieren; aktive Session über `setTabActive`.
- Fenster/Popups mit `target=_blank` laufen über `TabDelegate.onNewTab` → neuer Gravity-Tab mit derselben GeckoSession.
- Manifest: INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE, POST_NOTIFICATIONS, WRITE_EXTERNAL_STORAGE (maxSdk 28), `usesCleartextTraffic=false`; Aktivitäten `MainActivity` (VIEW http/https, singleTop) und `SettingsActivity`; Service `AdBlockVpnService` mit `BIND_VPN_SERVICE`.
- Abhängigkeiten: AndroidX Core 1.13.1, AppCompat 1.7.0, Material 1.12.0, ConstraintLayout 2.1.4, AndroidX WebKit 1.11.0, GeckoView `133.0.20241209150345`.
- Build: Android Gradle Plugin 8.5.2, Kotlin 1.9.24, Gradle 8.7, Java 17, compileSdk/targetSdk 34, minSdk 24, ViewBinding, `useLegacyPackaging=true` für komprimierte native Bibliotheken.

---

## 🛠️ Projekt bauen

Voraussetzungen: Android SDK (API 34), Java 17, Gradle Wrapper (Gradle 8.7).

```bash
# Universal-APK: alle ABIs (arm64-v8a, armeabi-v7a, x86, x86_64)
./gradlew assembleDebug -Pabi=arm64-v8a,armeabi-v7a,x86,x86_64

# Standard-APK: arm64-v8a + x86_64 (Handys/Emulatoren)
./gradlew assembleDebug

# 32-Bit-ARM-APK: armeabi-v7a (TV-Stick, ältere Geräte)
./gradlew assembleDebug -Pabi=armeabi-v7a
```

Ergebnis: `app/build/outputs/apk/debug/app-debug.apk`.  
Die ABI-Auswahl steuert `-Pabi=<abi>` (kommagetrennt möglich, z. B. `-Pabi=armeabi-v7a,arm64-v8a`).

Installation per ADB (USB oder WLAN-Debugging):
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Hinweis: Debug-Builds sind nicht für den Play Store gedacht; `release` ist derzeit nicht minifiziert und ohne eigene Signierung konfiguriert.

---

## 🧪 Teststand v0.4.28 (22.12.2026)

**Handy SM-A536B (per ADB, Gecko-Engine)**
- **Seitenzoom:** Google geladen, Menü → Seitenzoom → 150 %: Seite sichtbar größer und neu umbrochen, Toast „Seitenzoom 150 %“. Danach 75 %: Seite sichtbar kleiner, füllt die Breite, Scrollen funktioniert. Zurück auf 100 %.
- **Externes Debugging:** Schalter ein → Socket `@com.gravity.browser/firefox-debugger-socket` und `@webview_devtools_remote_*` vorhanden, Status „aktiv“; Schalter aus → Gecko-Socket wieder weg. Geräte-IP im Dialog: 192.168.0.77.
- **Erweiterungen:** uBlock Origin 1.78.0 und Dark Reader 4.9.138 über Mozilla Add-ons installiert („Zu Firefox hinzufügen“ → Gravity-Dialog → Installieren). Echte Icons in der Liste. uBlock-Popup zeigt „Auf dieser Seite blockiert“ und blockierte auf spiegel.de 5 Anfragen; Dashboard öffnet in neuem Tab. Dark Reader-Popup mit Reglern; example.com wurde automatisch dunkel. Proton-Pass-Popup weiter funktionsfähig. Deinstallieren über Papierkorb entfernt beide Test-Erweiterungen wieder; Toolbar aktualisiert.

## 🧪 Teststand v0.4.27 (19.12.2026)

**Handy — SoundCloud-Wiedergabe (SM-A536B, per ADB/Logcat geprüft)**
- SoundCloud-Seite in der Seitenleiste geöffnet, Lied gestartet: Audio-Player der App läuft (`dumpsys audio`: `state:started`, `USAGE_MEDIA`).
- Seitenleiste geschlossen: Player bleibt `state:started`.
- App minimiert (Home): nach 10 s und nach 30 s bleibt der Player `state:started`; Vordergrund-Dienst `SoundCloudPlaybackService` läuft (`isForeground=true`).
- Zurück in der App: Player zeigt weiter Pause-Knopf, Fortschritt läuft weiter.
- Seitenleiste ausgeblendet: SoundCloud-Seite sitzt korrekt (Position aus tatsächlicher Größe von Seitenleiste und Kopfzeile berechnet).
- Dunkler Hintergrund (#121212) hinter der SoundCloud-Seite.

## 🧪 Teststand v0.4.26 (18.12.2026)

**Geräte**
- **Handy:** Samsung SM-A536B (Android, 1080 × 2400), Installation per ADB, Bedienung per Touch.
- **Android-TV-Stick:** 1280 × 720, armeabi-v7a, ca. 1 GB RAM, Bedienung per D-pad-Fernbedienung.

**Handy — geprüft**
- Erweiterung per `.xpi`-Dateiauswahl installiert (uBlock Origin 1.77.4): Datei in Downloads → Erweiterungen → `.XPI-Datei installieren` → Datei gewählt → erscheint nach Neuladen des Dialogs mit Schalter an; Popup über Puzzle-Knopf öffnet, „Mehr“ klappt Optionen auf.
- Erweiterung über Mozilla Add-ons installiert (Dark Reader 4.9.137): Add-ons-Seite → „Zu Firefox hinzufügen“ → Gravity-Bestätigungsdialog → Installieren → Eintrag im Dialog; Seite abdunkelt; Popup öffnet; Umschalten Ein/Aus funktioniert.
- Proton Pass 1.45.0: Popup lesbar (schmales Layout, Schrift 100 %), kein Absturz; Inline-Autofill füllt E-Mail nach Tippen; Eintrag im Popup zeigt Details ohne Absturz.
- Keine Abstürze in libxul nach Entfernen von `fontSizeFactor`; Absturzspeicher leer.

**TV — geprüft**
- Proton Pass 1.45.0 ist installiert und wird im Erweiterungsdialog angezeigt.
- Erweiterungs-Knopf per D-pad erreichbar (Fokusrahmen sichtbar); OK öffnet Popup.
- Popup lesbar („Willkommen bei Proton Pass“, „Mit Proton anmelden“, „Proton-Konto erstellen“).
- Im Popup: DOWN + OK aktiviert „Mit Proton anmelden“ und öffnet `account.proton.me/pass` in neuem Tab; BACK schließt das Popup.
- TV-Startfokus und D-pad-Navigation in Toolbar/Dialog funktionieren; Tab-Verlauf wurde nach OOM auf `gravity://start` zurückgesetzt.

**Bekannte Einschränkungen**
- **TV-RAM:** Der TV-Stick hat ca. 1 GB RAM. Schwere Seiten wie Proton-Registrierung zusammen mit Popup führten zu `lowmemorykiller: Kill 'com.gravity.browser'`. Leichte Startseite verwenden; Anmeldung ggf. auf dem Handy abschließen.
- **Proton Pass auf TV:** Noch nicht angemeldet (Willkommens-/Anmeldeseite).
- **Erweiterungsdialog-Refresh:** Liste aktualisiert sich nach `.xpi`-Installation erst nach Schließen/Öffnen des Dialogs.
- **GeckoView-API-Umfang:** Einige Firefox-APIs fehlen; Manifest-Warnungen möglich (z. B. uBlock Origin).
- **Popup-Fokus per Maus/Touch:** Popup ist ein eigenes Fenster; Tastatur-/D-pad-Fokus wird über Tab/Shift+Tab/Enter abgebildet.
- **WebView-Modus:** Keine echten Firefox-WebExtensions; nur integrierte Skripte/Legacy-XPI-Unterstützung.
- **VPN:** Nur IPv4/UDP/53; kein DNS-over-TLS/HTTPS, kein TCP-Fallback, kein Standort-VPN.
- **Debug-Signatur:** APKs sind Debug-Builds; kein Produktions-Release-Key.
- **harte Speicher-/Leistungsgrenzen:** GeckoView-APK ist groß (83–159 MB) und für schwache Geräte schwer.

---

## 📝 Änderungen

Die vollständige Dokumentation aller Änderungen und Tests steht in [CHANGELOG.md](CHANGELOG.md).

Kurzfassung v0.4.28:
- Seitenzoom (Auflösung) 50–200 % über Browser-Menü und Einstellungen, sofort wirksam.
- Externes Debugging über USB und WLAN (WebView `chrome://inspect` und Gecko `about:debugging`) mit Anleitung und Geräte-IP.
- Erweiterungsdialog mit echten Icons und besserem Layout; Popup öffnet nach Dialogen, nicht mehr dahinter. Erweiterungen von Mozilla Add-ons getestet (uBlock Origin blockiert nachweislich, Dark Reader dunkelt Seiten ab).
- Neue Universal-APK mit allen vier ABIs (arm64-v8a, armeabi-v7a, x86, x86_64).

Kurzfassung v0.4.27:
- SoundCloud-Wiedergabe läuft weiter, wenn die Seitenleiste geschlossen oder die App minimiert wird.
- SoundCloud-Seite bleibt dafür dauerhaft eingebunden (Surface wird nicht zerstört); im Hintergrund hält ein Vordergrund-Dienst (`mediaPlayback`) die Wiedergabe am Laufen und die Gecko-Sitzung wird aktiv gehalten.
- Autoplay-Berechtigungen für GeckoView erteilt; Seite mit dunklem Hintergrund; Position folgt der echten Größe von Seitenleiste und Kopfzeile.

Kurzfassung v0.4.26:
- Echte Firefox-WebExtensions über GeckoView `WebExtensionController` statt Polyfill-Bridge.
- Installation per `.xpi`-Dateiauswahl und über Mozilla Add-ons mit Bestätigungsdialog.
- Erweiterungsdialog mit Ein/Aus, ÖFFNEN, Deinstallieren; Toolbar-Puzzle mit Popup-Auswahl.
- Popup-Overlay-Karte mit eigenem GeckoView; 600-px-Desktop-Viewport für Proton Pass; Schriftfaktor 1.0 gegen Abstürze.
- TV-/Fernbedienungsmodus: Fokusführung, D-pad-Mapping im Popup, BACK schließt Popup.
- Zahlreiche UI-/Settings-Funktionen: Tasks, Speed Dial, Favoriten, Verlauf, Downloads, Themes, Buffy-Chat, Adblock/VPN, DevTools/UA.

---

## 📄 Lizenz

Open Source unter der Apache-2.0-Lizenz (wie im ursprünglichen Projekt deklariert).
