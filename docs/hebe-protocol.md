# Hebe protocol notes

What `:vulcan-hebe` implements, and why, where the reference clients disagree. VULCAN publishes no
schema, so this file plus `HebeProtocol.kt` is the record of each choice.

## Reference repositories

The brief's `wulkanowy/wulkanowy-sdk` does not exist on GitHub. These were used instead:

| Repository | State | Used for |
|---|---|---|
| `wulkanowy/sdk` | archived, 2024 | Baseline structure |
| `Pengwius/wulkanowy-sdk` | last commit 2024-07; what freewulkanowy builds against | Routing, tenant errors |
| `wulkanowy/uonet-request-signer` | archived | Signing, known-answer vectors |
| `bbrjpl1310b/iris` | active, 2025-12 | Newest evidence: endpoints, envelope, status codes |
| `hypedevss/hebece` | 2025-05 | Cross-check on headers and grades |

`Pengwius/freewulkanowy` has had no protocol commits since 2024.

## Flow

1. `GET komponenty.vulcan.net.pl/UonetPlusMobile/RoutingRules.txt` and match the token's first
   three characters. Unsigned.
2. `POST {base}/{symbol}/api/mobile/register/token` with the public key, token and PIN. Signed.
3. `GET {tenant}/api/mobile/register/hebe?mode=2` lists accounts, including `Unit.RestURL`.
4. `GET {Unit.RestURL}/mobile/grade/byPupil?...` with `vHint: {pupilId}`.

## Signing

```
Digest:         SHA-256={base64 sha256 of the body}     (omitted when there is no body)
vCanonicalUrl:  lowercase percent-encoded "api/mobile/..."
vDate:          Fri, 30 Oct 2026 07:45:01 GMT
Signature:      keyId="{fingerprint}",headers="vCanonicalUrl Digest vDate",
                algorithm="sha256withrsa",signature=Base64(SHA256withRSA({base64}))
```

The signed text is the header *values* concatenated, in that order, with no separators. The base64
digest is signed without its `SHA-256=` prefix.

## Where the references disagree

| Question | Sources | Choice | Reason |
|---|---|---|---|
| Register path | SDK `register/new`, iris `register/token` | `register/token` | Newest; the live server routes it |
| Canonical URL includes query? | SDK and iris no, hebece yes | Path only | Proven against queries with spaces, such as `lastSyncDate` |
| Certificate | SDK and iris `RSA_PEM`, hebece `X509` | `RSA_PEM` | The form both token-flow clients use |
| Key id | SDK MD5 of base64 key, iris MD5 of PEM, hebece SHA-1 of cert | MD5 of base64 key | The live server treats it as opaque and echoes it back |
| `Base64(...)` casing | Android signer and iris `SHA256withRSA`, hebece lowercase | `SHA256withRSA` | Matches the two signers |
| `Digest` on GET | SDK sends a digest of `""`, iris and hebece omit | Omit | Newest behaviour |
| `Timestamp` | SDK milliseconds, iris and hebece seconds | Seconds | Newest behaviour |
| `/api/...` under `RestURL` | SDK appends, iris expects it included | Append only when missing | Handles either shape |

## Data endpoints

All are `GET` on the unit's `RestURL`, with `vHint` set to the pupil id, and take `lastSyncDate`,
`lastId` and `pageSize`.

| Domain | Path | Extra query |
|---|---|---|
| Grades | `mobile/grade/byPupil` | `unitId`, `pupilId`, `periodId` |
| Term grades | `mobile/grade/summary/byPupil` | `unitId`, `pupilId`, `periodId` |
| Subject averages | `mobile/grade/average/byPupil` | `unitId`, `pupilId`, `periodId` |
| Behaviour points | `mobile/note/byPupil` | `pupilId` |
| Timetable | `mobile/schedule/withchanges/byPupil` | `pupilId`, `dateFrom`, `dateTo` |
| Timetable changes | `mobile/schedule/changes/byPupil` | `pupilId`, `dateFrom`, `dateTo` |
| Attendance | `mobile/lesson/byPupil` | `pupilId`, `dateFrom`, `dateTo` |
| Monthly attendance | `mobile/presence/stats/perMonth` | `pupilId`, `periodId` |
| Tests | `mobile/exam/byPupil` | `pupilId`, `dateFrom`, `dateTo` |
| Lucky number | `mobile/school/lucky` | `pupilId`, `constituentId`, `day` |
| Holidays | `mobile/school/vacation` | `pupilId`, `constituentId`, `dateFrom`, `dateTo` |
| School information | `mobile/school/info` | `pupilId` |
| Teachers | `mobile/teacher/byPeriod` | `pupilId`, `periodId` |

`constituentId` is `ConstituentUnit.Id` from the account. Holidays answer 404 without it, even with
`unitId`, which iris does not send either.

## Observed on a real account, 2026-10-30

Recorded on a Pixel 8 Pro with a throwaway test inside the app, because the key belongs to the app's
process. It logged field names, types and flags, plus values for a short list of non-personal
fields. All of these endpoints answered status 0.

**Account.** `Periods` listed one term in `mode` 1, 2, 3 and with no mode, so a school may list only
the current term. `Journal.StartAt` and `EndAt` give the school year. `Unit.DisplayName` can contain
a doubled "im. im." that `Unit.Name` and `Unit.Patron` do not. `Capabilities` here were `REGULAR`,
`AVG_ENABLED`, `POINTS_ENABLED`, `LESSONS_VISIBLE`, `PLANNED_VISIBLE`, `LUCKY_NUMBERS`,
`QUESTIONNAIRES`, `ANNOUNCEMENTS` and `SELF_HOSTED`.

**Grades.** `Column.Color` is an RGB int, and 0 means none was set (21 of 33 here). `Value` is null
for `nb`, `np` and `+`. `CorrectedGrade` is a whole grade nested inside the original, in the same
column and created later. It is not a top-level row. Replacing the original with it matches
`Average` on 14 of 14 subjects, against 13 of 14 without it. `Average` is text in the form `4,50`.

**Term grades.** Summary rows exist for every subject with `Entry_1`, `Entry_2` and `Entry_3` all
null. wulkanowy/sdk and szkolny-android read `Entry_1` as proposed and `Entry_2` as final. This has
not been seen with values.

**Behaviour.** VULCAN's Behaviour rows are in `mobile/note/byPupil`, checked against the official app
on 2026-10-31: the same four rows, points and dates. `mobile/grade/behaviour/byPupil` answers with no
rows, with or without `unitId`, and 404 without `periodId`. A row has `Id`, `Key`, `IdPupil`,
`Positive`, `ValidAt`, `ModifiedAt`, `Points`, `Content`, `Category` (`Id`, `Name`, `Type`,
`DefaultPoints`, `Kind`) and `Creator` (`Id`, `DisplayName`, `Name`, `Surname`). `Positive` was false
on all four although they award points, so it isn't read. The list isn't per term.

**Timetable.** `Change.Type` is 1 exempted, 2 substituted, 3 moved and 4 class absent. It appears at
the top level and again under `Substitution.Change`, and the two can differ, so the top level is
read first.

- `Substitution.Subject`, `Room` and `TeacherPrimary` were null on all 14 rows, because the top-level
  row already holds the replacement.
- A moved lesson sets `Substitution.ChangeDateAt` and `Substitution.TimeSlot`, and can arrive with a
  `DateAt` before the requested range.
- `Change.Separation` marks a lesson split between groups. It arrives as two rows of one lesson, with
  the same `Id`, `Substitution`, subject, teacher and room, differing only in `Change.Id` and
  `Change.Type`. One group's lesson is off (type 1) and the other's is substituted (type 2), and the
  two groups do not overlap.
- The timetable carries changes for groups the pupil is not in. Which group is the pupil's shows on
  the planned rows: `Distribution` named one language group on 132 of 346 rows and the other on none.
  Attendance is no guide, because a combined lesson there can carry the other group's name.
- `TeacherAbsenceEffectName` explains the change, for example "Czytelnia" or "Uczniowie przychodzą
  później".
- `Event` was null throughout, even on a day taken up by a trip. That day's lessons came as class
  absences, and the trip itself is in `mobile/trips/byPupil`.

`mobile/schedule/changes/byPupil` is the only source of a change's own subject, teacher, group and
effect. Its `Id` equals the lesson's `Change.Id`, and `ScheduleId` the lesson's `Id`. On a type 2 row
the subject and teacher differ from the plan. It also returned a row whose `ScheduleId` was not on
the pupil's timetable, so it adds detail to `withchanges` rows rather than replacing them.

**Attendance.** `TimeSlot.Position` is the lesson's number. `LessonNumber` never matched it in 29
rows, so it means something else. Joining attendance to the timetable on date and `Position` matched
28 of 29. Over a whole term, only `obecność` (`●`) and `nieob. uspraw.` (`u`) appeared. Lateness,
exemptions and school reasons have not been seen.

**Trips.** Recorded through the app on 2026-11-01, logging key names and booleans only. On a
timetable row for a trip day (2026-10-30), the trip's name sits in `Substitution.Reason`, and nowhere
else: it was the only string field containing it. `Event` stayed null. The row has the usual keys
(`Change`, `Substitution` with `ClassAbsence`, `Change.Type` 4) and nothing trip-specific. Attendance
had no rows at all for that day: the term's rows ran from 2026-09-01 to 2026-10-29, so the trip day is
absent from `mobile/lesson/byPupil` and its name cannot come from there.

**Substituted lessons.** For `Change.Type` 2 rows, top-level `Subject.Id` is compared with `Subject.Id`
on the `schedule/changes` row that has the same `Change.Id`. The two never matched: of 10 rows, 8
differed (6 finished before 2026-11-01 and 2 upcoming) and 2 finished ones had `Subject` missing on
one side. So both subjects are available whether the lesson is upcoming or finished, one in the
`withchanges` row and one in the `changes` row. Which of the two is the plan was not checked, because
that needs values.

**Monthly attendance.** `perMonth` returns a row with `Month` 0 holding the term total, beside one
row per real month, so summing the rows counts everything twice. The total's `PresencePercentage`
equals present lessons over all marked lessons.

**Unavailable here.** `mobile/announcements/byPupil` answers 404. `mobile/lesson/planned/byPupil`
returned no rows despite `PLANNED_VISIBLE`.

## School information and the class teacher, 2026-11-02

`mobile/school/info` answers with `Id`, `Topic`, `Content`, `DateAt`, `ModifiedAt`, `Availability` and
`UnitId`. Its rows are school-wide text, so they are logged as counts only. A successful answer with
no rows replaces the cache with none. `ModifiedAt` carries no zone and is read as Polish wall time.

No field names this pupil's class teacher. `mobile/teacher/byPeriod` returned 149 rows with 25
distinct `Description` values; 3 contain `wychowawc`, and between them they cover the whole school.
None of the 7 `EducatorsList` names carries a marker. The app therefore shows no class teacher, only
the educators from `EducatorsList`.

## Verified through the app, 2026-10-31

A real account upgraded from schema 1 to 2 on a Pixel 8 Pro with its pairing intact, and all nine
sync domains recorded success. Subject averages from corrected grades matched VULCAN on 14 of 14
subjects, and term attendance matched its 74.42%. All 9 rows of a day with two split lessons were
stored with the right subject, teacher and group. Behaviour, term entries and the lucky number had
no real values to store: there were no behaviour rows, every `Entry_*` was null, and the check ran on
a Saturday with no number.

## Bugs deliberately not ported

- Upstream's Android signer formats `vDate` with `hh`, which is 12-hour: 16:03 is signed as 04:03.
- The SDK's `TimestampFormatted` has the same `hh` bug.
- iris sends local time labelled `GMT` in `vDate`, which is only right on a machine set to UTC.
- iris looks tokens up by the whole token rather than its prefix, so `get_base_url_by_token` can
  never match. Its hardcoded table is also why this client reads `RoutingRules.txt` instead.
- Default-locale date and case handling. The device is Polish; everything here pins its locale.

## Observed on the live server, 2026-10-30

Sent by hand with a throwaway key and the fake token `3S1PROBEFAKE`, so no account was involved.

| Request | Answer | Meaning |
|---|---|---|
| Register, tenant `warszawa` | Status 110, `AppUnsupported` | This tenant refuses `DzienniczekPlus 2.0` before reading the token |
| Accounts, tenant `warszawa` | Status 108, certificate `{our fingerprint}` not found | The `Signature` header parses; the key id is read correctly |
| Register, unknown tenant | HTTP 500 with JSON Status -1, `TransactionException` | A mistyped symbol |
| Accounts, unknown tenant | HTTP 200 HTML page titled Eduone | HTML can arrive with a 200 |

`LiveGradesTest` then passed on a Pixel 8 Pro (Android 17) on 2026-10-30, using a real token and an
AndroidKeyStore key: registration, accounts and raw grades all returned status 0. That confirms the
choices in the table above for this tenant, including `register/token`, `RSA_PEM`, the path-only
canonical URL and the 2025 app version string.

`AppUnsupported` is therefore a per-tenant refusal rather than a refusal of this client as a whole.
If a tenant returns it, the school has probably moved to eduVULCAN, or the app version string has
aged out. The first needs the `register/jwt` flow, not a change to the app identity.

## QR pairing code

The QR code on VULCAN's "add a device" page is base64 (MIME, so line breaks are allowed) of
AES/ECB/PKCS5Padding with the fixed key `tDVS4ykCBBAeN33h`, from szkolny-android
`Utils.VulcanQrEncryptionUtils`. The plaintext is `CERT#https://host/{symbol}/mobile-api#{token}#ENDCERT`.
The symbol is the first path segment and the token is the single-use pairing token. Anything that
does not decrypt or match this shape is not a pairing code, and `HebeQrCode.decode` returns null.

## Live test

The token is single-use, and each run registers a new device.

1. Copy `live-test.properties.example` to `live-test.properties` and fill it in.
2. Run `./gradlew :vulcan-keystore:connectedDebugAndroidTest` with the phone connected.
3. Read the output with `adb logcat -d -s VulcanLive`.

A spent token makes this test fail with `UsedToken`, so empty or delete `live-test.properties` after
a run. With no values the test skips itself and the rest of the device suite still runs. The test
app's uninstall destroys the key, so the device entry a run leaves behind can be removed in the web
register.
