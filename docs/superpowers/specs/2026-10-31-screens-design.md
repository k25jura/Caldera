# Screens

Part 3 of five from the review of the real-account build. It turns Today, Grades, Timetable, Tests and
Attendance into screens good enough to use instead of Dzienniczek VULCAN day to day, built from the
part 2 components in the app's own style.

## Goal

Done means:

- Every item in the review for these five screens is on screen, on real data where the data exists.
- Timetable, Tests and Attendance share one calendar page and behave the same way.
- Tapping any day animates in the right direction, and a new week lands on Monday.
- It all works in dark and light, in English, Polish and Ukrainian, at 1.3× text, and with glass off.
- Paging days and switching views stays smooth on the Pixel, at under 5% janky frames on a
  non-debuggable build.
- No `tween()` in app code, and no hex colours outside `ui/theme`.

## Evidence

From the official app and the synced database on the user's phone, 2026-10-31, with the user's
permission.

| Finding | Consequence |
|---|---|
| Поведінка is the last row of VULCAN's Grades list, as points like `10p` | Behaviour is part of Grades. Notes (Зауваження) are a separate page and stay out of scope |
| `behaviour_grade` has 0 rows while `Behaviour` reports success, and VULCAN shows 4 rows | The request is wrong or incomplete, so this needs a live check |
| VULCAN's Behaviour rows hold points, category, comment and date | `BehaviourGradeEntity` already has the fields |
| Proposed and final grades read "none" in the official app too | Empty term results are normal for now, and their values are still unseen |
| VULCAN ticks finished lessons, and not cancelled ones | The app needs a completion rule |
| Attendance has 192 present and 66 excused rows | Only those two statuses have real rows |
| `presence_month` month 0 holds the total so far, 74.42% here | It supplies the headline figure and isn't a month row |
| VULCAN's all absences equals excused plus unexcused | The year rows can be added up from `presence_month` |
| Lessons include 51 cancelled, 16 substituted, 8 moved and 8 moved here | There's real data to test these screens against |
| VULCAN shows a corrected grade as `5 [3-]` | `replacedContent` already holds the old grade |

`PROJECT_BRIEF.md` says not to reverse engineer the API. Searching the official app's code needs the
user's say-so first.

## Decisions already made

Chosen from mock-ups on 2026-10-31.

| Topic | Decision |
|---|---|
| Today | Large lucky number beside the lesson, with scrolling chips that show counts |
| Grades | Term dropdown beside the average, plus a switch between Grades and Term results |
| Switches | The pill and the page slide together on the app's springs |
| Subject | Its own page, with the subject in the top bar |
| Substitutions | Day by day, on the same calendar as Timetable |
| Lesson and test details | A frosted sheet that grows from the row |
| Attendance | The same pull-down calendar, with a switch between Calendar and Year |
| Attendance year | Overall percentage on top, then VULCAN-style icon rows per month, in numbers |
| Test and grade rows | Nothing on the left. A grade is plain text at the end of the row, in the teacher's colour |

## Shared pieces

**`ViewSwitch`** in `ui/components` takes the options and the selected index. The indicator moves on the
default spatial spring. `ViewSwitchContent` slides the views left or right by the full width on the
same spring, and the direction follows the index. It only changes by tapping the pill, because sideways
swipes already belong to the days. The selected view survives leaving the tab. Options fill the width
equally and text ellipsizes, for 1.3× text and Ukrainian labels.

**`CalendarPage`** in `ui/calendar` takes over the calendar and pager from `TimetableScreen`. It holds
the `CalendarState`, reserves `CalendarClosedHeight`, and takes each page's content as a slot. Timetable
and Attendance page by day, and Tests pages by week.

The calendar renders in the overlay, so on Attendance its offset follows the view switch, which moves
it away with its page when Year opens.

**Calendar movement.** Both are plain functions, tested on the JVM.

- `weekTarget(selected, direction, today, range)` gives Monday of the new week, or today if that week
  contains it, clamped to the range. It replaces `plusWeeks` in `MorphingCalendar.move`, for both the
  arrows and sideways swipes.
- `pageJump(from, to)` gives the page to start from: `to - 1` going forwards and `to + 1` going
  backwards. The pager snaps there, then animates one page, so every jump slides the right way without
  composing the pages between.

When paging crosses into another week, the week row slides in the same direction as the list. The three
reported Timetable bugs each get a failing test first, because the causes above come from reading the
code and aren't yet confirmed on the device.

**`DetailSheet`** in `ui/components` renders through `PageOverlaySlot` on `GlassSurface`. It grows from
the row's bounds on the default spatial spring, and back or a tap outside closes it. Below Android 12 or
with glass off it paints a solid tone, as `GlassSurface` already does. Its content is a title, a subtitle
and label and value rows. A value that's unknown drops its row.

**Attendance status.** `AttendanceStyle` in `ui/theme` maps each `AttendanceStatus` to a bare 28dp icon
and a colour role. `AppTokens` gains colours for present, excused, late and excused late, and absent uses
`error`. Light and dark values are checked with `readableOn`. Exempt, school reason, other and unmarked
get their own icons.

**Sync errors.** `SHOWN_DOMAINS` gains every domain that now has a screen, so a failure in tests, term
grades, behaviour, monthly attendance or the lucky number shows in the banner.

## Today

`TodayScreen` drops the card.

| Moment | Day line | Below it |
|---|---|---|
| During a lesson | "Tuesday, current lesson:" | Subject, then time and room |
| Before or between lessons | "Tuesday, next lesson:" | Subject, then time and room |
| Lessons finished | "Tuesday, no more lessons" | The next school day's first lesson, smaller |
| Weekend | "Saturday, no lessons" | The next school day's first lesson, smaller |
| Holiday | "Monday, no lessons" | The holiday's name, then the next school day's first lesson |
| Nothing synced | The existing empty message | |

Time and room read "10:05–10:50, room 202A". There is no teacher and no dot. A changed next lesson still
shows its status line. A cancelled lesson is skipped, as now. The lucky number sits to the right with a
small label, and only shows when `lucky_number` has a row for today.

**Chips** scroll sideways below the hero, each with a count, and change the list under them.

| Chip | Holds |
|---|---|
| Lessons | Today's remaining lessons |
| Tests | Tests in the next 14 days |
| New grades | Grades from the last 7 days, newest first |
| Attendance | Entries from the last 7 days that aren't plain presence, newest first |
| Changes | Lessons in the next 14 days that aren't `Planned` |

An empty chip is hidden. The first chip with anything in it starts selected, and the choice survives
leaving the tab. If the selected chip empties, the first remaining one takes over.

Rows open what they'd open elsewhere: a lesson or change opens its details sheet, a test opens its sheet,
a grade opens the subject page, and an attendance row opens its lesson's sheet. Test and grade rows have
nothing on the left, as on their own pages.

## Grades

The top reads "Calculated average", then the smaller "May count differently", then the number, with a
`PillDropdown` beside it for the term. With one known term it shows as plain text. Only terms VULCAN has
listed appear, because a term the app hasn't seen has nothing to show.

`HomeViewModel` keeps the selected term, starting on the current one, and reads it through
`repository.gradesFor`.

**Grades view.** Subjects in Polish alphabetical order, each with its average and grades, tapping through
to the subject page. The book icon is removed. It replaces the row that expands in place, and its
expansion code goes with it.

`GradeGlyph` becomes `GradeText`, which sits at the end of a row and keeps the teacher's colour.

**Term results view.** One row per subject from `term_summary`, in VULCAN's `position` order, showing
proposed, final and VULCAN's average, with a dash for a missing value.

**Subject page.** `Route.Subject(name)` joins the back stack, with a back circle and the subject centred
in the top bar.

- Term average and year average at the top, in the large number style.
- Each row shows the column name, then the category and weight, then the date, with the grade as
  `GradeText` at the end. A comment follows when there is one.
- A corrected grade adds "was 3-" under the grade, from `replacedContent`.
- Proposed and final for that subject follow the list, and the row is hidden when both are empty.

The year average uses `subjectAverage` over the subject's grades in every cached term, which needs a
query for all terms' grades. A subject with no grade that counts shows no number.

**Behaviour.** Its own group below the subjects, reading the points total and the latest points.
`Route.Behaviour` opens a page with the total on top, then the rows: points, category, comment, date. The
total adds the leading number of each row's content, and a row without one counts as nothing. Rows follow
the selected term. The group is hidden when there are no rows.

## Timetable

`ViewSwitch` sits above the calendar with Timetable and Substitutions.

Timetable rows drop the teacher. A completed lesson shows a tick at the end of the row.

Substitutions shows the selected day's lessons that aren't `Planned`, or "No changes this day". Calendar
dots stay as they are, since a change dot already marks those days.

**Completion.** A lesson is complete when it takes place and an attendance row exists for its date and
position, whatever the status. VULCAN's own rule is unknown, so this is checked against its ticks on an
excused day during the build. The pairing happens in `timetableUiState`, joining on `date` and `position`.

**Lesson details** are a `DetailSheet`:

| Row | Value |
|---|---|
| Title | Subject, with the date below it |
| Time | Lesson number, then start and end |
| Status | Took place, Planned, Cancelled, Substituted or Moved, with the date for a move |
| Reason | The lesson's `note` |
| Attendance | The status label, from the matching row |
| Room | The lesson's room |
| Teacher | The lesson's teacher |

## Tests

The page uses `CalendarPage`, paged by week. Each week lists its tests under day headers, oldest first.
Rows show the subject, then the type and description, with nothing on the left. An empty week reads "No
tests this week".

Picking a day in the open calendar moves to its week and scrolls that day's header to the top. A day with
no tests lands on the nearest later header in the week. The existing dots mark test days.

Test details are a `DetailSheet` with subject, category, test date, description, who added it and the
date it was added. `ExamEntity` already holds all of these. The page and its rows take over from
`TestsScreen`'s plain list, and the more button keeps opening it.

## Attendance

`ViewSwitch` sits at the top with Calendar and Year.

**Calendar view** pages by day on `CalendarPage`. Rows show the status icon, the subject, then the lesson
number and time. Tapping one opens its lesson's sheet, or a sheet built from the attendance row if no
lesson is cached. The legend sits under the calendar and only lists statuses found in the shown month.

| Page state | Shows |
|---|---|
| Entries | The lessons, by position |
| Holiday | The holiday's name |
| Nothing marked | "Nothing marked" |
| Not loaded | "Couldn't load this month" |
| Loading | The loading indicator |

**Day colours.** `DayMarks` gains `attendance`, the day's worst status in the order absent, late,
excused late, excused, exempt, school reason. A day of plain presence has no colour. In the grid the day
takes that colour, and a neighbouring day of the same colour in the same row joins it into one pill.
`attendanceRuns(week, marks)` works this out as a plain function. Timetable and Tests pass no attendance
marks, so they don't change. VULCAN's colours for a partly absent day haven't been seen, so worst status
is the app's own rule.

**Year view.** The overall percentage on top, from the current term's `presence_month` month 0, or the
existing calculation if that row is missing, and hidden when neither exists. Below it, months from every
cached term, newest first, each as a section with four icon rows:

| Row | Value |
|---|---|
| All absences | `absences + absencesJustified` |
| Excused | `absencesJustified` |
| Unexcused | `absences` |
| Late | `lateArrivals + lateArrivalsJustified` |

The old attendance hero and count rows are removed.

## Behaviour data

This comes first, because it may change the request.

1. A throwaway test tries `mobile/grade/behaviour/byPupil` with other period and paging values, then
   checks whether the rows sit in other endpoints already in `docs/hebe-protocol.md`. It records field
   names and row counts. It must run in the real package, because the key belongs to that process and
   the `.qa` build has no pairing. It's installed with `adb install -r` and run with `am instrument`,
   never a `connected*AndroidTest` task, and it's deleted afterwards.
2. If nothing returns them, the work stops and the user is asked before the official app's code is
   searched for the path.
3. If the rows still can't be found, the Behaviour group stays hidden and the user is told.

The check must not touch the real pairing, so the app is installed over, never uninstalled. Any new field goes through a Room migration with a test, as in
part 1. `docs/hebe-protocol.md` records what's found, and the unused `Behaviour` path is corrected or
removed.

## Code structure

- `ui/components`: `ViewSwitch`, `DetailSheet`.
- `ui/calendar`: `CalendarPage`, plus `weekTarget`, `pageJump` and `attendanceRuns` in `CalendarLogic`.
- `ui/grades`: `SubjectScreen`, `BehaviourScreen`, `TermResults`.
- `ui/today`: chips and hero logic in `TodayUiState`.
- `ui/details`: the lesson and test sheet content, because Today, Timetable, Tests and Attendance all
  open them.
- `ui/navigation`: `Route.Subject` and `Route.Behaviour`.

Screens keep `(state, onEvent)` with `Modifier` as the first optional parameter, and state mappings stay
pure Kotlin. Every string goes in `values`, `values-pl` and `values-uk`. `SampleData` grows to cover every
screen, including all seven statuses, behaviour rows, term results and a lucky number.

## Build order

1. Behaviour data check.
2. Shared pieces and the Timetable bug fixes.
3. Timetable.
4. Tests.
5. Attendance.
6. Grades and Behaviour.
7. Today.

Today is last because its rows open the other screens' sheets and pages. It all lands on one branch and
one PR, so `main` never holds half-changed screens.

## Testing

- JVM: `weekTarget` across month, year and range ends, `pageJump`, `attendanceRuns`, day marks, year rows,
  completion, year averages, behaviour totals, today's hero states, and chip contents and fallback.
- Device, on the `qa` build through `:app:connectedQaAndroidTest`: view switching, far day jumps, week
  changes, sheets opening and closing with back, the subject and Behaviour pages, and Tests day jumps.
- Layout: the switch, chips, sheet and year rows at 1.3× text and on a 360dp-wide screen.
- Smoothness: janky frames from `dumpsys gfxinfo` on a non-debuggable build, paging days and switching
  views.
- Manual: screenshots in dark and light, in all three languages, on sample data.
- Live: every screen on the real account, comparing Timetable ticks, year totals and Behaviour with the
  official app.

## Not in this part

- Notes, messages, announcements, homework and attendance per subject.
- Avatars, several accounts, accent colours, school details and notifications, in part 4.
- The fade during predictive back, its direction, and startup speed, in part 5.

## Risks

| Risk | Plan |
|---|---|
| Behaviour rows can't be found | The group stays hidden and the user is told |
| Proposed, final, lucky number and rare statuses have no real values yet | Built on sample data, and each hides or shows a dash when empty |
| The completion rule differs from VULCAN's | Checked against the official app, and it's one function to change |
| Month 0 may cover one term rather than the year | Only one term exists so far, so this is rechecked when term 2 starts |
| Sliding full pages may cost frames | Measured on a non-debuggable build, and blur stays limited to floating controls |
