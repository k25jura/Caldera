# Accounts and Personalisation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let one phone hold several VULCAN accounts, add QR login and personalisation, and notify from background checks, without risking the real pairing.

**Architecture:** Each account has its own Room database and its own KeyStore alias per login, listed in a small `accounts.db`. `AccountManager` owns the open repositories and the active one. `vulcan.db` and `vulcan-device-key` remain the real account's, untouched except for an additive migration.

**Tech Stack:** Kotlin, Compose Material 3 Expressive, Room, WorkManager, CameraX, ML Kit barcode scanning (bundled), material-kolor, OkHttp.

**Spec:** `docs/superpowers/specs/2026-11-02-accounts-personalisation-design.md`

## Global Constraints

- Real accounts never get invented values. Unknown stays null.
- The Pixel's pairing can't be recovered. Never sign out, clear app data or uninstall `io.github.expressivevulcan`, and never run bare `:app:connectedDebugAndroidTest`.
- Device tests: `:app:connectedQaAndroidTest` and `:vulcan-data:connectedDebugAndroidTest`. Install on the phone only with `:app:installDebug`.
- Never read `live-test.properties`. Never log real grades or names. Never change the phone's system settings.
- Every string in `values`, `values-pl` and `values-uk`. No `tween()` in app code. No hex colours outside `ui/theme`.
- Source files use CRLF. Match the surrounding comment density and naming.
- Pushing or merging needs the user's approval.
- Each stage ends with the app working.

## Review Focus

1. A process killed between adding a registry row and creating the database, or mid sign-out: the next launch must open a working account, not crash on a missing file. Tests in Tasks 4 and 6.
2. Signing out of an account while a background check or VULCAN-triggered sync is running on it: nothing writes to a closed database or recreates a deleted one. Test in Task 6.
3. A switch while the current account's sync is running: rows must land in the account that started the sync, and the UI must not show another pupil's data. Test in Task 4.
4. An account the server reports as unpaired (key removed in the web register): other accounts keep working, and notifications stay quiet for it. Test in Task 18.
5. A Room flow collected across a switch: no `IllegalStateException` from a closed database, and no blank page beyond the first frame. Test in Task 8.

---

## Stage 1: Accounts and switching

### Task 1: Schema 4 and the fuller account model

**Files:**
- Modify: `vulcan-hebe/.../HebeModels.kt`, `vulcan-data/.../RemoteMappers.kt`, `.../db/Entities.kt`, `.../db/Migrations.kt`, `.../db/VulcanDatabase.kt`, `.../db/Daos.kt`
- Generate: `vulcan-data/schemas/.../4.json`
- Test: `vulcan-data/src/test/.../RemoteMappersTest.kt`, `vulcan-data/src/androidTest/.../db/MigrationTest.kt`, `vulcan-hebe/src/test/.../HebeDataEndpointsTest.kt`

**Interfaces:**
- Produces: `Account.login: Login?` with `Login(id: Int?, loginRole: String?)`; `ConstituentUnit(id, name?, address?, patron?, schoolTopic?)`; `SchoolUnit.schoolTopic`.
- Produces: `AccountEntity` columns `loginId: Int?`, `loginRole: String?`, `schoolTopic: String?`, `constituentName: String?`, `constituentAddress: String?`, `constituentPatron: String?`, all default null.
- Produces: `SchoolInfoEntity(id: Int PK, topic: String, content: String, date: LocalDate?, modifiedAt: Instant?)` with `SchoolInfoDao.observeAll()` (newest first) and `replaceAll(rows)`.
- Produces: `NotifiedEntity(domain: String, key: String)` composite PK, with `NotifiedDao.keys(domain): List<String>` and `insert(rows)`.
- Produces: `internal val MIGRATION_3_4`, registered in `VulcanDatabase.create`. `create(context, name = "vulcan.db")`.

- [ ] **Step 1: Write failing tests**

  `RemoteMappersTest`: `toEntity` copies `login.id`, `login.loginRole`, and the three constituent fields, and leaves them null when the response has none. `HebeDataEndpointsTest`: an account JSON with `"Login":null` still parses. `MigrationTest.upgradesFrom3To4`: insert a schema 3 `account` row with `pupilId = 7`, run `MIGRATION_3_4`, and assert every old column is unchanged, every new one null, and `school_info` and `notified` exist and are empty.

- [ ] **Step 2: Run them to verify they fail**

  Run: `./gradlew :vulcan-data:testDebugUnitTest :vulcan-hebe:test`. Expected: compile failures on the new fields.

- [ ] **Step 3: Add the fields, entities, DAOs and `MIGRATION_3_4`**

  Six `ALTER TABLE account ADD COLUMN` statements plus two `CREATE TABLE`s matching Room's generated SQL in `4.json`. Bump `version = 4`.

- [ ] **Step 4: Run all tests**

  Run: `./gradlew :vulcan-data:testDebugUnitTest :vulcan-hebe:test :vulcan-data:connectedDebugAndroidTest`. Expected: PASS. The device run is safe for the pairing.

- [ ] **Step 5: Commit** with `4.json` included.

### Task 2: The account registry

**Files:**
- Create: `vulcan-data/.../registry/AccountsDatabase.kt`, `.../registry/StoredAccount.kt`
- Test: `vulcan-data/src/androidTest/.../registry/AccountsDatabaseTest.kt`

**Interfaces:**
- Produces: `StoredAccount(id: String PK, pupilId: Int, unitId: Int, tenantUrl: String, loginId: Int?, pupilName: String, classDisplay: String?, databaseName: String, keyAlias: String, isParent: Boolean?, picturePath: String?, position: Int)`.
- Produces: `ActiveAccountRow(slot: Int = 0 PK, accountId: String)`.
- Produces: `RegistryDao`: `observeAll(): Flow<List<StoredAccount>>` by `position`, `all()`, `byId(id)`, `upsert(account)`, `delete(id)`, `observeActiveId(): Flow<String?>`, `activeId()`, `setActive(id)`, `updateDetails(id, loginId, pupilName, classDisplay, isParent)`, `updatePicture(id, path)`, `countUsingAlias(alias): Int`.
- Produces: `AccountsDatabase.create(context)` on `accounts.db`.

- [ ] **Step 1: Write failing tests:** `listsByPosition`, `activeSurvivesReopen`, `countsAliasUse`, `updateDetailsLeavesPicture`.
- [ ] **Step 2: Run to verify failure:** `./gradlew :vulcan-data:connectedDebugAndroidTest --tests "*AccountsDatabaseTest"`. Expected: compile failure.
- [ ] **Step 3: Implement** with `exportSchema` to `vulcan-data/schemas` and version 1.
- [ ] **Step 4: Run to verify they pass.**
- [ ] **Step 5: Commit.**

### Task 3: A remote per key alias

**Files:**
- Modify: `vulcan-data/.../VulcanRemote.kt`, `vulcan-data/.../VulcanRepository.kt`
- Test: `vulcan-data/src/androidTest/.../VulcanRepositoryTest.kt`, `.../FakeRemote.kt`

**Interfaces:**
- Produces: `HebeRemote(deviceModel, keyAlias: String = AndroidKeyStoreDeviceKey.DEFAULT_ALIAS, httpClient)`. It passes `keyAlias` to `getOrCreate`. `forgetDevice()` deletes that alias.
- Produces: `VulcanRepository.signOut(forgetKey: Boolean = true)`, skipping `remote.forgetDevice()` when false.
- Produces: `VulcanRepository.close()`, which takes `syncLock` so it waits for a running sync, then sets `closed = true`. `sync()` and `ensureMonth()` return at once when closed.
- Produces: `VulcanRepository.pairedWith(account: Account, tenantUrl: String)`, the write half of `pair()`.

- [ ] **Step 1: Write failing tests:** `signOutCanKeepTheKey`, `closedRepositoryIgnoresSync` (no remote calls after `close()`), `pairedWithWritesAccountAndPeriods`.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.** `pair()` stays for sample replacement by calling `pairedWith`.
- [ ] **Step 4: Run** `./gradlew :vulcan-data:connectedDebugAndroidTest`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 4: AccountManager: seeding, opening, switching

**Files:**
- Create: `vulcan-data/.../AccountManager.kt`
- Test: `vulcan-data/src/androidTest/.../AccountManagerTest.kt`

**Interfaces:**
- Consumes: Tasks 1 to 3.
- Produces:

```kotlin
class AccountManager(
    private val context: Context,
    private val registry: AccountsDatabase,
    private val remoteFor: (keyAlias: String) -> VulcanRemote,
    private val clock: Clock,
) {
    val accounts: Flow<List<StoredAccount>>
    val activeAccountId: StateFlow<String?>
    val activeRepository: StateFlow<VulcanRepository>
    suspend fun start()
    suspend fun switchTo(id: String)
    fun repository(id: String): VulcanRepository
}
```

`start()` must complete before any read of `activeRepository`. It seeds and opens. With no rows, `activeRepository` is the repository over `vulcan.db` using `DEFAULT_ALIAS`, which is what sample data and the first pairing use. Keep each opened `VulcanRepository` in a map keyed by account id.

- [ ] **Step 1: Write failing tests**

  - `seedsOnceFromVulcanDb`: a real row in `vulcan.db` gives one row with `databaseName == "vulcan.db"`, `keyAlias == DEFAULT_ALIAS`, `isParent == null`, and active. A second `start()` adds nothing.
  - `sampleAccountIsNotSeeded`.
  - `seedingLeavesVulcanDbRowsUnchanged`: account and grade rows compare equal before and after.
  - `switchChangesActiveRepository`: two databases with different pupils. `activeRepository.value.account.first()` follows `switchTo`.
  - `aSyncKeepsToItsOwnAccount` (Review Focus 3): start a sync on A with a `FakeRemote` gate, switch to B, release, and assert the grades are in A's database and not B's.
  - `missingDatabaseFileIsDropped` (Review Focus 1): a row whose file doesn't exist, on a non-`vulcan.db` name, is removed on `start()`, and the next account becomes active.

- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.** Create new database files only inside the pairing transaction of Task 5, so a row without a file is always an interrupted add.
- [ ] **Step 4: Run** `./gradlew :vulcan-data:connectedDebugAndroidTest --tests "*AccountManagerTest"`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 5: Adding an account

**Files:**
- Modify: `vulcan-data/.../AccountManager.kt`
- Create: `vulcan-data/.../PairingResult.kt`
- Test: `vulcan-data/src/androidTest/.../AccountManagerAddTest.kt`

**Interfaces:**
- Produces:

```kotlin
sealed interface PairingResult {
    data class Added(val accountId: String) : PairingResult
    data class ChoosePupil(val choices: List<PupilChoice>, val session: PairingSession) : PairingResult
    data object AlreadyAdded : PairingResult
}
data class PupilChoice(val pupilId: Int, val name: String, val classDisplay: String?)

suspend fun AccountManager.pair(token: String, pin: String, symbol: String): PairingResult
suspend fun AccountManager.addPupil(session: PairingSession, pupilId: Int): String
suspend fun AccountManager.cancelPairing(session: PairingSession)
suspend fun AccountManager.otherPupils(): List<PupilChoice>
suspend fun AccountManager.addFromExistingLogin(pupilId: Int): String
```

`PairingSession` holds the alias, `tenantUrl`, the fetched `List<Account>`, and the remote. With an empty registry the first account goes into `vulcan.db` with `DEFAULT_ALIAS`, replacing any sample rows. Otherwise it gets `vulcan-<uuid>.db` and `vulcan-device-key-<uuid>`. `otherPupils` calls `accounts()` for the active login and lists those not on the phone, and returns an empty list on a network failure, so "Add account" falls through to the form.

- [ ] **Step 1: Write failing tests:** `firstAccountUsesVulcanDb`, `secondAccountKeepsTheFirst`, `severalPupilsAskFirst`, `alreadyOnPhoneListsOnlyOthers`, `onlyDuplicatePupilsGivesAlreadyAdded` (key deleted), `failedRegisterLeavesNothing` (no file, no row, no alias, active unchanged), `noAccountsLeavesNothing`, `addFromExistingLoginSharesAlias`, `pairingFromSampleReplacesIt`.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.** Register and fetch before anything is written. Then create the database and write it, then the row, then `setActive`.
- [ ] **Step 4: Run to verify they pass.**
- [ ] **Step 5: Commit.**

### Task 6: Signing out of one account

**Files:**
- Modify: `vulcan-data/.../AccountManager.kt`
- Test: `vulcan-data/src/androidTest/.../AccountManagerSignOutTest.kt`

**Interfaces:**
- Produces: `suspend fun AccountManager.signOut(id: String)`, and `suspend fun AccountManager.leaveSample()`.

Order: if `id` is active, `switchTo` the next by `position`, or to the fallback `vulcan.db` repository. Then `repository.close()`, close its database, `context.deleteDatabase(name)`, delete the picture file, delete the row, and delete the key when `countUsingAlias` is 0. If the deleted name was `vulcan.db`, drop the cached fallback and reopen it only when the registry is empty.

- [ ] **Step 1: Write failing tests:** `signOutLeavesOthers`, `activeMovesToNext`, `lastAccountLeavesPairingState` (`account` is null), `sharedKeyStaysWhileUsed`, `keyGoesWithLastUser`, `interruptedSignOutRecovers` (row present, file gone, handled by Task 4), `signOutWaitsForRunningSync` (Review Focus 2: gate a sync, sign out, release; no file reappears).
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run to verify they pass.**
- [ ] **Step 5: Commit.**

### Task 7: Role reading and keeping the registry current

**Files:**
- Create: `vulcan-data/.../AccountRole.kt`
- Modify: `vulcan-data/.../AccountSync.kt`, `.../VulcanRepository.kt`, `.../AccountManager.kt`
- Test: `vulcan-data/src/test/.../AccountRoleTest.kt`, `vulcan-data/src/androidTest/.../AccountManagerTest.kt`

**Interfaces:**
- Produces: `fun isParent(loginRole: String?): Boolean?`.
- Produces: `VulcanRepository(onAccountRefreshed: suspend (AccountEntity) -> Unit = {})`, called after `accountDao.update` in `refreshedAccount`.

- [ ] **Step 1: Write failing tests:** `isParent("Uczen") == false`, `isParent("uczen") == false`, `isParent("Opiekun") == true`, `isParent(null) == null`. `syncFillsRegistryDetails`: a seeded row with `isParent == null` is `false` after a sync, and `picturePath` is unchanged.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run to verify they pass.**
- [ ] **Step 5: Commit.**

### Task 8: Wiring the app to AccountManager

**Files:**
- Modify: `app/.../ExpressiveVulcanApp.kt`, `MainActivity.kt`, `data/SyncCoordinator.kt`, `ui/AppViewModel.kt`, `ui/home/HomeViewModel.kt`, `ui/navigation/AppNavigation.kt`, `ui/pairing/PairingViewModel.kt`, `ui/pairing/PairingScreen.kt`, `app/build.gradle.kts`
- Test: `app/src/test/.../data/SyncCoordinatorTest.kt`, `app/src/androidTest/.../ui/navigation/AppNavigationTest.kt`

**Interfaces:**
- Consumes: `AccountManager`.
- Produces: `AppContainer.accounts: AccountManager`. `container.repository` is removed.
- Produces: `SyncCoordinator` with `requestSync()` and `requestSyncIfDue()` keeping last request and running job per account id, plus `signOut(id)`.
- Produces: `AppViewModel` destination from `accounts.activeRepository.flatMapLatest { it.account }`, `activeAccountId` exposed.
- Produces: `Route.AddAccount`. `PairingViewModel(accounts, adding: Boolean)`; `PairingUiState` gains `choices: List<PupilChoice>`; events `PickPupil(id)`, and `Cancel`. `PairingError.AlreadyAdded`.
- `HomeViewModel(container, repository)`, created with `key = "home-$visit-$activeId"`.
- `AccountManager.start()` runs in `Application.onCreate` on a background scope. The splash waits for it by way of `Loading`.

- [ ] **Step 1: Write failing tests:** `SyncCoordinatorTest.gapIsPerAccount`, `signOutStopsOnlyThatAccount`. In `AppNavigationTest`: `switchKeepsTheAccountPage`, and `switchNeverCrashesOnAClosedDatabase` (Review Focus 5: switch, sign out the previous account, and assert the new account's name shows).
- [ ] **Step 2: Run to verify failure.** `./gradlew :app:testDebugUnitTest`.
- [ ] **Step 3: Implement.** Strings: `pairing_error_already_added` says the pupil is already on this phone and the token has been used. `pairing_choose_pupil`, `add_account_title`. All three languages.
- [ ] **Step 4: Run** `./gradlew :app:testDebugUnitTest :app:connectedQaAndroidTest`. Unlock the phone first (see memory: "No compose hierarchies" means locked). Expected: PASS.
- [ ] **Step 5: Upgrade check on the Pixel.** `./gradlew :app:installDebug`, open the app, and confirm that the real account shows, sync succeeds, and no new pairing was needed. Stop and report if not.
- [ ] **Step 6: Commit.**

### Task 9: The switcher

**Files:**
- Create: `app/.../ui/account/AccountAvatar.kt`, `app/.../ui/account/AccountRow.kt`
- Modify: `ui/components/FloatingControls.kt`, `ui/home/HomeShell.kt`, `ui/account/AccountScreen.kt`, `ui/shell/ShellUiState.kt`, `ui/home/HomeViewModel.kt`, strings
- Test: `app/src/test/.../ui/shell/ShellUiStateTest.kt`, `app/src/androidTest/.../ui/account/AccountSwitcherTest.kt`

**Interfaces:**
- Produces: `AccountChip(id, initials, picturePath, label)` and `ShellUiState.accounts: List<AccountChip>`, `activeAccountId`, `roleLine: String?` inputs (`isParent: Boolean?`, `classDisplay`).
- Produces: `AccountAvatar(initials, picturePath, size, modifier)`, used by every avatar. `picturePath` is ignored until Task 12.
- `AvatarButton` gains `onLongClick`. Long-press opens `GlassMenu` with accounts, a tick on the active one, then "Account page" and "Add account". "Add account" is left out on sample data, and the row's plus is hidden there too.
- `HomeEvent.SwitchAccount(id)`, `HomeEvent.AddAccount`.

- [ ] **Step 1: Write failing tests:** `ShellUiStateTest`: pupil role line, parent role line ("Parent of Jan, 3A"), and null role omitting the role word. `AccountSwitcherTest`: `longPressListsAccounts`, `tapStillOpensAccount`, `rowSwitchesAccount`, `oneAccountShowsOnlyAvatarAndPlus`, `sampleHidesAdd`.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.** Use `combinedClickable`, keep `pressScale`, and animate the row with `motionScheme`. Strings in all three languages.
- [ ] **Step 4: Run** `./gradlew :app:testDebugUnitTest :app:connectedQaAndroidTest`. Expected: PASS.
- [ ] **Step 5: Commit.** Stage 1 ends here. Report to the user for a feel check.

## Stage 2: QR login

### Task 10: QR decoding

**Files:**
- Create: `vulcan-hebe/.../HebeQrCode.kt`
- Modify: `vulcan-hebe/.../HebeProtocol.kt`, `docs/hebe-protocol.md`
- Test: `vulcan-hebe/src/test/.../HebeQrCodeTest.kt`

**Interfaces:**
- Produces: `object HebeQrCode { fun decode(value: String): QrPairing? }`, `data class QrPairing(val token: String, val symbol: String)`. `QR_KEY = "tDVS4ykCBBAeN33h"` in `HebeProtocol`, cited to szkolny-android `Utils.VulcanQrEncryptionUtils`.

- [ ] **Step 1: Write failing tests.** Encrypt in the test with AES/ECB/PKCS5Padding:

```kotlin
assertEquals(QrPairing("3S1ABCDEF", "powiat_1"), HebeQrCode.decode(encrypt("CERT#https://h.example/powiat_1/mobile-api#3S1ABCDEF#ENDCERT")))
assertNull(HebeQrCode.decode("https://example.com"))
assertNull(HebeQrCode.decode(encrypt("CERT#nonsense")))
assertNull(HebeQrCode.decode(""))
```

- [ ] **Step 2: Run to verify failure:** `./gradlew :vulcan-hebe:test --tests "*HebeQrCodeTest"`.
- [ ] **Step 3: Implement** with `java.util.Base64` MIME decoding and pattern `CERT#https?://[^/]+/([A-Za-z0-9_-]+)/[^#]+#([A-Za-z0-9]+)#ENDCERT`. Every failure returns null.
- [ ] **Step 4: Run to verify they pass.**
- [ ] **Step 5: Add the format to `docs/hebe-protocol.md`, and commit.**

### Task 11: The switch and camera view

**Files:**
- Create: `app/.../ui/pairing/QrScanner.kt`
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml`, `ui/pairing/PairingScreen.kt`, `ui/pairing/PairingViewModel.kt`, strings
- Test: `app/src/test/.../ui/pairing/PairingViewModelTest.kt`, `app/src/androidTest/.../ui/pairing/PairingScreenTest.kt`

**Interfaces:**
- Consumes: `HebeQrCode.decode`.
- Produces: `PairingEvent.SelectMode(mode)`, `QrRead(raw: String)`; `PairingUiState.mode: PairingMode` (Text default), `qrFilled: Boolean`, `qrError: Boolean`.
- Produces: `QrScanner(onCode: (String) -> Unit, modifier)`, which is CameraX preview plus ML Kit `BarcodeScanning` limited to `FORMAT_QR_CODE`. Add `androidx.camera:camera-camera2`, `camera-lifecycle`, `camera-view` (`PreviewView` in an `AndroidView`), and `com.google.mlkit:barcode-scanning` (the bundled artifact).

- [ ] **Step 1: Write failing tests:** `PairingViewModelTest`: `startsOnText`, `goodCodeFillsTokenAndSymbol`, `badCodeSetsErrorAndKeepsScanning`, `typingClearsError`. `PairingScreenTest`: `textIsFirst`, `tokenIsNotShownAfterScan`, `refusedCameraOffersText`.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.** Use `ViewSwitch`. Ask for `CAMERA` with `rememberLauncherForActivityResult` only when QR is selected. A successful read stops analysis, then a `FocusRequester` moves to PIN.
- [ ] **Step 4: Run** `./gradlew :app:testDebugUnitTest :app:connectedQaAndroidTest`. Expected: PASS.
- [ ] **Step 5: Ask the user to show a real code.** Add nothing to the codebase for this. Check with the `.qa` build's Add account screen that the fields fill, and do not press Connect. Log nothing from the code. Report if the format differs.
- [ ] **Step 6: Commit.**

## Stage 3: Personalisation and school details

### Task 12: Pictures

**Files:**
- Create: `app/.../data/AvatarStore.kt`
- Modify: `ui/account/AccountAvatar.kt`, `ui/account/AccountScreen.kt`, `ui/home/HomeViewModel.kt`, strings
- Test: `app/src/androidTest/.../data/AvatarStoreTest.kt`

**Interfaces:**
- Produces: `class AvatarStore(context, ioDispatcher) { suspend fun save(accountId: String, source: Uri): String?; fun delete(path: String) }`. `save` returns null when unreadable.
- Produces: `AccountManager.setPicture(id, path)`, `HomeEvent.ChoosePicture(uri)`, `HomeEvent.RemovePicture`.

- [ ] **Step 1: Write failing tests:** `savesA512Square` (a 1000×600 PNG gives 512×512), `appliesExifRotation`, `unreadableReturnsNull`, `replacingKeepsOneFile`.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement** with `BitmapFactory` plus `androidx.exifinterface`, because `minSdk` is 26 and `ImageDecoder` starts at 28. Sample down during decoding, and write JPEG to `filesDir/avatars/<id>.jpg`. `AccountAvatar` decodes off the main thread with `produceState`.
- [ ] **Step 4: Run to verify they pass.**
- [ ] **Step 5: Add the pencil and menu.** `ActivityResultContracts.PickVisualMedia(ImageOnly)`.
- [ ] **Step 6: Commit.**

### Task 13: Accent colour

**Files:**
- Create: `app/.../ui/theme/AccentColors.kt`
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `data/SettingsRepository.kt`, `ui/theme/Theme.kt`, `MainActivity.kt`, `ui/settings/SettingsScreen.kt`, `ui/settings/SettingsViewModel.kt`, strings
- Test: `app/src/test/.../ui/theme/AccentColorsTest.kt`, `app/src/test/.../data/SettingsRepositoryTest.kt` if present, else in a new file

**Interfaces:**
- Produces: `enum class AccentColor { VulcanBlue, Violet, Red, Orange, Gold, Green, Teal, Pink }`, in `data/SettingsRepository.kt`, and `AppSettings.accentColor = VulcanBlue`.
- Produces: `fun accentScheme(accent: AccentColor, dark: Boolean): ColorScheme`, returning the fallbacks for `VulcanBlue`. Tertiary roles copied from the fallback for all others.
- `ExpressiveVulcanTheme` gains `accent: AccentColor`.
- `SettingsEvent.SetAccent(accent)`.

- [ ] **Step 1: Write failing tests:** `everyAccentKeepsAmberTertiary`, `primaryDiffersPerAccent`, `onPrimaryIsReadable` (contrast at least 4.5:1 for every accent and mode, using the existing `ReadableColor` helper or a local luminance formula), and `unknownStoredValueFallsBackToBlue`.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.** Seeds only in `ui/theme`. Swatches use `AccentColor`'s seed through a theme function, so no hex reaches the settings screen.
- [ ] **Step 4: Run** `./gradlew :app:testDebugUnitTest`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 14: School information sync and the class teacher check

**Files:**
- Modify: `vulcan-hebe/.../HebeClient.kt`, `HebeDataModels.kt`, `HebeProtocol.kt`, `vulcan-data/.../VulcanRemote.kt`, `RemoteMappers.kt`, `AccountSync.kt`, `VulcanRepository.kt`, `db/Entities.kt`, `app/.../ui/shell/ShellUiState.kt`, `docs/hebe-protocol.md`
- Test: `vulcan-hebe/src/test/.../HebeDataEndpointsTest.kt`, `vulcan-data/src/test/.../RemoteMappersTest.kt`, `vulcan-data/src/androidTest/.../VulcanRepositoryTest.kt`, `FakeRemote.kt`

**Interfaces:**
- Produces: `HebeClient.schoolInfo(account): List<RemoteSchoolInfo>` on `mobile/school/info`, `pupilId` only, with `Id`, `Topic`, `Content`, `DateAt`, `ModifiedAt`.
- Produces: `SyncDomain.SchoolInfo`. It is left out of the list in `ShellUiState.kt:33`, so a failure there doesn't raise the page's sync warning.
- Produces: `VulcanRepository.schoolInfo: Flow<List<SchoolInfoEntity>>`, and `classTeacher: Flow<String?>`, only if Step 1 finds a marker.

- [ ] **Step 1: Check the teacher list, with a throwaway probe.** Follow the method of the part 4 probe: a test package only, in a worktree under `D:/docs`, `adb install -r -t` of the androidTest APK, `am instrument`, `adb uninstall io.github.expressivevulcan.test`. Log only two things: how many `mobile/teacher/byPeriod` rows have a lowercased `Description` containing `wychowawca`, and how many `EducatorsList` names do. Log no values. Record the answer in `docs/hebe-protocol.md`.
- [ ] **Step 2: Write failing tests:** the endpoint URL; the mapper; `failedSchoolInfoKeepsRows`; `schoolInfoFailureRaisesNoWarning`. If a marker exists, `classTeacherComesFromMarker` and `noMarkerMeansNull`.
- [ ] **Step 3: Run to verify failure.**
- [ ] **Step 4: Implement.**
- [ ] **Step 5: Run** `./gradlew :vulcan-hebe:test :vulcan-data:testDebugUnitTest :vulcan-data:connectedDebugAndroidTest`. Expected: PASS.
- [ ] **Step 6: Commit.**

### Task 15: Account page sections and School information page

**Files:**
- Create: `app/.../ui/account/SchoolInfoScreen.kt`
- Modify: `ui/account/AccountScreen.kt`, `ui/navigation/AppNavigation.kt`, `ui/shell/ShellUiState.kt`, strings
- Test: `app/src/androidTest/.../ui/account/AccountScreenTest.kt`

**Interfaces:**
- Consumes: Task 14's flows; `SectionLabel`.
- Produces: `Route.SchoolInfo`; `SchoolDetails(name, address, patron, classTeacher, educators, hasInfo)` in `ShellUiState`.

- [ ] **Step 1: Write failing tests:** `sectionsAppearInOrder` (School, This device, App), `sampleHidesDevice`, `constituentNameIsPreferred`, `fallsBackToSchoolName`, `educatorsShowWithoutClassTeacher`, `infoRowHiddenWhenEmpty`, `signOutNamesThePupil`.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.** Change `spacedBy(12.dp)` to `spacedBy(8.dp)` to match Settings.
- [ ] **Step 4: Run** `./gradlew :app:connectedQaAndroidTest`. Expected: PASS.
- [ ] **Step 5: Check "im.im" on the phone** after `:app:installDebug`, and fix `DOUBLED_PATRON_PREFIX` with a test only if it still shows.
- [ ] **Step 6: Commit.** Stage 3 ends here. Report to the user for a feel check.

## Stage 4: Notifications

### Task 16: Notification settings

**Files:**
- Create: `app/.../ui/settings/NotificationSection.kt`
- Modify: `data/SettingsRepository.kt`, `ui/settings/SettingsScreen.kt`, `ui/settings/SettingsViewModel.kt`, `AndroidManifest.xml`, strings
- Test: `app/src/androidTest/.../ui/settings/NotificationSectionTest.kt`

**Interfaces:**
- Produces: `NotificationSettings(enabled = false, intervalMinutes = 60, grades = true, tests = true, absences = true, timetable = true, watchVulcan = false, dismissVulcan = false)` as `AppSettings.notifications`.
- Produces: `SettingsEvent.SetNotifications(transform)`.

- [ ] **Step 1: Write failing tests:** `offByDefault`, `refusedPermissionStaysOff`, `dismissNeedsWatch`, `intervalsOffered` (exactly 15, 30, 60).
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.** The access row opens `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` and shows the grant state from `NotificationManagerCompat.getEnabledListenerPackages`. Only the user grants it.
- [ ] **Step 4: Run to verify they pass.**
- [ ] **Step 5: Commit.**

### Task 17: ChangeDetector

**Files:**
- Create: `vulcan-data/.../ChangeDetector.kt`
- Test: `vulcan-data/src/androidTest/.../ChangeDetectorTest.kt`

**Interfaces:**
- Produces: `enum class ChangeKind { Grades, Tests, Absences, Timetable }`, `data class Changes(val kind: ChangeKind, val titles: List<String>)`.
- Produces: `VulcanRepository.collectChanges(enabled: Set<ChangeKind>): List<Changes>`, run after a sync. Keys are stored in `notified`.

Each kind's rule is in the spec's "Finding what is new". A domain with no `notified` rows for that kind is a first run: it stores all keys and reports nothing. A kind not in `enabled` stores nothing, so turning it on later counts as a first run.

- [ ] **Step 1: Write failing tests:** `firstRunReportsNothing`, `newGradeIsReported`, `gradeAlreadyReadIsQuiet`, `sameRowTwiceReportsOnce`, `onlyAbsencesCount` (present rows ignored), `pastTimetableChangesIgnored`, `categoryTurnedOnLaterIsQuiet`, `titlesHoldSubjectNames`.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.** Reuse the app's own absence rule. If it lives in `app`, move the predicate to `:vulcan-data` and leave a call in its place.
- [ ] **Step 4: Run to verify they pass.**
- [ ] **Step 5: Commit.**

### Task 18: CheckWorker and sending

**Files:**
- Create: `app/.../notifications/CheckWorker.kt`, `QuietHours.kt`, `Notifier.kt`, `CheckScheduler.kt`
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `ExpressiveVulcanApp.kt`, `MainActivity.kt`, strings
- Test: `app/src/test/.../notifications/QuietHoursTest.kt`, `app/src/androidTest/.../notifications/CheckWorkerTest.kt`

**Interfaces:**
- Produces: `fun isQuiet(time: LocalTime): Boolean`, covering 22:00 inclusive to 06:00 exclusive.
- Produces: `CheckScheduler.apply(settings: NotificationSettings, hasAccounts: Boolean)`: unique periodic work `"checks"`, `UPDATE` policy, `NetworkType.CONNECTED`, cancelled when off. Called from `AppContainer` whenever settings or accounts change.
- Produces: `CheckScheduler.runNow()`: unique one-time work `"check-now"` with `KEEP`.
- Produces: `Notifier.post(account: StoredAccount, changes: Changes, showPupil: Boolean)`, one channel per `ChangeKind`, `VISIBILITY_PRIVATE`, with a public version naming only the category. `PendingIntent` to `MainActivity` with extras `accountId` and `tab`.
- `MainActivity` reads the extras, calls `switchTo`, and opens the tab.

- [ ] **Step 1: Write failing tests:** `QuietHoursTest`: 21:59 false, 22:00 true, 05:59 true, 06:00 false. `CheckWorkerTest` using `TestListenableWorkerBuilder`: `oneFailureDoesNotStopTheNext`, `failedSyncSendsNothing`, `allFailedRetries`, `unpairedAccountStaysQuiet` (Review Focus 4), `quietHoursSkipSync`, `sampleIsSkipped`, `oneTimeRunAlsoHonoursQuietHours`.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement.** A one-time run from the listener also honours quiet hours. Never log titles.
- [ ] **Step 4: Run** `./gradlew :app:testDebugUnitTest :app:connectedQaAndroidTest`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 19: Watching VULCAN's notification

**Files:**
- Create: `app/.../notifications/VulcanNotificationService.kt`
- Modify: `AndroidManifest.xml`
- Test: `app/src/test/.../notifications/VulcanWatchTest.kt`

**Interfaces:**
- Consumes: `CheckScheduler.runNow()`, `NotificationSettings`.
- Produces: `fun watchAction(packageName: String, settings: NotificationSettings): WatchAction`, `data class WatchAction(val sync: Boolean, val dismiss: Boolean)`. The package constant is `pl.edu.vulcan.hebe`.

- [ ] **Step 1: Write failing tests:** `ignoresOtherApps`, `offDoesNothing`, `watchSyncs`, `dismissNeedsWatch`, `notificationsMasterOffStillObeysWatch`.
- [ ] **Step 2: Run to verify failure.**
- [ ] **Step 3: Implement** the pure function, then the service, which reads only `packageName` and `key`. Settings are read with `first()` in a service-owned scope, cancelled in `onDestroy`. `android:exported="true"` with `BIND_NOTIFICATION_LISTENER_SERVICE`.
- [ ] **Step 4: Run to verify they pass.**
- [ ] **Step 5: Commit.**

### Task 20: Whole-branch check

- [ ] **Step 1: Run everything.** `./gradlew :vulcan-hebe:test :vulcan-data:testDebugUnitTest :app:testDebugUnitTest :vulcan-data:connectedDebugAndroidTest :app:connectedQaAndroidTest`. Expected: PASS.
- [ ] **Step 2: Scan.** No `tween(`, no hex outside `ui/theme`, and every new string in all three languages: `git diff origin/main --stat`, then grep the changed files.
- [ ] **Step 3: On the Pixel.** `./gradlew :app:installDebug`. Confirm the real account, all sync domains, the switcher with one account, dark, light, 1.3× text and glass off.
- [ ] **Step 4: Ask the user** to turn on notifications and VULCAN watching themselves, and to supply a token if a real second account is to be tested.
- [ ] **Step 5: Update `docs/hebe-protocol.md` and `README.md` where facts changed, and commit.**
