# Daten, Export und Sicherung

## Wo liegen die Daten?
| Was | Wo |
|---|---|
| Journal (Einträge) | App-interne Datenbank (Room/SQLite) |
| Scan-Bilder | App-interner Speicher |
| PDFs | `Dokumente/Belege/<Bereich>/<Jahr>/<Kategorie>/` |
| Exporte | `Downloads/PocketScan/` oder Teilen-Menü |

## Update der App
- **Gleicher Signaturschlüssel:** die neue APK einfach über die alte installieren. Alle Daten bleiben erhalten.
- **Anderer Schlüssel (z. B. Debug → Release):** Android verlangt eine Deinstallation, dabei werden die App-Daten gelöscht.
  Vorher unbedingt eine **Komplettsicherung** erstellen (siehe unten). `versionCode` muss bei jedem Update steigen.

## Exportieren
Menü → Exportieren:
- **Excel / CSV:** die Tabelle mit allen Spalten (Datum, Betrag, Information, Kategorie, Bezahlung, Bereich, Währung, Beleg-Datei).
- **Belege als PDF-ZIP:** alle PDFs im Ordnerbaum Bereich/Jahr/Kategorie.
- **Komplettsicherung (ZIP):** Excel-Tabelle und alle PDFs in einer Datei. Das ist die Datei für Handywechsel und Neuinstallation.

Auswahl nach Bereich, Kategorie, Jahr und Monat; Speichern legt die Dateien in `Downloads/PocketScan`, Teilen öffnet das Teilen-Menü.

## Wiederherstellen
1. **Komplettsicherung:** Menü → *Tabelle oder Sicherung einlesen* → ZIP wählen. Die App importiert die Einträge, überspringt
   vorhandene, ordnet jedem Eintrag sein PDF als Scan zu und legt die PDFs auf Wunsch wieder unter `Dokumente/Belege` ab.
   Liegen die PDFs noch im Ordner, wähle „Nein“, sonst entstehen Kopien.
2. **Nur Excel/CSV:** Menü → *Tabelle oder Sicherung einlesen*. Danach fragt die App, ob du den Ordner mit den PDFs wählen willst,
   und verknüpft sie automatisch.
3. **Nur der PDF-Ordner:** Menü → *Belege-Ordner einlesen* → `Dokumente/Belege` wählen. Fehlende Einträge werden aus dem Dateinamen
   (Datum, Händler, Betrag) angelegt, vorhandene Einträge ohne Scan bekommen ihr PDF zurück.

## Doppelte vermeiden
- Tabellenimport und Sicherung überspringen Einträge mit gleichem Datum, Betrag, Information und Bereich.
- Fotos und PDFs: der Prüfbildschirm warnt, wenn Tag und Betrag schon vorkommen.
- Gelöschte oder ersetzte Belege merkt sich die App, ihr PDF wird beim Ordner-Einlesen nicht wieder angelegt.
