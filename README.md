<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/caldera-white.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/caldera-dark.png">
    <img src="assets/caldera-dark.png" width="420" alt="Caldera">
  </picture>
</p>

<p align="center">An independent Android app for the Dzienniczek VULCAN school register.</p>

---

<p align="center">
  <img src="assets/readme-preview.png" width="900" alt="Caldera on three phones showing Home, Grades, and Timetable with sample data">
</p>

<p align="center">
  <a href="https://github.com/k25jura/Caldera/releases/latest"><b>Download the latest APK</b></a> ·
  <a href="docs/run-on-phone.md">Setup and troubleshooting</a>
</p>

## Getting started

Caldera runs on **Android 8.0 or later**. Open the app and choose **Preview with sample data** to explore without an account. To connect your register, generate a fresh token in VULCAN's **Dostęp mobilny** page. Enter the token, school symbol and PIN in Caldera, or scan the pairing QR code and enter the PIN. Availability depends on your school's mobile API.

Starting with 1.0.2, **Account → Updates** checks for new releases. You can review the release notes, download the APK, and confirm the update in Android's installer.

If you are on 1.0.2, update from **Account → Updates** or install the latest APK from GitHub Releases. Install the APK over the existing app to keep your data.

## Inside the app

- **Landscape and tablets** get a side rail and two panes, such as the month beside the day or a list beside the opened page.
- **The home screen widget** shows the current or next lesson, its room, the lessons after it and the lucky number.
- **Timetable** shows lessons by day, including substitutions, cancellations and room changes.
- **Navigation** lets you tap More to open the page list, or hold More or the account avatar and slide to a choice. Lift your finger to open it. You can use the same gesture on the mail folder button.
- **Grades and attendance** show individual entries, subject averages and attendance summaries. Swipe across the view switch to change tabs. You can also check tests, behaviour notes, school information and the lucky number when your school supplies them.
- **Today** shows the next school day’s dated timetable after class. If there are no later lessons on file, you can still review today’s finished lessons.
- **Mail** in More opens your inbox. The folder menu shows message counts. Swipe the list to move between all, unread and starred messages. Tap both filters to combine them. Pull down to refresh or search names, subjects, message text and attachment names. Tap a message to read, reply or forward. Hold a row or tap an avatar to select messages. Select all applies to the current results. Moving mail to Trash requires confirmation.
- **New message** lets you search for recipients or pick several people from Teachers. You can also start from the envelope beside a teacher. Select text to apply bold, italic or underline. Back saves a draft. Drafts, stars and manual unread reminders stay on this device.
- **Homework** in More lists assignments by due date. Tap a task for the instructions, dates and reply details supplied by your school. Search by subject or instructions and swipe to filter by completion. Checking a task off is private. Send any required answer separately.
- **School** in More groups meetings, announcements, additional and planned lessons, praise and the questionnaire link supplied by VULCAN. Praise uses the selected term in Grades.
- **Parents** can select the edit button beside an unexcused absence to submit a reason when the school supplies a lesson identifier. The school decides whether to excuse the absence.
- **Read indicators** clear on settled calendar days and visible grade previews. More → Mark all read clears register updates. Mail is read separately.
- **Notifications** let you choose which changes you hear about and set when quiet hours start and end.
- **Appearance** lets you adjust the transparency of floating controls on Android 12 and later. Turn glass off for solid backgrounds.
- **Accounts** keep separate local registers. Hold the avatar to switch between student and parent logins or open Settings. Generate a separate token for each new login.
- **Appearance** includes light and dark themes, wallpaper colours, optional frosted controls, and English, Polish and Ukrainian text.

## How Caldera works

Caldera pairs with VULCAN's mobile API and keeps Android KeyStore signing keys on the device. It saves each account's register in a separate Room database, so you can still check the last synced timetable, grades and attendance offline.

| Module | Responsibility |
| --- | --- |
| `app` | Compose screens, account switching, settings and notifications |
| `vulcan-data` | Per-account Room databases, sync and change detection |
| `vulcan-hebe` | Mobile API requests, pairing and request signing |
| `vulcan-keystore` | Device signing keys held in Android KeyStore |

- [Hebe protocol notes](docs/hebe-protocol.md) document pairing, signing and discoveries about the mobile API.
- [Data layer design](docs/superpowers/specs/2026-10-31-data-layer-expansion-design.md) covers the stored data, sync flow and migrations.
- [Material 3 Expressive design](docs/superpowers/specs/2026-10-30-expressive-redesign-design.md) records the app's visual and interaction design decisions.
- [Account and settings design](docs/superpowers/specs/2026-11-02-accounts-personalisation-design.md) covers account switching and personalisation.

## Build and test

Use JDK 21, Android SDK Platform 37 and the Gradle wrapper included in this repository. On Windows, use `.\gradlew.bat` in place of `./gradlew`.

```sh
./gradlew :app:assembleRelease
./gradlew :vulcan-hebe:test :vulcan-data:testDebugUnitTest :app:testQaUnitTest
```

Gradle writes the APK to `app/build/outputs/apk/release/app-release.apk`. Local release builds use the build machine's Android debug keystore. To test your own build alongside a downloaded release, run `./gradlew :app:installQa`. The QA app has its own package and data.

In-app updates need a publicly readable GitHub Releases repository. The default is `k25jura/Caldera`. Set `-PcalderaReleaseRepository=owner/public-repo` at build time to use a separate release repository. Publish stable, versioned tags with an APK such as `Caldera-1.1.1.apk`. Use the same package and signing certificate as the installed app and increase the APK's version code.

## Issues and maintenance

You can [report a bug or suggest an improvement](https://github.com/k25jura/Caldera/issues/new/choose). Code changes are handled by Yurii Krasivskyi and invited collaborators. See the [contribution policy](CONTRIBUTING.md) and [license](LICENSE).

Caldera is maintained independently of VULCAN. Third-party notices are available under **Settings → About** and [in the source tree](app/src/main/res/raw/font_license.txt).
