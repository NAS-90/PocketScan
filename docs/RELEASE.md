# Release erstellen

Damit „Auf Update prüfen“ in der App etwas findet, braucht jede Version ein GitHub-Release mit der APK.

1. In Android Studio: **Build → Generate Signed App Bundle / APK → APK → release**. Ergebnis:
   `app/release/pocketscan-vXX-release.apk`.
2. Auf GitHub: **Releases → Draft a new release**.
3. **Tag**: `vXX` (z. B. `v05`), **Titel**: `PocketScan vXX`.
4. Beschreibung: den Abschnitt der Version aus [CHANGELOG.md](../CHANGELOG.md) einfügen.
5. APK per Drag & Drop bei *Attach binaries* hochladen, **Publish release**.

Wichtig: Immer mit demselben Keystore signieren, sonst lässt sich die neue Version nicht über die alte installieren.
Der Keystore gehört **nicht** ins Repository.

Das Repository muss **öffentlich** sein, damit Außenstehende die Release-Seite sehen
(*Settings → General → Danger Zone → Change visibility*).
