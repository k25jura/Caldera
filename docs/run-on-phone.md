# Run the app on your phone

## Before you start

- USB debugging is on and the phone is plugged in. Check with `adb devices`, which should list it as
  `device`. If it says `unauthorized`, accept the prompt on the phone.
- If `adb` isn't found, open a new terminal so it picks up the updated `PATH`.
- Run commands from the project folder.

## Build and install

From a terminal:

```bash
./gradlew :app:installRelease
```

The release build is what to judge speed and animations on. It's shrunk by R8 and compiled ahead of
time from a startup profile, while a debug build runs Compose unoptimised and stutters, mostly in the
first seconds and in the open calendar. Both are signed with the same debug key, so either installs
over the other in place and keeps the pairing. Use `installDebug` only when you need a debugger.

```bash
adb shell am start -n io.github.expressivevulcan/.MainActivity
```

Or from Android Studio: open the project, wait for the sync, pick **app** and your Pixel in the
toolbar, then press **Run**.

The app also appears in your launcher as **Caldera**.

## Preview without a token

1. Open the app.
2. Tap **Preview with sample data**.

This fills the database with a made-up pupil, so Today, Grades, Timetable and Attendance show real
screens with no VULCAN account and no network. The timetable includes one changed and one cancelled
lesson, and a small pill reads "Sample data". To return to the first screen, tap the avatar at the top
left, then Leave sample data.

Theme, wallpaper colours, frosted glass and language are under avatar, then Settings.

## Preview with your real account

1. In the web register, open **Uczeń**, then **Dostęp mobilny**, and generate a new token. Tokens are
   single-use, so the one in `live-test.properties` won't work.
2. In the app, enter the **Token**, **Symbol** and **PIN**, then tap **Connect**.
3. The app registers, opens your data, and syncs in the background. Your first sync can take a few
   seconds. Avatar shows when it last updated.

Pull down on any tab, or tap the refresh icon, to sync again. Everything stays readable offline.

Signing out, from the avatar page, deletes the cached data and this device's key, so reconnecting needs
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

Timetable, attendance and behaviour have been checked against a real account, but a new kind of entry can still surprise the parser, so the "something unexpected" message is
the likeliest thing to see on a first real sync. It affects only the tab involved: the others still update.

## Clean up the live test

`live-test.properties` still holds a spent token, so delete it or empty its values. Otherwise the
**Device tests** run configuration fails with `UsedToken`.

Device tests need the phone unlocked, and they uninstall the app afterwards, which clears any pairing.

## Device tests

Run them with `./gradlew :app:connectedQaAndroidTest` and the phone unlocked. They use the `qa` build,
which installs beside the real app as `io.github.expressivevulcan.qa` with its own data, so they
cannot touch a pairing.
