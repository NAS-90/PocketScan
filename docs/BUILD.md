# App bauen

## Voraussetzungen
Android Studio (aktuell), JDK 17, Android SDK 34. Das Projekt liegt im Ordner mit `settings.gradle.kts`.

## Debug
`Build > Build APK(s)` oder `./gradlew assembleDebug`. Debug-Builds sind größer, weil sie nicht verkleinert werden.

## Release
1. Keystore selbst anlegen (`Build > Generate Signed App Bundle or APK`) und **außerhalb des Repos** sichern.
   Passwörter und Schlüssel gehören nicht in Git; `*.jks`, `*.keystore` und `keystore.properties` sind ausgeschlossen.
2. `versionCode` und `versionName` in `app/build.gradle.kts` erhöhen (Name der APK: `pocketscan-<version>-release.apk`).
3. Release-Variante bauen. Im Release sind Code- und Ressourcen-Verkleinerung aktiv.

## Klein halten
- `abiFilters += "arm64-v8a"`: nur 64-Bit-ARM.
- `resourceConfigurations`: nur Deutsch und Englisch aus Bibliotheken.
- `isMinifyEnabled` und `isShrinkResources` im Release.
- Native Bibliotheken sind 16-KB-ausgerichtet (Android 15).

## Tests
`./gradlew testDebugUnitTest` führt die JVM-Tests aus (Parser, Mehrsprachigkeit, Dashboard-Logik, Duplikate, Sicherung).
