# Accounts and personalisation

Part 4 of 5, based on `main` after PR #7. It delivers the Part 4 list of the user's review, plus the
user's additions: parent detection, account page headers, quick switching, QR login and a picture for
each account. Mockups were agreed in the session on 2026-11-02.

## Goal

Done means:

- One phone can hold several accounts, and switching shows the other account's cached data at once.
- The Pixel's real pairing survives the upgrade, with its data and key untouched.
- A new login can start from text or a QR code, and text remains the default.
- Each account can have a picture, and the app has an accent colour chooser.
- The account page has section headers and school details.
- Background checks notify about new grades, tests, absences and timetable changes, and the app can
  also react to VULCAN's own notification.
- It works in dark and light, in English, Polish and Ukrainian, at 1.3× text, and with glass off.

Not in this part: the absence excuse form and mailing, nicknames, manual picture cropping, an accent
colour per account, and predictive back (part 5).

## What the API allows

Checked on 2026-11-02 against the reference clients and a read-only probe on the Pixel. The probe
installed only a test package, sent GET requests, logged field names and non-personal flags, and was
removed afterwards. The official app's binary was not scanned.

| Topic | Finding | Consequence |
|---|---|---|
| Role | `Login.LoginRole` is `Uczen` here. szkolny-android reads `Opiekun` as a parent, and wulkanowy treats anything but `Uczen` as one. `CaretakerId` is null here. | Parent detection reads `LoginRole`. No parent account has been seen live. |
| Excuses | No excuse endpoint in the mobile API. wulkanowy sends excuses through the website. The mobile route is a message, through `mobile/messagebox/message` in szkolny-android. | The form belongs with mailing. This part only stores the role. |
| Several pupils | `register/hebe` returns a list, one entry per pupil on the login. This account has one. | A login with several pupils offers a choice, with no extra token. |
| QR code | Base64 of AES/ECB/PKCS5 over `CERT#https://host/SYMBOL/mobile-api#TOKEN#ENDCERT`, with the key published in szkolny-android's `Utils.VulcanQrEncryptionUtils`. | The code gives the token and symbol. The PIN is still typed. Not yet checked against a real code. |
| Pictures | No photo field in the account or teacher responses. | Pictures stay on the phone. |
| Push | VULCAN's pushes go through its own Firebase project. | Notifications come from background checks. |
| VULCAN's notification | Package `pl.edu.vulcan.hebe` is on the Pixel. wulkanowy listens with a `NotificationListenerService`. | The app can sync when one arrives, and can dismiss it. |
| School | `ConstituentUnit` and `Unit` carry name, address, patron and school topic. `mobile/school/info` returned 4 rows of `Topic`, `Content`, `DateAt`, `Availability`, `ModifiedAt`. `mobile/teacher/byPeriod` returned 149 rows with `Description` and `Position`. | School details come from these. |
| Class teacher | `EducatorsList` has 7 rows of `GlobalKey`, `Group` and `Name`. Which one is the class teacher is unknown. | See School details. |
| Doubled "im.im" | `cleanSchoolName` on `main` already covers `im. im.` and `im.im.`, with tests. | Check it on the phone. Fix only if it still shows. |

## Accounts

### Storage

Each account has its own database file. `vulcan.db` stays where it is and remains the database of the
paired account. New accounts get `vulcan-<uuid>.db`. Every table keeps its shape, so no row gains a
pupil id and no existing query changes. This was chosen over a pupil column on all 13 tables, whose
migration would risk the only real pairing.

A new small Room database, `accounts.db` in `:vulcan-data`, lists the accounts:

| Column | Meaning |
|---|---|
| `id` | Local id, a UUID |
| `pupilId`, `unitId`, `tenantUrl` | Identity, and what is needed to reach the server |
| `loginId` | Null until known. Accounts on one login share a key |
| `pupilName`, `classDisplay` | What the switcher shows without opening the account's database |
| `databaseName` | `vulcan.db` or `vulcan-<uuid>.db` |
| `keyAlias` | The KeyStore alias |
| `isParent` | Nullable. Null means not known yet |
| `picturePath` | Null means initials |
| `position` | Order in the switcher |

The active account's id is in the same database, in a one-row table, so a process death cannot leave
it pointing at a row in another store.

### Upgrade

On first launch, if `accounts.db` has no rows and `vulcan.db` holds a real account, one row is written
with `databaseName = "vulcan.db"`, `keyAlias = AndroidKeyStoreDeviceKey.DEFAULT_ALIAS` and
`isParent = null`, and it becomes active. The write is one transaction, and it runs before any screen
reads a repository. It never touches `vulcan.db` or the key. A sample account is not listed.

Each account database moves to schema 4, by additions only:

- `account` gains `loginId`, `loginRole`, `schoolTopic`, `constituentName`, `constituentAddress` and
  `constituentPatron`, all nullable.
- A new `school_info` table holds `id`, `topic`, `content`, `date` and `modifiedAt`.

Real accounts never get invented values, so these stay null until the next sync fills them. The sync
that writes `account` also copies `loginId`, `pupilName`, `classDisplay` and `isParent` to `accounts.db`.

### Keys

Each login has its own KeyStore key. The existing key keeps `vulcan-device-key`. A new pairing makes
`vulcan-device-key-<uuid>`. A login's several pupils share its alias and tenant.

`HebeRemote` takes the alias instead of always using the default. `forgetDevice` deletes that alias
only, and only when no other row uses it.

### Switching

`AccountManager` in `:vulcan-data` owns the list, opens each `VulcanDatabase`, and builds one
`VulcanRepository` per open account. `activeRepository` is a `StateFlow`. `AppViewModel` follows it with
`flatMapLatest`. `HomeViewModel` is keyed on the active account, so a switch builds a fresh one over
that account's repository, and a selected term or loaded month can't leak across accounts. The back
stack is not keyed, so a switch on the account page stays on that page. `SyncCoordinator` calls the active repository, and a switch does not cancel a running sync, because
each repository has its own lock.

A switch runs `requestSyncIfDue` for the new account, with its own last request time, so `syncOnOpen`
works per account.

### Pairing

`pair()` no longer calls `clearTables()` on a real account. Adding an account:

1. Makes a new key alias, then registers with it.
2. Calls `accounts()`. With one pupil, go on. With several, the screen asks which to add, listing
   those not already on the phone. Adding more of them later needs no token: "Add account" on an
   account whose login has others offers them first.
3. Creates the database, writes the account and periods, adds the row, and makes it active.

Any failure deletes the new key alias and the new database file, and leaves the active account as it
was. A pupil already on the phone shows `pairing_error_already_added` and adds nothing, and the new key
is deleted, though the token is spent and the user must be told so in that message.

Sample data stays apart. It is not listed in the switcher. Pairing from sample replaces it, as now.
"Add account" is not offered on sample data.

### Signing out

Sign-out acts on one account. It stops that account's sync, closes its database, deletes the file and
the picture, deletes the row, and calls `forgetDevice` as above. Another account then becomes active,
the next by `position`. With none left, the app goes to Pairing. The confirmation names the pupil.

Deleting `vulcan.db` is the same as deleting any other account's file.

### Switcher

- Long-pressing the avatar on any tab opens a `GlassMenu` listing accounts, with the active one ticked,
  then "Account page" and "Add account". A tap on the avatar still opens the account page.
- The account page has an avatar row at the top: the active account large, then the others, then a
  plus. With one account, only the large avatar and the plus show.

Both use the app's springs. The theme doesn't change on a switch.

## Parent accounts

`isParent` is `loginRole != null && !loginRole.equals("Uczen", ignoreCase = true)`. A null role stays
null. Parents see the same screens. The header line reads "Parent of Jan, 3A", and "Pupil, 3A" for a
pupil. When `isParent` is null the role word is left out.

## Login

The pairing screen gains a `ViewSwitch` with Text and QR code, starting on Text. It is shared by first
login and "Add account". For "Add account" it has a back arrow and no sample data button.

- QR opens a camera view on the page, using CameraX with bundled ML Kit barcode scanning, so it doesn't
  depend on Play services. Android asks for camera access the first time.
- `HebeQrCode.decode(value)` in `:vulcan-hebe` returns the token and symbol or null. It accepts digits
  and underscores in the symbol, which szkolny-android's pattern does not.
- On a good read the camera stops, a confirmation line shows, the token and symbol fill in, and focus
  moves to PIN with the keyboard open. The token is not displayed.
- A code that isn't VULCAN's shows `pairing_qr_invalid` while the camera keeps scanning.
- With camera access refused, the view explains and offers the Text form. The permission is not
  requested again unless the user taps retry.

The key and format go in `HebeProtocol`, cited to szkolny-android, as every other copied value is.
Unit tests use a code encrypted in the test. A real code is checked by decoding only, so no token is
spent.

## Personalisation

### Picture

A pencil badge on the large avatar opens a small menu: choose a picture, and remove it when one is
set. Choosing uses Android's Photo Picker, which needs no storage permission. The picture is decoded,
centre-cropped to a 512px square, saved as JPEG in `filesDir/avatars/<id>.jpg` and shown in the avatar
button, the switcher and the account page. Decoding runs off the main thread, with EXIF rotation
applied. A picture that can't be read leaves the current one and shows a message.

### Accent colour

Settings gains an accent row with eight swatches under Appearance: VULCAN blue (the default), violet,
red, orange, gold, green, teal and pink. `accentColor` is stored in `AppSettings`.

- While wallpaper colours are on, on Android 12 and later, the row shows as inactive with a line saying
  why.
- VULCAN blue uses the existing `LightFallback` and `DarkFallback`.
- The others come from `material-kolor` with a seed colour, overriding the tertiary roles so test dots
  stay amber, and surfaces follow from the seed.
- Seed colours live in `ui/theme`.

### Account page

Sections use `SectionLabel`, as Settings does:

- Avatar row, name, and role line.
- **School:** name and address, class teacher, term, journal number, and "School information".
- **This device:** sync and device model, hidden on sample data.
- **App:** Settings and About.
- "Sign out of this account" at the bottom.

"School information" opens a sub-page listing `school_info` rows by date, and is hidden when there are
none.

### School details

The name row prefers `constituentName`, falling back to `schoolName`. The address prefers
`constituentAddress`. The patron shows when `constituentPatron` or `schoolPatron` is set.

The class teacher row needs a real source. The plan's first task for this stage checks, on the phone
and logging only flags, whether `mobile/teacher/byPeriod`'s `Description` marks the class teacher. If
it does, the row shows that name. If not, the row becomes "Educators" with the names from
`EducatorsList`, and no teacher is guessed.

`school_info` is a new sync domain, so a failure there is recorded like any other and leaves its rows.

## Notifications

### Settings

Settings gains a Notifications section. Its master switch is off until the user turns it on, which
asks for `POST_NOTIFICATIONS` where Android needs it. With permission refused, the switch stays off and
a line explains.

- Check every 15, 30 or 60 minutes, default 60.
- A switch each for new grades, tests, absences and timetable changes, all on by default.
- "Watch VULCAN's notifications", then "Dismiss VULCAN's notification" under it.

### Background checks

`CheckWorker` is a unique periodic WorkManager job with a network constraint. It skips 22:00 to 06:00
local time. Turning the master switch off cancels it. Sign-out of the last account cancels it too, and
pairing reschedules it when the switch is on.

For each account in turn it runs a sync through that account's repository, and one account's failure
doesn't stop the next. A failed sync sends nothing. The job retries with WorkManager's backoff only
when every account failed.

### Finding what is new

`ChangeDetector` compares ids before and after a sync:

- Grades by `id`, against `grade_read` too, so a grade already seen in the app stays quiet.
- Tests by `id`.
- Absences by attendance row, counting only rows the app shows as absences.
- Timetable changes by `(id, date, position, changeId)`, for today onwards.

Ids already notified go in a new `notified` table in each account's database, keyed on domain and id,
so a later sync can't repeat them. An account's first sync stores everything and sends nothing. So does
the first sync after turning a category on, so a long-off category doesn't flood the shade.

### What is sent

One channel for each category, with one notification per account and category, grouped when several
are new. The text names the pupil when more than one account exists. Notifications use
`VISIBILITY_PRIVATE`, with a public version that names only the category. Tapping one switches to that
account and opens the matching tab.

No real grade or name reaches a log.

### Watching VULCAN's notification

`VulcanNotificationService` is a `NotificationListenerService`. The switch opens Android's access page,
because only the user can grant this, and the row shows whether it's granted. For a notification from
`pl.edu.vulcan.hebe`, with the switch on:

- It enqueues a one-time `CheckWorker` for all accounts, as unique work with `KEEP`, so a burst becomes
  one sync.
- With the second switch on, it calls `cancelNotification(key)`.

It reads only the package name, not the notification's content.

## Build

`vulcan-data` gains `accounts.db` and migrations. `app` gains CameraX, ML Kit barcode scanning,
WorkManager and `material-kolor`, each pinned in `libs.versions.toml`. The manifest gains `CAMERA` and
`POST_NOTIFICATIONS`, and the listener service, protected by `BIND_NOTIFICATION_LISTENER_SERVICE`.

Standing rules hold: every string in `values`, `values-pl` and `values-uk`, no `tween()`, no hex colours
outside `ui/theme`, CRLF source files.

## Stages

Each stage leaves the app working, and gets its own review.

1. **Accounts and switching.** `accounts.db`, schema 4, keys per login, `AccountManager`, pairing that
   adds, sign-out per account, role, the switcher.
2. **QR login.** Decoder, camera view, the switch.
3. **Personalisation and school details.** Pictures, accent, account page sections, school information.
4. **Notifications.** Settings, `CheckWorker`, `ChangeDetector`, the listener.

## Testing

- Unit: QR decoding, role reading, `ChangeDetector`, quiet hours, account ordering after sign-out.
- `:vulcan-data` device tests, which are safe: migration 3 to 4 with a pairing row, registry seeding
  from `vulcan.db` and that it runs once, adding and removing accounts, two databases staying apart,
  and a failed pairing leaving nothing behind.
- `:app:connectedQaAndroidTest` for the switcher, pairing screen and account page. Never bare
  `:app:connectedDebugAndroidTest`, and no sign-out, app data clear or uninstall on the real package.
- On the Pixel, `:app:installDebug`, then confirm that the real account is listed, all sync domains
  succeed, and the pairing survives.

Needed from the user: a real QR code on screen, decoded and not paired; a fresh token if a real second
account is to be tested. Parent accounts can only be tested with a parent login, so until then they
rest on the reference clients and unit tests.
