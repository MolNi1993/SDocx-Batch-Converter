<p align="center">
  <img src="docs/icon.png" width="112" alt="App-Symbol von SDocx Batch Converter">
</p>

<h1 align="center">SDocx Batch Converter</h1>

<p align="center">
  <b>Wandelt TXT-Dateien in Samsung-Notes-Notizen (.sdocx) um und zurück – stapelweise, offline.</b><br>
  TXT ⇄ SDOCX · Stapelumwandlung · Offline · 11 Sprachen
</p>

<p align="center">
  <a href="LICENSE"><img alt="Lizenz: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 2.0" src="https://img.shields.io/badge/Version-2.0-success"></a>
  <img alt="Keine Internet-Berechtigung" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <b>Deutsch</b> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

SDocx macht aus Textdateien (`.txt`) Samsung-Notes-Notizen (`.sdocx`) und aus Notizen wieder Textdateien – beliebig viele auf einmal, vollständig auf dem Android-Handy. Auf dem Handy heißt die App **SDocx**.

**Download:** Die APK liegt auf der [Releases-Seite](../../releases/latest). Benötigt Android 8.0 oder neuer.

## Bildschirmfotos

| Auswahl und Optionen | Umwandlung mit Restzeit | Einstellungen mit 11 Sprachen |
|---|---|---|
| <img src="docs/screenshots/de/1-main.png" width="260" alt="Auswahl und Optionen"> | <img src="docs/screenshots/de/2-progress.png" width="260" alt="Umwandlung mit Restzeit"> | <img src="docs/screenshots/de/3-settings.png" width="260" alt="Einstellungen mit 11 Sprachen"> |

## Funktionen

- **Beide Richtungen:** TXT → SDOCX und SDOCX → TXT. Die Richtung wird automatisch gewählt, wenn die Auswahl eindeutig ist.
- **Stapelumwandlung:** mehrere Dateien oder ganze Ordner (wahlweise mit Unterordnern) wählen und die Ordnerstruktur im Ausgabeordner beibehalten. Dateien lassen sich auch aus anderen Apps an die App teilen.
- **Optionen:** vorhandene Dateien überschreiben oder beide behalten, Ordnerstruktur beibehalten, Notiztitel als erste Zeile in die TXT-Datei übernehmen.
- **Fortschrittsleiste** mit Prozent, vergangener Zeit und geschätzter Restzeit – in der App und in der Benachrichtigung.
- **Arbeitet im Hintergrund**, die Umwandlung läuft also weiter, wenn man die App verlässt (innerhalb der Grenze von 6 Stunden pro Tag, die Android 15 und neuer für diese Art von Arbeit setzt; wird sie erreicht, hält die App sauber an und sagt Bescheid).
- **11 Sprachen:** Englisch, Deutsch, Mandarin-Chinesisch, Hindi, Spanisch, Französisch, Arabisch (von rechts nach links), Bengalisch, Portugiesisch, Russisch und Urdu. Beim ersten Start fragt die App nach der Sprache; sie lässt sich jederzeit in den Einstellungen ändern.
- Knöpfe **Zurücksetzen** (Auswahl, Ausgabeordner, Optionen und Ergebnis) und **Beenden**.
- **Debug-Protokoll** als Textdatei (Menü ⋮ → Debug-Protokoll: anzeigen, teilen, speichern, löschen).

## Datenschutz

- Keine Internet-Berechtigung, kein Tracking, keine Werbung. Alles geschieht auf dem Gerät.
- Dateien werden nur über die Android-Dateiauswahl geöffnet; die App hat keinen allgemeinen Speicherzugriff.
- App-Sicherung und Geräteübertragung sind ausgeschaltet, Einstellungen und Protokoll bleiben also auf dem Handy.

## Debug-Protokoll

Das Protokoll hilft bei der Fehlersuche. Es liegt im privaten Speicher der App und verlässt das Gerät nur, wenn man es teilt oder speichert.

- Aktiv in den ersten 24 Stunden nach der Erstinstallation.
- Danach nur in der ersten Minute nach jedem Start der App (in Minuten einstellbar).
- In den Einstellungen lässt es sich sofort (bis die App beendet wird) oder dauerhaft einschalten.
- Es enthält Dateinamen, Einstellungen, Zeiten, Fehlerdetails und grundlegende Geräteangaben (Android-Version, Gerätemodell) – nie den Inhalt der Notizen oder Textdateien.

## Berechtigungen

| Berechtigung | Wofür |
|---|---|
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Umwandlung fortsetzen, während die App im Hintergrund ist |
| `POST_NOTIFICATIONS` | Fortschritt und Abbrechen-Knopf in der Benachrichtigung zeigen (optional) |
| `WAKE_LOCK` | Prozessor während einer Umwandlung wach halten |

## Download prüfen

Die APK ist mit diesem Zertifikat signiert (SHA-256-Fingerabdruck):

```
BB:BA:D9:2A:8A:2A:BC:4D:4B:6A:85:47:47:70:32:BB:7F:B7:94:AC:C9:87:9E:0D:95:8C:15:39:EB:18:57:72
```

Prüfen mit `apksigner verify --print-certs`.

## Aus dem Quellcode bauen

Voraussetzungen: JDK 17 oder neuer, Android SDK 35. Der Gradle-Wrapper lädt Gradle 8.14.3.

Bauen und testen:

```
./gradlew assembleGithubDebug          (Windows: gradlew.bat assembleGithubDebug)
./gradlew testGithubDebugUnitTest
```

Für eine signierte Release-Version neben `settings.gradle` die Datei `github-signing.properties` anlegen (von Git ignoriert) mit `storeFile`, `storePassword`, `keyAlias` und `keyPassword`, dann `./gradlew assembleGithubRelease` ausführen. Ohne diese Datei entsteht eine unsignierte Release-APK.

`ReadmeScreenshotTest` erzeugt das Symbol und die Bildschirmfotos dieser Seite in `app/build/readme-screens`.

Technik: Java, Views des Android-Frameworks (keine AndroidX-Bibliothek in der App), `minSdk 26`, `targetSdk 35`. Lesen und Schreiben von `.sdocx` ist vollständig selbst in Java geschrieben (`app/src/main/java/app/sdocx/core`).

## Hinweise

- Samsung Notes und das Format `.sdocx` gehören Samsung. Dieses Projekt steht in keiner Verbindung zu Samsung und wird nicht von Samsung unterstützt.
- Das Format ist nicht öffentlich dokumentiert. Der Konverter verarbeitet den Text der Notizen; Handschrift, Bilder und andere Inhalte werden nicht umgewandelt. Gesperrte Notizen lassen sich nicht lesen.
- Dank an die Open-Source-Projekte [twangodev/sdocx](https://github.com/twangodev/sdocx) und [squ1dd13/sdocx2pdf](https://github.com/squ1dd13/sdocx2pdf), deren Arbeit half, das Format zu verstehen.

## Lizenz

Apache License 2.0 – siehe [LICENSE](LICENSE).

---

*Die Übersetzungen dieser Seite wurden mit Hilfe von KI erstellt.*
