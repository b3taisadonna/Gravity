# Changelog — Gravity

Alle wichtigen Änderungen und Testergebnisse dieses Projekts.

## v0.4.28 — 22.12.2026

Release: https://github.com/b3taisadonna/Gravity/releases/tag/v0.4.28

### Seitenzoom (Auflösung)
- Neuer Schalter `SettingsManager.getPageZoom/setPageZoom` (Standard 100 %, Werte 50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200 %).
- Auswahl im Browser-Menü als „Seitenzoom (… %)“ und in den Einstellungen unter Darstellung als „Seitenzoom (Auflösung)“.
- `ViewZoomController`: legt die Seitenansicht mit Elternbreite/-höhe geteilt durch Zoom aus und skaliert sie mit `scaleX/scaleY` auf 100 % der Elternfläche. Funktioniert für GeckoView und WebView, auch bei Größenänderung (Listener auf Eltern-Layout); Touch-Eingaben rechnet Android automatisch zurück.
- Wirkt sofort auf alle offenen Tabs und Pop-ups, gilt für neue Tabs und bleibt gespeichert. Die feste SoundCloud-Seitenleiste bleibt absichtlich bei 100 %.

### Externes Debugging (USB & WLAN)
- Neuer Schalter „Externes Debugging aktivieren“ in den Entwicklertools.
- Aktiviert `WebView.setWebContentsDebuggingEnabled(true)` (Chrome/Edge `chrome://inspect`) und `GeckoRuntimeSettings.setRemoteDebuggingEnabled(true)` (Firefox `about:debugging`), beim Ausschalten wieder deaktiviert.
- Dialog zeigt eine Anleitung für USB und WLAN und die aktuelle Geräte-IP für `adb connect <IP>:<Port>`.

### Erweiterungen
- Erweiterungszeile neu aufgebaut: echtes Erweiterungs-Icon (`WebExtension.MetaData.icon`), Name/Version und Beschreibung über die volle Breite, Ein/Aus-Schalter, darunter „ÖFFNEN“ und Papierkorb.
- Popup öffnet sich jetzt nach `dialog.dismiss()`, liegt also nicht mehr hinter dem geöffneten Erweiterungsdialog.
- Deinstallieren-Knopf nutzt das Papierkorb-Symbol.

### Build
- Universal-APK mit allen vier GeckoView-ABIs: `-Pabi=arm64-v8a,armeabi-v7a,x86,x86_64`.
- Version 0.4.28, versionCode 33.

### Tests v0.4.28 (22.12.2026, Handy SM-A536B per ADB, Gecko)
- Seitenzoom 150 %: Google größer, neu umbrochen; 75 %: kleiner, volle Breite; 100 % wiederhergestellt.
- Externes Debugging ein: `@com.gravity.browser/firefox-debugger-socket` und `@webview_devtools_remote_*` vorhanden; aus: Gecko-Socket weg. Statusanzeige und Geräte-IP (192.168.0.77) im Dialog korrekt.
- Erweiterungen: uBlock Origin 1.78.0 und Dark Reader 4.9.138 über Mozilla Add-ons installiert; Icons sichtbar; uBlock blockierte auf spiegel.de 5 Anfragen und öffnete das Dashboard in neuem Tab; Dark Reader dunkelte example.com ab; Proton-Pass-Popup weiter funktionsfähig; Deinstallation beider Test-Erweiterungen erfolgreich, Toolbar aktualisiert.

### Release-Artefakte
- `Gravity-v0.4.28-universal-debug.apk` (arm64-v8a, armeabi-v7a, x86, x86_64), debug-signiert, versionCode 33.

## v0.4.27 — 19.12.2026

Release: https://github.com/b3taisadonna/Gravity/releases/tag/v0.4.27

### SoundCloud-Wiedergabe
- **Autoplay in GeckoView erlaubt:** `GeckoEnginePage` setzt einen `permissionDelegate`, der `PERMISSION_AUTOPLAY_AUDIBLE`, `PERMISSION_AUTOPLAY_INAUDIBLE` und `PERMISSION_MEDIA_KEY_SYSTEM_ACCESS` erlaubt; alle anderen Inhaltsberechtigungen bleiben abgelehnt. Vorher verweigerte GeckoView ohne Delegate alle Berechtigungen, wodurch SoundCloud nach asynchronen Anfragen nicht startete.
- **Wiedergabe beim Schließen der Seitenleiste:** Die SoundCloud-Seite liegt nicht mehr im einklappbaren Panel, sondern direkt in `bodyContainer` hinter der Oberfläche. Beim Schließen der Seitenleiste wird sie nur transparent und ohne Touch geschaltet (kein `GONE`, kein Entfernen). Dadurch bleibt die GeckoView-Surface erhalten und Gecko deaktiviert die Sitzung nicht.
- **Wiedergabe im Hintergrund:** Neuer Vordergrund-Dienst `SoundCloudPlaybackService` (Typ `mediaPlayback`, Kanal `soundcloud_playback_channel`, Benachrichtigung „SoundCloud – Musik läuft im Hintergrund“, öffnet MainActivity). Er startet in `onPause()` und stoppt in `onResume()`/`onDestroy()`. Die SoundCloud-Seite wird in `onPause()` nicht pausiert und nicht fokussiert-gehemmt.
- **Sitzung aktiv halten:** `GeckoEnginePage` hat den Modus `keepActiveInBackground` (nur für die SoundCloud-Seite): `suspendMediaWhenInactive(false)`, `pause()` ist wirkungslos, `visibility` setzt die Sitzung aktiv, und `setBackgroundKeepAlive(true)` aktiviert die Sitzung alle 400 ms erneut, solange die App im Hintergrund ist. So friert JavaScript (SoundCloud-Player) nicht ein.
- **Dunkler Hintergrund:** Die SoundCloud-Seite hat einen dunklen Hintergrund (#121212) hinter dem Seiteninhalt.
- **Position:** Die SoundCloud-Seite wird aus der tatsächlichen Position und Größe von `soundcloudWebContainer` berechnet (auch wenn die Seitenleiste in den Einstellungen ausgeblendet ist), nicht mehr mit festen 48dp/40dp.
- **Dienststart auf Android 7:** `startForegroundService()` erst ab API 26, davor `startService()`.
- **Manifest:** `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS` und `<service android:name=".audio.SoundCloudPlaybackService" android:exported="false" android:foregroundServiceType="mediaPlayback" />`.

### Tests v0.4.27 (19.12.2026, Handy SM-A536B per ADB/Logcat)
- SoundCloud in der Seitenleiste: Lied gestartet, `dumpsys audio` zeigt App-Player `state:started` (`USAGE_MEDIA`).
- Seitenleiste geschlossen: Player bleibt `state:started`.
- App minimiert (Home): nach 10 s und 30 s Player weiter `state:started`; `SoundCloudPlaybackService` mit `isForeground=true`.
- Zurück in der App: Player zeigt weiter Pause-Knopf, Fortschritt läuft.

### Release-Artefakte
- `Gravity-v0.4.27-debug.apk` (arm64-v8a + x86_64) und `Gravity-v0.4.27-armeabi-v7a-debug.apk` (armeabi-v7a), beide debug-signiert, versionCode 32.

## v0.4.26 — 18.12.2026

Release: https://github.com/b3taisadonna/Gravity/releases/tag/v0.4.26

### Firefox-Erweiterungen (echte WebExtensions)
- Umstellung der Erweiterungs-Laufzeit auf **GeckoView `WebExtensionController`** (`GeckoExtensions.kt`): Erweiterungen laufen mit eigenen Hintergrundskripten, Content-Skripten und Popups; kein Polyfill für den Gecko-Modus mehr nötig.
- **Installation über `.xpi`-Dateiauswahl:** Erweiterungen → „.XPI-Datei installieren“ → Android-Dateiauswahl; Datei wird in `filesDir/xpi_repo/` kopiert und per `controller.install(file-URI, FROM_FILE)` installiert.
- **Installation über Mozilla Add-ons:** Erweiterungen → „Mozilla Firefox Add-ons öffnen“ (Desktop-UA); XPI-Downloads werden in `GeckoEnginePage.onExternalResponse` abgefangen, Gravity zeigt einen Bestätigungsdialog („Firefox-Erweiterung (.xpi)“, Dateiname) und installiert per `controller.install(url, MANAGER)`.
- **Erweiterungsdialog:** Liste aller WebExtensions mit Name, Version, Beschreibung, **ÖFFNEN**, **X** (Deinstallieren mit Rückfrage) und **Ein/Aus-Schalter**; Änderungen über `enable/disable/uninstall`.
- **Toolbar-Knopf (Puzzle):** Bei einer Aktion direktes Öffnen des Popups; bei mehreren Aktionen Auswahlliste; erneutes Antippen der aktiven Erweiterung schließt das Popup.
- **Popup-Overlay:** Eigene Overlay-Karte oben rechts mit Titel, Schließen-Knopf und eigenem GeckoView (`BACKEND_TEXTURE_VIEW`, damit es über anderen GeckoViews gezeichnet wird). Karte passt sich an Bildschirmgröße an; auf TV volle verfügbare Höhe.
- **Proton-Pass-Layout:** Gecko-Config `filesDir/geckoview-config.yaml` mit `browser.viewport.desktopWidth: 600`; Proton-Pass-Popup (600 × 430, ohne Viewport-Meta) nutzt dadurch das schmale Layout. Schriftfaktor bleibt `.fontSizeFactor(1.0f)`, nachdem `1.3` auf dem Handy SIGSEGV in libxul (`mapped_hyph::Hyphenator::find_hyphen_values`) verursachte.
- **Berechtigungen:** `PromptDelegate` erteilt Installations-/Update-/optionale Berechtigungen für signierte Erweiterungen automatisch.
- **Tabs/Neue Fenster:** `TabDelegate.onNewTab` öffnet neue Gravity-Tabs; `onCloseTab` schließt Tabs über die Session; Tab-Sessions werden für `tabs.*`-APIs registriert und aktiv geschaltet.
- **Legacy-Migration:** Alte entpackte XPI-Ordner aus `XpiManager` werden zu Archiv gepackt und einmalig in Gecko installiert; Legacy-Klassen (`XpiManager`, `ExtensionManager`, `WebExtensionBridge`) bleiben für WebView/Altbestand.

### Android TV / Fernbedienung
- Automatische TV-Erkennung (`UI_MODE_TYPE_TELEVISION`), Fokusrahmen (`TvFocus`), Startfokus auf `sidebarHomeButton`, Zurückführen verlorenen Fokus auf sichtbare Sidebar-Knöpfe.
- Explizite Fokus-Nachbarn in der Toolbar (`nextFocusRightId`/`nextFocusDownId`); `addressBar` gibt DPAD_RIGHT am Textende an `extensionButton` (falls sichtbar), sonst `favoriteButton`; DPAD_LEFT an `reloadButton`.
- D-pad zwischen Seitenleiste und Webseite: RIGHT aus Sidebar → Seite, LEFT aus Seite → Sidebar.
- Erweiterungsdialog startet mit Fokus auf „Mozilla Firefox Add-ons öffnen“.
- Popup-Fokus auf TV: Overlay/Karte nicht fokussierbar (`FOCUS_AFTER_DESCENDANTS`), Fokus auf Popup-GeckoView (Fallback Schließen-Knopf), Fokus wird per `post`/`postDelayed(500)` abgesichert.
- D-pad im Popup: DOWN/RIGHT → `TAB`, UP/LEFT → `Shift+TAB`, CENTER/ENTER → `ENTER` (synthetische Tastendrücke an GeckoView); BACK schließt das Popup; jede Richtung auf dem Schließen-Knopf führt zurück ins Popup.
- TV-Startseite: Hinweis „OK zum Öffnen, lange OK zum Bearbeiten“ für Speed-Dial-Kacheln.

### Fehlerbehebungen
- **Handy-Absturz im Popup behoben:** Entfernen der Schriftvergrößerung `setFontSizeFactor(1.3)` → `fontSizeFactor(1.0f)`; seitdem keine SIGSEGV-Abstürze in libxul mehr reproduziert.
- **Popup unlesbar/abgeschnitten:** 600-px-Desktop-Viewport für Popups ohne Viewport-Meta; Proton-Pass-Karte im Verhältnis 600 × 430; Seitenleiste ausgeblendet, Namen in der Liste sichtbar.
- **Popup weißer Bildschirm:** TextureView-Backend für Popup-GeckoViews.
- **TV-Popup nicht bedienbar:** D-pad-Mapping auf Tab/Enter und Fokusführung ergänzt.
- **TV-Fokus verloren:** Fokus-Fallbacks nach `hideExtensionPopup`, Dialog-Schließen und Fensterfokus.
- **Erweiterungsdialog-Refresh:** Nach `.xpi`-Installation bleibt die offene Liste veraltet; Schließen und Neuöffnen lädt die Liste korrekt (dokumentierte Einschränkung).

### Oberfläche, Funktionen & Architektur (Stand v0.4.26)
- **Zwei Engines:** GeckoView 133 (Standard, Gecko + SpiderMonkey) und System-WebView (Blink + V8), umschaltbar in den Einstellungen; Tab-Neuladen bei Wechsel.
- **Opera-Neon-artige Oberfläche:** Titelleiste mit horizontaler Tab-Leiste, Werkzeugleiste mit Adress-Pill, Sidebar, Task-Panel, SoundCloud-Seitenpanel, Buffy-Chat-Panel rechts, Speed-Dial-Startseite.
- **Tasks/Arbeitsbereiche:** Eigene Tabs, Notizen, Quellen, Farben; persistent in `block_browser_tasks.xml`; anlegen, umbenennen, löschen, wechseln.
- **Speed Dial:** Standardkacheln (Google, YouTube, Wikipedia, GitHub, Reddit, DuckDuckGo), eigene Kacheln, zuletzt besucht.
- **Favoriten, Verlauf, Downloads:** Eigene Manager, Löschen/Leeren, Download-Ordner öffnen; `.xpi`-Download-Erkennung.
- **6 Designs:** Neon (Standard), Hell, Dunkel, Mitternachtsblau, Wald, Hoher Kontrast; Umschalten erstellt Activity neu.
- **Suche & Startseite:** Google, DuckDuckGo, Bing, Ecosia; Startseite Speed Dial (`gravity://start`) oder eigene URL; JavaScript und DOM-Speicher schaltbar; Browserdaten löschen (Cookies, WebStorage, Gecko-Daten, Verlauf, WebView-Cache).
- **Buffy KI-Chat:** Kostenlos ohne Konto/API-Schlüssel über Kilo Gateway (`kilo-auto/free`), Fallback OVHcloud (`gpt-oss-120b`); eigene API-URL/Modell/Key/Webseite in Einstellungen.
- **Werbeblocker & VPN:** In-Page-Tracker-Blocker, Tracking-Protection in Gecko; lokaler DNS-Sinkhole-`VpnService` (IPv4/UDP/53, blockt Werbe-/Tracking-Domains, kein externer Server, kein Standort-VPN).
- **DevTools & User-Agent:** UA-Modi (Auto/Firefox Desktop/Firefox Mobil/Standard Mobil/Standard Desktop), Desktop-Website-Schalter, Mozilla-Add-ons öffnen, „Öffnen mit…“, `.xpi` installieren, JS-Konsole, Seitenquelltext.
- **Einstellungen:** Vollbild-Settings mit Engine, Suche, Startseite, Desktop-Standard, Design, JavaScript, DOM-Speicher, Daten löschen, Erweiterungen, Buffy, Über Gravity.
- **Manifest/Permissions:** INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE, POST_NOTIFICATIONS, WRITE_EXTERNAL_STORAGE (maxSdk 28); `usesCleartextTraffic=false`; VIEW-Intent für http/https; `AdBlockVpnService` mit `BIND_VPN_SERVICE`.
- **Build:** MinSdk 24, Target/Compile 34, Java 17, AGP 8.5.2, Kotlin 1.9.24, Gradle 8.7, GeckoView `133.0.20241209150345`; Standard-ABIs arm64-v8a + x86_64, per `-Pabi=armeabi-v7a` 32-Bit-ARM-Build.
- **Release-Artefakte:** `Gravity-v0.4.26-debug.apk` (arm64-v8a + x86_64, ca. 159 MB) und `Gravity-v0.4.26-armeabi-v7a-debug.apk` (armeabi-v7a, ca. 83 MB), beide debug-signiert.

### Tests v0.4.26 (18.12.2026)

**Handy (Samsung SM-A536B, 1080 × 2400, Touch)**
- Installation von **uBlock Origin 1.77.4** über die `.xpi`-Dateiauswahl: XPI in `Downloads` → Erweiterungen → „.XPI-Datei installieren“ → Datei ausgewählt → Eintrag nach Schließen/Öffnen des Dialogs sichtbar (`uBlock Origin (v1.77.4)`, Schalter an).
- Popup von uBlock Origin über Toolbar-Puzzle geöffnet: zeigt „uBlock Origin“, Ein/Aus-Knopf, „Dashboard öffnen“, „Mehr“; Aufklappen von „Mehr“ zeigt zusätzliche Optionen (Kosmetisches Filtern, Externe Schriftarten, JavaScript) → Popup reagiert.
- Installation von **Dark Reader 4.9.137** über **Mozilla Add-ons**: Erweiterungen → „Mozilla Firefox Add-ons öffnen“ → `addons.mozilla.org/de/firefox/addon/darkreader/` → „Zu Firefox hinzufügen“ → Gravity-Dialog „Firefox-Erweiterung (.xpi)“ mit `darkreader-4.9.137.xpi` → „Installieren“ → Eintrag `Dark Reader (v4.9.137)`, Schalter an.
- Dark Reader aktiv: Seite wurde abgedunkelt. Popup über Toolbar-Puzzle → „Dark Reader“ geöffnet; Anzeige „Extension is enabled“; Tippen auf „Aus“ → Anzeige „Extension is disabled“; zurück auf „Ein“ gestellt.
- Erweiterungsdialog zeigt beide neuen Erweiterungen mit Schalter an und **ÖFFNEN**; Scrollen bis ans Ende bestätigt uBlock Origin und Dark Reader in der Liste.
- **Proton Pass 1.45.0:** Popup lesbar (schmales Layout, Schriften sichtbar), Schrift 100 %; Inline-Autofill („Log in as … login.yahoo.com“) füllt E-Mail nach Antippen; Eintrag im Popup antippen zeigt Details; keine Abstürze, Absturzspeicher leer.
- Hinweis: uBlock Origin und Dark Reader sind nach dem Test auf dem Handy installiert geblieben.

**Android-TV-Stick (1280 × 720, armeabi-v7a, ~1 GB RAM, D-pad-Fernbedienung)**
- **Proton Pass 1.45.0** über `.xpi` installiert; Eintrag im Erweiterungsdialog „Proton Pass: Free Password Manager (v1.45.0)“ sichtbar.
- **Erweiterungs-Knopf per D-pad erreichbar:** Startfokus `sidebarHomeButton` → 6× DPAD_UP → `tabBarAddButton` → DPAD_RIGHT → Puzzle-Knopf mit Fokusrahmen; OK öffnet Popup.
- **Popup lesbar:** „Willkommen bei Proton Pass“, „Mit Proton anmelden“ und „Proton-Konto erstellen“ groß und klar.
- **Popup bedienbar:** DPAD_DOWN + OK aktivierte „Mit Proton anmelden“ und öffnete `account.proton.me/pass` in einem neuen Tab; Popup schloss sich.
- **Back:** Schließt das Popup.
- **TV-RAM-Grenze:** Schwere Proton-Anmeldeseite führte zu `lowmemorykiller: Kill 'com.gravity.browser'`; gespeicherter Tab-Zustand wurde auf `gravity://start` zurückgesetzt.

### Bekannte Einschränkungen (v0.4.26)
- TV-Stick mit ~1 GB RAM ist OOM-anfällig bei schweren Seiten (Proton-Registrierung); leichte Startseite verwenden oder Anmeldung am Handy abschließen.
- Proton Pass auf TV noch nicht angemeldet (Willkommensseite).
- Nach `.xpi`-Installation aktualisiert der offene Erweiterungsdialog seine Liste nicht; Schließen/Neuöffnen nötig.
- GeckoView unterstützt nicht alle Firefox-APIs; uBlock Origin meldet Manifest-Warnungen (`menus`, `publicSuffix`, `commands`, `data_collection_permissions`), läuft aber.
- Nur signierte `.xpi`-Dateien werden akzeptiert.
- Popup-Interaktion auf TV über synthetische Tab/Enter-Events; kein freier Mauszeiger.
- WebView-Engine ohne echte WebExtensions.
- VPN nur IPv4/UDP/53, kein DoH/DoT/TCP-Fallback.
- Debug-Builds, keine Play-Store-/Release-Signierung.

---

## Frühere Entwicklung (vor v0.4.26, nicht einzeln getaggt)

- **v1.0.0 (Prototyp):** Erster Stand mit Android WebView, integrierten Skript-/`.xpi`-Entpack-Logik (`XpiManager`), `WebExtensionBridge`-Polyfill (`browser.storage/runtime/tabs/i18n`), lokales DNS-VPN, Material-3-Design. Release unter https://github.com/b3taisadonna/Gravity/releases/tag/v1.0.0 (ca. 5,8 MB).
- **Umbau auf GeckoView 133:** Einführung von `GeckoEnginePage`/`GeckoRuntime` als Standard-Engine, Engine-Auswahl in den Einstellungen, echte Firefox-WebExtensions über `WebExtensionController`, Popup-Overlay mit eigenem GeckoView.
- **Oberflächen-Redesign:** Opera-Neon-artige Sidebar, Tab-Leiste, Task-Panels, Speed Dial, Buffy-KI-Chat mit freiem Gateway, SoundCloud-Panel, 6 Designs, neue Launcher-Icons und Neon-Assets.
- **Versionen 0.4.20–0.4.26 (iterativ):** Proton-Pass-Integration auf Handy und TV; Behebung des libxul-Absturzes durch Entfernen der Schriftvergrößerung; 600-px-Popup-Viewport; TV-Fokus-/D-pad-Führung; Popup-D-pad-Mapping; Tests mit uBlock Origin und Dark Reader auf dem Handy.
