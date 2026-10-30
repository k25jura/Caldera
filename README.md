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

## Development

Requires Android Studio with the API 37 SDK. Tests and protocol notes:

- `./gradlew :vulcan-hebe:test` runs the JVM tests.
- `./gradlew :vulcan-keystore:connectedDebugAndroidTest` runs the device tests on a connected phone.
- [docs/hebe-protocol.md](docs/hebe-protocol.md) records how the API works and why.

Pairing credentials for the live test go in `live-test.properties`, which is git-ignored.
