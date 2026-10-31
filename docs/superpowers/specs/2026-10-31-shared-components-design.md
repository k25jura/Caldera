# Shared components

Part 2 of five from the review of the real-account build. It replaces the filled icon tiles, adds a
morphing calendar, a frosted page menu and a pill dropdown, and uses them on today's screens. Parts 3
and 4 then build on these pieces instead of inventing their own.

## Goal

The app stops looking generated, and every floating thing behaves the same way: it grows out of what
you touched, it is frosted, and back closes it.

Done means:

- No filled icon tile or grade chip is left in the app.
- Timetable uses the calendar, on real data, including months outside the synced fortnight.
- The pill has four tabs and a separate more button, and Tests opens from it.
- Language and Theme use the dropdown.
- All of it works in dark and light, in English, Polish and Ukrainian, at 1.3× text, and with glass
  off.
- Dragging the calendar stays smooth on the Pixel, at under 5% janky frames.
- No `tween()` in app code, and no hex colours outside `ui/theme`.

## Decisions already made

Chosen from mockups on 2026-10-31.

| Topic | Decision |
|---|---|
| Rows | Big bare glyph: a number, grade or icon with no shape behind it |
| Grades | The grade in the teacher's colour as text colour |
| Calendar | Pull down from the week line, morphing into a floating frosted sheet over the list |
| Navigation | Four-tab pill plus a separate circle that opens a small frosted list |
| Dropdown | Value in a small pill on the right of the row, opening a frosted menu |

## Rows

`ui/components/Glyphs.kt` replaces the tile half of `Tiles.kt`.

- `RowIcon(icon, tone)` is a bare 28dp icon. `GlyphTone` is `Primary` or `Error`.
- `RowNumber(text, tone)` is a 30dp-wide number in a large, heavy style, used for lesson numbers.
- `GradeGlyph(content, color, small)` is a grade as bare text. `small` is for the collapsed subject
  row. It takes one line, and its width is capped at 64dp so long content ellipsizes.

`IconTile`, `TileTone`, `TileCorner`, `GradeChip`, `GradeTone` and `gradeTone` are deleted. The
subject row's corner-morphing tile goes with them.

**Teacher colours.** A colour chosen for paper can be unreadable here, so
`readableOn(color, background)` in `ui/theme` blends it towards the page's text colour until it
reaches 3:1 contrast. A grade with no colour uses the normal text colour. High and low grades no
longer get their own tones, because the teacher's colour replaces that signal.

## Overlay layer

Compose popups are separate windows, so Haze cannot blur through them, and a source must never
contain its own glass. Everything floating therefore renders in one layer above the page.

`PageScaffold` gains a `PageOverlay` state, exposed through `LocalPageOverlay`, and draws it after
`chrome`. `PageOverlay` also exposes the page's `HazeState`.

- `PageOverlaySlot(content)` lets a screen place content in the layer for as long as it is composed.
- `GlassMenu(anchor, onDismiss, items)` is the shared frosted list. It grows from its anchor on the
  default spatial spring, and opens upwards when there is no room below. A transparent layer behind
  it closes it on tap, and back closes it. It is one menu with one look, so navigation and dropdowns
  cannot drift apart.

With glass off or below Android 12, `GlassSurface` already paints a solid tone, so this needs no
extra handling.

## Calendar

`ui/calendar/` holds the calendar. It renders through `PageOverlaySlot`, so its sheet can sit above
the list it blurs. The page reserves the closed height, and the list is clipped below that line, so
nothing scrolls behind the week row.

**Layout logic**, in plain functions tested on the JVM:

- `monthGrid(month)` gives whole Monday-first weeks. Weeks start on Monday in every language, because
  the app follows the Polish school week.
- `weekOf(date)` gives that week's days.
- `dayMarks(lessons, exams, daysOff)` gives each day's `DayMarks(hasChange, hasTest, holiday)`.
  `hasChange` is any lesson that is not `Planned`.

**Morph.** One `Animatable` from 0 to 1 drives everything, so the parts cannot drift apart. It follows
the finger, then settles on the default spatial spring, opening past halfway or on a fast downward
fling.

- Height runs from the week line to the whole month.
- The selected week's row stays under the finger: each row sits at
  `openY(row) - (1 - f) * openY(selectedRow)`, and other rows fade in with `f`.
- The glass behind it fades in with `f`, and its corners grow to 30dp. The blur radius stays fixed
  and the glass is not drawn at 0, because animating blur is what would cost frames.

**Interaction.**

- Pull the handle down, or tap it, to open. Pull up, tap the handle, pick a day, tap outside, or go
  back to close.
- Picking a day selects it and folds to that week.
- Swiping sideways on the calendar changes the week when closed and the month when open, sliding on
  a spring. It does not track the finger, because a pager cannot morph between weeks and months.
  Arrows in the open header do the same, for TalkBack too.
- Pulling the list does not open the calendar, so pull to refresh keeps working.
- A Today button appears in the header when another day is selected.

**Days.** Cells are 48dp tall. Weekends are dim and holidays use the error colour. Dots show a change
or a test. The open sheet names the month's holidays beneath the grid. Each cell's description gives
the full date, plus any holiday, change or test. Weekday and month names follow the app's language.

The range runs from the school year's start to its end, from `journalStart` and `journalEnd`, falling
back to the terms' dates and then to six months either way. The arrows stop at its ends.

## Timetable

`TimetableScreen` swaps its day pills for the calendar, and its pager now spans the whole range,
including weekends, so sideways swiping on the list still moves between days.

Each page is one of:

| State | Shows |
|---|---|
| Lessons | The lessons, with `RowNumber` for the lesson number and error tone when it doesn't take place |
| Holiday | The holiday's name |
| Nothing | "No lessons" |
| Not loaded | "Couldn't load this month" |

`HomeViewModel` keeps the shown month and calls `ensureMonth` when it changes. `ensureMonth` now
returns whether it worked, so an offline month reads as not loaded and not as an empty month. Months
already fetched are not fetched again until the next pull to refresh.

The rest of the Timetable work, including the Substitutions tab and lesson details, is part 3.

## Navigation

`FloatingNavPill` takes a nullable `selectedIndex`. With none selected, its tabs are equal width and
the indicator is hidden.

`MoreNavButton` is a 62dp glass circle beside the pill, opening a `GlassMenu` of the extra pages. It
shows a more icon, or the open page's icon on the primary colour.

`HomeTab` gains `Tests`, marked as an extra page. It starts as the menu's only entry, with Messages
and the rest added when they exist. The Tests page here is a simple list of `exams` by deadline,
upcoming first. Its calendar and detail pages are part 3.

## Dropdown

`PillDropdown(value, options, onSelect)` is the trailing part of a `GroupRow`: the value and a chevron
in a small `surfaceContainerHighest` pill. The chevron rotates on a spring while open, and tapping
anywhere on the row opens it. The menu marks the current option with a tick.

Language moves to it. Theme moves from the toggle buttons to its own row with it. A switch stays a
switch.

## Device tests

`AppNavigationTest` calls `loadSampleData()`, which wipes a real pairing, and any
`connectedAndroidTest` uninstalls the app. Nothing could be run freely on the only test phone, and
this part changes navigation, so it needs that test.

A `qa` build type fixes this. It is a copy of debug with `applicationIdSuffix = ".qa"` and is the
`testBuildType`, so it installs beside the real app with its own data. `./gradlew
:app:connectedQaAndroidTest` then cannot touch the pairing.

## Testing

- JVM: month and week grids across month and year ends, day marks, `readableOn`, page states and the
  year range.
- Device: drag and tap to open, pick a day, sideways swipes, each way of closing, menu placement near
  the bottom edge, dropdown selection, the nav pill with no selection, and Tests from the more button.
  `AppNavigationTest` runs again.
- Layout: the calendar, rows and dropdown at 1.3× text and on a 360dp-wide screen.
- Smoothness: janky frames measured with `dumpsys gfxinfo` while dragging the calendar on the Pixel.
- Manual: screenshots in dark and light, in all three languages, on the `qa` build's sample data.
- Live: Timetable on the real account, including a month outside the synced fortnight.

## Not in this part

- Substitutions tab, lesson details, and the full Tests page, in part 3.
- The calendar on Attendance and its Year view, in part 3.
- Today, Grades and Attendance redesigns, beyond swapping their glyphs.
- Predictive back direction and startup speed, in part 5.
