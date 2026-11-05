# Accounts Review Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Act on the user's first device review of part 4: Settings categories and a clearer Notifications page, a compact account page with a Teachers page and picture crop, Home date headers, and calendar fixes, plus two bugs.

**Architecture:** UI changes on the existing screens. One new sync domain (`Teachers`) in schema 5, which only adds a table. Pure logic (grouping, search, teacher list, pull rule, day-off ranges) goes in small functions with JVM tests, and screens stay thin.

**Tech Stack:** Kotlin, Compose Material 3 Expressive, Room, OkHttp.

**Spec:** `docs/superpowers/specs/2026-11-05-accounts-review-design.md`

## Global Constraints

- Work only on branch `accounts`, in its worktree. Nothing is pushed or merged without the user's approval.
- The Pixel holds a real pairing that can't be recovered:
  - Never sign out, clear app data or uninstall `io.github.expressivevulcan`.
  - Never run bare `:app:connectedDebugAndroidTest`.
  - Install only with `:app:installDebug`.
- Device tests run through `:app:connectedQaAndroidTest` and `:vulcan-data:connectedDebugAndroidTest`, and only the controller runs them.
- Real accounts never get invented values. Never log real grades, names or tokens.
- Every string goes in `values`, `values-pl` and `values-uk`, as real translations.
- No `tween()`. No hex colours outside `ui/theme`. CRLF source files.
- Device tests look up text by resource id, because the phone isn't in English.
- Each stage ends with the user's feel check before the next starts.

## Review Focus

1. The Settings back stack: back from a sub-page returns to Settings, not Home, and a rotation keeps the sub-page. Test in Task 1.
2. A teacher name written differently in lessons and the staff list ("Nowak Anna" against "Anna Nowak", extra spaces, case). They still match and show once. Test in Task 6.
3. A change spanning midnight, or a moved lesson whose source day has passed, must neither vanish early nor linger. Test in Task 10.
4. A day-off range crossing a month edge shows the full range in both months. Test in Task 12.
5. The crop screen with a very wide or tall photo: Save stores exactly what's in the circle, and the frame can't be dragged off the photo. Test in Task 8.

---

## Stage 1: Settings and notifications

### Task 1: Settings categories

**Files:**
- Create: `app/.../ui/settings/SettingsHome.kt`, `app/.../ui/settings/AppearanceSettings.kt`, `app/.../ui/settings/SyncSettings.kt`, `app/.../ui/settings/LanguageSettings.kt`
- Modify: `app/.../ui/settings/SettingsScreen.kt`, `app/.../ui/navigation/AppNavigation.kt`, strings
- Test: `app/src/androidTest/.../ui/settings/SettingsHomeTest.kt`

**Interfaces:**
- Produces: `Route.SettingsAppearance`, `Route.SettingsNotifications`, `Route.SettingsSync` and `Route.SettingsLanguage`, each with `@Serializable` like the others.
- Produces: `SettingsHome(state: SettingsUiState, onOpen: (Route) -> Unit, onBack: () -> Unit)`.
- Produces: one composable per sub-page taking `(state, onEvent, onBack)`. The notification page's body stays in `NotificationSection.kt`.
- Subtitles:
  - Appearance: "Theme, accent, glass", fixed text.
  - Notifications: "On" or "Off".
  - Sync and data: "Sync on open" or "Off".
  - Language: the chosen language's label.

- [ ] **Step 1: Write failing tests:**
  - `homeListsFourCategories`
  - `notificationsSubtitleFollowsTheSwitch`
  - `eachRowOpensItsPage`
  - `backFromASubPageReturnsToSettings` (Review Focus 1)
  - `subPageSurvivesRecreation`
- [ ] **Step 2: Run** `./gradlew :app:compileQaAndroidTestKotlin`. Expected: a compile failure.
- [ ] **Step 3: Implement.** Move the existing rows unchanged into the sub-pages. All four routes share one `SettingsViewModel` scoped to the `Settings` entry, or each builds its own from the container; choose one and say why in the report.
- [ ] **Step 4: Run** `./gradlew :app:testQaUnitTest :app:compileQaAndroidTestKotlin`. Expected: PASS. The controller runs the device tests.
- [ ] **Step 5: Commit.**

### Task 2: The Notifications page

**Files:**
- Modify: `app/.../ui/settings/NotificationSection.kt`, `app/.../ui/settings/SettingsScreen.kt` (or the sub-page from Task 1), strings, drawables if an icon is missing
- Test: `app/src/test/.../ui/settings/NotificationRowsTest.kt`, `app/src/androidTest/.../ui/settings/NotificationSectionTest.kt`

**Interfaces:**
- Produces: `fun notificationRowsEnabled(settings: NotificationSettings): RowsEnabled`, with `data class RowsEnabled(val interval: Boolean, val categories: Boolean, val dismiss: Boolean)`.
- Produces: `fun watchSwitchOn(stored: Boolean, accessGranted: Boolean): Boolean = stored && accessGranted`.

- [ ] **Step 1: Write failing unit tests:**

```kotlin
assertEquals(RowsEnabled(false, false, false), notificationRowsEnabled(NotificationSettings()))
assertEquals(RowsEnabled(true, true, false), notificationRowsEnabled(NotificationSettings(enabled = true)))
assertEquals(true, notificationRowsEnabled(NotificationSettings(watchVulcan = true)).dismiss)
assertFalse(watchSwitchOn(stored = true, accessGranted = false))
```

  Device tests:
  - `intervalAndCategoriesAreDisabledWhileOff`: `assertIsNotEnabled` on each.
  - `categoriesSitInTheirOwnGroup`
  - `watchWithoutAccessOpensTheAccessPage`: inject the opener and assert it was called and nothing was stored.
  - `rowsHaveIcons`
- [ ] **Step 2: Run to verify they fail.**
- [ ] **Step 3: Implement.**
  - Greyed rows use `animateFloatAsState` with `MaterialTheme.motionScheme.defaultEffectsSpec()` for alpha. They're not clickable and carry `Modifier.semantics { disabled() }`.
  - The categories go in a `RowGroup` after a `SectionLabel`.
  - Turning on watch without access calls the access opener instead of storing. On resume, if the stored value is on and access is now granted, nothing is needed. If the user turned it on and came back without access, show the line "Notification access is needed" under the row.
- [ ] **Step 4: Run** `./gradlew :app:testQaUnitTest :app:compileQaAndroidTestKotlin`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 3: The permission dialog bug

**Files:**
- Modify: whatever the root cause is in. It's likely the notifications sub-page's launcher wiring.
- Test: a test that pins the cause, at the level the cause lives.

- [ ] **Step 1: Investigate with superpowers:systematic-debugging.** Add a temporary `Log.d("VulcanPerm", ...)` on the `.qa` build only. Log each master-switch tap, whether `needsNotificationPermission()` returned true, whether `launch` was called, and the launcher's result. Leave it uncommitted.
- [ ] **Step 2: Ask the controller to install the `.qa` build and reproduce with the user.** Use `./gradlew :app:installQa`, which leaves the real package alone. Read `adb logcat -d -s VulcanPerm`. Find the cause from the evidence. Suspects to rule in or out:
  - a recomposition re-creating the launcher
  - the row's `onClick` and the `Switch` both firing
  - Android 17 ignoring a request made before the window has focus
- [ ] **Step 3: Write a test that fails for that cause.**
- [ ] **Step 4: Fix it, remove the logging, and run** `./gradlew :app:testQaUnitTest :app:compileQaAndroidTestKotlin`. Expected: PASS.
- [ ] **Step 5: Commit.** The controller confirms on the Pixel that one tap asks once. Stage 1 ends here: the user's feel check.

## Stage 2: Account page

### Task 4: Registration without retries, and the clearer "token used" message

**Files:**
- Modify: `vulcan-hebe/.../HebeClient.kt`, `vulcan-data/.../VulcanRemote.kt`, `app/.../ui/pairing/PairingScreen.kt` (error text), strings
- Test: `vulcan-hebe/src/test/.../HebeClientTest.kt`

**Interfaces:**
- Produces: `HebeClient` builds a `registerClient = httpClient.newBuilder().retryOnConnectionFailure(false)...` used only by `register`. Other calls are unchanged.

- [ ] **Step 1: Write a failing test,** `registerIsSentOnceWhenTheConnectionDrops`. Use `MockWebServer` with `SocketPolicy.DISCONNECT_AFTER_REQUEST` on the register path. Assert `server.requestCount == 1` and that an `IOException` reaches the caller.
- [ ] **Step 2: Run** `./gradlew :vulcan-hebe:test --tests "*HebeClientTest"`. Expected: FAIL with a request count of 2.
- [ ] **Step 3: Implement.** Change `pairing_error_used_token` to two sentences: the token was already used, so check the device list on VULCAN's site and make a new token. In all three languages.
- [ ] **Step 4: Run** `./gradlew :vulcan-hebe:test :app:testQaUnitTest`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 5: Teachers sync domain and schema 5

**Files:**
- Modify: `vulcan-hebe/.../HebeClient.kt`, `HebeDataModels.kt`, `HebeProtocol.kt`, `vulcan-data/.../VulcanRemote.kt`, `RemoteMappers.kt`, `AccountSync.kt`, `VulcanRepository.kt`, `db/Entities.kt`, `db/Daos.kt`, `db/Migrations.kt`, `db/VulcanDatabase.kt`
- Generate: `vulcan-data/schemas/.../5.json`
- Test: `HebeDataEndpointsTest.kt`, `RemoteMappersTest.kt`, `vulcan-data/src/androidTest/.../db/MigrationTest.kt`, `VulcanRepositoryTest.kt`, `FakeRemote.kt`

**Interfaces:**
- Produces: `HebeClient.teachers(account, period): List<RemoteTeacher>` on `mobile/teacher/byPeriod` with `periodId` and `pupilId`, paged like the rest. `RemoteTeacher(id, name?, surname?, displayName?, description?)`.
- Produces: `TeacherEntity(id: Int PK, name: String?, surname: String?, displayName: String?, description: String?)`, plus `TeacherDao.observeAll()` and `replaceAll(rows)`.
- Produces: `SyncDomain.Teachers` appended last, and left out of `SHOWN_DOMAINS`.
- Produces: `VulcanRepository.teachers: Flow<List<TeacherEntity>>`, cleared by `clearTables()`.
- Produces: `MIGRATION_4_5`, which only creates `teacher`. Version 5.

- [ ] **Step 1: Write failing tests:**
  - the endpoint URL
  - the mapper, with nulls kept
  - `upgradesFrom4To5`: a schema 4 row with `pupilId = 7` and a `grade` row survive unchanged, and `teacher` exists and is empty
  - `failedTeachersKeepRows`
  - `teachersFailureRaisesNoWarning`
- [ ] **Step 2: Run** `./gradlew :vulcan-hebe:test :vulcan-data:testDebugUnitTest :vulcan-data:compileDebugAndroidTestKotlin`. Expected: failures.
- [ ] **Step 3: Implement.** The sync step uses the current term. A failure goes through `syncDomain`, like School information.
- [ ] **Step 4: Run** the same commands. Expected: PASS. The controller runs the device suite.
- [ ] **Step 5: Commit** with `5.json`.

### Task 6: Teacher list and search

**Files:**
- Create: `app/.../ui/teachers/TeacherList.kt`
- Test: `app/src/test/.../ui/teachers/TeacherListTest.kt`

**Interfaces:**
- Produces: `data class TeacherRow(val name: String, val subjects: List<String>, val role: String?)`.
- Produces: `data class TeacherLists(val yours: List<TeacherRow>, val others: List<TeacherRow>)`.
- Produces: `fun teacherLists(lessons: List<LessonEntity>, grades: List<GradeEntity>, staff: List<TeacherEntity>): TeacherLists`.
- Produces: `fun TeacherLists.search(query: String): TeacherLists`.
- Produces: `fun nameKey(name: String): String`, which sorts the words of a name, lowercases them, strips diacritics (ł becomes l) and collapses spaces. `"Nowak  Anna"` and `"anna nowak"` give the same key.

Rules:
- Yours comes from `teacherName` on lessons and grades, with subjects from the same rows, deduplicated and sorted.
- Others is the staff not matched by `nameKey`, with `description` as the role.
- A name on lessons that isn't in the staff list still goes under yours, with no role.
- A teacher found in the staff list takes the staff `displayName` for display, or else the lesson spelling.
- Both lists are sorted by surname, taken as the last word of the display name.

- [ ] **Step 1: Write failing tests:**
  - `lessonTeachersComeFirstWithTheirSubjects`
  - `differentSpellingsMatchOnce` (Review Focus 2)
  - `unknownStaffNameStillShows`
  - `staffNotTeachingYouAreOthersWithRoles`
  - `searchFindsASubjectIgnoringDiacritics`: `"jezyk"` finds "Język polski"
  - `searchFindsAName`
  - `blankSearchReturnsAll`
- [ ] **Step 2: Run** `./gradlew :app:testQaUnitTest --tests "*TeacherListTest"`. Expected: a compile failure.
- [ ] **Step 3: Implement** with `java.text.Normalizer` plus a manual `ł` to `l`, as `HebeClient.normalizeSymbol` does.
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 7: Account page, More menu, Teachers page

**Files:**
- Create: `app/.../ui/teachers/TeachersScreen.kt`
- Modify: `app/.../ui/account/AccountScreen.kt`, `app/.../ui/shell/ShellUiState.kt`, `app/.../ui/home/HomeShell.kt`, `app/.../ui/home/HomeViewModel.kt`, `app/.../ui/navigation/AppNavigation.kt`, strings
- Test: `app/src/test/.../ui/shell/ShellUiStateTest.kt`, `app/src/androidTest/.../ui/account/AccountScreenTest.kt`, `app/src/androidTest/.../ui/teachers/TeachersScreenTest.kt`

**Interfaces:**
- Consumes: `teacherLists`, `search`, `VulcanRepository.teachers`.
- Produces: `Route.Teachers`. `SchoolDetails` loses `educators` and gains `nameWithPatron: String?`.
- Produces: `fun nameWithPatron(name: String?, patron: String?): String?`. It returns `"$name im. $patron"` unless the name already contains the patron, ignoring case. If the patron already starts with `im.`, it doesn't add a second one.
- The More menu gains Teachers and School information. School information is hidden when there are no rows.

- [ ] **Step 1: Write failing tests:**
  - `nameWithPatron("SP nr 5", "Jana Pawła II") == "SP nr 5 im. Jana Pawła II"`
  - a name already containing the patron is unchanged
  - a null patron returns the name
  - device tests: `journalNumberAndTermAreTiles`, `educatorsAndInfoLeftTheAccountPage`, `moreMenuOpensTeachersAndSchoolInfo`, `teachersSearchFilters`, `teachersShowsYoursFirst`
- [ ] **Step 2: Run to verify they fail.**
- [ ] **Step 3: Implement.** The search field filters as you type. The Teachers page uses `SubPageScaffold` and `SectionLabel` for "Your teachers" and "Everyone at school". Rows use initials avatars.
- [ ] **Step 4: Run** `./gradlew :app:testQaUnitTest :app:compileQaAndroidTestKotlin`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 8: Picture crop

**Files:**
- Create: `app/.../ui/account/CropScreen.kt`, `app/.../ui/account/CropMath.kt`
- Modify: `app/.../data/AvatarStore.kt`, `app/.../ui/account/AccountScreen.kt`, `app/.../ui/navigation/AppNavigation.kt`, strings
- Test: `app/src/test/.../ui/account/CropMathTest.kt`, `app/src/androidTest/.../data/AvatarStoreTest.kt`, `app/src/androidTest/.../ui/account/CropScreenTest.kt`

**Interfaces:**
- Produces: `data class CropFrame(val centerX: Float, val centerY: Float, val radius: Float)`, in image pixels.
- Produces: `fun clampFrame(frame: CropFrame, imageWidth: Int, imageHeight: Int): CropFrame`, which keeps the circle inside the image with a radius of at most half the shorter side.
- Produces: `AvatarStore.save(accountId: String, source: Uri, frame: CropFrame?): String?`. `null` keeps today's centre crop.
- Produces: `AvatarStore.preview(source: Uri, maxSide: Int): Bitmap?`, a sampled, EXIF-upright image for the crop screen.
- Produces: `Route.CropPicture(uri: String)`. Save calls `save` with the frame, and Cancel returns with nothing changed.

- [ ] **Step 1: Write failing tests:**
  - `frameCannotLeaveTheImage`
  - `radiusIsCappedByTheShorterSide`
  - `wideImageClampsHorizontally` (Review Focus 5)
  - `saveWithAFrameStoresThatArea`: a 1000×600 image whose left half is red and right half is blue. A frame centred in the blue half saves a 512 square whose centre pixel is blue.
  - `cancelKeepsThePicture`
- [ ] **Step 2: Run to verify they fail.**
- [ ] **Step 3: Implement.** Use `detectTransformGestures` for drag and pinch, and draw the dimmed outside and the circle on a `Canvas`. Preview coordinates map back to image pixels through the preview's scale.
- [ ] **Step 4: Run** `./gradlew :app:testQaUnitTest :app:compileQaAndroidTestKotlin`. Expected: PASS.
- [ ] **Step 5: Commit.** Stage 2 ends here: the user's feel check.

## Stage 3: Home

### Task 9: Date headers on Home

**Files:**
- Create: `app/.../ui/today/DayGroups.kt`
- Modify: `app/.../ui/today/TodayScreen.kt`, `app/.../ui/today/TodayUiState.kt`, strings
- Test: `app/src/test/.../ui/today/DayGroupsTest.kt`, `app/src/androidTest/.../ui/today/TodayScreenTest.kt`

**Interfaces:**
- Produces: `data class DayGroup<T>(val date: LocalDate, val items: List<T>)`.
- Produces: `fun <T> groupByDay(items: List<T>, date: (T) -> LocalDate, order: Comparator<T>): List<DayGroup<T>>`, sorted by date.
- Produces: a header label composable for "Today, Wed 5 Nov", "Tomorrow, Thu 6 Nov", and the short date for any other day. It uses the locale's day and month names.
- Cards lose their date line in the Tests, New grades and Changes pages.

- [ ] **Step 1: Write failing tests:** `groupsAreInDateOrder`, `itemsKeepTheirOrderWithinADay`, and the device test `datesAreHeadersNotInCards`.
- [ ] **Step 2: Run to verify they fail.**
- [ ] **Step 3: Implement.** Changes are ordered by `position`, tests by start time, and new grades by creation.
- [ ] **Step 4: Run** `./gradlew :app:testQaUnitTest :app:compileQaAndroidTestKotlin`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 10: Ended changes, moved lessons, number colour

**Files:**
- Modify: `app/.../ui/today/TodayUiState.kt`, `app/.../ui/today/TodayScreen.kt`, strings
- Test: `app/src/test/.../ui/today/TodayUiStateTest.kt`, `app/src/androidTest/.../ui/today/TodayScreenTest.kt`

**Interfaces:**
- Produces: `fun upcomingChanges(changes: List<LessonEntity>, now: LocalDateTime): List<LessonEntity>`. It keeps a change unless its `endTime` on its `date` is before `now`. A change with no `endTime` is kept until its date has passed.
- A moved lesson shows on `date`, the day it moves to, with "Moved here from {day}" from `movedFrom`.

- [ ] **Step 1: Write failing tests:**
  - `endedChangeIsHidden`
  - `changeWithoutEndLastsTheDay`
  - `changeEndingAt0005TomorrowStaysTonight` (Review Focus 3)
  - `movedLessonShowsOnItsNewDay`
  - the user's example: a move to today from tomorrow, a cancellation tomorrow and a substitution that ended today. The result is today's move, then tomorrow's cancellation.
  - device test `changedLessonNumberUsesTheChangeColour`: compare the number's colour with `LocalAppTokens.current` through a test tag and semantics, or assert the tint type the screen exposes.
- [ ] **Step 2: Run to verify they fail.**
- [ ] **Step 3: Implement.** The number uses the same change colour token as Timetable's `LessonTint.Changed`.
- [ ] **Step 4: Run** `./gradlew :app:testQaUnitTest :app:compileQaAndroidTestKotlin`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 11: Gap under view switches

**Files:**
- Modify: `app/.../ui/components/ViewSwitch.kt` or the screens that place it (Grades and any page with a `ViewSwitch`)
- Test: `app/src/androidTest/.../ui/grades/GradesScreenTest.kt`

- [ ] **Step 1: Write a failing test,** `contentStartsBelowTheSwitchWithAGap`. After scrolling, the first content node's top is at least `8.dp` below the switch's bottom, the same as the gap under the page title.
- [ ] **Step 2: Run to verify it fails** (the controller runs it).
- [ ] **Step 3: Implement** with one shared spacing value, not per screen.
- [ ] **Step 4: Run** `./gradlew :app:compileQaAndroidTestKotlin`. Expected: PASS.
- [ ] **Step 5: Commit.** Stage 3 ends here: the user's feel check.

## Stage 4: Calendar

### Task 12: Day-off ranges

**Files:**
- Modify: `app/.../ui/calendar/CalendarLogic.kt`, `app/.../ui/calendar/MorphingCalendar.kt` (`Holidays`), strings
- Test: `app/src/test/.../ui/calendar/CalendarLogicTest.kt`

**Interfaces:**
- Produces: `data class DayOffRange(val name: String, val start: LocalDate, val end: LocalDate)`.
- Produces: `fun dayOffRanges(month: YearMonth, daysOff: List<DayOffEntity>): List<DayOffRange>`. It returns the days off that touch the month, with their full start and end even outside it, ordered by start.
- The label is "{name}, {start} – {end}", or "{name}, {date}" for a single day. Dates use the existing `shortDate`.

- [ ] **Step 1: Write failing tests:**
  - `singleDayHasOneDate`
  - `breakShowsItsRange`
  - `rangeCrossingMonthsShowsInBoth` (Review Focus 4)
  - `orderedByStart`
- [ ] **Step 2: Run to verify they fail.**
- [ ] **Step 3: Implement.** `Holidays` reads `DayOffEntity` rows rather than per-day marks, passed in from the caller.
- [ ] **Step 4: Run** `./gradlew :app:testQaUnitTest`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 13: Header animation and the overlap bug

**Files:**
- Modify: `app/.../ui/calendar/MorphingCalendar.kt` (`Header`), `app/.../ui/home/HomeShell.kt` or the page holding the pull-to-refresh indicator
- Test: `app/src/androidTest/.../ui/calendar/MorphingCalendarTest.kt`

- [ ] **Step 1: Write failing device tests:**
  - `headerControlsHideWhenFolded`: the month name, arrows and today button aren't displayed when folded and are when open.
  - `refreshIndicatorIsAboveTheWeekdays`: the indicator's `zIndex` or draw order puts it over the calendar. Pin this with a semantics check on the indicator's position, or a screenshot comparison if one exists in the project.
- [ ] **Step 2: Run to verify they fail** (the controller runs them).
- [ ] **Step 3: Implement.** The header controls use `AnimatedVisibility`, with `fadeIn` and `slideInVertically` driven by `MaterialTheme.motionScheme`, keyed to the open state. The indicator draws above the calendar.
- [ ] **Step 4: Run** `./gradlew :app:compileQaAndroidTestKotlin`. Expected: PASS.
- [ ] **Step 5: Commit.**

### Task 14: The folded pull

**Files:**
- Create: `app/.../ui/calendar/PullRule.kt`
- Modify: `app/.../ui/calendar/MorphingCalendar.kt` (the `draggable` at line 270 and its release)
- Test: `app/src/test/.../ui/calendar/PullRuleTest.kt`

**Interfaces:**
- Produces: `fun resisted(drag: Float, stop: Float): Float`. It eases the drag toward `stop` and never passes it. It's monotonic, `resisted(0, s) == 0`, and `resisted(huge, s) < s`.
- Produces: `fun releaseOpens(offset: Float, stop: Float): Boolean`, true when `offset >= stop * 0.9f`.
- Produces: `fun cappedOvershoot(target: Float, max: Float): Float`, which limits how far the opening spring may travel past the open height.
- Stop: 56.dp past the handle. Overshoot cap: 24.dp. Both are constants beside the calendar's other sizes.

- [ ] **Step 1: Write failing tests:**
  - `resistanceNeverPassesTheStop`
  - `smallPullsMoveAlmostOneToOne`, checking `resisted(4f, 56f) > 3.5f`
  - `releaseNearTheStopOpens`
  - `earlyReleaseCloses`
  - `overshootIsCapped`
- [ ] **Step 2: Run** `./gradlew :app:testQaUnitTest --tests "*PullRuleTest"`. Expected: a compile failure.
- [ ] **Step 3: Implement.**
  - While folded, the draggable applies `resisted` to the panel offset.
  - On release it animates with the app's spring to open or shut by `releaseOpens`.
  - The open animation's bounce is clamped by `cappedOvershoot`, so it never reaches the nav bar.
  - Use `Animatable` with spring specs from `motionScheme`. No `tween()`.
- [ ] **Step 4: Run** `./gradlew :app:testQaUnitTest`. Expected: PASS.
- [ ] **Step 5: Commit.** Stage 4 ends here: the user's feel check.

### Task 15: Whole-branch check

- [ ] **Step 1: The controller runs** `./gradlew :vulcan-hebe:test :vulcan-data:testDebugUnitTest :app:testQaUnitTest :vulcan-data:connectedDebugAndroidTest :app:connectedQaAndroidTest`. Expected: PASS.
- [ ] **Step 2: Scan the changed files.** No `tween(` in app code (match the word, not `between(`). No hex outside `ui/theme`. Every new string key in all three languages.
- [ ] **Step 3: On the Pixel,** run `./gradlew :app:installDebug`. Confirm the account is still there, all domains sync including Teachers, the database is on schema 5, and the app doesn't crash.
- [ ] **Step 4: Ask the user** for the final feel check, and a fresh parent token if they want to test parent accounts.
