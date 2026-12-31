# Run Caldera on your phone

## Try it with sample data

Open Caldera and tap **Preview with sample data**. The timetable includes a moved lesson and a cancellation so you can see how changes appear. To leave the preview, open the avatar menu, go to the account page and choose **Leave sample data**.

## Connect a register

1. Sign in to the VULCAN web register with the login you want to add. Open **Dostęp mobilny** and generate a fresh device token.
2. In Caldera, enter the token, school symbol and PIN. You can also scan the QR code and enter the PIN.
3. Tap **Connect**. If the login has several pupils, choose one. After the first sync, you can read the cached register offline.

To add a second login, hold the avatar and choose **Add account**. Each new registration consumes one token. To refresh later, pull down on a tab or tap the refresh button. Signing out removes that account's local cache. You can remove an old device registration separately on the VULCAN website.

| Message | What to do |
| --- | --- |
| Token already used | Generate a fresh token from the login you want to pair. |
| School does not allow this app | The school's server declined this client. Use your school's supported access method. |
| Offline or VULCAN is busy | Read the cached data and refresh later. |
| Device is no longer connected | Check the web register's device list and pair again with a fresh token. |

## Run a local build

Enable USB debugging and check that `adb devices` lists the phone as `device`. Accept the debugging prompt on the phone if it says `unauthorized`. From the project root, install the isolated QA build or run its device tests with the phone unlocked.

```sh
./gradlew :app:installQa
./gradlew :vulcan-data:connectedDebugAndroidTest :app:connectedQaAndroidTest
```

On Windows use `.\gradlew.bat`. The QA package is `io.github.expressivevulcan.qa` and keeps its own accounts and settings. For the optional real-server test, see the [live test instructions](hebe-protocol.md#live-test).

If you already use QA, run device tests in a separate package so they cannot reset your QA accounts, drafts or preferences. The following commands build and run `io.github.expressivevulcan.device.qa`. Keep the test device unlocked for the UI tests.

```sh
./gradlew -PcalderaIsolatedQa=true :app:assembleQa :app:assembleQaAndroidTest
./gradlew -PcalderaIsolatedQa=true :app:connectedQaAndroidTest
```
