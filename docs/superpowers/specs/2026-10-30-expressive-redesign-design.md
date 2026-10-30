# Expressive redesign

Replaces the plain preview UI in `:app` with the app's real design. This covers Milestones 3 and 4
of `PROJECT_BRIEF.md`, plus Account and Settings pages the brief did not include. The data layer
from Milestone 2 stays as it is.

## Goal

The app should feel like a modern Pixel app: Material 3 Expressive with frosted floating controls,
in the spirit of exteraGram's take on Liquid Glass, kept Android rather than copying iOS. Motion is
spring-based and fluid. It opens to what a pupil needs right now.

The reference apps are exteraGram (first), Essentials and SimpMusic.

Done means:

- All screens below run on the Pixel 8 Pro in dark and light, in English, Polish and Ukrainian.
- No `tween()` in app code. Every animation is a spring.
- Scrolling under the glass stays smooth on the Pixel (see Verification).
- Screens read only from Room, as the brief requires.

## Decisions already made

| Topic | Decision |
|---|---|
| Navigation | Today, Grades, Timetable and Attendance in a floating frosted pill. The active tab stretches to show its label |
| Account | Avatar button at the top left of each tab |
| Sub-pages | Frosted back circle and centred title at the top, exteraGram style |
| Subject tap | The row expands in place with a spring. Several can be open at once |
| Languages | English, Polish and Ukrainian, with a picker in Settings |
| Fonts | Google Sans Flex for English and Polish, Google Sans for Ukrainian |
| Colour | Wallpaper colours by default, with a static fallback |

## Technical foundation

| Need | Choice | Version |
|---|---|---|
| Expressive components | `androidx.compose.material3`, pinned above the BOM | 1.5.0-beta02 |
| Compose | Existing BOM | 2026.09.00 (Compose 1.12.1) |
| Frosted glass | Haze | 2.0.1 |
| Sub-page navigation | Navigation 3 | 1.2.0 |
| Language switching | AppCompat per-app locales | 1.8.0 |
| Settings storage | DataStore Preferences | 1.3.0 |
| Icons | Material Symbols Rounded, as vector drawables, in outline and filled pairs | Apache 2.0 |

Material 1.5 is needed because the BOM's 1.4.0 is what made the app look dated. Both SimpMusic and
Essentials pin 1.5 pre-releases, and SimpMusic runs this same BOM with this same Haze version.

Haze was chosen over a refractive backdrop library because the goal is frosted glass, not lens
distortion. It is simpler to tune and to turn off.

## Design system

### Theme

`ExpressiveVulcanTheme` wraps `MaterialExpressiveTheme` with `MotionScheme.expressive()`. Colours
come from `dynamicColorScheme` on Android 12+ when wallpaper colours are on, otherwise from static
high-contrast light and dark schemes.

Colours with no Material role, such as the low-grade tint and the ambient glow, go in a small token
class provided by `staticCompositionLocalOf`, so no hex values spread through composables.

### Typography

Each language gets one bundled variable font, chosen from the app language:

- English and Polish use Google Sans Flex.
- Ukrainian uses Google Sans.

Both are subset with fonttools to the scripts needed, keep only the `wght` axis, and are expected to
be under 1 MB each, down from 3.9 MB and 5 MB. VULCAN data stays Polish, and Google Sans covers that
under a Ukrainian UI. Cyrillic text inside an English or Polish UI falls back to the system font.

The fonts are bundled with `OFL.txt` and shown under About. The licence has no reserved font names,
so subsetting is allowed, but the trademark terms rule out using the Google marks in the app's
branding, so the files get neutral names.

The type scale follows the brief: heavy `displayMedium` and `headlineLarge` for grades and averages,
with tabular figures so counters do not jitter.

### Shape and spacing

- Outer group corners are 24dp, and inner corners between rows are 7dp, with 3dp gaps, as in exteraGram.
- Icon tiles are 42dp squircles with 14dp corners. Icons are 24dp in tiles and bars, up from the small icons in the preview UI.
- Rows are at least 66dp tall.
- Screen margins are 14dp.
- Floating controls are fully round.

### Motion

- `MotionScheme.expressive()` drives components. Custom animations read its spring specs rather than defining their own.
- Tabs change with a spring on the content and the stretching pill.
- Sub-pages push with a spring, and predictive back is enabled.
- Rows and buttons scale slightly when pressed.
- Averages count up with a spring.
- Loading uses Material's `LoadingIndicator`, the morphing shape, for first load and pull to refresh, and `ContainedLoadingIndicator` inside the Connect button.
- Android's "remove animations" setting is respected.

### Glass

One shared `GlassSurface` is the only thing that draws the effect. It reads a `LocalGlassEnabled`
setting, so the toggle reaches every surface in one place.

- It is used only for floating controls: the navigation pill and top circle buttons. Content cards stay solid, which keeps the glass special and the text readable.
- With glass off, or below Android 12, the surface keeps the same size and shape and paints a solid tone, so nothing moves.
- The scrolling content is the Haze source, and glass controls are its siblings, never children.
- A soft ambient glow at the top of each page gives the glass something to pick up when a page is empty.

### Fades

Content fades out at the top and bottom edges using an eased multi-stop gradient into the page
colour, so no seam shows. Every fade and the page share one resolved background colour.

## Screens

### Shell

The four tabs change by tapping the pill. Tabs do not swipe, because that would fight the timetable's
day swipe. The selected tab survives rotation.

Navigation 3 holds the stack of Home, Account, Settings and Licences. When no account is stored, the
app shows Pairing instead.

### Today

- A hero card with the next lesson that will actually happen, its time, room and teacher. It marks a changed lesson. Cancelled lessons are skipped here and shown under the rest of today.
- New grades, from the last 7 days, newest first, at most 3, each opening the Grades tab.
- The rest of today's lessons.
- When today has no lessons left, the hero shows the next school day.
- An empty state for when nothing is synced yet.

Grade dates have no time of day, so "new" means within 7 days, not since you last looked.

### Grades

- A hero with the calculated average, which counts up. It is labelled as calculated because schools can count differently, and hidden rather than shown as 0 when no grade has a numeric value.
- Subjects in Polish alphabetical order, each row showing its tile, name, subject average and grade chips.
- Tapping a row expands it in place, the tile morphs to a circle, and each grade shows its column, weight and date.
- High grades use the primary colour and low grades the warm tint.

A subject's average is `sum(value × weight) / sum(weight)` over grades with a value and a weight
above 0. The overall average is the plain mean of subject averages, so a subject with many grades
does not dominate it.

### Timetable

- A row of day pills above a `HorizontalPager` of days, which swipes.
- Lesson rows show time, subject, room and teacher.
- Cancelled lessons are struck through with the reason, and changed lessons are marked with their note.
- It opens on today, or the next school day.

### Attendance

- A hero with the attendance percentage, counting up, hidden when nothing is marked.
- Rows for present, late, absent and excused counts.
- Days listed newest first.

Late counts as present, and unmarked lessons are ignored, as the existing state logic does.

### Account

Opened from the avatar.

- A large avatar with initials, then the pupil's name, class and school.
- The current term, sync status with a Sync now row, and this device.
- Rows for Settings and About.
- Sign out, with the existing confirmation. In sample mode it reads Leave sample data.

### Settings

- Theme: System, Light or Dark, as a connected button group. The default is System.
- Wallpaper colours: a switch, hidden below Android 12.
- Frosted glass: a switch, hidden below Android 12.
- Language: a picker with System, English, Polski and Українська.
- Sync when opened: a switch, on by default.

Language is stored by AppCompat, and the rest in DataStore. Settings live outside Room because they
are not pupil data and must survive signing out.

### About

Version, the note that the app is unofficial, and open-source licences including `OFL.txt`.

### Pairing

Same design language: the logo, a large title, the three fields, Connect with the morphing loader,
and Preview with sample data. Errors keep their current meanings, translated.

## Language

Every string moves to `values`, `values-pl` and `values-uk`, and `locales_config.xml` declares the
three. `MainActivity` becomes an `AppCompatActivity` so the picker works back to Android 8. Dates
and numbers follow the app language.

## Code structure

`:app` is reorganised by feature, keeping `(state, onEvent)` composables with `Modifier` as the first
optional parameter:

```
app/src/main/kotlin/.../
  ui/theme/       Theme, Type, Tokens, Motion
  ui/components/  GlassSurface, FloatingNavPill, GroupedRows, IconTile, GradeChip, PageScaffold, CountUpNumber
  ui/navigation/  AppNavigation
  ui/today/  ui/grades/  ui/timetable/  ui/attendance/
  ui/account/  ui/settings/  ui/pairing/
  data/           SettingsRepository
```

`HomeUiState` splits into one state and one mapping per tab. Those mappings stay pure Kotlin, as
they are now, so they can be tested on the JVM.

## Testing

- JVM tests for the new logic, written first: next lesson selection, new grades, averages, and which day is selected.
- Existing `HomeUiStateTest` cases move with the logic they cover. `vulcan-hebe` and `vulcan-data` tests are unaffected.
- A Compose UI test on the Pixel covers tab switching and opening Settings and returning.

## Verification on the Pixel

Using sample data:

1. All screens in dark and light, in all three languages, by screenshot.
2. Font scale at 1.3, checking that nothing clips.
3. Glass on and off, confirming nothing moves.
4. Under 5% janky frames from `dumpsys gfxinfo` while scrolling Grades under the glass.

A real account is checked last, with a fresh token, because the Milestone 2 parsers have not met real
timetable or attendance data yet.

## Out of scope

Notifications, widgets, background sync, messages, several pupils on one login, eduVULCAN login, the
final logo and icon, and tablet layouts.

## Risks

| Risk | Plan |
|---|---|
| Material 1.5 is a beta | Pinned to one version, and the 1.5 APIs stay behind our own components |
| Blur may cost frames | Glass is limited to floating controls, and the toggle exists. If the jank check fails, reduce the blur radius first |
| Real data may not parse | Failures already show per tab and leave saved data alone, and this is checked with a real account at the end |
