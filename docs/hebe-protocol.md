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

## School services and mail

These paths are relative to the same signed unit API root. The school-year window comes from
the journal, falling back to September through August. Each page replaces only its own Room
snapshot after a successful response. Opening a page refreshes its snapshot. A register sync
also checks the inbox for accounts with a mailbox. Failure there leaves register sync independent.

| GET path | Query in addition to the paging parameters |
|---|---|
| `mobile/homework/byPupil` | `pupilId`, `dateFrom`, `dateTo` |
| `mobile/meetings/byPupil` | `pupilId`, `from` |
| `mobile/announcements/byPupil` | `pupilId`, `view=6` |
| `mobile/schedule/extra/withchanges/byPupil` | `pupilId`, `dateFrom`, `dateTo` |
| `mobile/lesson/planned/byPupil` | `pupilId`, `dateFrom`, `dateTo` |
| `mobile/messages/{received,sent,deleted}/byBox` | `box` from `MessageBox.GlobalKey`, `pupilId` |
| `mobile/addressbook` | Only `box`, without paging |

The [iris API](https://github.com/bbrjpl1310b/iris/blob/master/iris/api/_base.py) describes the
school services. [Dzienniczek](https://github.com/barszczmm/dzienniczek) and
[eduVULCAN client endpoints](https://github.com/przemeklagod/eduvulcan-clone/tree/master/src/api/hebe/endpoints)
supply additional examples for the mailbox and requests. These are community references.
The new signed requests have been checked with MockWebServer. A school may reject them or
disable a service. No live mail or absence submissions were made during development.

- `POST mobile/messages` carries `BoxKey`, `Sender`, `Receiver`, `Subject`, `Content` and an
  optional reply `ThreadKey`. Sender and recipients use the directory's global keys and names.
  `Receiver` is an array, even for one recipient. An ambiguous teacher name requires an explicit
  selection. The editor sends plain text by default. It escapes literal tags and uses a small
  HTML subset (`b`, `i`, `u`, `br` in a `div`) for formatting. Live delivery and rendering
  in school clients remain unverified. Forwarding copies the message text and emphasis,
  showing HTTPS addresses beside link labels so the sender can review them.
- Opening unread inbox mail records a local read and attempts `POST mobile/messages/status`
  with `BoxKey`, `MessageKey` and `Status=1`. Moving mail to Trash uses the same endpoint with
  `Status=2`, following [Oshi’s VULCAN provider](https://github.com/Ogaku/Oshi/blob/eb36a49e32b6ea5c0bdabe560f4666e3414456f2/lib/providers/vulcan/vulcan_data.dart#L2194-L2216).
  Each confirmed move uses the server message key. Failed moves retain their cached originals.
  Permanent deletion, restoring mail and uploads have no verified contract here.
- Stars, manual unread reminders, drafts and homework completion are local to the account.
  Discarding a draft makes no server request. The reader opens HTTPS links and attachments
  and displays formatted text without loading external images.
- `POST mobile/presence/justification/lesson` carries `Reason`, `LessonClassId`, `PupilId` and
  `Pupil.LoginId` when supplied. Require an explicit guardian login and recheck the cached
  absence before sending. Save a submission flag only on success. Attendance changes on sync.
- `Links.QuestionnaireRoot` supplies an external HTTPS destination. There is no verified native
  form API in the references. Positive notes use `mobile/note/byPupil` and share read state
  with Grades. Nonzero points take precedence over `Positive`.

## Mobile register response details

These notes describe responses observed during device testing. Available fields and capabilities vary by school.

- **Account and terms.** Different account-list modes can all return only the current term. Use `Journal.StartAt` and `EndAt` for the school year. Read the capability list supplied by the server.
- **Grades.** `Column.Color` is an RGB integer and zero means unset. Non-numeric marks can have a null `Value`. A `CorrectedGrade` is nested in the original grade. Use the correction when calculating averages. The server's `Average` is text and may use a decimal comma.
- **Term grades.** Summary rows can have null `Entry_1`, `Entry_2` and `Entry_3`. The SDK and szkolny-android interpret the first two as proposed and final grades.
- **Behaviour.** The official app's notes correspond to `mobile/note/byPupil`. This list spans terms. `Positive` can be false even when a note awards points. Rows include dates, points, content, category and creator.
- **Timetable.** Top-level `Change.Type` takes precedence over the nested substitution change. Types 1–4 represent an exemption, substitution, move and class absence. Replacement details may be on the top-level lesson. Moved lessons carry `Substitution.ChangeDateAt` and `TimeSlot` and can originate before the requested range. Split groups can share a lesson ID while differing in change ID and type. Use planned-row `Distribution` to identify groups.
- **Substitution details.** Join `mobile/schedule/changes/byPupil` to a lesson using its change ID. The change can supply another subject, teacher, group or effect. A changes response can contain entries outside the pupil's timetable. `TeacherAbsenceEffectName` can explain the change.
- **Trips.** A timetable row can report a class absence with the trip name in `Substitution.Reason`, while `Event` is null and attendance has no row that day.
- **Attendance.** Join on date and `TimeSlot.Position` for the lesson number. A monthly attendance row with `Month` zero holds the term total. Exclude it when summing individual months.
- **School information.** `mobile/school/info` returns school-wide text with `Id`, `Topic`, `Content`, `DateAt`, `ModifiedAt`, `Availability` and `UnitId`. Read the zone-less modification time as Polish wall time. A successful empty response clears the cache. The teacher list describes staff across the school. The app displays `EducatorsList` because the response does not identify the pupil's class teacher.
- **Endpoint availability.** A school can return 404 for announcements or an empty planned-lessons response even when it advertises `PLANNED_VISIBLE`.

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
