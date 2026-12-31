<div align="center">

# PocketScan

**Belege scannen, ordnen, auswerten – komplett offline.**

Beleg-Scanner und Ausgaben-Tracker für Android, gebaut für Selbstständige und kleine Unternehmen.
Keine Cloud, kein Konto, keine `INTERNET`-Berechtigung.

[![Release](https://img.shields.io/github/v/release/NAS-90/PocketScan?label=release&color=2E7D6B)](https://github.com/NAS-90/PocketScan/releases/latest)
[![Lizenz: MIT](https://img.shields.io/badge/lizenz-MIT-3D6FB4)](LICENSE)
![Plattform](https://img.shields.io/badge/plattform-Android%20(arm64)-5B8C3E)
![Offline](https://img.shields.io/badge/netzwerk-keins-C0553B)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-8A5CD0)

**[Download](#download) · [Funktionen](#funktionen) · [So funktioniert es](#so-funktioniert-es) · [Daten & Sicherung](#deine-daten-und-sicherungen) · [Bauen](#selbst-bauen) · [FAQ](#faq) · [Update-Log](#update-log)**

[🇬🇧 English](README.md) · 🇩🇪 Deutsch

</div>

---

## Was ist PocketScan?

PocketScan fotografiert Kassenbons und Rechnungen, richtet sie gerade, liest sie per Texterkennung
direkt auf dem Gerät aus und legt Händler, Datum, Betrag und Währung in einem lokalen Journal ab.
Daraus entstehen Dashboards, Excel-/CSV-Tabellen und sauber benannte PDFs – ohne dass ein einziges Byte das Handy verlässt.

Das Projekt ist ein Fork von [xj16/pocketscan](https://github.com/xj16/pocketscan) und wurde zu einem
vollständigen Buchhaltungs-Helfer für Selbstständige in Deutschland ausgebaut: Bereiche *Dienstlich* und *Privat*,
Bewirtungsbeleg, Export für die Steuerberatung, Belegerkennung in 16 Sprachen, Komplettsicherung und Wiederherstellung.

## Download

1. Öffne das **[neueste Release](https://github.com/NAS-90/PocketScan/releases/latest)**.
2. Lade `pocketscan-vXX-release.apk` herunter und öffne sie auf dem Handy (Installation aus dem Browser erlauben).
3. Updates: **Einstellungen → Info → Auf Update prüfen** öffnet diese Seite. Neue APK einfach über die alte installieren – die Daten bleiben.

Voraussetzung: Android 8 oder neuer, 64-Bit-Handy (`arm64-v8a`) – das sind alle aktuellen Geräte.

## Funktionen

<table>
<tr>
<td width="50%" valign="top">

**📷 Scannen**
- Kamera mit Live-Kantenerkennung und automatischer Entzerrung, auch auf unruhigem Untergrund (Holz, Sofa)
- Fotos und PDFs importieren, mehrere auf einmal, Beleg für Beleg prüfen
- Warnung, wenn ein Beleg schon existiert

**🔎 Erkennen**
- Offline-OCR mit Parser für Händler, Datum, Summe, Trinkgeld, Währung
- 16 Sprachen: DE, EN, IT, FR, ES, PT, NL/BE, DA, SV, NO, FI, LB, PL, LV, LT, HU, RO
- Zehn Währungen, u. a. EUR, CHF, PLN, HUF, RON, CZK, DKK, SEK, NOK

**🗂 Ordnen**
- Bereiche (Dienstlich, Privat, eigene) mit eigenen Kategorien und Bezahlarten
- Einträge nachträglich bearbeiten, inkl. PDF austauschen
- PDFs unter `Documents/Belege/<Bereich>/<Jahr>/<Kategorie>/20261219_Händler_87,40EUR.pdf`

</td>
<td width="50%" valign="top">

**📊 Auswerten**
- Ein Dashboard mit drei Ansichten: **Verteilung**, **Monate**, **Jahresvergleich**
- Filter nach Bereich, Kategorie, Jahr und Monat
- Sortierbare Belegliste mit Anzeige, welcher Eintrag ein PDF hat

**📤 Exportieren**
- Excel, CSV, PDF-ZIP
- **Komplettsicherung:** ein ZIP mit Excel-Tabelle und allen PDFs

**♻️ Wiederherstellen**
- Tabelle oder Komplettsicherung einlesen – Doppelte werden übersprungen
- Belege-Ordner **einmal** wählen: PDFs werden bei jedem Start und nach jedem Import automatisch den Einträgen zugeordnet

**🍽 Bewirtungsbeleg**
- Zweite PDF-Seite mit allen steuerlich nötigen Angaben und Unterschrift

**🎨 Komfort**
- Seitenmenü, mehrere Designs, Deutsch/Englisch, Versionsinfo und Update-Link in den Einstellungen

</td>
</tr>
</table>

## So funktioniert es

```
 Kamera / Foto / PDF
        │
        ▼
 Kantenerkennung (OpenCV) ──► entzerren ──► OCR (ML Kit, lokal)
                                                  │
                                                  ▼
                                  Parser: Händler · Datum · Summe · Währung
                                                  │
                                         du prüfst & speicherst
                                                  ▼
                       Room-Datenbank ──► Dashboard · Excel/CSV · PDF · Sicherung
```

Alles läuft lokal. Die App fordert die `INTERNET`-Berechtigung gar nicht an – Belege können das Gerät technisch nicht verlassen.

## Deine Daten und Sicherungen

| Was | Wo |
|---|---|
| Journal (Einträge) | App-interne Datenbank auf dem Handy |
| Beleg-PDFs | `Documents/Belege/…` (sichtbar in der Dateien-App) |
| Komplettsicherung | `PocketScan_Sicherung_<Datum>.zip` – Excel-Tabelle + alle PDFs |

**Neu installiert?** Android blendet Dateien einer früheren Installation für die neue App aus. Nach einer Neuinstallation also:
Sicherungs-ZIP einlesen, oder die Excel-Tabelle importieren und einmal `Documents/Belege` unter
**Einstellungen → Belege-Ordner** wählen. Danach verknüpft PocketScan jeden Eintrag selbstständig mit seinem PDF.
Eine neue Version *über* die alte zu installieren (gleiche Signatur) behält alles.

Mehr: [docs/DATEN_UND_SICHERUNG.md](docs/DATEN_UND_SICHERUNG.md).

## Selbst bauen

```bash
git clone https://github.com/NAS-90/PocketScan.git
cd PocketScan
./gradlew assembleDebug        # Debug-APK
./gradlew assembleRelease      # Release-APK – braucht deinen eigenen Keystore, siehe docs/BUILD.md
```

Android Studio mit JDK 17 und Android SDK 34. Technik: Kotlin 2.0, Jetpack Compose (Material 3),
CameraX, OpenCV, ML Kit Texterkennung (Latein), Room.
Keystores und `keystore.properties` stehen in der `.gitignore` – niemals committen.

## FAQ

**Geht die App wirklich nie online?**
Im Manifest steht keine `INTERNET`-Berechtigung. „Auf Update prüfen“ öffnet nur diese Seite im Browser.

**Warum muss ich nach einer Neuinstallation den Ordner einmal wählen?**
Android (Scoped Storage) lässt eine App nur ihre selbst erzeugten Dateien sehen. Die einmalige Ordnerfreigabe ist der vorgesehene Weg.

**Ist das Steuerberatung?**
Nein. PocketScan hilft beim Sammeln und Benennen von Belegen. Anforderungen bitte mit der Steuerberatung abstimmen.

## Update-Log

Die jüngsten Änderungen – den vollständigen Verlauf gibt es im [CHANGELOG.md](CHANGELOG.md).

| Version | Datum | Highlights |
|---|---|---|
| **v06** | 31.12.2026 | Mögliche Duplikate (gleicher Händler, gleicher Tag, Betrag mit/ohne Trinkgeld) werden markiert und lassen sich zusammenführen; PDF-Symbol nur noch farbig, wenn wirklich ein Scan vorhanden ist |
| **v05** | 31.12.2026 | Ein Dashboard mit drei Ansichten, PDF-Symbol in der Belegliste, Einstellungen in Abschnitten, README auf Englisch und Deutsch |
| **v04** | 31.12.2026 | Automatische Zuordnung PDF ↔ Eintrag über gemerkten Belege-Ordner, Link „Auf Update prüfen“ |
| **v03** | 31.12.2026 | Komplettsicherung als ZIP, Duplikatprüfung beim Import, OCR in 16 Sprachen, Seitenmenü |

## Dokumentation

[Bedienung](docs/BEDIENUNG.md) · [Daten & Sicherung](docs/DATEN_UND_SICHERUNG.md) · [OCR-Sprachen](docs/OCR_SPRACHEN.md) · [Bauen](docs/BUILD.md) · [Release erstellen](docs/RELEASE.md) · [Update-Log](CHANGELOG.md) · [Sicherheit](SECURITY.md) · [Mitmachen](CONTRIBUTING.md)

## Herkunft und Lizenz

Basiert auf [xj16/pocketscan](https://github.com/xj16/pocketscan) (MIT) – Originalbeschreibung in [docs/UPSTREAM_README.md](docs/UPSTREAM_README.md).
Erweiterungen von **NAS-90**. Unter der [MIT-Lizenz](LICENSE); der ursprüngliche Copyright-Vermerk bleibt erhalten.
