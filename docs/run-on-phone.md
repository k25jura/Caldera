# Run the app on your phone

The app currently has a plain preview UI. The Material 3 Expressive look arrives in Milestones 3 and 4.

## Before you start

- USB debugging is on and the phone is plugged in. Check with `adb devices`, which should list it as
  `device`. If it says `unauthorized`, accept the prompt on the phone.
- If `adb` isn't found, open a new terminal so it picks up the updated `PATH`.
- Run commands from the project folder.

## Build and install

From a terminal:

```bash
./gradlew :app:installDebug
```

```bash
adb shell am start -n io.github.expressivevulcan/.MainActivity
```

Or from Android Studio: open the project, wait for the sync, pick **app** and your Pixel in the
toolbar, then press **Run**.

The app also appears in your launcher as **ExpressiveVulcan**, with the placeholder icon.

## Preview without a token

1. Open the app.
2. Tap **Preview with sample data**.

This fills the database with a made-up pupil, so the three tabs show real screens with no VULCAN
account and no network. The timetable includes one changed and one cancelled lesson, and the banner
reads "Sample data, not a real pupil". To return to the first screen, tap the exit icon at the top right.

## Preview with your real account

1. In the web register, open **Uczeń**, then **Dostęp mobilny**, and generate a new token. Tokens are
   single-use, so the one in `live-test.properties` won't work.
2. In the app, enter the **Token**, **Symbol** and **PIN**, then tap **Connect**.
3. The app registers, opens your data, and syncs in the background. Your first sync can take a few
   seconds, and the banner shows when it last updated.

Pull down on any tab, or tap the refresh icon, to sync again. Everything stays readable offline.

The exit icon signs out. That deletes the cached data and this device's key, so reconnecting needs
another new token. It doesn't remove the entry under **Dostęp mobilny**, which you can delete in the
web register.

## If something goes wrong

| What you see | What it means |
|---|---|
| "Your school doesn't allow this app" | The tenant answered `AppUnsupported`. It shouldn't happen for your school. |
| "That token has already been used" | Generate a new token. |
| "VULCAN sent something unexpected: ..." | The real data doesn't match what the app expects. Send that text to Claude. It contains field names, not your grades. |
| "VULCAN is busy" or "Offline" | Saved data stays on screen. Try again later. |
| "This device is no longer connected" | The entry was removed in the web register. Sign out and connect again. |

Timetable and attendance parsing hasn't met real data yet, so the "something unexpected" message is
the likeliest thing to see on a first real sync. It affects only the tab involved: the others still update.

## Clean up the live test

`live-test.properties` still holds a spent token, so delete it or empty its values. Otherwise the
**Device tests** run configuration fails with `UsedToken`.
