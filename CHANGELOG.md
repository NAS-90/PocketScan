# Update-Log

Alle wichtigen Änderungen an PocketScan. Format angelehnt an [Keep a Changelog](https://keepachangelog.com/de/1.1.0/).
Der Verlauf des ursprünglichen Open-Source-Projekts steht in [docs/UPSTREAM_CHANGELOG.md](docs/UPSTREAM_CHANGELOG.md).

## v06 – 2026-12-31 (Build 7)

### Neu
- **Mögliche Duplikate erkennen (Trinkgeld-Fall):** Gleicher Händler, gleicher Tag, gleiche Währung und ein Betrag, der höchstens 30 % abweicht
  (z. B. 60,50 € und 65,00 €). In der Belegliste erscheint ein Kopier-Symbol; im Beleg gibt es eine Karte „Mögliches Duplikat (Trinkgeld?)“
  mit der Aktion „Diesen behalten, den anderen löschen“. Hat nur der gelöschte Eintrag ein PDF, wandert es zum behaltenen.
- **Warnung beim Erfassen:** Der Prüfbildschirm weist auf einen gleichen Händler mit anderem Betrag am selben Tag hin.
- **PDF-Status im Beleg:** Zeile „PDF zugeordnet“ bzw. „Kein PDF zugeordnet“ mit demselben Symbol wie in der Liste.
- **Update-Checkliste** in `docs/RELEASE.md`; Update-Log als Tabelle in beiden READMEs.

### Behoben
- PDF-Symbol in der Liste war farbig, obwohl die Scan-Datei fehlte. Jetzt zählt nur, was wirklich auf dem Gerät liegt.
  Die automatische Zuordnung behandelt solche Einträge als „ohne PDF“ und verknüpft sie neu, wenn ein passendes PDF im Belege-Ordner liegt.

### Geändert
- Version `v06`, versionCode 7.

## v05 – 2026-12-31 (Build 6)

### Neu
- **Dashboard in einer Seite:** Ansichten *Verteilung*, *Monate* und *Jahresvergleich* wählbar; die Zwischenseite entfällt.
- **PDF-Symbol in der Belegliste:** farbig = PDF zugeordnet, ausgegraut = keine Zuordnung.
- **Einstellungen in Bereiche gegliedert:** Allgemein, Belege & Daten, Bewirtungsbeleg, Info.
- **GitHub-Seite:** README auf Englisch und Deutsch, SECURITY, CONTRIBUTING, Anleitung zum Erstellen von Releases.

### Geändert
- Erklärtexte bei Belege-Ordner, Update-Prüfung und Bereichen gekürzt bzw. entfernt; Hinweis bei der Unterschrift (nötig für die automatische Bewirtungsbeleg-Erstellung).
- Kreisdiagramm ohne Prozentangabe in der Mitte (steht in der Legende).
- Version `v05`, versionCode 6.

## v04 – 2026-12-31 (Build 5)

### Neu
- **Automatische Zuordnung Eintrag ↔ PDF:** Der Belege-Ordner (`Dokumente/Belege`) wird einmal gewählt (Einstellungen → „Belege-Ordner“)
  und dauerhaft gemerkt. Bei jedem App-Start und nach jedem Tabellen-Import ordnet die App Einträgen ohne PDF still ihr PDF zu –
  über den erwarteten Dateinamen (Datum_Händler_Betrag), sonst über Datum + Betrag + Währung, wenn genau ein offener Eintrag passt.
- **Auf Update prüfen:** Einstellungen → Info öffnet die Release-Seite auf GitHub im Browser. Die App bleibt offline (keine Internet-Berechtigung).

### Geändert
- Nach dem Tabellen-Import erscheint die Ordner-Abfrage nur noch, wenn noch kein Belege-Ordner verknüpft ist.
- Version `v04`, versionCode 5.

## v03 – 2026-12-31 (Build 4)

### Neu
- **Komplettsicherung:** ein ZIP mit Excel-Tabelle und allen PDFs (Export-Bildschirm und Menü). Wiederherstellen über
  „Tabelle oder Sicherung einlesen“: Einträge ohne Doppelte importieren, PDFs den Einträgen zuordnen, auf Wunsch wieder unter
  `Dokumente/Belege` ablegen.
- **Verknüpfung nach Excel-Import:** Einträge ohne PDF werden gemeldet, die App bietet direkt die Ordnerauswahl an und verknüpft die PDFs.
- **Duplikatprüfung beim Import:** Prüfbildschirm warnt bei gleichem Tag und Betrag; Beleg überspringen oder trotzdem speichern.
- **OCR in 16 Sprachen:** Italienisch, Französisch, Spanisch, Portugiesisch, Niederländisch/Belgisch, Dänisch, Schwedisch, Norwegisch,
  Finnisch, Luxemburgisch, Polnisch, Lettisch, Litauisch, Ungarisch, Rumänisch – Schlüsselwörter, Monatsnamen, Währungen
  (PLN, HUF, RON, CHF, CZK, DKK, SEK, NOK), Tausender mit Leerzeichen, Forint ohne Nachkommastellen.
- **Info in den Einstellungen:** Version, Build, Datum und Entwickler (NAS-90).

### Geändert
- **Menü** als seitliche Schublade mit Kopfbereich im App-Farbton und Gruppen (Auswertung, Belege hinzufügen, Exportieren).
- **Dashboard-Startseite:** zwei Kacheln mit Vorschau: „Ausgaben im Blick“ und „Jahres- & Monatsvergleich“, ohne Beschreibungstexte.
- **Jahresvergleich:** Erklärtexte und Spalte „Spitze“ entfernt.
- **APK-Größe:** Ressourcen-Verkleinerung im Release, nur Deutsch/Englisch aus Bibliotheken, weiterhin nur `arm64-v8a`.
- Version `v03`, versionCode 4.

### Behoben
- Bearbeiten-Bildschirm: Übersetzungstexte wurden im Klick-Handler aufgerufen (Compile-Fehler).

## v02 – 2026-12-31 (Build 3)

### Neu
- **Belege bearbeiten:** Händler, Datum, Bereich, Kategorie, Bezahlart, Währung und Betrag; das PDF wird unter dem richtigen Namen
  und Ordner neu abgelegt, das alte entfernt.
- **Sortierung der Belegliste** (Datum, Betrag, Händler), Standard: neueste zuerst.
- **Jahresvergleich** im Dashboard: eine Linie je Jahr, monatlich oder kumuliert, Tabelle mit Summe, Durchschnitt und Vorjahresvergleich.
- **Dashboard-Auswahl** (Ausgaben im Überblick / Jahresvergleich).
- **Belege-Ordner einlesen** und einmaliger automatischer Abgleich der PDFs unter `Dokumente/Belege` nach dem Update.
- **Bessere Kantenerkennung** auf Holz, Sofa und dunklem Untergrund: mehrere Kandidaten werden bewertet, Rückfall auf den Textbereich
  oder das ganze Foto.

### Geändert
- Monatsbalken: bei einem Jahr Jan–Dez mit Jahr im Titel, bei „Alle Jahre“ scrollbar.
- Oberes Menü als Hamburger-Menü.

## v01 – 2026-12 (Build 2)

- Erste Release-Version: signierte APK, nur `arm64-v8a`, APK-Name `pocketscan-v01`.
- Grundfunktionen: Scan, Offline-OCR, Parser, Kategorisierung, PDF-Export mit Dateinamen `JJJJMMTT_Händler_Betrag.pdf`,
  Bewirtungsbeleg, Bereiche/Kategorien/Bezahlarten, Dashboard mit Filtern, Excel/CSV-Export und -Import, PDF-ZIP-Export,
  Stapel-Import, Designs, Deutsch/Englisch, 16-KB-Ausrichtung.
