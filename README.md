<img src="assets/logo.svg" width="96" alt="ExpressiveVulcan logo (placeholder)">

# ExpressiveVulcan

A lightweight, personal Android client for Dzienniczek VULCAN, built with Kotlin, Jetpack Compose and
an offline-first Room database. It is unofficial and not affiliated with VULCAN.

The logo and app icon are placeholders.

## Modules

| Module | Purpose |
|---|---|
| `vulcan-hebe` | Plain Kotlin client for VULCAN's mobile API: routing, registration, request signing |
| `vulcan-keystore` | RSA-2048 device key held in the Android KeyStore |
| `vulcan-data` | Room database and offline-first repository for grades, timetable and attendance |
| `app` | Compose app: Material 3 Expressive design, frosted floating controls, English, Polish and Ukrainian |

## Development

Requires Android Studio with the API 37 SDK.

- [docs/run-on-phone.md](docs/run-on-phone.md) covers building, installing and previewing the app.
- [docs/hebe-protocol.md](docs/hebe-protocol.md) records how the API works and why.
- [The design spec](docs/superpowers/specs/2026-10-30-expressive-redesign-design.md) records the design system.
- `tools/` holds the scripts that build the bundled fonts and fetch the icons.
- `./gradlew :vulcan-hebe:test :vulcan-data:testDebugUnitTest :app:testQaUnitTest` runs the JVM tests.
- `./gradlew :vulcan-data:connectedDebugAndroidTest :app:connectedQaAndroidTest` runs the device tests on a connected phone. The `qa` build installs beside the real app, so it can't touch a pairing.

Pairing credentials for the live test go in `live-test.properties`, which is git-ignored.
