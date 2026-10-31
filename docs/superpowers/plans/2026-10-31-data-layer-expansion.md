# Data Layer Expansion Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Store everything the later screens need in Room, read correctly from VULCAN, and fix how lessons, grades and attendance are interpreted, without losing the user's pairing.

**Architecture:** `:vulcan-hebe` gains models and calls shaped by the real-account recording. `:vulcan-data` moves to schema 2 with a hand-written migration, and a new `AccountSync` runs each domain independently. `:app` changes only enough to compile and to label the new statuses.

**Tech Stack:** Kotlin 2.4.21, Room 2.8.5, OkHttp 5.5.1, kotlinx.serialization 1.12.0, MockWebServer, Compose (labels only).

**Spec:** `docs/superpowers/specs/2026-10-31-data-layer-expansion-design.md`. Real field names are in `docs/hebe-protocol.md`.

## Global Constraints

- Work on `data-layer-expansion`. Commit per task. Do not push until asked.
- Commit messages end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Only commit after the task's tests pass.
- Never read `live-test.properties`. Never print real grades, names or row contents. Live checks print counts and failure enums only.
- **Never run `:app:connectedAndroidTest` or `:app:connectedDebugAndroidTest`.** They uninstall the app, which destroys the pairing and costs a fresh token. Device tests in `:app` use `adb install -r -t` for both APKs, then `adb shell am instrument -w -e class <class> io.github.expressivevulcan.test/androidx.test.runner.AndroidJUnitRunner`, then `adb uninstall io.github.expressivevulcan.test`.
- **Never run `AppNavigationTest` while paired.** It calls `loadSampleData()`, which clears the real account. Its navigation is untouched by this plan, so it is skipped, and the final report says so.
- `:vulcan-data:connectedDebugAndroidTest` is safe: it uses its own package.
- Do not change the phone's system settings. Ask the user before each device run that needs the screen unlocked.
- New nullable entity fields default to `null`, so existing fixtures keep compiling.
- No user-visible text outside `strings.xml`, and new strings go in `values`, `values-pl` and `values-uk`.
- JSON in tests uses invented values, in the shape recorded in `docs/hebe-protocol.md`.

## Review Focus

1. Upgrading while offline: the first sync after the migration fails, and the app must keep the account and key, show its normal failure, and recover next time. Covered in Task 3 and Task 4.
2. Signing out or re-pairing must empty every new table, or one pupil's data would show under another. Covered in Task 4.
3. A grade with no numeric value, or a correction to `nb`, must still show and must not skew an average. Covered in Task 2.
4. A lesson moved within the same day, or from a date outside the synced window, must not collide on its key or be lost. Covered in Task 2.
5. A failure in a domain with no screen yet, above all `Behaviour` with its unknown shape, must not raise a banner over the tabs that work. Covered in Task 2 and Task 4.

---

### Task 1: Remote models and client calls

**Files:**
- Modify: `vulcan-hebe/src/main/kotlin/io/github/expressivevulcan/hebe/HebeDataModels.kt`
- Modify: `vulcan-hebe/src/main/kotlin/io/github/expressivevulcan/hebe/HebeModels.kt`
- Modify: `vulcan-hebe/src/main/kotlin/io/github/expressivevulcan/hebe/HebeClient.kt`
- Modify: `vulcan-hebe/src/main/kotlin/io/github/expressivevulcan/hebe/HebeProtocol.kt`
- Test: `vulcan-hebe/src/test/kotlin/io/github/expressivevulcan/hebe/HebeDataEndpointsTest.kt`

**Interfaces:**
- Produces, added to existing models with safe defaults:
  - `SchoolUnit`: `short`, `address`, `patron`, all `String?`
  - `Account`: `constituentUnit: ConstituentUnit?` (`id: Int`), `journal: Journal?` (`start`, `end`: `LocalDate?`, `pupilNumber: Int?`), `educators: List<Educator>` from `EducatorsList` (`name: String?`)
  - `Period.level: Int?`
  - `RemoteGradeCategory.code`, `RemoteGradeColumn.color: Int = 0`
  - `RemoteGrade.modifiedAt: LocalDate?`, `RemoteGrade.correctedGrade: RemoteGrade?`
  - `RemoteChange(type: Int?, separation: Boolean = false)`
  - `RemoteLesson.change: RemoteChange?`
  - `RemoteSubstitution`: `change`, `distribution`, `timeSlot`, `changeDate: LocalDate?` from `ChangeDateAt`, `effect: String?` from `TeacherAbsenceEffectName`
  - `RemotePresenceType.legalAbsence: Boolean`, `RemoteAttendance.distribution`
- Produces, new models: `RemoteTermSummary(id, periodId, subject, entry1, entry2)`, `RemoteSubjectAverage(id, periodId, subject, average: String?)`, `RemoteBehaviourGrade(id, periodId?, content?, columnName?, comment?, teacher?, createdAt?)` with every field but `Id` optional, `RemoteExam(id, type, content, deadline, createdAt, modifiedAt, creator, subject)`, `RemoteLuckyNumber(day, number)`, `RemoteVacation(id, name, from, to)`, `RemotePresenceMonth(periodId, month, percentage, absences, absencesJustified, lateArrivals, lateArrivalsJustified, exemptions, absencesDueToSchool)`.
- Produces, on `HebeClient`:
  - `termSummaries(account, period)`, `subjectAverages(account, period)`, `behaviour(account, period)`, each with `gradesQuery`
  - `exams(account, from, to)` with `dateRangeQuery`
  - `vacations(account, from, to)` with `dateRangeQuery` plus `constituentId`
  - `luckyNumber(account, day): RemoteLuckyNumber?` with `pupilId`, `constituentId`, `day`
  - `presenceMonths(account, period)` with `pupilId`, `periodId`
  - The two `constituentId` calls throw `IllegalArgumentException` when `account.constituentUnit` is null. `AccountSync` never reaches that.

- [ ] **Step 1: Write the failing tests** in `HebeDataEndpointsTest`:
  - `each new endpoint sends the recorded path and query`: for every call, assert `server.takeRequest()`'s path and its parameters, including `constituentId` on holidays and lucky number.
  - `a grade keeps its nested correction`: `CorrectedGrade` with a different `Content` decodes, and a null one is null.
  - `a lesson reads its change at both levels`: top-level `Change.Type` 2 and nested 1 both decode, with `Separation`, `ChangeDateAt`, `TimeSlot` and `TeacherAbsenceEffectName`.
  - `no lucky number is not a failure`: `"Envelope":null` with status 0 returns null.
  - `presence months are not paged`: a single row list makes one request.
  - `the account reads its school details`: `ConstituentUnit.Id`, `Journal`, `EducatorsList`, `Unit.Address`, `Periods[].Level`.
  - `behaviour tolerates missing fields`: `[{"Id":1}]` decodes.
- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew :vulcan-hebe:test --tests "*HebeDataEndpointsTest*" --console=plain`
Expected: compile failure on the missing models.

- [ ] **Step 3: Add the models, path constants and calls.** Paged calls use `fetchAllPages`, with `Id` as cursor and key. Add `private suspend fun <T> fetchList(...)` for one unpaged page, and a nullable decode for the lucky number, because `decodeEnvelope` throws on a missing envelope. Each new path constant names `docs/hebe-protocol.md` as its source.
- [ ] **Step 4: Run the suite**

Run: `./gradlew :vulcan-hebe:test --console=plain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit** with message `Add the remaining VULCAN endpoints`.

---

### Task 2: Schema, mappers and screen labels

**Files:**
- Modify: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/db/Entities.kt`
- Modify: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/db/Daos.kt`
- Modify: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/db/VulcanDatabase.kt`
- Modify: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/RemoteMappers.kt`
- Modify: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/SampleData.kt`
- Modify: `app/src/main/kotlin/io/github/expressivevulcan/ui/shell/ShellUiState.kt`, `ui/today/TodayUiState.kt`, `ui/today/TodayScreen.kt`, `ui/timetable/TimetableScreen.kt`, `ui/attendance/AttendanceUiState.kt`, `ui/attendance/AttendanceScreen.kt`
- Modify: `app/src/main/res/values*/strings.xml`
- Test: `vulcan-data/src/test/kotlin/io/github/expressivevulcan/data/RemoteMappersTest.kt`, `app/src/test/kotlin/.../ui/Fixtures.kt`, `ShellUiStateTest.kt`, `TodayUiStateTest.kt`, `AttendanceUiStateTest.kt`

**Interfaces:**
- Consumes: Task 1's models.
- Produces, in `Entities.kt`, the fields and tables exactly as in the spec's Data shape section. Also:
  - `AccountEntity.educators: List<String>` with `@ColumnInfo(defaultValue = "")`, through a converter that joins with `"\n"` and reads `""` as empty.
  - `LessonEntity` key `["id", "date", "position"]`, plus `changeGroup`, `movedTo`, `movedFrom`.
  - `val LessonEntity.takesPlace: Boolean`, false for `Cancelled` and `Moved`.
  - `AttendanceEntity.position: Int?` in place of `lessonNumber`.
  - `SyncDomain` as in the spec.
- Produces, in `Daos.kt`:
  - `AccountDao.update(account, periods)` in place of `replace`: deletes the account, upserts it, clears `isCurrent` on all terms, then upserts `periods`. `AccountDao.observePeriods()`.
  - `TermSummaryDao`, `BehaviourGradeDao`, `PresenceMonthDao`: `observeForPeriod(periodId)`, `replaceForPeriod(periodId, rows)`, `deleteAll()`.
  - `ExamDao`, `DayOffDao`: `observeAll()`, `replaceAll(rows)`. `exam` is indexed on `deadline`, and `observeAll` orders by it.
  - `LuckyNumberDao`: `observe(day): Flow<Int?>`, `replaceAll(rows)`.
- Produces, in `RemoteMappers.kt`: `toTermSummaryEntities(periodId, summaries, averages)`, `toBehaviourEntities(periodId)`, `toExamEntities()`, `toLuckyEntities()`, `toDayOffEntities()`, `toPresenceMonthEntities()`, and `internal fun cleanSchoolName(name: String?): String?`.
- Produces, in `SampleData`: `termSummaries`, `behaviour`, `exams`, `luckyNumbers`, `daysOff`, `presenceMonths`, with colours, a corrected grade, and one lesson of each status.
- Produces, in `ShellUiState.kt`: failures and `lastSyncedAt` read only `Grades`, `Timetable` and `Attendance`, the domains that have a screen today.

Database version becomes 2 with the six new entities. Task 3 adds the migration, so device runs wait until then.

- [ ] **Step 1: Write the failing mapper tests** in `RemoteMappersTest`:
  - Lessons, for top-level type 1 and 4 → `Cancelled`; `ClassAbsence` → `Cancelled`; 2 with nested 1 → `Substituted`; a substitution with no type → `Changed`; type 9 → `Changed`; no change → `Planned`.
  - `a split lesson keeps both rows with their group`: two rows in one slot, `changeGroup` from `Substitution.Distribution`, and `groupName` from `Distribution` unchanged.
  - `a moved lesson appears on both dates`: `Moved` with `movedTo` at the old date and position, and `MovedHere` with `movedFrom`, `position` and times from `Substitution.TimeSlot` at the new one.
  - `a lesson moved within one day keeps both rows`: same date, different position, no key clash.
  - `the note prefers what the pupil is told`: `PupilNote`, then effect, then `Reason`, skipping blanks.
  - Grades: `a correction replaces the grade but keeps its id` with `replacedContent` set; `a chain of corrections ends at the last`; `a correction to nb has a null value`; `colour 0 means none`.
  - `each presence type maps to its status`, one case per row of the spec's table, with `zwolnienie` for `Exempt`, and `legalAbsence` outranking `Absence`.
  - `attendance uses the slot position`: `LessonNumber` 412 and `Position` 3 → 3.
  - `cleanSchoolName`: `"Szkoła im. im. Jana"` → `"Szkoła im. Jana"`, `"im.im."` too, and a clean name is unchanged.
  - `term summaries join both endpoints`: a subject only in averages, one only in summaries, `"4,50"` → 4.5, blank → null, `Entry_1` proposed, `Entry_2` final.
- [ ] **Step 2: Write the failing `:app` tests:** `ShellUiStateTest` `a failure in a domain with no screen shows no banner` and `a domain that never synced does not hide the update time`. `TodayUiStateTest` `a moved lesson is not next`. `AttendanceUiStateTest` `an excused late counts as late` and `exempt and school reasons stay out of the percentage`.
- [ ] **Step 3: Run them to see them fail**

Run: `./gradlew :vulcan-data:testDebugUnitTest :app:testDebugUnitTest --console=plain`
Expected: compile failures.

- [ ] **Step 4: Change the entities, DAOs and database version.** Add `:vulcan-data`'s new DAOs to `VulcanDatabase`.
- [ ] **Step 5: Rewrite the mappers.** `toLessonEntities` becomes a `flatMap`. Read the type as `lesson.change?.type ?: substitution?.change?.type`. `AccountEntity` mapping applies `cleanSchoolName`, and `toRemote` carries `constituentUnit` and `journal` so an offline sync keeps them.
- [ ] **Step 6: Update `SampleData` and the screens.** `TodayUiState` picks the first lesson with `takesPlace`. `TodayScreen` shows its status line for any status but `Planned` and `Cancelled`. `TimetableScreen` strikes through when `!takesPlace`, and its `when` gets labels for the new statuses, ending in `changeGroup` and `note`. `AttendanceUiState` adds `ExcusedLate` to `late`. New strings: `lesson_substituted`, `lesson_moved`, `lesson_moved_here`, `attendance_excused_late`, `attendance_exempt`, `attendance_school_reason`.
- [ ] **Step 7: Run the suites**

Run: `./gradlew :vulcan-data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --console=plain`
Expected: BUILD SUCCESSFUL. `vulcan-data/schemas/.../2.json` is generated.

- [ ] **Step 8: Commit** with message `Add schema 2 and read lessons, grades and attendance correctly`, including `2.json`.

---

### Task 3: Migration

**Files:**
- Create: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/db/Migrations.kt`
- Modify: `VulcanDatabase.kt`, `vulcan-data/build.gradle.kts`, `gradle/libs.versions.toml`
- Test: `vulcan-data/src/androidTest/kotlin/io/github/expressivevulcan/data/db/MigrationTest.kt`

**Interfaces:**
- Produces: `internal val MIGRATION_1_2: Migration`, added to `VulcanDatabase.create`. No `fallbackToDestructiveMigration`.

Add `androidx-room-testing` to the catalog and `androidTestImplementation` it. The Room Gradle plugin should expose the schemas to the test. If `MigrationTestHelper` cannot find `1.json`, add `schemas` to the `androidTest` assets.

- [ ] **Step 1: Write the failing tests** using `MigrationTestHelper`, opening version 1 with a real account, two terms, a grade, a lesson, attendance and a sync status:
  - `a paired account survives`: `pupilId`, `restUrl`, `tenantUrl` and `isSample = false` intact, new columns null or default, both terms kept with `level` null.
  - `caches are emptied so the next open syncs`: `grade`, `lesson`, `attendance` and `sync_status` are empty.
  - `a sample account is removed`: `account` is empty after migrating one with `isSample = 1`.
  - `the migrated schema matches`: `runMigrationsAndValidate(..., validateDroppedTables = true)`.
- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew :vulcan-data:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=io.github.expressivevulcan.data.db.MigrationTest" --console=plain`
Expected: FAIL, because `MIGRATION_1_2` does not exist or validation fails.

- [ ] **Step 3: Write `MIGRATION_1_2`** as in the spec's Migration section. Take each `CREATE TABLE` and index from `2.json` verbatim, because Room validates the exact schema.
- [ ] **Step 4: Run them to see them pass.** Same command. Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** with message `Migrate the database without losing the pairing`.

---

### Task 4: Per-domain sync

**Files:**
- Create: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/AccountSync.kt`
- Modify: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/VulcanRepository.kt`
- Modify: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/VulcanRemote.kt`
- Test: `vulcan-data/src/androidTest/kotlin/io/github/expressivevulcan/data/FakeRemote.kt`, `VulcanRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 1's client calls, Task 2's DAOs and mappers.
- Produces: `VulcanRemote` gains `termSummaries`, `subjectAverages`, `behaviour`, `exams`, `vacations`, `luckyNumber`, `presenceMonths`, matching `HebeClient`.
- Produces: `internal class AccountSync(database, remote, clock, backoff, wait)` with `suspend fun run(cached: AccountEntity)` and `suspend fun loadMonth(cached: AccountEntity, month: YearMonth)`. It takes over `syncAccount`, `refreshedAccount`, `syncDomain`, `retrying` and the failure mapping.
- Produces, on `VulcanRepository`: `periods: Flow<List<PeriodEntity>>`, `gradesFor(periodId)`, `termSummaries(periodId)`, `behaviour(periodId)`, `presenceMonths(periodId)`, `exams`, `daysOff`, `luckyNumber(day): Flow<Int?>`, and `suspend fun ensureMonth(month: YearMonth)`.

The term rule, used by Grades, TermGrades, Behaviour and AttendanceStats: fetch the current term first, then the other cached terms. An `IOException` or `HebeException` from a non-current term keeps that term's rows and moves on. One from the current term fails the domain as usual. Terms come from `accountDao.periods()` after the account refresh, so a term VULCAN stopped listing is still fetched.

`schoolYear(account, periods)` returns `journal.start..journal.end`, then the earliest and latest term dates, then `today.minusMonths(6)..today.plusMonths(6)`.

`ensureMonth` holds `syncLock`, returns at once for a sample or missing account, and swallows `IOException` and `HebeException`, leaving the cache alone.

- [ ] **Step 1: Extend `FakeRemote`** with an answer lambda and call counter per new method, defaulting to empty, and give its `account` a `constituentUnit` and `journal`.
- [ ] **Step 2: Write the failing tests** in `VulcanRepositoryTest`:
  - `every domain records success`: after `sync()`, each `SyncDomain` has `lastSuccessAt`.
  - `one failing domain leaves the rest`: a parameterised loop over the new domains. The failing one keeps its old rows and records the failure, and the others succeed.
  - `a malformed behaviour response stays in behaviour`: `HebeMalformedResponseException` from `behaviour` marks only `Behaviour`.
  - `an empty lucky number clears yesterday's`.
  - `a term VULCAN stops listing keeps its grades and stops being current`: sync with terms 40 and 41, then with only 42 current. Rows for 40 and 41 remain, exactly one term `isCurrent`, and 40 and 41 are still requested.
  - `a failure on an older term does not fail the domain`.
  - `exams and holidays use the school year`: their requested range equals the journal's.
  - `without a constituent id the two calls are skipped`: `accountsAnswer` throws `IOException` with a cached account that has no `constituentId`, so `luckyNumber` and `vacations` calls stay 0 and those domains record nothing.
  - `upgrading offline keeps the account`: every answer throws `IOException`, the account stays, and domains record `Network`.
  - `signing out empties every table` and `pairing empties every table`: seed all tables, then assert each is empty.
  - `ensureMonth fills that month`, `ensureMonth keeps the cache on failure`, `ensureMonth does nothing for sample data`.
  - `sample data fills every table`.
- [ ] **Step 3: Run them to see them fail**

Run: `./gradlew :vulcan-data:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=io.github.expressivevulcan.data.VulcanRepositoryTest" --console=plain`
Expected: compile failures on the new members.

- [ ] **Step 4: Add the calls to `VulcanRemote` and `HebeRemote`, then create `AccountSync`.** `VulcanRepository` keeps `pair`, `loadSampleData`, `signOut`, `sync`, the flows and `syncLock`. `clearTables` empties all twelve tables. `pair` uses `AccountDao.update`.
- [ ] **Step 5: Run the device suite**

Run: `./gradlew :vulcan-data:connectedDebugAndroidTest --console=plain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Run everything on the JVM**

Run: `./gradlew :vulcan-hebe:test :vulcan-data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --console=plain`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Commit** with message `Sync every domain independently`.

---

### Task 5: Verify on the Pixel with the real account

**Files:**
- Create, then delete before committing: `app/src/androidTest/kotlin/io/github/expressivevulcan/SyncCheckTest.kt`
- Modify: `docs/hebe-protocol.md`, `README.md` if it lists data domains

- [ ] **Step 1: Ask the user to connect the phone and confirm the app is paired.** State that the upgrade runs the migration on their real database.
- [ ] **Step 2: Install over the app**

Run: `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --console=plain`, then `adb install -r -t app/build/outputs/apk/debug/app-debug.apk`.
Expected: `Success`. The app opens to their account with no pairing screen.

- [ ] **Step 3: Write the throwaway check.** It opens `VulcanDatabase.create`, reads `sync_status` and `SELECT COUNT(*)` for each table, plus `SELECT status, COUNT(*) FROM lesson WHERE date = '2026-11-02' GROUP BY status`, and logs only these to tag `VulcanCheck`.
- [ ] **Step 4: Run it after the app has synced**

Run the `am instrument` command from Global Constraints with `-e class io.github.expressivevulcan.SyncCheckTest`, then `adb logcat -d -s VulcanCheck:I`.
Expected: every domain has `lastSuccessAt` and no failure. `exam`, `day_off`, `term_summary` and `presence_month` are non-empty. `behaviour_grade` may be 0. No `Changed` rows on 2 November.

- [ ] **Step 5: Run `:app`'s device tests except navigation** with the same `am instrument` command, using `-e notClass io.github.expressivevulcan.ui.navigation.AppNavigationTest`. Expected: `OK`, and the app is still paired afterwards.
- [ ] **Step 6: Check the app by screenshot** on Timetable for 2 November, Attendance and Grades.
- [ ] **Step 7: Delete `SyncCheckTest.kt`, remove the test APK, and reinstall a clean build.**
- [ ] **Step 8: Note what was verified live in `docs/hebe-protocol.md`,** then commit with message `Record the real-account sync check`.
