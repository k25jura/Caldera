# Shared Components Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace filled tiles with bare glyphs, and add a morphing calendar, a frosted page menu and a pill dropdown, used on today's screens.

**Architecture:** A `PageOverlay` layer in `PageScaffold` hosts everything floating, because Compose popups cannot blur through Haze. `GlassMenu` is shared by navigation and dropdowns, and the calendar's layout logic is plain tested functions under one `Animatable`-driven composable.

**Tech Stack:** Kotlin 2.4.21, Compose BOM 2026.09.00, Material3 1.5.0-beta02, Haze 2.0.1, Navigation 3 1.2.0.

**Spec:** `docs/superpowers/specs/2026-10-31-shared-components-design.md`

## Global Constraints

- Work on `shared-components`, which carries the unmerged group filter from PR #3. Commit per task. Do not push until asked. Run `gh pr view <n> --json state` before pushing to any PR's branch.
- Commit messages end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Only commit after the task's tests pass.
- No `tween()` in app code: every animation comes from `MaterialTheme.motionScheme`. No hex colours outside `ui/theme`. No user-visible text outside `strings.xml`, and new strings go in `values`, `values-pl` and `values-uk`.
- Only `GlassSurface` draws blur. Glass never sits inside the content it blurs.
- Composables take `(state, onEvent)`, with `Modifier` as the first optional parameter.
- Never read `live-test.properties`. Never print real grades, names or row contents. Screenshots of real data only where a task says so.
- Before Task 1 is finished, never run `AppNavigationTest` or a `connected*AndroidTest` on `:app`, because they wipe the pairing. After it, `:app:connectedQaAndroidTest` is the device test command.
- Do not change the phone's system settings. Ask the user before a run that needs the screen unlocked. `No compose hierarchies found` means the phone locked.
- JVM suite: `./gradlew :vulcan-hebe:test :vulcan-data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --console=plain`.

## Review Focus

1. Switching tabs, or the app going to the background, with the calendar or a menu open: nothing stays stuck on screen. Covered in Tasks 3 and 6.
2. Choosing a language recreates the Activity while the menu is closing: no crash, and the page stays. Covered in Task 4.
3. A long value at 1.3× text, such as "Українська": the row title stays readable and the pill stays in the row. Covered in Task 4.
4. Teacher colours that are white or black, in both light and dark themes: still readable. Covered in Task 2.
5. Months of four, five and six rows, and a selected day in the first or last row: the morph stays aligned and nothing clips. Covered in Task 6.

---

### Task 1: QA build for device tests

**Files:**
- Modify: `app/build.gradle.kts`, `vulcan-data/build.gradle.kts` if the variant does not resolve
- Modify: `app/src/androidTest/kotlin/io/github/expressivevulcan/ui/navigation/AppNavigationTest.kt:22`
- Modify: `docs/run-on-phone.md`, memory `hebe-live-status.md`

**Interfaces:**
- Produces: `./gradlew :app:connectedQaAndroidTest`, on package `io.github.expressivevulcan.qa`.

- [ ] **Step 1:** Add `buildTypes { create("qa") { initWith(getByName("debug")); applicationIdSuffix = ".qa"; matchingFallbacks += "debug" } }` and `testBuildType = "qa"`. Move `debugImplementation` test-manifest and tooling dependencies so `qa` gets them (`qaImplementation`).
- [ ] **Step 2: Ask the user to unlock the phone, then run** `./gradlew :app:connectedQaAndroidTest --console=plain`. Expected: BUILD SUCCESSFUL, including `AppNavigationTest`.
- [ ] **Step 3: Confirm the real app is untouched.** Run `adb shell pm list packages | grep expressivevulcan` and `adb shell run-as io.github.expressivevulcan ls -l databases`. Expected: the real package is present, and `vulcan.db` has a timestamp from before the run.
- [ ] **Step 4:** Update the `AppNavigationTest` comment, `docs/run-on-phone.md` and the memory note.
- [ ] **Step 5: Commit** with message `Run device tests on a separate QA build`.

---

### Task 2: Bare glyphs

**Files:**
- Create: `app/src/main/kotlin/io/github/expressivevulcan/ui/components/Glyphs.kt`
- Create: `app/src/main/kotlin/io/github/expressivevulcan/ui/theme/ReadableColor.kt`
- Modify: `ui/components/Tiles.kt` (keep only `SectionLabel`), `ui/theme/Tokens.kt` (drop `lowGradeContainer`, `onLowGrade`), `ui/grades/GradesUiState.kt` (drop `gradeTone`), `ui/grades/GradesScreen.kt`, `ui/today/TodayScreen.kt`, `ui/timetable/TimetableScreen.kt`, `ui/attendance/AttendanceScreen.kt`, `ui/account/AccountScreen.kt`, `ui/settings/SettingsScreen.kt`
- Test: `app/src/test/kotlin/io/github/expressivevulcan/ui/theme/ReadableColorTest.kt`, `app/src/test/kotlin/.../ui/grades/GradesUiStateTest.kt`, `app/src/androidTest/kotlin/.../ui/grades/GradesScreenTest.kt`

**Interfaces:**
- Produces: `enum class GlyphTone { Primary, Error }`
- Produces: `RowIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier, tone: GlyphTone = GlyphTone.Primary)`, 28dp.
- Produces: `RowNumber(text: String, modifier: Modifier = Modifier, tone: GlyphTone = GlyphTone.Primary)`, 30dp wide, `headlineSmall` at `FontWeight.SemiBold`.
- Produces: `GradeGlyph(content: String, color: Int?, modifier: Modifier = Modifier, small: Boolean = false)`, one line, `widthIn(max = 64.dp)`, ellipsis.
- Produces: `fun readableOn(color: Color, background: Color, text: Color, minContrast: Float = 3f): Color`, and `fun gradeColor(rgb: Int): Color`.

- [ ] **Step 1: Write the failing tests** in `ReadableColorTest`, using a local WCAG contrast helper:

```kotlin
@Test fun `a readable colour is kept`() =
    assertEquals(mid, readableOn(mid, darkSurface, lightText))
@Test fun `a dark colour on a dark surface is lightened to 3 to 1`() =
    assertTrue(contrast(readableOn(Color.Black, darkSurface, lightText), darkSurface) >= 3f)
@Test fun `white on a light surface is darkened to 3 to 1`() =
    assertTrue(contrast(readableOn(Color.White, lightSurface, darkText), lightSurface) >= 3f)
@Test fun `gradeColor makes the server's rgb opaque`() =
    assertEquals(1f, gradeColor(0xF04C4C).alpha)
```

- [ ] **Step 2: Run them.** `./gradlew :app:testDebugUnitTest --tests "*ReadableColorTest*" --console=plain`. Expected: compile failure.
- [ ] **Step 3: Implement** `ReadableColor.kt`, stepping `lerp(color, text, t)` from 0 to 1 and returning the first colour that reaches `minContrast`, or `text`.
- [ ] **Step 4: Run them.** Expected: PASS.
- [ ] **Step 5: Add `Glyphs.kt`.** `GradeGlyph` reads `surfaceContainerHigh` and `onSurface` from the scheme, and a null `color` uses `onSurface`.
- [ ] **Step 6: Swap every use.** Timetable rows use `RowNumber(lesson.position.toString(), tone = if (cancelled) Error else Primary)`. Today's Rest of Today does the same. Grades' `ChipRow` and `GradeDetail` use `GradeGlyph`, and the count chip uses `GradeGlyph(..., color = null, small = true)`. Remove `tileCorner`, `CircleTileCorner` and the `IconTile` import in `GradesScreen`. Delete the `gradeTone` tests.
- [ ] **Step 7: Run the JVM suite.** Expected: BUILD SUCCESSFUL. `grep -rn "IconTile\|GradeChip\|TileTone" app/src` finds nothing.
- [ ] **Step 8: Run** `:app:connectedQaAndroidTest`. Expected: BUILD SUCCESSFUL, with `GradesScreenTest` still passing at 1.3× text.
- [ ] **Step 9: Commit** with message `Replace filled tiles with bare glyphs`.

---

### Task 3: Overlay layer and glass menu

**Files:**
- Create: `app/src/main/kotlin/io/github/expressivevulcan/ui/components/PageOverlay.kt`, `ui/components/GlassMenu.kt`
- Modify: `ui/components/PageScaffold.kt`, `tools/fetch_icons.sh`
- Test: `app/src/test/kotlin/.../ui/components/MenuPositionTest.kt`, `app/src/androidTest/kotlin/.../ui/components/GlassMenuTest.kt`

**Interfaces:**
- Produces: `class PageOverlay(val hazeState: HazeState)`, `val LocalPageOverlay: ProvidableCompositionLocal<PageOverlay>`.
- Produces: `@Composable fun PageOverlaySlot(content: @Composable BoxScope.() -> Unit)`. It registers in a `DisposableEffect` through `rememberUpdatedState`, and unregisters on dispose. State must be hoisted to the caller, because the lambda is composed elsewhere.
- Produces: `data class GlassMenuItem(val label: String, val icon: Int? = null, val selected: Boolean = false, val onClick: () -> Unit)`.
- Produces: `@Composable fun GlassMenu(anchor: Rect, onDismiss: () -> Unit, items: List<GlassMenuItem>)`, placed through `PageOverlaySlot`.
- Produces: `fun menuPosition(anchor: IntRect, menu: IntSize, page: IntSize, gap: Int, margin: Int): IntOffset`.
- Produces: icons `more_horiz`, `check`, `assignment`, `chevron_left`, `chevron_right`, added to `tools/fetch_icons.sh` and downloaded.

- [ ] **Step 1: Write the failing tests** in `MenuPositionTest`: `opens below and right-aligned to its anchor`; `opens upwards when there is no room below`; `stays inside the left margin when it is wider than the space`; `stays inside the top margin when it fits neither way`.
- [ ] **Step 2: Run them.** Expected: compile failure.
- [ ] **Step 3: Implement `PageOverlay.kt` and `menuPosition`,** and have `PageScaffold` provide `LocalPageOverlay` and draw the slots after `chrome`, in a full-size `Box`.
- [ ] **Step 4: Run them.** Expected: PASS.
- [ ] **Step 5: Write the failing device tests** in `GlassMenuTest`, inside a `PageScaffold`: `tapping an item runs it and closes`, `tapping outside closes`, `back closes before the page handles it`, `removing the owner removes the menu`.
- [ ] **Step 6: Run them.** `./gradlew :app:connectedQaAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=io.github.expressivevulcan.ui.components.GlassMenuTest" --console=plain`. Expected: compile failure.
- [ ] **Step 7: Implement `GlassMenu`.** A full-size transparent clickable behind it dismisses. `GlassSurface` with a 24dp shape holds the items, each at least 48dp tall, with `Role.MenuItem`-style semantics. It grows with `scale` and `alpha` on the default spatial spring, from a `TransformOrigin` at the anchor's corner. `BackHandler` dismisses.
- [ ] **Step 8: Run them.** Expected: BUILD SUCCESSFUL.
- [ ] **Step 9: Commit** with message `Add page overlay and glass menu`.

---

### Task 4: Pill dropdown

**Files:**
- Create: `app/src/main/kotlin/io/github/expressivevulcan/ui/components/PillDropdown.kt`
- Modify: `ui/settings/SettingsScreen.kt`, `app/src/main/res/values*/strings.xml`
- Test: `app/src/androidTest/kotlin/.../ui/components/PillDropdownTest.kt`, `AppNavigationTest.kt`

**Interfaces:**
- Consumes: `GlassMenu`, `GlassMenuItem`.
- Produces: `data class DropdownOption<T>(val value: T, val label: String)`.
- Produces: `@Composable fun <T> DropdownRow(title: String, selected: T, options: List<DropdownOption<T>>, onSelect: (T) -> Unit, position: RowPosition, modifier: Modifier = Modifier, icon: Int? = null)`, a `GroupRow` with the pill as `trailing`, where tapping anywhere on the row opens the menu.

- [ ] **Step 1: Write the failing tests** in `PillDropdownTest`: `tapping the row opens the menu and marks the current option`; `choosing closes and reports it`; `the chevron's state is exposed as expanded semantics`; at `fontScale = 1.3f` in 360dp with "Українська", assert `title.width >= 110.dp` and `pill.right <= row.right`.
- [ ] **Step 2: Run them.** Expected: compile failure.
- [ ] **Step 3: Implement it.** The pill is `surfaceContainerHighest`, `CircleShape`, with `labelLarge` text and `widthIn(max = 150.dp)`. The chevron rotates with `animateFloatAsState` on `fastSpatialSpec`. `onGloballyPositioned` captures the pill's `boundsInRoot()` as the anchor.
- [ ] **Step 4: Replace `LanguageRow` and `ThemePicker`** with `DropdownRow`, adding Theme as the first row of the appearance group. Add `settings_theme` with icon `ic_palette`, and move wallpaper to `ic_tune` so two rows don't share an icon.
- [ ] **Step 5: Add to `AppNavigationTest`** `choosingALanguageKeepsTheSettingsPage`: open Settings, choose Polski, assert the title is the Polish one, choose English again.
- [ ] **Step 6: Run** `:app:connectedQaAndroidTest`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 7: Commit** with message `Add pill dropdown and use it in Settings`.

---

### Task 5: More button and Tests page

**Files:**
- Create: `app/src/main/kotlin/io/github/expressivevulcan/ui/tests/TestsScreen.kt`, `ui/tests/TestsUiState.kt`
- Modify: `ui/components/FloatingControls.kt`, `ui/home/HomeShell.kt`, `ui/home/HomeViewModel.kt`, `app/src/main/res/values*/strings.xml`
- Test: `app/src/test/kotlin/.../ui/tests/TestsUiStateTest.kt`, `AppNavigationTest.kt`

**Interfaces:**
- Consumes: `GlassMenu`, `RowIcon`, `repository.exams`.
- Produces: `FloatingNavPill(items, selectedIndex: Int?, onSelect, hazeState, modifier)`.
- Produces: `MoreNavButton(selected: NavPillItem?, contentDescription: String, onClick: (Rect) -> Unit, hazeState: HazeState, modifier: Modifier = Modifier)`, 62dp.
- Produces: `data class TestsDay(val date: LocalDate, val exams: List<ExamEntity>)`, `data class TestsUiState(val upcoming: List<TestsDay>, val past: List<TestsDay>)`, `fun testsUiState(exams: List<ExamEntity>, today: LocalDate): TestsUiState`, and `HomeUiState.tests`.
- Produces: `HomeTab.Tests`, with `val isExtra: Boolean` on `HomeTab`.
- Produces: strings `tab_tests`, `action_more_pages`, `tests_empty`, `tests_past`.

- [ ] **Step 1: Write the failing tests** in `TestsUiStateTest`: `a test today is upcoming`; `upcoming runs soonest first`; `past runs newest first`; `tests on one day stay together`.
- [ ] **Step 2: Run them.** Expected: compile failure.
- [ ] **Step 3: Implement `testsUiState`, then `HomeUiState.tests`.** `combine` takes five flows, so nest `exams` beside the account and term.
- [ ] **Step 4: Run them.** Expected: PASS.
- [ ] **Step 5: Add to `AppNavigationTest`** `testsOpensFromTheMoreButton` and `leavingTestsGivesThePillItsSelectionBack`, tapping `text(R.string.action_more_pages)`, then Tests, then asserting `page_title`.
- [ ] **Step 6: Run** that class. Expected: compile failure or FAIL.
- [ ] **Step 7: Implement.** With `selectedIndex == null`, `position` holds the last value and the indicator's alpha animates to 0, while `closeness` animates to 0 through a second spring so widths equalise. `HomeShell` lays the pill and button in a `Row` with a 6dp gap, with `pill.weight(1f)`, and opens `GlassMenu` from the button with `HomeTab.entries.filter { it.isExtra }`. `TestsScreen` uses `SectionLabel` per day and `GroupRow(title = subjectName, subtitle = type and description, leading = RowIcon(ic_assignment))`.
- [ ] **Step 8: Run** `:app:connectedQaAndroidTest`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 9: Commit** with message `Add the more button and a Tests page`.

---

### Task 6: Morphing calendar

**Files:**
- Create: `app/src/main/kotlin/io/github/expressivevulcan/ui/calendar/CalendarLogic.kt`, `ui/calendar/CalendarState.kt`, `ui/calendar/MorphingCalendar.kt`
- Modify: `ui/home/HomeShell.kt`, `app/src/main/res/values*/strings.xml`
- Test: `app/src/test/kotlin/.../ui/calendar/CalendarLogicTest.kt`, `app/src/androidTest/kotlin/.../ui/calendar/MorphingCalendarTest.kt`

**Interfaces:**
- Consumes: `PageOverlaySlot`, `GlassSurface`.
- Produces, in `CalendarLogic.kt`: `fun monthGrid(month: YearMonth): List<List<LocalDate>>`, `fun weekOf(date: LocalDate): List<LocalDate>`, `data class DayMarks(val hasChange: Boolean = false, val hasTest: Boolean = false, val holiday: String? = null)`, `fun dayMarks(lessons: List<LessonEntity>, exams: List<ExamEntity>, daysOff: List<DayOffEntity>): Map<LocalDate, DayMarks>`, `fun morphRowY(row: Int, selectedRow: Int, rowHeight: Float, fraction: Float): Float`, `fun schoolYear(account: AccountEntity, terms: List<PeriodEntity>, today: LocalDate): ClosedRange<LocalDate>`.
- Produces: `@Stable class CalendarState` with `selected: LocalDate`, `shownMonth: YearMonth`, `isOpen: Boolean`, `fun select(date)`, `suspend fun open()`, `suspend fun close()`, and `@Composable fun rememberCalendarState(initial: LocalDate): CalendarState`, surviving recreation with a `Saver`.
- Produces: `@Composable fun MorphingCalendar(state: CalendarState, marks: Map<LocalDate, DayMarks>, range: ClosedRange<LocalDate>, today: LocalDate, onMonthShown: (YearMonth) -> Unit, modifier: Modifier = Modifier)`, placed through `PageOverlaySlot`.
- Produces: `val CalendarClosedHeight: Dp`, which the page reserves: month header plus weekday names, one 48dp row and the handle.
- Produces: `val LocalTabAlpha: ProvidableCompositionLocal<Float>`, set by `HomeShell` from the `AnimatedContent` transition, so the overlay fades with its tab.
- Produces: strings `calendar_today`, `calendar_previous_month`, `calendar_next_month`, `calendar_open`, `calendar_close`, `calendar_change`, `calendar_test`.

- [ ] **Step 1: Write the failing tests** in `CalendarLogicTest`:

```kotlin
@Test fun `a month starting on Monday with 28 days has four rows`() =
    assertEquals(4, monthGrid(YearMonth.of(2027, 2)).size)
@Test fun `a month running over six weeks has six rows`() =
    assertEquals(6, monthGrid(YearMonth.of(2026, 8)).size)
@Test fun `every row starts on Monday`()
@Test fun `the first row reaches back into the previous month`()
@Test fun `the week crosses a year end`() =
    assertEquals(LocalDate.of(2027, 1, 3), weekOf(LocalDate.of(2026, 12, 30)).last())
@Test fun `a planned lesson marks nothing`()
@Test fun `a cancelled lesson marks a change`()
@Test fun `a test marks its deadline`()
@Test fun `a holiday marks every day it spans`()
@Test fun `closed puts the selected row at the top`() =
    assertEquals(0f, morphRowY(3, 3, 48f, 0f))
@Test fun `open puts each row at its own place`() =
    assertEquals(144f, morphRowY(3, 3, 48f, 1f))
@Test fun `the school year comes from the journal, then terms, then six months either way`()
```

- [ ] **Step 2: Run them.** Expected: compile failure.
- [ ] **Step 3: Implement `CalendarLogic.kt`.** `morphRowY` is `(row - (1 - fraction) * selectedRow) * rowHeight`.
- [ ] **Step 4: Run them.** Expected: PASS.
- [ ] **Step 5: Write the failing device tests** in `MorphingCalendarTest`, inside a `PageScaffold` with a list behind: `dragging the handle down opens the month`; `tapping the handle opens it`; `picking a day selects it and closes`; `tapping outside closes`; `back closes`; `swiping sideways when closed moves a week`; `swiping sideways when open moves a month`; `the arrows stop at the range ends`; `Today appears only when another day is selected`; `a holiday is named in the open sheet`; `a day's description includes its holiday and test`; `a selected day in the last row stays aligned when closing, for 4, 5 and 6 row months`; `leaving the composition removes the sheet`; `recreation keeps the selected day`; at `fontScale = 1.3f` in 360dp, `nothing clips`.
- [ ] **Step 6: Run them.** Expected: compile failure.
- [ ] **Step 7: Implement `MorphingCalendar`.**
  - `expansion = Animatable(0f)`, updated by `snapTo` while dragging, then `animateTo` with `motionScheme.defaultSpatialSpec()`. It opens past 0.5 or on a downward fling.
  - Rows lay out in a clipped custom `Layout`, at `morphRowY`, with the other rows' alpha at `f` and the height a `lerp` from closed to open.
  - A `GlassSurface` sits behind in a `Box` with `graphicsLayer { alpha = f }`, its shape's corners a `lerp` from 0 to 30dp, and it is not composed at `f == 0f`. Blur radius never changes.
  - While open, a transparent clickable behind closes, and `BackHandler` closes.
  - Sideways gestures use `Modifier.draggable` with a threshold, and the grid slides through `AnimatedContent` on the default spatial spring.
  - Names use `DayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, locale)` and `DateTimeFormatter.ofPattern("LLLL yyyy", locale)`.
  - `HomeShell` provides `LocalTabAlpha`, applied with `graphicsLayer`.
- [ ] **Step 8: Run them.** Expected: BUILD SUCCESSFUL.
- [ ] **Step 9: Commit** with message `Add the morphing calendar`.

---

### Task 7: Timetable on the calendar

**Files:**
- Modify: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/VulcanRepository.kt`, `data/AccountSync.kt`, `data/SampleData.kt`
- Modify: `ui/timetable/TimetableUiState.kt`, `ui/timetable/TimetableScreen.kt`, `ui/home/HomeViewModel.kt`, `ui/home/HomeShell.kt`, `app/src/main/res/values*/strings.xml`
- Test: `vulcan-data/src/androidTest/.../VulcanRepositoryTest.kt`, `app/src/test/kotlin/.../ui/timetable/TimetableUiStateTest.kt`, `app/src/androidTest/kotlin/.../ui/timetable/TimetableScreenTest.kt`

**Interfaces:**
- Consumes: `MorphingCalendar`, `CalendarState`, `CalendarClosedHeight`, `dayMarks`, `schoolYear`, `RowNumber`.
- Produces: `suspend fun ensureMonth(month: YearMonth): Boolean`, true for sample data, and `AccountSync.loadMonth` returning whether lessons loaded.
- Produces: `sealed interface TimetablePage { data class Lessons(val lessons: List<LessonEntity>); data class Holiday(val name: String); data object NoLessons; data object Loading; data object NotLoaded }`.
- Produces: `data class TimetableUiState(val range: ClosedRange<LocalDate>, val initialDate: LocalDate, val today: LocalDate, val marks: Map<LocalDate, DayMarks>, val days: Map<LocalDate, List<LessonEntity>>, val monthsLoaded: Set<YearMonth>, val monthsFailed: Set<YearMonth>)` and `fun TimetableUiState.pageFor(date: LocalDate): TimetablePage`.
- Produces: `HomeEvent.ShowMonth(val month: YearMonth)`.
- Produces: strings `timetable_no_lessons`, `timetable_month_failed`.

`pageFor` order: lessons, then holiday, then failed month, then loaded month as `NoLessons`, otherwise `Loading`. `Loading` is not in the spec's table: without it, a month being fetched would flash "No lessons".

- [ ] **Step 1: Write the failing test** in `VulcanRepositoryTest`: `ensureMonthReportsWhetherItWorked`, true when answered, false when `timetableAnswer` throws, true for sample data.
- [ ] **Step 2: Run it.** `./gradlew :vulcan-data:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=io.github.expressivevulcan.data.VulcanRepositoryTest" --console=plain`. Expected: compile failure.
- [ ] **Step 3: Change `ensureMonth` and `loadMonth`.** Run it again. Expected: BUILD SUCCESSFUL.
- [ ] **Step 4: Write the failing tests** in `TimetableUiStateTest`: one for each `pageFor` result; `lessons win over a holiday`; `a holiday wins over a failed month`; `it opens on the next day with lessons`; `with no lessons ahead it opens today`. Replace the old `timetableUiState` tests.
- [ ] **Step 5: Run them.** Expected: compile failure.
- [ ] **Step 6: Implement** the state and `pageFor`.
- [ ] **Step 7: Run them.** Expected: PASS.
- [ ] **Step 8: Wire `HomeViewModel`.** `lessons` now reads the whole `range`, and Today gets only the fortnight it reads today. `ShowMonth` calls `ensureMonth` once per month, recording it in `monthsLoaded` or `monthsFailed`. `Refresh` clears both sets, then re-fetches the shown month.
- [ ] **Step 9: Rewrite `TimetableScreen`.** Keep the `HorizontalPager`, over `range`, with its page tied both ways to `CalendarState.selected`. The pager's top padding adds `CalendarClosedHeight`, and it clips, so nothing shows behind the week row. Keep the saved opening date so midnight still moves the page. The `TimetableScreenTest` midnight test passes unchanged apart from the state's new shape.
- [ ] **Step 10: Add to `TimetableScreenTest`:** `a holiday page shows its name`, `a failed month says so`, `swiping the list moves the calendar`, `picking a day moves the list`.
- [ ] **Step 11:** Add a day off to `SampleData` inside the shown fortnight's month.
- [ ] **Step 12: Run** the JVM suite and `:app:connectedQaAndroidTest`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 13: Commit** with message `Put Timetable on the calendar`.

---

### Task 8: Verify and record

**Files:**
- Modify: `README.md` if it describes the navigation, `docs/superpowers/specs/2026-10-31-shared-components-design.md` if a ruling changed it

- [ ] **Step 1: Check the rules.** `grep -rn "tween(" app/src/main` and a search for hex colours outside `ui/theme`. Expected: nothing.
- [ ] **Step 2: Measure.** On the `qa` build with sample data, open Timetable, run `adb shell dumpsys gfxinfo io.github.expressivevulcan.qa reset`, drag the calendar open and closed ten times, then read `dumpsys gfxinfo`. Expected: under 5% janky frames.
- [ ] **Step 3: Check by screenshot on the `qa` build** Today, Grades, Timetable open and closed, Tests, Settings with a menu open, in dark and light, and in all three languages. Glass off once.
- [ ] **Step 4: Ask the user to connect and unlock the phone, then install over the real app** with `adb install -r -t app/build/outputs/apk/debug/app-debug.apk`. Open Timetable, go to a month outside the fortnight, and confirm it loads. Check by screenshot, then by a counts-only `sync_status` check that nothing failed.
- [ ] **Step 5: Commit** any docs changes with message `Record the shared components check`.
