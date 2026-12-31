<div align="center">

# PocketScan

**Scan receipts. Keep them organised. Stay 100 % offline.**

Receipt scanner and expense tracker for Android — built for freelancers and small businesses.
No cloud, no account, no `INTERNET` permission.

[![Release](https://img.shields.io/github/v/release/NAS-90/PocketScan?label=release&color=2E7D6B)](https://github.com/NAS-90/PocketScan/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-3D6FB4)](LICENSE)
![Platform](https://img.shields.io/badge/platform-Android%20(arm64)-5B8C3E)
![Offline](https://img.shields.io/badge/network-none-C0553B)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-8A5CD0)

**[Download](#download) · [Features](#features) · [How it works](#how-it-works) · [Data & backup](#your-data-and-backups) · [Build](#build-it-yourself) · [FAQ](#faq) · [Update log](#update-log)**

🇬🇧 English · [🇩🇪 Deutsch](README.de.md)

</div>

---

## What is PocketScan?

PocketScan photographs receipts and invoices, straightens them, reads them with on-device
text recognition and stores merchant, date, amount and currency in a local ledger.
From that ledger it builds dashboards, Excel/CSV tables and neatly named PDFs —
without a single byte leaving the phone.

It started as a fork of [xj16/pocketscan](https://github.com/xj16/pocketscan) and was extended into a
complete bookkeeping helper for the German self-employed: business and private areas,
hospitality receipts (*Bewirtungsbeleg*), tax-advisor exports, a 16-language receipt parser,
full backup and restore.

> The app interface is available in **German and English**. Most of the documentation in [`docs/`](docs) is in German.

## Download

1. Open the **[latest release](https://github.com/NAS-90/PocketScan/releases/latest)**.
2. Download `pocketscan-vXX-release.apk` and open it on your phone (allow installing from your browser when asked).
3. Updates: **Settings → About → Check for updates** opens this page. Install the new APK over the old one — your data stays.

Requirements: Android 8+ on a 64-bit (`arm64-v8a`) phone — that is every current device.

## Features

<table>
<tr>
<td width="50%" valign="top">

**📷 Scan**
- Camera with live edge detection and auto-straightening, also on busy backgrounds (wood, sofa)
- Import photos and PDFs, many at once, review one by one
- Warns when a receipt already exists

**🔎 Recognise**
- Offline OCR + parser for merchant, date, total, tip, currency
- 16 languages: DE, EN, IT, FR, ES, PT, NL/BE, DA, SV, NO, FI, LB, PL, LV, LT, HU, RO
- Ten currencies incl. EUR, CHF, PLN, HUF, RON, CZK, DKK, SEK, NOK

**🗂 Organise**
- Areas (Business, Private, your own) with their own categories and payment methods
- Edit entries afterwards, including replacing the PDF
- PDFs stored as `Documents/Belege/<area>/<year>/<category>/20261219_Merchant_87,40EUR.pdf`

</td>
<td width="50%" valign="top">

**📊 Analyse**
- One dashboard with three views: **Distribution**, **Months**, **Year comparison**
- Filter by area, category, year and month
- Sortable receipt list showing which entries have a PDF linked

**📤 Export**
- Excel, CSV, PDF-ZIP
- **Full backup:** one ZIP with the Excel table and every PDF

**♻️ Restore**
- Import a table or a full backup — duplicates are skipped
- Pick the receipts folder **once**; PDFs are matched to entries automatically at every start and after every import

**🍽 Hospitality receipt**
- Second PDF page with all legally required details and your signature

**🎨 Comfort**
- Navigation drawer, several themes, German/English, version info and update link in Settings

</td>
</tr>
</table>

<!--
Screenshots: put PNG files into docs/screenshots/ and uncomment this block.

<p align="center">
  <img src="docs/screenshots/01-home.png" width="22%">
  <img src="docs/screenshots/02-scan.png" width="22%">
  <img src="docs/screenshots/03-dashboard.png" width="22%">
  <img src="docs/screenshots/04-settings.png" width="22%">
</p>
-->

## How it works

```
 Camera / photo / PDF
        │
        ▼
 Edge detection (OpenCV) ──► straighten ──► OCR (ML Kit, on device)
                                                  │
                                                  ▼
                                   Parser: merchant · date · total · currency
                                                  │
                                         you review & save
                                                  ▼
                       Room database ──► dashboard · Excel/CSV · PDF · backup
```

Everything on this path runs locally. The app does not request the `INTERNET` permission,
so receipts physically cannot leave the device.

## Your data and backups

| What | Where |
|---|---|
| Ledger (entries) | App-private database on the phone |
| Receipt PDFs | `Documents/Belege/…` (visible in your Files app) |
| Full backup | `PocketScan_Sicherung_<date>.zip` — Excel table + all PDFs |

**Reinstalling?** Android hides files of a previous install from the new one. So after a fresh install:
restore the backup ZIP, or import the Excel table and choose `Documents/Belege` once in
**Settings → Receipts folder**. From then on PocketScan links every entry to its PDF by itself.
Installing a new version *over* the old one (same signature) keeps everything.

Details: [docs/DATEN_UND_SICHERUNG.md](docs/DATEN_UND_SICHERUNG.md) (German).

## Build it yourself

```bash
git clone https://github.com/NAS-90/PocketScan.git
cd PocketScan
./gradlew assembleDebug        # debug APK
./gradlew assembleRelease      # release APK – needs your own keystore, see docs/BUILD.md
```

Android Studio with JDK 17 and Android SDK 34. Stack: Kotlin 2.0, Jetpack Compose (Material 3),
CameraX, OpenCV, ML Kit text recognition (Latin), Room.
Keystores and `keystore.properties` are git-ignored — never commit them.

## FAQ

**Does it really never go online?**
There is no `INTERNET` permission in the manifest. The "Check for updates" button just opens this page in your browser.

**Why do I have to pick the folder once after reinstalling?**
Android's storage rules (scoped storage) only let an app see files it created itself. A one-time folder grant is the official way around that.

**Which accounting rules does it follow?**
PocketScan helps you collect and name documents. It is not tax advice — check requirements with your tax advisor.

**Can I use it outside Germany?**
Yes. Receipts in 16 languages and ten currencies are recognised; the interface is German/English.

## Update log

Latest changes — the full history is in [CHANGELOG.md](CHANGELOG.md).

| Version | Date | Highlights |
|---|---|---|
| **v06** | 2026-12-31 | Possible duplicates (same merchant, same day, amount differs by tip) are flagged and can be merged; PDF icon is greyed out unless a scan really exists |
| **v05** | 2026-12-31 | One dashboard with three views, PDF icon in the receipt list, Settings split into sections, English/German README |
| **v04** | 2026-12-31 | Automatic PDF ↔ entry matching via a remembered receipts folder, "Check for updates" link |
| **v03** | 2026-12-31 | Full backup ZIP, duplicate check on import, OCR in 16 languages, navigation drawer |

## Documentation

[Usage](docs/BEDIENUNG.md) · [Data & backup](docs/DATEN_UND_SICHERUNG.md) · [OCR languages](docs/OCR_SPRACHEN.md) · [Build](docs/BUILD.md) · [Releasing](docs/RELEASE.md) · [Changelog](CHANGELOG.md) · [Security](SECURITY.md) · [Contributing](CONTRIBUTING.md)

## Credits and license

Based on [xj16/pocketscan](https://github.com/xj16/pocketscan) (MIT) — original description in [docs/UPSTREAM_README.md](docs/UPSTREAM_README.md).
Extensions by **NAS-90**. Built with [ML Kit](https://developers.google.com/ml-kit), [OpenCV](https://opencv.org), [CameraX](https://developer.android.com/media/camera/camerax), [Room](https://developer.android.com/training/data-storage/room) and [Jetpack Compose](https://developer.android.com/jetpack/compose).

Released under the [MIT License](LICENSE). The original copyright notice is retained.
