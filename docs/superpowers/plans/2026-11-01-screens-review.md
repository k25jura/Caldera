# Screens Review Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Apply the user's review of part 3 to Today, Grades, Timetable, Attendance, Tests and the shared calendar, switch, nav bar and rows.

**Architecture:** Data changes first (schema 3), then shared components, then each screen, then motion. Pure rules live in `*UiState.kt` or `CalendarLogic.kt` so they can be unit tested. Spring values sit in one new file so they can be tuned on the phone.

**Tech Stack:** Kotlin, Jetpack Compose with Material 3 Expressive, Room, Ktor client in `vulcan-hebe`.

**Spec:** `docs/superpowers/specs/2026-11-01-screens-review-design.md`

## Global Constraints

- Under 5% janky frames on a non-debuggable build. No `tween()` in app code. No hex colours outside `ui/theme`.
- Works in dark and light, English, Polish and Ukrainian, at 1.3× text, and with glass off.
- Every new string goes in `values`, `values-pl` and `values-uk`.
- Real accounts never get invented values. Only `SampleData` may fill in term grades.
- Run `:app` device tests only through `:app:connectedQaAndroidTest`. A plain `connectedDebugAndroidTest` wipes the pairing. `:vulcan-data:connectedDebugAndroidTest` is safe, and `./gradlew :app:installDebug` keeps the pairing.
- From live runs, read only outcomes, sizes, field names and flags. Don't log real grades or names.
- Don't scan the official app's binary. `PROJECT_BRIEF.md` forbids it without the user's say-so.
- If the Pixel reports "No compose hierarchies", it has locked. Ask the user to unlock it, and never change system settings.

## Review Focus

- A grade tapped on Today whose term isn't loaded yet: Grades must open that subject once it arrives, not lose the request. Test in Task 4.
- An open subject that doesn't exist in the newly picked term: the page must not crash or stay stuck. Test in Task 4.
- A sync rewriting grades: read marks must survive, and signing out must clear them. Test in Task 2.
- The week window across a year boundary and on Sunday night. Test in Task 6.
- Marking all read while New grades is the selected chip: the page must fall to another chip or the empty state. Test in Task 6.

---

### Task 1: Record what VULCAN sends

**Files:**
- Modify: `docs/hebe-protocol.md`
- Create and later delete: a throwaway androidTest in `:app`'s real package, because the signing key belongs to the app's process. Follow how `docs/hebe-protocol.md` describes earlier recordings

**Interfaces:**
- Produces: which field holds the trip name in attendance and timetable rows, and whether a lesson's planned subject is available when upcoming and when finished. Tasks 2 and 8 use these.

- [ ] **Step 1: Write the recorder.** For date range 2026-10-26 to 2026-11-08, log, for `ATTENDANCE_PATH` and `TIMETABLE_PATH` rows dated 2026-10-30, the JSON key names with non-null values. For `TIMETABLE_PATH` rows with `Change.Type` 2, log whether top-level `Subject.Id` equals the `schedule/changes` row's `Subject.Id`, separately for dates before and after today. Log keys and booleans only, never values.
- [ ] **Step 2: Run it.** Install with `adb install -r` and run through `adb shell am instrument` against the real package. Don't use `connectedDebugAndroidTest`.
Expected: keys printed in logcat, and the app stays paired.
- [ ] **Step 3: Delete the recorder.** `git status` shows only `docs/hebe-protocol.md`.
- [ ] **Step 4: Record the findings** in `docs/hebe-protocol.md`, under Timetable and Attendance.
- [ ] **Step 5: Commit**

```bash
git add docs/hebe-protocol.md
git commit -m "Record trips and substituted lessons"
```

### Task 2: Schema 3

**Files:**
- Modify: `vulcan-hebe/.../HebeDataModels.kt` (the field from Task 1, if not modelled), `vulcan-data/.../data/RemoteMappers.kt`, `db/Entities.kt`, `db/Daos.kt`, `db/VulcanDatabase.kt`, `db/Migrations.kt`, `data/VulcanRepository.kt`
- Generated: `vulcan-data/schemas/.../3.json`
- Test: `vulcan-data/src/test/.../RemoteMappersTest.kt`, `src/androidTest/.../db/MigrationTest.kt`, `src/androidTest/.../VulcanRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 1's findings.
- Produces:
  - `LessonEntity.plannedSubject: String? = null` and `LessonEntity.tripName: String? = null`, added last.
  - `@Entity(tableName = "grade_read") data class GradeReadEntity(@PrimaryKey val gradeId: Int)`
  - `GradeReadDao`: `observeAll(): Flow<List<Int>>`, `insert(rows: List<GradeReadEntity>)` with `OnConflictStrategy.IGNORE`, `deleteAll()`
  - `VulcanRepository.readGrades: Flow<Set<Int>>` and `suspend fun markGradesRead(ids: Collection<Int>)`

- [ ] **Step 1: Write the failing mapper tests** in `RemoteMappersTest`:
  - `substitutedLessonKeepsItsPlannedSubject`: a type 2 lesson with top-level subject Geografia and detail subject Matematyka gives `subjectName == "Matematyka"`, `plannedSubject == "Geografia"`.
  - `plainLessonHasNoPlannedSubject`: `plannedSubject == null`.
  - `classAbsenceWithReasonIsATrip`: a `Change.Type` 4 lesson with `Substitution.Reason` "Wycieczka" gives `tripName == "Wycieczka"` and keeps status Cancelled.
  - `classAbsenceWithoutReasonHasNoTrip`, and `exemptedLessonWithReasonHasNoTrip` for type 1.
- [ ] **Step 2: Add the failing device tests.**
  - `MigrationTest.migrates2To3KeepsLessonsAndAddsGradeRead`.
  - `VulcanRepositoryTest.readMarksSurviveAGradeSync`: mark a grade, run a sync that replaces its period, and `readGrades` still has the id.
  - `VulcanRepositoryTest.signOutClearsReadMarks`.
- [ ] **Step 3: Run them**

Run: `./gradlew :vulcan-data:testDebugUnitTest`
Expected: FAIL, unresolved `plannedSubject`.

- [ ] **Step 4: Implement.** Set `plannedSubject` in `RemoteLesson.toEntities` from top-level `lesson.subject` only when `status == Substituted`, a `detail` subject exists, and the names differ: `withchanges` holds the plan and `schedule/changes` the replacement. Set `tripName` from `substitution.reason` when the type is `CHANGE_CLASS_ABSENT`. Add `MIGRATION_2_3`, which only runs `ALTER TABLE lesson ADD COLUMN` for both columns and creates `grade_read`, so no cache is dropped. Set `version = 3`, register the entity and migration, and clear the table alongside the other `deleteAll()` calls in `VulcanRepository`.
- [ ] **Step 5: Run the tests**

Run: `./gradlew :vulcan-data:testDebugUnitTest :vulcan-data:connectedDebugAndroidTest`
Expected: PASS, and `3.json` generated.

- [ ] **Step 6: Commit**

```bash
git add vulcan-hebe vulcan-data
git commit -m "Add schema 3 with read grades and planned subjects"
```

### Task 3: Shared rows, colours and headings

**Files:**
- Create: `app/.../ui/theme/Motion.kt`, `ui/theme/TestStyle.kt`, `ui/components/PageHeading.kt`
- Modify: `ui/theme/Tokens.kt`, `ui/components/GroupedRows.kt`, `ui/components/Glyphs.kt`, `ui/components/GlassMenu.kt`
- Test: `app/src/test/.../ui/theme/TestStyleTest.kt`, `src/androidTest/.../ui/components/GlassMenuTest.kt`

**Interfaces:**
- Produces:
  - `object AppSpring { fun <T> view(): SpringSpec<T>; fun <T> nav(): SpringSpec<T>; fun <T> handle(): SpringSpec<T> }`. Starting values, to tune on the phone: `view` damping 1.0, stiffness 380 (no overshoot, because its content is clipped). `nav` damping 0.75, stiffness 320. `handle` damping 0.85, stiffness 500.
  - `enum class TestKind { Quiz, Test, ClassWork; companion object { fun of(type: String): TestKind? } }`
  - `@Composable fun testTypeColor(type: String): Color`, which is `onSurface` for an unknown type.
  - `AppTokens` gains `changeContainer`, `onChangeContainer`, `testQuiz`, `testTest`, `testClassWork`, `unreadDot`.
  - `sealed interface RowIndicator { data object Auto; data object None; data class Expand(val open: Boolean) }`. `Auto` draws `›` after `trailing` when `onClick != null`.
  - `GroupRow` gains `indicator: RowIndicator = RowIndicator.Auto`, `containerColor: Color = surfaceContainerHigh`, `titleColor: Color = onSurface`, `statusColor: Color = error`.
  - `fun Modifier.unreadDot(visible: Boolean): Modifier`, a 6dp dot at the top end, outside the text.
  - `@Composable fun PageHeading(title: String, value: String?, note: String? = null, trailing: @Composable (() -> Unit)? = null, modifier: Modifier = Modifier)`: `title` in primary at `titleLarge`, `note` at `bodySmall`, `value` at `displayLarge`.

- [ ] **Step 1: Write the failing tests.**
  - `TestStyleTest`: `TestKind.of("Kartkówka") == Quiz`, `of("SPRAWDZIAN") == Test`, `of("Praca klasowa") == ClassWork`, `of("Inne") == null`, `of("") == null`.
  - `GlassMenuTest.rowsFillTheMenu`: with short labels, every row's width equals the menu's inner width.
- [ ] **Step 2: Run them**

Run: `./gradlew :app:testDebugUnitTest --tests "*TestStyleTest"`
Expected: FAIL, unresolved `TestKind`.

- [ ] **Step 3: Implement.** Token colours for dark and light: amber pair dark `0xFF4D3A10` / `0xFFFFCF7A`, light `0xFFFFE2A8` / `0xFF5C4300`; quiz blue dark `0xFF8EC5FF`, light `0xFF1565C0`; test red dark `0xFFFF8A80`, light `0xFFC62828`; class work purple dark `0xFFD0A6FF`, light `0xFF7B3FA8`; unread dot `0xFFFF5449` in both. Match `TestKind` on lowercase `contains`. The arrow in `Expand` is `ic_chevron_right` rotated from 90° to 270° with `animateFloatAsState` on `motionScheme.fastSpatialSpec()`, the same as `PillDropdown`. For `GlassMenu`, give the inner `Column` a `widthIn(min = MenuMinWidth - 12.dp)` after `width(IntrinsicSize.Max)`, so short labels still fill it.
- [ ] **Step 4: Run the tests**

Run: `./gradlew :app:testDebugUnitTest --tests "*TestStyleTest"` then `./gradlew :app:connectedQaAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.expressivevulcan.ui.components.GlassMenuTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add app
git commit -m "Add row indicators, test colours and the page heading"
```

### Task 4: Grades expands in place

**Files:**
- Modify: `ui/grades/GradesUiState.kt`, `ui/grades/GradesScreen.kt`, `ui/home/HomeShell.kt`, `ui/home/HomeViewModel.kt`, `ui/navigation/AppNavigation.kt`, `res/values*/strings.xml`
- Create: `ui/grades/GradeRows.kt`, holding `GradeRow` moved from `SubjectScreen.kt`
- Delete: `ui/grades/SubjectScreen.kt`, `SubjectUiState.kt`, `BehaviourScreen.kt`, `src/test/.../SubjectUiStateTest.kt`
- Test: `GradesUiStateTest.kt`, `src/androidTest/.../GradesScreenTest.kt`, plus any `AppNavigationTest` case that opens a subject

**Interfaces:**
- Consumes: `readGrades`, `markGradesRead`, `PageHeading`, `RowIndicator.Expand`, `unreadDot`.
- Produces:
  - `fun GradeEntity.isUnread(read: Set<Int>, today: LocalDate): Boolean`: true when `createdAt` is within `UNREAD_DAYS = 7L` and the id isn't in `read`. A null `createdAt` is read.
  - `SubjectGrades(name, grades, average, yearAverage: Double?, unread: Set<Int>)`
  - `gradesUiState(..., allGrades: List<GradeEntity> = emptyList(), read: Set<Int> = emptySet(), today: LocalDate = LocalDate.MIN)`
  - `HomeEvent.MarkGradesRead(val ids: Collection<Int>)`
  - `GradesScreen(state, openSubject: String?, onOpenSubject: (String?) -> Unit, contentPadding, onEvent, modifier)`, where the behaviour row uses the key `BEHAVIOUR_KEY = "behaviour"`.

- [ ] **Step 1: Write the failing tests** in `GradesUiStateTest`:
  - `gradeFromSevenDaysAgoIsUnread`, `gradeFromEightDaysAgoCountsAsRead`, `gradeInReadSetIsNotUnread`, `gradeWithNoDateCountsAsRead`.
  - `subjectCarriesItsYearAverage`, from grades in two terms.
- [ ] **Step 2: Write the failing device tests** in `GradesScreenTest`:
  - `tappingSubjectExpandsItsGrades`, and tapping it again hides them.
  - `openingAnotherSubjectClosesTheFirst`.
  - `expandingMarksItsGradesRead`: asserts `onEvent` got `MarkGradesRead` with the subject's unread ids, and the dot stays until collapse.
  - `behaviourRowShowsTotalAndExpands`: one line "Behaviour: 30", then its rows.
  - `openSubjectMissingFromTermShowsNothingOpen`: `openSubject = "Nieistniejący"` renders the list with nothing open.
  - `openSubjectArrivingLaterOpensAndScrolls`: state starts empty, then gains the subject, and it's open and displayed.
- [ ] **Step 3: Run them**

Run: `./gradlew :app:testDebugUnitTest --tests "*GradesUiStateTest"`
Expected: FAIL, unresolved `isUnread`.

- [ ] **Step 4: Implement the state.** In `HomeViewModel`, pass `rows.allGrades` filtered to `yearTermIds`, `read` and `date` to `gradesUiState`, and add a `val live = combine(repository.isSyncing, repository.readGrades, ::Pair)` so the top `combine` stays at five arguments. Remove `allGrades` from `HomeUiState` if nothing else reads it.
- [ ] **Step 5: Implement the screen.** Each subject is one `LazyColumn` item holding its row and an `AnimatedVisibility` with `expandVertically`/`shrinkVertically` on `motionScheme.defaultSpatialSpec()`. Inside are one line with the term and year averages, then `GradeRow`s. An open subject's header becomes `RowPosition.Middle` or `First`, and its last grade row takes the header's lower corners. When a subject opens, dispatch `MarkGradesRead(subject.unread)`, and remember those ids for the dots until it closes, because the state then reports them read. A `LaunchedEffect(openSubject, state.subjects)` scrolls to the open subject once it exists. Hoist `openSubject` with `rememberSaveable` in `HomeShell`. Today's `onOpenGrade` selects the term, sets `tab = HomeTab.Grades` and sets `openSubject`.
- [ ] **Step 6: Finish the row details.** Replace `AverageHeading`'s column and `CountUpNumber` with `PageHeading`, keeping `TermPicker` as `trailing`. In `ChipRow`, draw the `+N` count as `Text` in `colorScheme.outline` at `titleMedium`, and apply `unreadDot` to unread previews. `GradeText` already has no background, so it needs no change here.
- [ ] **Step 7: Implement Behaviour.** Title is `grades_behaviour_total`, no subtitle, no preview. Change the string to "Behaviour: %1$d", "Zachowanie: %1$d", "Поведінка: %1$d". Expanded rows are `GroupRow`s with `columnName`, comment and date, and `content` as `GradeText` trailing. Remove `grades_behaviour` if unused, `Route.Subject`, `Route.Behaviour` and the deleted files.
- [ ] **Step 8: Run the tests**

Run: `./gradlew :app:testDebugUnitTest` then `./gradlew :app:connectedQaAndroidTest`
Expected: PASS

- [ ] **Step 9: Commit**

```bash
git add app
git commit -m "Expand subjects and Behaviour in place on Grades"
```

### Task 5: Term results

**Files:**
- Modify: `ui/grades/GradesUiState.kt`, `ui/grades/TermResults.kt`, `ui/home/HomeViewModel.kt`
- Test: `GradesUiStateTest.kt`, `GradesScreenTest.kt`

**Interfaces:**
- Produces: `TermResult(subject, proposed, final)`, with `average` removed. `gradesUiState` gains `lessons: List<LessonEntity> = emptyList()`.

- [ ] **Step 1: Write the failing tests.**
  - `termResultsListSubjectsWithNoSummary`: a subject with grades but no summary, and a `Planned` lesson's subject inside the term, both appear with null grades.
  - `termResultsIgnoreCancelledAndOutOfTermLessons`, so a trip name can't become a subject.
  - `summarySubjectsKeepTheirOrder`, with extras after them, sorted by the Polish collator.
  - Device: `termResultsShowHeaderAndDashes` checks Subject, Proposed and Final, and a dash for empty.
  - Device: `longSubjectWrapsAndKeepsGradeColumns`, at 1.3× font scale with a 60-character subject and grade `5 [3-]`: both grade columns stay displayed.
- [ ] **Step 2: Run them**

Run: `./gradlew :app:testDebugUnitTest --tests "*GradesUiStateTest"`
Expected: FAIL

- [ ] **Step 3: Implement.** `HomeViewModel` passes `rows.lessons`. Filter them to `status == Planned` and dates inside `selectedTerm`. Header line uses `grades_proposed` and `grades_final` above 72dp columns. Rows put the subject in `weight(1f)` with no `maxLines` limit. Proposed uses `GradeText` in `onSurfaceVariant`, final in `primary`, empty a dash in `outline`. Add `GradeText(tint: Color? = null)`, which overrides the teacher's colour. Use `GroupRow(onClick = null)` with `trailing`.
- [ ] **Step 4: Run the tests** as in Task 4, Expected: PASS.
- [ ] **Step 5: Commit**

```bash
git add app
git commit -m "Lay term results out in columns with every subject"
```

### Task 6: Today's rules

**Files:**
- Modify: `ui/today/TodayUiState.kt`, `ui/home/HomeViewModel.kt`
- Test: `TodayUiStateTest.kt`

**Interfaces:**
- Consumes: `isUnread`.
- Produces:
  - `fun todayWindow(today: LocalDate): ClosedRange<LocalDate>`
  - `todayUiState(..., read: Set<Int>)`
  - `TodayUiState.holiday: String?`, the name of a day off covering today, for the top bar.

- [ ] **Step 1: Write the failing tests**, all with 2026 dates:
  - `todayWindow(Mon 2 Nov) == 2 Nov..8 Nov`, `todayWindow(Wed 4 Nov) == 4 Nov..8 Nov`, `todayWindow(Sun 8 Nov) == 9 Nov..15 Nov`, `todayWindow(Sat 7 Nov) == 9 Nov..15 Nov`.
  - `todayWindow(Thu 31 Dec) == 31 Dec..3 Jan 2027`.
  - `testsStopAtTheWindow`, `changesStopAtTheWindow`.
  - `newGradesLeaveOutReadOnes`.
  - `markingEveryGradeReadDropsTheChip`: `chips` no longer has `NewGrades`, and `shownChip(NewGrades, chips)` returns the first remaining chip, or null.
  - `holidayNameIsSetOnADayOff`.
- [ ] **Step 2: Run them**

Run: `./gradlew :app:testDebugUnitTest --tests "*TodayUiStateTest"`
Expected: FAIL, unresolved `todayWindow`.

- [ ] **Step 3: Implement.** On Saturday and Sunday the window is next Monday to Sunday. Otherwise it's today to this Sunday, so past tests stay out. `newGrades` uses `isUnread`. Remove `RECENT_DAYS` from grades only, because attendance still uses it.
- [ ] **Step 4: Run the tests**, Expected: PASS.
- [ ] **Step 5: Commit**

```bash
git add app
git commit -m "Limit Today to its week and to unread grades"
```

### Task 7: Today's screen

**Files:**
- Modify: `ui/today/TodayScreen.kt`, `ui/home/HomeShell.kt`, `res/values*/strings.xml`
- Test: `TodayScreenTest.kt`, and `AppNavigationTest` where it reads `page_title` on Today

**Interfaces:**
- Consumes: `ViewSwitchContent`, `testTypeColor`, `todayUiState`, `HomeEvent.MarkGradesRead`, `TodayUiState.holiday`.
- Produces: `TodayScreen(state, onOpenGrade, onMarkAllRead: () -> Unit, contentPadding, modifier)`, and `HomeTopBar` gains `subtitle: String?`.

- [ ] **Step 1: Write the failing device tests.**
  - `testRowShowsDateDashDescription`: "02.11 - ruch drgający (II termin)" is shown and the type isn't.
  - `gradeRowShowsDateDashColumn`, with the grade on the right.
  - `markAllReadCallsBack`, on the New grades chip.
  - `heroShowsNextClassOnDayOff`: the caption and subject show, and the holiday name isn't in the hero.
  - `topBarShowsDateAndHoliday`, in `HomeShell`.
- [ ] **Step 2: Run them**, Expected: FAIL.
- [ ] **Step 3: Implement the top bar.** On `HomeTab.Today`, the title is `dayDescription(state.today.date, locale)` capitalised and the subtitle is `state.today.holiday` at `bodySmall`. Keep the `page_title` tag.
- [ ] **Step 4: Implement the hero.** With a current lesson, the caption is `today_current`. With a next lesson on any day, the caption is the new `today_next_class`: "Next class, %1$s", "Następna lekcja, %1$s", "Наступний урок, %1$s". Under it, the subject in `displaySmall`, ExtraBold, `primary`, two lines at most, then time and room at `titleMedium`. With nothing next, show `today_finished` or `today_no_lessons`. Remove `today_next`, `NextSchoolDay` and `NoLessonHero`.
- [ ] **Step 5: Implement the list.** Replace the outer `LazyColumn` with a `Column` of hero, chips and `ViewSwitchContent(chip?.ordinal ?: -1, Modifier.weight(1f))`, with a `LazyColumn` inside for that chip's rows and the bottom padding. Test rows: `titleColor = testTypeColor(exam.type)`, subtitle `"${shortDate(deadline)} - $description"`, or just the date if blank. Grade rows: `"${date} - $columnName"`. The New grades view starts with a right-aligned `TextButton`, `today_mark_all_read`: "Mark all read", "Oznacz wszystkie jako przeczytane", "Позначити всі як прочитані". `HomeShell` wires it to `MarkGradesRead(state.today.newGrades.map { it.id })`.
- [ ] **Step 6: Run the tests**

Run: `./gradlew :app:connectedQaAndroidTest`
Expected: PASS

- [ ] **Step 7: Commit**

```bash
git add app
git commit -m "Rebuild the Today header and sliding chip lists"
```

### Task 8: Timetable changes

**Files:**
- Modify: `ui/format/Formatters.kt`, `ui/timetable/TimetableScreen.kt`, `ui/today/TodayScreen.kt`, `ui/details/LessonDetails.kt`, `res/values*/strings.xml`
- Create: `ui/timetable/LessonTint.kt`
- Test: `app/src/test/.../ui/timetable/LessonTintTest.kt`, `TimetableScreenTest.kt`

**Interfaces:**
- Consumes: `plannedSubject`, `tripName`, the `GroupRow` colour parameters. A lesson with `tripName` shows that name as its title with no strikethrough, status line or tint.
- Produces:
  - `enum class LessonTint { None, Cancelled, Changed }`
  - `fun lessonTint(lesson: LessonEntity, isComplete: Boolean): LessonTint`
  - `lessonStatusLine(lesson: LessonEntity, isComplete: Boolean = false): String?`
  - `LessonDetails.replaced: String?`

- [ ] **Step 1: Write the failing tests** in `LessonTintTest`: Cancelled and Moved give their tint regardless of `isComplete`. Substituted, MovedHere and Changed give `Changed` when upcoming and `None` when complete. Planned gives `None`. Device: `finishedSubstitutionHasNoStatusLine`, `upcomingSubstitutionNamesThePlannedLesson`, `substitutionWithUnknownPlanSaysSubstitution`.
- [ ] **Step 2: Run them**

Run: `./gradlew :app:testDebugUnitTest --tests "*LessonTintTest"`
Expected: FAIL

- [ ] **Step 3: Implement.** Cancelled uses `errorContainer` with `error` status text. Changed uses `tokens.changeContainer` with `tokens.onChangeContainer`. New strings: `lesson_substituted_for` "Substitution for %1$s", "Zastępstwo za %1$s", "Заміна замість %1$s". `lesson_replaced` "Replaced %1$s", "Zamiast %1$s", "Замість %1$s". Show `lesson_replaced` in the sheet when `replaced != null`. Today's change rows pass `isComplete = false`.
- [ ] **Step 4: Run the tests**, Expected: PASS.
- [ ] **Step 5: Commit**

```bash
git add app
git commit -m "Tint changed lessons and name what they replace"
```

### Task 9: Attendance and Tests

**Files:**
- Modify: `ui/attendance/AttendanceYear.kt`, `ui/tests/TestsScreen.kt`, `res/values-uk/strings.xml`
- Delete: `ui/components/CountUpNumber.kt`
- Test: `AttendanceScreenTest.kt`, `TestsScreenTest.kt`

**Interfaces:**
- Consumes: `PageHeading`, `testTypeColor`.

- [ ] **Step 1: Write the failing device tests.** `yearHeadingShowsCaptionAboveTheFigure` compares the two nodes' tops. `tripRowShowsItsName`: a day whose lessons have `tripName` and no attendance rows shows the name with the present icon. Unit test in `AttendanceUiStateTest`: `tripRowsDontCountTowardsTotals`, and `realAttendanceRowWinsOverATrip` for the same slot.
- [ ] **Step 2: Run them**, Expected: FAIL.
- [ ] **Step 3: Implement.** `YearHero` becomes `PageHeading(attendance_caption, formatted percent)`. Test rows use `titleColor = testTypeColor(exam.type)` and subtitle `exam.description`, since the type is in the sheet. Set `attendance_status_excused` in `values-uk` to "Виправдано". `attendanceUiState` adds a display-only row with status Present for each `tripName` lesson whose day and position have no real row; these rows never enter percentages or counts. `SampleData` gets one trip lesson so the screen can be tested.
- [ ] **Step 4: Run the tests**, Expected: PASS.
- [ ] **Step 5: Commit**

```bash
git add app vulcan-data
git commit -m "Match the Attendance heading and colour Tests by type"
```

### Task 10: Calendar details

**Files:**
- Modify: `ui/calendar/MorphingCalendar.kt`, `ui/calendar/CalendarLogic.kt`, `ui/calendar/CalendarPage.kt`, `ui/tests/TestsScreen.kt`
- Test: `CalendarLogicTest.kt`, `MorphingCalendarTest.kt`

**Interfaces:**
- Consumes: `AppSpring.handle()`.
- Produces:
  - `MorphingCalendar(..., pickDays: Boolean = true)` and `CalendarPage(..., pickDays: Boolean = true)`
  - `fun handleResponse(pull: Float): Float`, which is `pull^1.6` on 0..1
  - `fun handlePull(expansion: Float): Float`, its inverse

- [ ] **Step 1: Write the failing tests.**
  - `handleResponse(0f) == 0f`, `handleResponse(1f) == 1f`, `handleResponse(0.5f) < 0.5f`, and `handlePull(handleResponse(x))` is `x` within 0.001 for five values.
  - Device: `daysAreNotTappableWithoutPicking`: with `pickDays = false`, tapping a day leaves `selected` alone and no node is selected. `arrowsStillMoveWeeksWithoutPicking`.
- [ ] **Step 2: Run them**

Run: `./gradlew :app:testDebugUnitTest --tests "*CalendarLogicTest"`
Expected: FAIL

- [ ] **Step 3: Implement the day picker option.** With `pickDays = false`, `Day` isn't clickable, `isSelected` is false, and the header's Today button shows only when `weekOf(state.selected)` isn't this week. `TestsScreen` passes false.
- [ ] **Step 4: Implement the circle.** Replace the `if (isSelected)` box with `AnimatedVisibility(fadeIn(defaultEffectsSpec) + scaleIn(defaultSpatialSpec, initialScale = 0.6f), fadeOut(fastEffectsSpec) + scaleOut(fastSpatialSpec, targetScale = 0.6f))`, and animate the text colour with `animateColorAsState`.
- [ ] **Step 5: Implement the handle.** Hold the finger's `pull` in a local float, set from `handlePull(expansion)` in `onDragStarted`. Each delta adds `delta / travel` to `pull`, then calls `state.drag(handleResponse(pull))`. Settling and tapping use `AppSpring.handle()`.
- [ ] **Step 6: Implement the month header.** Offset the month `Text` with `graphicsLayer { translationX = expansion * MonthInset.toPx() }`, `MonthInset = 16.dp`, so the name clears the rounded corner as the sheet opens.
- [ ] **Step 7: Run the tests**, Expected: PASS. Then have the user try the handle on the Pixel and tune `AppSpring.handle` and the 1.6 exponent to their liking.
- [ ] **Step 8: Commit**

```bash
git add app
git commit -m "Refine the calendar's days, handle and month header"
```

### Task 11: Calendar moves like a page

**Files:**
- Modify: `ui/calendar/MorphingCalendar.kt`, `ui/calendar/CalendarPage.kt`
- Test: `MorphingCalendarTest.kt`, `CalendarLogicTest.kt`

**Interfaces:**
- Consumes: `CalendarPage`'s `pager`.
- Produces: `MorphingCalendar(..., weekOffset: (() -> Float)? = null)`, and `fun pagerWeekOffset(currentPage: Int, offset: Float, selectedPage: Int): Float`, clamped to -1..1.

- [ ] **Step 1: Write the failing tests.** `pagerWeekOffset(5, 0.25f, 5) == 0.25f`, `pagerWeekOffset(9, 0f, 5) == 1f`, `pagerWeekOffset(1, 0f, 5) == -1f`. Device: `neighbourWeekIsDrawnWhileSliding`: during a held drag, days of both weeks are displayed side by side.
- [ ] **Step 2: Run them**, Expected: FAIL.
- [ ] **Step 3: Implement the panels.** `Grid` draws the current content plus, only while the offset isn't 0, the neighbouring week (closed) or month (open) one full width to each side. Remove `SLIDE_FRACTION` and the alpha fade. The slide uses `defaultSpatialSpec`, the same as the pager, not `fastSpatialSpec`.
- [ ] **Step 4: Follow the finger.** The horizontal `draggable` writes `slide` directly as `-delta / width`. On release past `SwipeThreshold`, it changes the week or month and continues from `slide + direction`, so nothing jumps. Below the threshold, it springs back to 0.
- [ ] **Step 5: Follow the page.** With `CalendarPaging.Week`, `CalendarPage` passes `weekOffset`, built from `pagerWeekOffset`. While it's non-null and the calendar is closed, `Grid` uses it and the `LaunchedEffect` skips its own slide.
- [ ] **Step 6: Run the tests**, Expected: PASS. Run a non-debuggable build and check calendar drag jank stays under 5%.
- [ ] **Step 7: Commit**

```bash
git add app
git commit -m "Slide the calendar like the pages under it"
```

### Task 12: View switch and nav bar

**Files:**
- Modify: `ui/components/ViewSwitch.kt`, `ui/components/FloatingControls.kt`
- Test: `app/src/test/.../ui/components/NavPillTest.kt`

**Interfaces:**
- Consumes: `AppSpring.view()`, `AppSpring.nav()`.
- Produces: `internal fun tabCloseness(position: Float, index: Int): Float`

- [ ] **Step 1: Reproduce the snap** using superpowers:systematic-debugging. Screen-record the switch on the Pixel, or step through frames, and confirm the cause. The first suspect is overshoot past the edge being cut by `clip(CircleShape)` on the pill and `clipToBounds` on the content, then springing back. Write down what the frames show before changing anything.
- [ ] **Step 2: Write the failing tests.** `tabCloseness(2f, 2) == 1f`, `tabCloseness(3f, 2) == 0f`, `tabCloseness(2.5f, 2) == 0.5f`, and `tabCloseness(2.25f, 2) > 0.75f`, so it eases rather than falling in a straight line.
- [ ] **Step 3: Run them**

Run: `./gradlew :app:testDebugUnitTest --tests "*NavPillTest"`
Expected: FAIL

- [ ] **Step 4: Fix the switch.** Use `AppSpring.view()` for the pill, the `position` value, and both slides in `ViewSwitchContent`, so they move as one, or apply what Step 1 found instead.
- [ ] **Step 5: Fix the nav bar.** `tabCloseness` is a smoothstep of `1 - abs(position - index)`. Use `AppSpring.nav()` for `position` and `selection`. In `NavPillTab`, use the same spatial spec for expand and shrink, because the mismatch ends the width change early. Keep the clamp in `settled`, and confirm on the phone that it doesn't cut overshoot at the first and last tabs. If it does, lower `nav`'s overshoot.
- [ ] **Step 6: Run the tests**, Expected: PASS. Have the user judge both on the Pixel and tune `AppSpring`.
- [ ] **Step 7: Commit**

```bash
git add app
git commit -m "Fix the switch snap and ease the nav bar"
```

### Task 13: Check it all on the phone

**Files:**
- Modify: `docs/superpowers/specs/2026-11-01-screens-review-design.md` only if a value changed during tuning, plus memory files outside the repo

- [ ] **Step 1: Run everything**

Run: `./gradlew :app:testDebugUnitTest :vulcan-data:testDebugUnitTest :vulcan-data:connectedDebugAndroidTest :app:connectedQaAndroidTest`
Expected: all PASS

- [ ] **Step 2: Confirm the upgrade.** Run `./gradlew :app:installDebug` over the real account. Expected: still paired, data intact, and all sync domains succeed.
- [ ] **Step 3: Compare with VULCAN on real data.** Term results list the same subjects, 30 Oct shows the trip, and Monday's cancelled lessons are red and skipped by Next class. No invented grades appear.
- [ ] **Step 4: Check the variations.** Dark and light, the three languages, 1.3× text, glass off.
- [ ] **Step 5: Check smoothness and rules.** Measure jank on a non-debuggable build, under 5%. Grep the diff for `tween(` and for hex colours outside `ui/theme`: none.
- [ ] **Step 6: Commit** any fixes with a message naming what they fix.
