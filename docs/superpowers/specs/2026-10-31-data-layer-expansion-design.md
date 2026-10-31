# Data layer expansion

Part 1 of five from the review of the real-account build. It adds the data the later parts need and
fixes what the app reads wrongly today. Almost nothing changes on screen, except that lessons stop
saying "changed" when they were cancelled, substituted or moved.

The parts, in order:

1. Data layer (this spec)
2. Shared components: calendar, rows without filled tiles, dropdown, expanding navigation
3. Screens: Today, Grades, Timetable, Tests, Attendance
4. Accounts and personalisation, including notifications
5. Polish: predictive back, startup speed

## Goal

Everything parts 3 and 4 show is already in Room, proven against the user's real account, so those
parts are design work and not protocol work.

Done means:

- A real sync on the Pixel records success for every domain.
- The existing pairing survives the upgrade, with no new token.
- Lessons on 2 November 2026 read as cancelled or substituted, not as "changed", and only for the
  pupil's own group.
- Attendance rows carry the lesson's real number.
- Grades match VULCAN's average for all 14 subjects when corrections are applied.
- All JVM and device tests pass.

## Evidence

The structure below was recorded from the user's account on 2026-10-30, as field names and flags
only. `docs/hebe-protocol.md` holds the details. Where this spec and the reference clients differ,
the recording wins.

| Finding | Consequence |
|---|---|
| `Change.Type` is 1 exempted, 2 substituted, 3 moved, 4 class absent | Status comes from the type, not from `ClassAbsence` alone |
| `Substitution.Subject` and `Room` were null on all 14 rows | The top-level row already holds the replacement, so field-by-field merging still works |
| The nested `Change.Type` can differ from the top-level one (top 2, nested 1) | Read the top-level type first |
| A split lesson is two rows of one lesson, identical except `Change.Id` and `Change.Type`, sharing one `Substitution` | The key includes `Change.Id`, and neither row can describe itself |
| Each change's subject, teacher, group and effect are only in `schedule/changes`, whose `Id` is the lesson's `Change.Id` | Merge that row into its lesson |
| A planned row's `Distribution` only ever named the pupil's own group, never the other one, across 346 rows | A pupil's groups come from their planned rows, and a change for any other group is dropped |
| `TeacherAbsenceEffectName` holds text like "Czytelnia" | It explains cancellations, so it joins the note |
| `CorrectedGrade` is the newer grade, nested inside the original | Applying it matched VULCAN's average on 14 of 14 subjects, against 13 of 14 without it |
| `Column.Color` is an RGB int, and 0 on 21 of 33 grades | 0 means no colour |
| `LessonNumber` never equals `TimeSlot.Position`, which is the lesson's number | Use `Position` |
| `mobile/school/vacation` answers 404 without `constituentId` | Send it, from `ConstituentUnit.Id` |
| Only one term is listed, in every `mode` | Keep terms once seen; see below |
| Summary rows exist with every `Entry_*` null, and behaviour returns no rows | Their values are untested until teachers fill them in |
| `Journal.StartAt` and `EndAt` cover the school year | Use them for year-wide ranges, since `Periods` may not |

## Data shape

`AccountEntity` gains `constituentId`, `schoolShort`, `schoolAddress`, `schoolPatron`, `pupilNumber`,
`journalStart`, `journalEnd` and `educators`, a list of names stored as joined text. `schoolName`
has "im. im." collapsed to "im.", because the doubling is in VULCAN's `DisplayName`.

`PeriodEntity` gains `level`.

`GradeEntity` gains `color` (null for 0), `categoryCode`, `modifiedAt` and `replacedContent`. When a
grade has a `CorrectedGrade`, the row keeps the original's id, takes content, value, weight, column
and dates from the correction, and stores the original's content in `replacedContent`. Corrections
are followed to the end of the chain.

`LessonEntity`:

- The key becomes `id, date, position, changeId`, so a lesson moved within one day and a split
  lesson both keep all their rows. `changeId` is `Change.Id`, or 0 for an unchanged lesson.
- `status` becomes `Planned`, `Cancelled`, `Substituted`, `Moved`, `MovedHere` or `Changed`. Type 1
  and 4 and `ClassAbsence` are cancelled, 2 is substituted, and 3 is moved. `Changed` remains only
  for a type this client does not know.
- A moved lesson produces two rows. The original date gets `Moved` with `movedTo`, and the new date
  and slot get `MovedHere` with `movedFrom`.
- `changeGroup` holds the group of the lesson's own change. A change for a group outside the pupil's
  own is dropped, so that lesson reads as planned, and only the pupil's row of a split lesson stays.
  A change with no group applies to everyone. With no groups known yet, nothing is dropped.
- `note` is the first non-blank of `PupilNote`, `TeacherAbsenceEffectName` and `Reason`, preferring
  the lesson's own change row over the substitution.

`AttendanceEntity`:

- `lessonNumber` becomes `position`, read from `TimeSlot.Position`.
- It gains `startTime`, `endTime` and `groupName`.
- `status` gains `ExcusedLate`, `Exempt` and `SchoolReason`, to match the official legend.

Status is worked out in this order. Only plain presence has been seen live, so the rest follow the
field names and must be checked against real entries.

| Check | Status |
|---|---|
| No `PresenceType` | `Unmarked` |
| `LegalAbsence` | `SchoolReason` |
| Name starts with "zwolni" | `Exempt` |
| `Absence` and `AbsenceJustified` | `Excused` |
| `Absence` | `Absent` |
| `Late` and `AbsenceJustified` | `ExcusedLate` |
| `Late` | `Late` |
| `Presence` | `Present` |
| Anything else | `Other` |

New tables:

| Table | Key | Fields |
|---|---|---|
| `term_summary` | `periodId, subjectId` | `subjectName`, `position`, `proposed`, `final`, `average` |
| `behaviour_grade` | `id` | `periodId`, `content`, `columnName`, `comment`, `teacherName`, `createdAt` |
| `exam` | `id` | `subjectName`, `type`, `description`, `deadline`, `createdAt`, `modifiedAt`, `teacherName` |
| `lucky_number` | `day` | `number` |
| `day_off` | `id` | `name`, `start`, `end` |
| `presence_month` | `periodId, month` | `percentage`, `absences`, `absencesJustified`, `lateArrivals`, `lateArrivalsJustified`, `exemptions`, `absencesDueToSchool` |

`term_summary` joins two endpoints, so a subject in only one of them still gets a row. `Entry_1` is
proposed and `Entry_2` is final, as wulkanowy/sdk and szkolny-android both read them. `Entry_3` is
ignored. `average` parses VULCAN's `d,dd` text, and a blank is null.

## Sync

`SyncDomain` becomes `Grades`, `TermGrades`, `Behaviour`, `Timetable`, `Attendance`,
`AttendanceStats`, `Exams`, `LuckyNumber` and `DaysOff`. Each is fetched and recorded on its own, so
one failing leaves the others and its own cached rows alone. `Behaviour` is decoded with every field
optional but `Id`, because its real shape is unknown.

| Domain | Range or scope |
|---|---|
| Grades, TermGrades, Behaviour | Every cached term |
| Timetable | This week and next, as now, merged with `schedule/changes` for the same range |
| Attendance | Term start to today, as now |
| AttendanceStats | Every cached term |
| Exams, DaysOff | `Journal` start to end, falling back to the terms' dates |
| LuckyNumber | Today. An answer with no envelope means no number, not a failure |

**Terms stay once seen.** Syncing the account upserts the listed terms and clears `isCurrent` on the
rest, instead of replacing the table. VULCAN listing only one term might mean term 1 drops off in
February, and its grades must not vanish. A failed fetch for the current term fails the domain as
usual. A failed fetch for an older term keeps that term's rows and does not mark the domain failed.

**Months load on demand.** `ensureMonth(YearMonth)` fetches that month's lessons and attendance for
the calendars in part 3, and leaves the cache alone if it fails. It waits for `syncLock`, so a
sign-out cannot race it. A moved lesson's other row can fall outside the range; it is upserted
anyway, and that date's own sync corrects it.

`LuckyNumber` and `DaysOff` are skipped when `constituentId` is unknown, which happens only if the
first account refresh after the upgrade fails.

Substitutions come from `Timetable` rows whose status is not `Planned`. `schedule/changes` only adds
detail to those rows, because it also returned a row outside the pupil's timetable, with no subject
to show. A failure in either request fails `Timetable`. An earlier version of this spec left the
endpoint out; the live check on 2026-10-31 showed split lessons need it.

## Code structure

- `:vulcan-hebe` gains the remote models and client calls. Unpaged calls and the optional envelope
  get their own small helpers beside `fetchAllPages`.
- A new `AccountSync` class in `:vulcan-data` takes over the per-domain steps from
  `VulcanRepository`, which keeps its flows, pairing, sign-out and the sync lock. It would otherwise
  pass 400 lines.
- `RemoteMappers.kt` splits by domain once it outgrows one file.
- `SampleData` grows to cover every new table and status, so parts 2 and 3 can be built and tested
  without a real account.
- Screens change only enough to compile and to label the new statuses, in all three languages.

## Migration

The database goes to version 2 with a hand-written migration, tested with `MigrationTestHelper`
against the exported version 1 schema:

- Add the new columns to `account` and `period`, and create the new tables.
- Drop and recreate `grade`, `lesson`, `attendance` and `sync_status`, since all four are caches.
- Delete a sample account, which would otherwise show empty tabs. It returns to the pairing screen.

An empty `sync_status` makes `openSync` sync as soon as the app opens, so the cache refills itself.
The KeyStore key and tenant URL are untouched, so no token is needed. There is deliberately no
destructive fallback, because it would silently unpair the user.

Part 4's multiple accounts should use one database per account, so this schema carries no pupil id.

## Testing

- JVM: mapper tests from JSON shaped like the recording, with invented values, for every rule in
  this spec. Client tests for each new request's path and query.
- Device, `:vulcan-data`: repository tests for domain isolation, kept terms, and `ensureMonth`, plus
  the migration test. Running `:vulcan-data` tests does not touch the installed app.
- Device, `:app`: never `connectedAndroidTest` while paired, because it uninstalls the app and costs
  a fresh token. Install over the app with `adb install -r` and run `am instrument`.
- Live: a throwaway test reads `sync_status` and row counts on the Pixel, never row contents.

## Not in this part

- Any new screen, calendar or component.
- Detecting new items and notifications, in part 4.
- Attendance per subject, homework, notes, messages and school announcements, which are not needed
  by anything agreed so far.
- Showing new domains' sync failures on screen, which arrives with their screens in part 3.
