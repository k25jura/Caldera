# Expressive Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the preview UI in `:app` with the Material 3 Expressive design, with frosted floating controls, spring motion, Today, Account and Settings pages, and three languages.

**Architecture:** `:app` is reorganised by feature on top of the unchanged Milestone 2 repository. A small design system in `ui/theme` and `ui/components` owns fonts, tokens, glass and rows, so screens stay plain `(state, onEvent)` composables. Screen state is built by pure Kotlin functions tested on the JVM.

**Tech Stack:** Kotlin 2.4.21, Compose BOM 2026.09.00, Material3 1.5.0-beta02, Haze 2.0.1, Navigation 3 1.2.0, AppCompat 1.8.0, DataStore Preferences 1.3.0.

**Spec:** `docs/superpowers/specs/2026-10-30-expressive-redesign-design.md`

## Global Constraints

- Work on a new branch `expressive-redesign`, cut from `milestone-2`. Commit per task. Do not push until the final task.
- No `tween()` in app code. Every animation is a spring from `MotionScheme.expressive()`.
- Composables take `(state, onEvent)` with `Modifier` as the first optional parameter.
- No hex colours outside `ui/theme`. No user-visible text outside `strings.xml`.
- Only `GlassSurface` draws blur, and only floating controls use it. The Haze source is never a parent of glass.
- Icons are 24dp in tiles and bars. Group corners 24dp outer and 7dp inner, 3dp gaps, tiles 42dp with 14dp corners, rows at least 66dp, screen margin 14dp.
- minSdk stays 26. Glass and wallpaper colours need Android 12.
- Never read `live-test.properties`, and never print real grades. Device checks use sample data until the final step.
- Commit messages end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. Signing out while a sync runs must not leave rows behind. Covered in Task 1.
2. Leaving the app open past a lesson or past midnight must not leave Today stale. Covered in Tasks 5 and 6.
3. Non-numeric grades such as `+`, `-`, `nb` and zero-weight grades must appear but not skew averages. Covered in Task 5.
4. A subject with many grades, a long name, or text at 1.3 scale must not overflow its row. Covered in Tasks 5 and 7.
5. Changing language recreates the Activity and must keep the current page and tab. Covered in Tasks 3 and 6.

---

### Task 1: Make sign-out safe during a sync

**Files:**
- Modify: `vulcan-data/src/main/kotlin/io/github/expressivevulcan/data/VulcanRepository.kt`
- Test: `vulcan-data/src/androidTest/kotlin/io/github/expressivevulcan/data/VulcanRepositoryTest.kt`

**Interfaces:**
- Produces: `signOut()` and `pair()` wait for a running sync. Signatures are unchanged.

- [ ] **Step 1:** Create the branch: `git switch -c expressive-redesign`.
- [ ] **Step 2: Write the failing test** `signingOutDuringASyncLeavesNoRows`: hold `gradesAnswer` on a `CompletableDeferred` that returns one grade, start `sync()` in `async`, await entry, start `signOut()` in a second `async`, complete the gate, await both, then assert `gradeIds()` and `repository.syncStatus.first()` are empty.
- [ ] **Step 3: Run it.** `./gradlew :vulcan-data:connectedDebugAndroidTest` fails because the grade row survives.
- [ ] **Step 4: Fix it.** Run the clearing in `signOut()` and the replace in `pair()` under `syncLock.withLock`. `sync()` keeps `tryLock`.
- [ ] **Step 5: Run it.** All 20 repository tests pass.
- [ ] **Step 6: Commit.**

### Task 2: Theme foundation and fonts

**Files:**
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Create: `tools/subset_fonts.py`, `app/src/main/res/font/app_sans_latin.ttf`, `app/src/main/res/font/app_sans_cyrillic.ttf`, `app/src/main/res/raw/font_license.txt`
- Create: `app/src/main/kotlin/io/github/expressivevulcan/ui/theme/AppFonts.kt`, `Type.kt`, `Tokens.kt`
- Modify: `app/src/main/kotlin/io/github/expressivevulcan/ui/theme/Theme.kt`
- Test: `app/src/test/kotlin/io/github/expressivevulcan/ui/theme/AppFontsTest.kt`

**Interfaces:**
- Produces: `enum class AppFont { Latin, Cyrillic }`, `fun appFontFor(languageTag: String): AppFont`, `fun appFontFamily(font: AppFont): FontFamily`, `fun appTypography(family: FontFamily): Typography`.
- Produces: `@Immutable data class AppTokens(val lowGradeContainer: Color, val onLowGrade: Color, val ambientGlow: Color, val pageBackground: Color)`, `val LocalAppTokens`, a `staticCompositionLocalOf`.
- Produces: `fun ExpressiveVulcanTheme(themeMode: ThemeMode, wallpaperColors: Boolean, languageTag: String, content: @Composable () -> Unit)`. `ThemeMode` comes from Task 3, so this task's version takes `darkTheme: Boolean` and Task 3 changes it.

- [ ] **Step 1: Add dependencies.** Material3 pinned to 1.5.0-beta02 with an explicit version, `dev.chrisbanes.haze:haze` 2.0.1, `androidx.navigation3:navigation3-ui` and `-runtime` 1.2.0, `androidx.appcompat:appcompat` 1.8.0, `androidx.datastore:datastore-preferences` 1.3.0, `androidx.compose.ui:ui-test-junit4` and `ui-test-manifest` from the BOM, and the serialization plugin for `:app`. Compile the existing app with `./gradlew :app:assembleDebug`; it passes.
- [ ] **Step 2: Write the failing test** `AppFontsTest`: `appFontFor("uk")` and `"uk-UA"` give `Cyrillic`. `"en"`, `"pl"`, `"de"` and `""` give `Latin`.
- [ ] **Step 3: Run it.** `./gradlew :app:testDebugUnitTest --tests '*AppFontsTest*'` fails to compile.
- [ ] **Step 4: Write `tools/subset_fonts.py`.** It takes the two source TTFs as arguments. With fontTools `instancer`, pin every axis except `wght` to its default and limit `wght` to 400:800. Subset the Latin file to U+0020-024F, U+2000-206F, U+20AC, and the Cyrillic file to those plus U+0400-052F. Install fonttools in a venv in the scratchpad, download sources and `OFL.txt` from `github.com/google/fonts` `ofl/googlesansflex` and `ofl/googlesans` into their own new folders, and run the script from outside them.
- [ ] **Step 5: Verify the fonts.** Each output is under 1 MB. A fontTools check confirms `ą ę ł ń ó ś ź ż` in both, and `і ї є ґ` in the Cyrillic file.
- [ ] **Step 6: Implement `AppFonts.kt`, `Type.kt`, `Tokens.kt` and `Theme.kt`.** `appFontFamily` uses `Font(resId, weight, variationSettings = FontVariation.Settings(FontVariation.weight(n)))` for 400, 500, 600, 700 and 800. `appTypography` sets the family on every style, weight 800 with tabular figures (`fontFeatureSettings = "tnum"`) on `displayMedium` and `headlineLarge`. `Theme.kt` calls `MaterialExpressiveTheme(colorScheme, MotionScheme.expressive(), typography = ...)` and provides `LocalAppTokens`. Combine the two `OFL.txt` files into `font_license.txt`.
- [ ] **Step 7: Run.** `./gradlew :app:testDebugUnitTest` passes, and the old UI still installs and opens on the Pixel in the new font.
- [ ] **Step 8: Commit.**

### Task 3: Settings and language

**Files:**
- Create: `app/src/main/kotlin/io/github/expressivevulcan/data/SettingsRepository.kt`, `ui/settings/AppLanguage.kt`, `app/src/main/res/xml/locales_config.xml`
- Modify: `ExpressiveVulcanApp.kt`, `MainActivity.kt`, `AndroidManifest.xml`, `ui/theme/Theme.kt`
- Test: `app/src/test/kotlin/io/github/expressivevulcan/data/SettingsRepositoryTest.kt`

**Interfaces:**
- Produces: `enum class ThemeMode { System, Light, Dark }`, `data class AppSettings(val themeMode: ThemeMode = ThemeMode.System, val wallpaperColors: Boolean = true, val frostedGlass: Boolean = true, val syncOnOpen: Boolean = true)`.
- Produces: `class SettingsRepository(dataStore: DataStore<Preferences>)` with `val settings: Flow<AppSettings>` and `suspend fun update(transform: (AppSettings) -> AppSettings)`.
- Produces: `enum class AppLanguage(val tag: String?) { System(null), English("en"), Polish("pl"), Ukrainian("uk") }`, `fun AppLanguage.apply()`, `fun currentAppLanguage(): AppLanguage`.
- Produces: `AppContainer.settings: SettingsRepository`.

- [ ] **Step 1: Write the failing tests:** `defaults match the spec`, `each setting persists`, and `an unknown stored theme falls back to System`, using `PreferenceDataStoreFactory.create` on a temp file.
- [ ] **Step 2: Run them.** They fail to compile.
- [ ] **Step 3: Implement `SettingsRepository`,** storing `themeMode` by name.
- [ ] **Step 4: Run them.** They pass.
- [ ] **Step 5: Wire it up.** `MainActivity` extends `AppCompatActivity` with an `AppCompat` DayNight theme parent in both `themes.xml`. The manifest gets `android:localeConfig`, the `AppLocalesMetadataHolderService` with `autoStoreLocales`, and `enableOnBackInvokedCallback="true"`. `Theme.kt` takes the final `ExpressiveVulcanTheme` signature from Task 2's Interfaces, and `AppRoot` collects settings before drawing.
- [ ] **Step 6: Run.** `./gradlew :app:assembleDebug` passes. Commit.

### Task 4: Design components

**Files:**
- Create: `tools/fetch_icons.sh`, `app/src/main/res/drawable/ic_*.xml`
- Create in `ui/components/`: `GlassSurface.kt`, `PageScaffold.kt`, `FloatingNavPill.kt`, `GlassCircleButton.kt`, `GroupedRows.kt`, `IconTile.kt`, `GradeChip.kt`, `CountUpNumber.kt`, `SectionLabel.kt`
- Test: `app/src/test/kotlin/io/github/expressivevulcan/ui/components/RowShapesTest.kt`, `app/src/androidTest/kotlin/io/github/expressivevulcan/ui/components/GlassSurfaceTest.kt`

**Interfaces:**
- Produces: `val LocalGlassEnabled: ProvidableCompositionLocal<Boolean>`, default `true`.
- Produces: `fun GlassSurface(state: HazeState, shape: Shape, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit)`.
- Produces: `fun PageScaffold(modifier: Modifier = Modifier, hazeState: HazeState, content: @Composable () -> Unit)`, which draws the page colour, the ambient glow, the Haze source, and eased top and bottom fades.
- Produces: `enum class RowPosition { Only, First, Middle, Last }`, `fun rowPosition(index: Int, count: Int): RowPosition`, `fun rowShape(position: RowPosition): Shape`.
- Produces: `fun GroupRow(position: RowPosition, onClick: (() -> Unit)?, modifier: Modifier = Modifier, leading: @Composable (() -> Unit)? = null, title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null)`.
- Produces: `fun IconTile(@DrawableRes icon: Int, modifier: Modifier = Modifier, tone: TileTone = TileTone.Primary)`, `enum class GradeTone { High, Neutral, Low }`, `fun GradeChip(content: String, tone: GradeTone, modifier: Modifier = Modifier)`, `fun CountUpNumber(value: Double, formatted: (Double) -> String, modifier: Modifier = Modifier, style: TextStyle)`.
- Produces: `fun FloatingNavPill(items: List<NavPillItem>, selectedIndex: Int, onSelect: (Int) -> Unit, hazeState: HazeState, modifier: Modifier = Modifier)`, `data class NavPillItem(@DrawableRes val icon: Int, @DrawableRes val selectedIcon: Int, val label: String)`.
- Produces: `fun GlassCircleButton(@DrawableRes icon: Int, contentDescription: String, onClick: () -> Unit, hazeState: HazeState, modifier: Modifier = Modifier)`.

- [ ] **Step 1: Fetch icons.** `tools/fetch_icons.sh` downloads `materialsymbolsrounded/<name>_24px.xml` and `<name>_fill1_24px.xml` from `google/material-design-icons` to `ic_<name>.xml` and `ic_<name>_fill.xml` for: `home`, `star`, `calendar_month`, `task_alt`, `arrow_back`, `refresh`, `tune`, `info`, `logout`, `school`, `sync`, `smartphone`, `palette`, `blur_on`, `language`, `check_circle`, `schedule`, `event_busy`, `expand_more`, `book`.
- [ ] **Step 2: Write the failing test** `RowShapesTest`: `rowPosition(0, 1)` is `Only`, `(0, 3)` is `First`, `(1, 3)` is `Middle`, `(2, 3)` is `Last`.
- [ ] **Step 3: Run it.** It fails to compile.
- [ ] **Step 4: Implement the components.** `GlassSurface` is the only caller of `hazeEffect`, using a blur near 22dp and a tint from `surfaceContainerHigh` at about 60% alpha, plus a 1dp hairline in `outlineVariant`. When `LocalGlassEnabled` is false or SDK is below 31, it paints solid `surfaceContainerHigh` with the same shape and size. Fades use an eased multi-stop `Brush.verticalGradient` ending in `LocalAppTokens.current.pageBackground`. `FloatingNavPill` springs the indicator offset and width, and animates each label with `MaterialTheme.motionScheme.defaultSpatialSpec()`. `CountUpNumber` uses `Animatable` from 0 with `MaterialTheme.motionScheme.slowSpatialSpec()`.
- [ ] **Step 5: Write `GlassSurfaceTest`** on the Pixel: with `composeTestRule`, render `GlassSurface` with fixed content in a `Box`, with `LocalGlassEnabled` true then false, and assert the node's `getBoundsInRoot()` is equal in both.
- [ ] **Step 6: Run.** `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest` passes. Commit.

### Task 5: Screen state logic

**Files:**
- Create: `ui/shell/ShellUiState.kt`, `ui/today/TodayUiState.kt`, `ui/grades/GradesUiState.kt`, `ui/timetable/TimetableUiState.kt`, `ui/attendance/AttendanceUiState.kt`
- Delete after moving tests: `ui/home/HomeUiState.kt`, `app/src/test/.../ui/home/HomeUiStateTest.kt`
- Test: one `*UiStateTest.kt` beside each, in `app/src/test/kotlin/io/github/expressivevulcan/ui/`

**Interfaces:**
- Produces: `data class ShellUiState(val pupilName: String, val initials: String, val subtitle: String?, val isSample: Boolean, val isSyncing: Boolean, val lastSyncedAt: Instant?, val failure: SyncFailure?, val failureDetail: String?)`, `fun shellUiState(account: AccountEntity, statuses: List<SyncStatusEntity>, isSyncing: Boolean): ShellUiState`.
- Produces: `data class NextLesson(val lesson: LessonEntity, val isInProgress: Boolean, val isToday: Boolean)`, `data class TodayUiState(val next: NextLesson?, val newGrades: List<GradeEntity>, val restOfToday: List<LessonEntity>)`, `fun todayUiState(lessons: List<LessonEntity>, grades: List<GradeEntity>, now: LocalDateTime): TodayUiState`.
- Produces: `data class SubjectGrades(val name: String, val grades: List<GradeEntity>, val average: Double?)`, `data class GradesUiState(val average: Double?, val subjects: List<SubjectGrades>)`, `fun gradesUiState(grades: List<GradeEntity>): GradesUiState`, `fun subjectAverage(grades: List<GradeEntity>): Double?`, `fun gradeTone(value: Double?): GradeTone`, `data class ChipPreview(val shown: List<GradeEntity>, val hiddenCount: Int)`, `fun chipPreview(grades: List<GradeEntity>, max: Int = 4): ChipPreview`.
- Produces: `data class TimetableDay(val date: LocalDate, val lessons: List<LessonEntity>)`, `data class TimetableUiState(val days: List<TimetableDay>, val initialDayIndex: Int)`, `fun timetableUiState(lessons: List<LessonEntity>, today: LocalDate): TimetableUiState`.
- Produces: `data class AttendanceDay(val date: LocalDate, val rows: List<AttendanceEntity>)`, `data class AttendanceUiState(val percent: Double?, val present: Int, val late: Int, val absent: Int, val excused: Int, val days: List<AttendanceDay>)`, `fun attendanceUiState(rows: List<AttendanceEntity>): AttendanceUiState`.

- [ ] **Step 1: Move the existing `HomeUiStateTest` cases** into the matching new test files, keeping their expected values, and write these new failing tests:
  - Today: `next is the lesson in progress` (now 08:20, lesson 08:00-08:45, `isInProgress` true); `next skips finished lessons`; `next skips cancelled lessons`; `after the last lesson next is the next school day` (`isToday` false); `a lesson with no times counts for its whole day`; `no future lessons gives no next`; `rest of today excludes next and past lessons but keeps cancelled ones`; `new grades cover 7 days inclusive, newest first, at most 3`; `grades with no date are not new`.
  - Grades: `subject average weights values` (5 at weight 3 and 2 at weight 1 give 4.25); `grades without a value or with zero weight are ignored by averages but still listed`; `a subject with no usable grades has a null average`; `overall average is the mean of subject averages` (subjects averaging 5 and 3 give 4 regardless of grade counts); `no usable grades gives a null overall average`; `gradeTone`: 5.0 is `High`, 3.0 `Neutral`, 2.75 `Low`, null `Neutral`; `chipPreview` with 6 grades shows 4 and hides 2.
  - Shell: `initials from two names` (`Jan Przykładowy` gives `JP`); `initials keep polish letters` (`Łukasz Żak` gives `ŁŻ`); `one name gives one initial`; `a blank name gives a question mark`.
- [ ] **Step 2: Run them.** `./gradlew :app:testDebugUnitTest` fails to compile.
- [ ] **Step 3: Implement the five files.** A `High` tone is 4.5 and above, `Low` is below 3. `initialDayIndex` keeps the existing selection rule (today, else next day with lessons, else last).
- [ ] **Step 4: Run them.** They pass. Commit.

### Task 6: Shell, navigation and Today

**Files:**
- Create: `ui/navigation/AppNavigation.kt`, `ui/home/HomeShell.kt`, `ui/today/TodayScreen.kt`
- Modify: `ui/home/HomeViewModel.kt`, `MainActivity.kt`, `AppViewModel.kt`
- Create: `ui/components/SubPageScaffold.kt`
- Delete: `ui/home/HomeScreen.kt`, `ui/home/HomeTabs.kt`
- Test: `app/src/androidTest/kotlin/io/github/expressivevulcan/ui/navigation/AppNavigationTest.kt`, `app/src/test/.../ui/home/ClockTest.kt`

**Interfaces:**
- Consumes: Tasks 3, 4 and 5.
- Produces: `@Serializable sealed interface Route : NavKey { data object Home; data object Account; data object Settings; data object About }`.
- Produces: `data class HomeUiState(val shell: ShellUiState, val today: TodayUiState, val grades: GradesUiState, val timetable: TimetableUiState, val attendance: AttendanceUiState)`, `HomeViewModel.state: StateFlow<HomeUiState?>`.
- Produces: `fun SubPageScaffold(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit)` with a `GlassCircleButton` back button and centred title.
- Produces: `sealed interface HomeEvent { Refresh; SignOut }`, and `fun minuteTicks(clock: Clock, delayMillis: suspend (Long) -> Unit = ::delay): Flow<LocalDateTime>`.

- [ ] **Step 1: Write the failing test** `ClockTest`: `minuteTicks` emits the current time first, then after each delay emits the new time. Use a mutable test clock and a recording `delayMillis`.
- [ ] **Step 2: Run it.** It fails to compile.
- [ ] **Step 3: Implement.** `minuteTicks` waits until the next whole minute. `HomeViewModel` derives `now` from it while subscribed, recomputes the Monday window with `flatMapLatest` when the date changes, and calls `requestSync()` on start only if `syncOnOpen` is on. `homeUiState` combines Task 5's functions.
- [ ] **Step 4: Build `AppNavigation`.** `NavDisplay` with `rememberNavBackStack(Route.Home)`, spring `transitionSpec`, `popTransitionSpec` and `predictivePopTransitionSpec`. Pairing replaces the stack when the account is null. Build `HomeShell` with `PageScaffold`, `FloatingNavPill` with four tabs, the avatar button at top left, the centred title, and a refresh `GlassCircleButton`. The selected tab uses `rememberSaveable` and swaps with `AnimatedContent` on a spring. Tabs do not swipe. Failure messages show in a banner below the title, and pull to refresh uses Material's `LoadingIndicator`.
- [ ] **Step 5: Build `TodayScreen`** as `fun TodayScreen(state: TodayUiState, onOpenGrades: () -> Unit, modifier: Modifier = Modifier)`: the hero card on `primaryContainer`, the New grades group, and the Rest of today group, with an empty state. The hero marks a changed lesson. Cancelled lessons never reach the hero, so they appear in Rest of today. Remove `material-icons-core` now that the old screens are gone. The other tabs, and Account, Settings and About as bare `SubPageScaffold` pages with a Settings row on Account, are placeholders until Tasks 7 and 8.
- [ ] **Step 6: Write `AppNavigationTest`** on the Pixel, using `createAndroidComposeRule<MainActivity>` and sample data: load the sample, tap each tab and assert its title, tap the avatar and assert Account, tap Settings and assert it shows, press back twice and assert the previous tab is still selected. After reaching Settings, call `activity.recreate()` and assert Settings still shows.
- [ ] **Step 7: Run.** `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest` passes. Commit.

### Task 7: Grades, Timetable and Attendance

**Files:**
- Create: `ui/grades/GradesScreen.kt`, `ui/timetable/TimetableScreen.kt`, `ui/attendance/AttendanceScreen.kt`
- Modify: `ui/home/HomeShell.kt`

**Interfaces:**
- Consumes: Task 5 states, Task 4 components.
- Produces: `fun GradesScreen(state: GradesUiState, modifier: Modifier = Modifier)`, `fun TimetableScreen(state: TimetableUiState, modifier: Modifier = Modifier)`, `fun AttendanceScreen(state: AttendanceUiState, modifier: Modifier = Modifier)`.

- [ ] **Step 1: Build `GradesScreen`.** The hero uses `CountUpNumber`, labelled as calculated, and is hidden when `average` is null. Expanded subject names live in `rememberSaveable`, several at once. Each row shows the tile, name, average, and `chipPreview` chips with a `+n` chip. The name truncates with an ellipsis before chips shrink. Expansion uses `animateContentSize` with a spatial spec, and the tile morphs from its 14dp squircle to a circle with an animated corner. Each expanded grade shows its chip, column, weight and date.
- [ ] **Step 2: Build `TimetableScreen`.** Day pills sit above a `HorizontalPager` starting at `initialDayIndex`, kept in sync both ways. Cancelled lessons are struck through with their reason, and changed lessons show their note.
- [ ] **Step 3: Build `AttendanceScreen`.** The hero is hidden when `percent` is null. Add the count rows, then days newest first.
- [ ] **Step 4: Check on the Pixel with sample data.** Install, open each tab, expand two subjects, swipe days, and capture screenshots at font scale 1.0 and 1.3 (`adb shell settings put system font_scale 1.3`, restored afterwards). Long names and six-grade subjects must not overflow. Fix what doesn't fit. Commit.

### Task 8: Account, Settings and About

**Files:**
- Create: `ui/account/AccountScreen.kt`, `ui/settings/SettingsScreen.kt`, `ui/settings/SettingsViewModel.kt`, `ui/settings/AboutScreen.kt`
- Modify: `ui/navigation/AppNavigation.kt`, `MainActivity.kt`

**Interfaces:**
- Consumes: `ShellUiState`, `HomeEvent`, `SettingsRepository`, `AppLanguage`, Task 4 components.
- Consumes: `SubPageScaffold` from Task 6.
- Produces: `data class SettingsUiState(val settings: AppSettings, val language: AppLanguage, val supportsGlassAndWallpaper: Boolean)`, `sealed interface SettingsEvent { data class SetTheme(val mode: ThemeMode); data class SetWallpaperColors(val on: Boolean); data class SetFrostedGlass(val on: Boolean); data class SetLanguage(val language: AppLanguage); data class SetSyncOnOpen(val on: Boolean) }`.

- [ ] **Step 1: Build `AccountScreen`** per the spec, with initials avatar, term, Sync now showing `LoadingIndicator` while `isSyncing`, device, Settings, About, and Sign out with the existing confirmation dialog. In sample mode the label is Leave sample data and it skips the dialog. Sync now is hidden in sample mode.
- [ ] **Step 2: Build `SettingsScreen`** with a connected `ButtonGroup` for theme, the wallpaper and glass switches hidden below SDK 31, the language picker as a dropdown of four, and sync when opened. Provide `LocalGlassEnabled` from settings at the app root.
- [ ] **Step 3: Build `AboutScreen`** with the version from `BuildConfig`, the unofficial note, and the licence text from `R.raw.font_license`. Enable `buildConfig = true`.
- [ ] **Step 4: Run.** `AppNavigationTest` passes. On the Pixel, toggling theme, glass and language each take effect without restarting. Commit.

### Task 9: Pairing and translations

**Files:**
- Modify: `ui/pairing/PairingScreen.kt`, `app/src/main/res/values/strings.xml`
- Create: `app/src/main/res/values-pl/strings.xml`, `app/src/main/res/values-uk/strings.xml`
- Test: `app/src/test/kotlin/io/github/expressivevulcan/ui/StringsParityTest.kt`

- [ ] **Step 1: Rebuild `PairingScreen`** on `PageScaffold` with the logo, the large title, fields with `shapes.large`, Connect with `ContainedLoadingIndicator` when busy, and Preview with sample data.
- [ ] **Step 2: Write the failing test** `StringsParityTest`: parse the three `strings.xml` files from `src/main/res`, and assert all have the same keys, and the same format specifiers per key.
- [ ] **Step 3: Run it.** It fails because the translations are missing.
- [ ] **Step 4: Write the Polish and Ukrainian strings.** Dates and numbers use the app locale through `DateTimeFormatter.ofLocalizedDate` and `NumberFormat`. Averages use one locale-aware two-decimal formatter.
- [ ] **Step 5: Run it.** It passes. In each language on the Pixel, check for clipped text. Commit.

### Task 10: Verify and hand over

**Files:**
- Modify: `docs/run-on-phone.md`, `README.md`, `PROJECT_BRIEF.md`

- [ ] **Step 1: Run the whole suite:** `./gradlew :vulcan-hebe:test :vulcan-data:testDebugUnitTest :app:testDebugUnitTest :vulcan-data:connectedDebugAndroidTest :app:connectedDebugAndroidTest`. All pass. `grep -rn "tween(" app/src/main` and `grep -rnE "Color\(0x" app/src/main --include=*.kt | grep -v ui/theme` print nothing.
- [ ] **Step 2: Capture screenshots** of every screen with sample data, in dark and light, in all three languages, first confirming the app has focus each time. Review them against the spec.
- [ ] **Step 3: Check glass on and off.** Compare screenshots with glass switched each way. Nothing may move.
- [ ] **Step 4: Measure jank.** Run `adb shell dumpsys gfxinfo io.github.expressivevulcan reset`, scroll Grades for 20 seconds with `adb shell input swipe`, then run `dumpsys gfxinfo` again. Janky frames must be under 5%. If not, reduce the blur radius and repeat.
- [ ] **Step 5: Update docs.** `run-on-phone.md` describes the new screens. `README.md` lists the design system. In `PROJECT_BRIEF.md`, mark Milestones 3 and 4 as covered by the spec.
- [ ] **Step 6: Commit and push** `expressive-redesign`.
- [ ] **Step 7: Ask the user** to pair with a fresh token, then check outcomes only: row counts per table with `adb shell run-as`, and the app's failure banners. Fix any parser mismatch with a test first.
