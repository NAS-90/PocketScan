# Contributing / Mitmachen

Issues and pull requests are welcome. Issues und Pull Requests sind willkommen.

- **Bugs:** open an issue with app version (Settings → About), phone model, and steps to reproduce. For OCR problems, describe the receipt (language, merchant type); do **not** attach receipts with personal data.
- **Code:** Kotlin + Jetpack Compose, stable Material 3 APIs only, no new network access, keep dependencies small. Parser changes need a test in `app/src/test`.
- **Tests:** `./gradlew testDebugUnitTest`
- **Privacy rule:** the app must stay offline — pull requests adding the `INTERNET` permission will not be merged.
