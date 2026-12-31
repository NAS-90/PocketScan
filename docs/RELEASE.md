# Update durchführen – Checkliste

Für **jede neue Version** (Beispiel v07):

1. **Version erhöhen** in `app/build.gradle.kts`: `versionCode` +1, `versionName = "v07"`, `archivesName` auf `pocketscan-v07`.
   Datum in `app/src/main/java/dev/xj16/pocketscan/util/AppInfo.kt` (`RELEASE_DATE`) anpassen.
2. **Update-Log pflegen:** neuen Abschnitt oben in `CHANGELOG.md` (Neu / Geändert / Behoben) und die Tabelle „Update log“
   in `README.md` und `README.de.md` um eine Zeile ergänzen.
3. **Bauen:** in Android Studio *Build → Generate Signed App Bundle / APK → APK → release* mit **demselben Keystore** wie bisher.
   Ergebnis: `app/release/pocketscan-v07-release.apk`. Auf dem Handy über die alte Version installieren – die Daten bleiben erhalten.
4. **Nach GitHub hochladen** (Projektordner):
   ```
   git add .
   git status
   git commit -m "PocketScan v07"
   git push
   ```
   Mit GitHub Desktop: *Commit to main*, dann *Push origin*. Vorher prüfen, dass kein Keystore in der Liste steht.
5. **Release veröffentlichen:** GitHub → *Releases → Draft a new release*, Tag `v07`, Titel `PocketScan v07`,
   Beschreibung aus dem CHANGELOG, die APK bei *Attach binaries* hochladen, *Publish release*.
   Erst jetzt findet „Auf Update prüfen“ in der App die neue Version.

Wichtig: Immer mit demselben Keystore signieren, sonst lässt sich die neue Version nicht über die alte installieren.
Der Keystore gehört **nicht** ins Repository. Das Repository muss **öffentlich** sein, damit Außenstehende die Release-Seite sehen
(*Settings → General → Danger Zone → Change visibility*).

Die Ziel-Adresse der App steht in `AppInfo.kt` (`REPO_URL = https://github.com/NAS-90/PocketScan`).
