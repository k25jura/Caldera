# Screens review

The user's review of part 3, still on branch `screens`. It changes Today, Grades, Timetable, Attendance
and Tests, then the parts they share: the calendar, the view switch, the nav bar and tappable rows.
Mockups were agreed on 2026-11-01 in `.superpowers/brainstorm/`, last in `part3-round2.html`.

## Goal

Done means:

- Every item below is on screen, on real data where the data exists.
- It works in dark and light, in English, Polish and Ukrainian, at 1.3× text, and with glass off.
- The app upgrades from schema 2 to 3 on the Pixel with its pairing and data intact.
- The goals of the screens spec still hold: under 5% janky frames on a non-debuggable build, no
  `tween()` in app code, and no hex colours outside `ui/theme`.

## Evidence

From the official app on the user's phone, 2026-11-01, with their permission.

| Finding | Consequence |
|---|---|
| VULCAN colours test subjects by type: Kartkówka blue, Sprawdzian red, Praca klasowa purple | Test type is shown as subject colour, not a pill |
| VULCAN's term grades list every subject under Subject, Proposed, Final. All read "none" for now | Empty subjects still get a row. Only sample data may fill in values |
| On 30 Oct VULCAN's Attendance shows `Екскурсія - "Lalka"` with a green present icon in each lesson slot. The user confirms trips are attendance and timetable entries | Trips come from rows the app already downloads, so no trips endpoint is needed |
| VULCAN lists Monday 2 Nov's lessons 2 and 3 as cancelled | Next class must skip cancelled lessons, which `hero()` already does |
| A substitution shows the new subject and teacher with only a "substitution" label, never the lesson it replaced | Naming the replaced lesson goes beyond VULCAN, and depends on the data |
| Once a substituted lesson is complete, VULCAN treats it as a normal lesson in that slot | Finished substitutions look plain. The replaced lesson may no longer be available by then |
| The app writes the replacement over a lesson's subject | The planned subject is lost today, if it's sent at all |

`docs/hebe-protocol.md` says `Substitution.Subject` is null and that a type 2 row's subject differs from
the plan, so where the planned subject survives has to be confirmed before relying on it.

## Data

Schema goes from 2 to 3, with a tested migration.

**Recording first.** With the throwaway androidTest described in `docs/hebe-protocol.md`, record field
names and flags only, for:

- The `mobile/lesson/byPupil` and `withchanges` rows on 30 Oct, to find the field holding the trip's name.
- An upcoming type 2 lesson in `withchanges` beside its row in `schedule/changes`, and a finished one.

Record the results in `docs/hebe-protocol.md`.

**Trips.** Recorded on 2026-11-01: the name is in `Substitution.Reason` on `Change.Type` 4 timetable rows, and `mobile/lesson/byPupil` has no rows for that day. So `LessonEntity` gets a nullable `tripName`, and the Timetable shows it as the lesson's title, with no strikethrough or tint. Attendance adds a display-only row for it with the present icon, as VULCAN shows, which never counts towards totals. There's no new endpoint or sync domain.

**Planned subject.** Add a nullable `plannedSubject` to `LessonEntity`, set only on a substituted lesson
whose plan differs from its replacement. When it's unknown, the row says only "Substitution", as VULCAN does.

**Read grades.** Add a `grade_read` table of grade ids. It is separate from `grade`, so a sync can't
reset it.

- A grade is unread when it's younger than 7 days and not in `grade_read`. Older grades count as read,
  so upgrading doesn't mark the whole year as new.
- Expanding a subject on Grades marks its grades read.
- Tapping a grade on Today marks that subject's grades read.
- "Mark all read" sits at the top of Today's New grades list.

**Attendance types.** `ExcusedLate` and `SchoolReason` already exist, with labels and styles. No change
beyond confirming they map once real rows appear.

## Today

- The top bar holds the avatar, the date with any holiday name under it, and refresh. There's no badge.
- Below it, outside any container: a caption like "Next class, Monday", the subject large in primary
  and extra bold, then time and room. The lucky number stays on the right.
- Tests read `date - description`. New grades read the same way, with the grade on the right.
- A test row has no type pill. Its subject takes the test colour, and the type stays in the detail sheet.
- Tests and changes cover today to this Sunday, so past ones stay out. On Saturday and Sunday they cover
  the next Monday to Sunday instead. Nothing further ahead shows.
- New grades shows unread grades only, and its chip disappears at zero.
- Changing chip slides the list left or right on the same motion as the timetable, in chip order.

## Grades

- The heading is "Calculated average" in primary at `titleLarge`, the "may differ" line, then the number
  with no counting. The term picker stays.
- Tapping a subject expands it in place, and the arrow turns on the spring as it opens and closes. Rows
  below move with the expansion. Only one subject is open at a time, so the page stays short.
- Expanded rows are `GradeRow` from `SubjectScreen`, keeping category, weight, date, comment and
  `was 3-`. The term and year averages come first, because the review asked for both.
- `SubjectScreen`, `BehaviourScreen`, `Route.Subject` and `Route.Behaviour` are removed.
- Tapping a grade on Today switches to Grades, opens that subject and scrolls it into view.
- Grades are text in their own colour, with no filled background, everywhere `GradeText` is used.
- A small red dot sits at the top corner of an unread grade, in the preview row and the expanded row.
- `+N` is darker text. In light theme "darker" means lower contrast against the row than the grades.

**Behaviour** expands the same way. The row has one line, "Zachowanie: 30", from the existing total
string, localised, with no average. Its rows look like grades: heading, comment and date, points on the
right. It has no unread dots.

**Term results.** The average is removed, and so is the proposed and final text under the subject. A
header line reads Subject, Proposed, Final. Each row holds the subject and two text grades in fixed
columns: proposed in `onSurfaceVariant`, final in primary, and a dim dash when empty. There are no
backgrounds. Long subject names wrap rather than shrink the columns.

Every subject gets a row, grades or not, matching VULCAN's list. `results` currently comes from
`term_summary` alone, so check it against VULCAN on the real account and add any missing subjects from
the term's timetable. `SampleData` may invent values for the test account. Real accounts never get
invented values: an empty grade stays a dash.

## Timetable

- Cancelled lessons sit on a red tint with the existing strikethrough. Upcoming substituted, moved and
  changed lessons sit on an amber tint. Amber is a new theme token pair for dark and light.
- An upcoming substitution shows the new subject and teacher and reads "Substitution for Geografia",
  or just "Substitution" if the planned subject isn't known.
- A finished substitution looks plain, like VULCAN. Its detail sheet adds "Replaced Geografia" only if
  the planned subject is still known.
- Lesson numbers stay on the left through `LessonGlyph`. Today's Changes list uses the same rows.

## Attendance

- The heading matches Grades: "Attendance this term" in primary at `titleLarge`, moved above the number,
  with no counting. Remove `CountUpNumber` once nothing uses it.
- Trips show as described under Data.
- In Ukrainian, `attendance_status_excused` becomes "Виправдано". The Year view's "Обґрунтовані" stays,
  because it's a plural heading.

## Tests

- The subject takes the test colour, on this page and on Today. `testTypeColor(type)` lives in `ui/theme`
  and matches VULCAN's type names ignoring case: red for sprawdzian, purple for praca klasowa, blue for
  kartkówka. An unknown type stays `onSurface`.
- `MorphingCalendar` gets `pickDays: Boolean = true`. Tests passes false: days aren't tappable and show
  no selection circle, and weeks and months still move.

## Shared

- **Tappable rows.** `GroupRow` draws a trailing `›` whenever it has `onClick` and no trailing content
  that says otherwise. Expanding rows use the turning arrow instead.
- **View switch.** Find the end-of-slide snap and fix its cause. The first suspect is `ViewSwitchContent`
  running two springs, one for `AnimatedContent` and one for `LocalPageOffset`, with `clipToBounds`
  cutting the overshoot.
- **Calendar sideways.** Weeks and months use the same pager motion as Tests' day list, so they look like
  pages that already existed. This replaces the `slide` animation in `MorphingCalendar`. The calendar
  also stops moving apart from the page.
- **Day circle.** The selection fades and scales in and out on a spring, with no sliding.
- **Handle.** Replace the straight tracking on release with a spring that starts slow and stretchy and
  ends fast with a snap. While the finger is down, resistance grows in the first part of the pull.
- **Month header.** The month name moves in from the rounded corner as the sheet opens.
- **Nav bar.** Replace the animations that look linear and stop dead with springs that settle, in
  `FloatingControls`.
- **Dropdown.** Options in `GlassMenu` fill the menu's width, so the press area covers the whole row.

## Order

1. Recording, then schema 3 and the mappers.
2. Shared rows, `GradeText`, colours and headings.
3. Grades, then Today, then Timetable, Attendance and Tests.
4. Motion, tuned on the Pixel, using a non-debuggable build for jank.

## Testing

- Unit tests cover the week window on each weekday, the unread rule, the migration, `testTypeColor`,
  the trip and planned-subject mapping, and empty subjects in term results.
- Device tests run only through `:app:connectedQaAndroidTest`, because a plain run wipes the pairing. The
  ones that open `Route.Subject` change to expanding in place.
- Each screen is checked on the user's real data on the Pixel, in all three languages.
- Motion is judged on the phone by the user, since tests can't tell a spring that feels right.

## Out of scope

Unread behaviour rows, re-flagging a corrected grade as new, and anything in the lists for parts 4 and 5.
