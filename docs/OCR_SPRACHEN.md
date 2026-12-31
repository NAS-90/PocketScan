# OCR-Sprachen

Die Texterkennung (ML Kit, lateinisches Modell) liegt in der App und braucht kein Netz. Das Modell liest alle
lateinischen Schriften. Der Parser erkennt zusätzlich Schlüsselwörter, Datumsformate und Währungen in diesen Sprachen:

Deutsch · Englisch · Italienisch · Französisch · Spanisch · Portugiesisch · Niederländisch (auch belgisch) ·
Dänisch · Schwedisch · Norwegisch · Finnisch · Luxemburgisch · Polnisch · Lettisch · Litauisch · Ungarisch · Rumänisch

## Was der Parser erkennt
- **Summe** („Total“, „Totale“, „Montant total“, „Total a pagar“, „Totaal“, „I alt“, „Att betala“, „Yhteensä“, „Razem“, „Összesen“ …)
  und grenzt Zwischensummen, Rückgeld, Rabatt, Trinkgeld und Steuerzeilen ab.
- **Datum** numerisch (`14/03/2026`, `14.03.26`, `2026-03-14`) und mit Monatsnamen in allen Sprachen („12 marzo 2026“, „5 janv. 2026“).
- **Währung** aus Symbolen und Codes: EUR, USD, GBP, CHF, PLN (zł), HUF (Ft), RON (lei), CZK (Kč), DKK/SEK/NOK (aus „kr“ plus Landeswörtern wie
  „moms“, „mva“, „kvitto“). Belege mit typischen Euro-Landwörtern („scontrino“, „TVA“, „BTW“, „ALV“, „PVN“ …) werden als EUR erkannt.
- **Beträge** mit Leerzeichen als Tausendertrenner („1 234,56“) und ganzzahlige Forint-Beträge („1 200 Ft“).
- **Händlername:** Zeilen wie „Kassabon“, „Kvittering“, „Paragon“ oder „Nyugta“ gelten nicht als Händler.

Die Wortlisten stehen in `app/src/main/java/dev/xj16/pocketscan/ocr/ReceiptParser.kt`; Tests mit Beispielbelegen je Sprache in
`app/src/test/java/dev/xj16/pocketscan/MultilingualParserTest.kt`.
