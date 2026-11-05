# Accounts review

The user's first device review of part 4, on branch `accounts` (head 3e5ec02, not pushed). It changes
Settings, the account page, Home and the calendar, and fixes two bugs found on the phone. Mockups were
agreed in the session on 2026-11-05. The review itself is recorded in the project memory as
`part-4-review-round-1`.

## Goal

Done means:

- Every item below is on screen on the Pixel, with real data where the data exists.
- It works in dark and light, in English, Polish and Ukrainian, at 1.3× text, and with glass off.
- The real pairing survives every install, which is done only with `:app:installDebug`.
- Each stage ends with the user's feel check before the next starts.

Not in this part: the absence excuse form, a named class teacher (no field identifies one), predictive
back and the first-seconds lag (part 5), and trimming the `notified` table (part 5).

## Settings

### Categories

The Settings page becomes a list of category rows, each opening its own sub-page:

| Row | Icon | Subtitle | Sub-page holds |
|---|---|---|---|
| Appearance | palette | Theme, accent, glass | Theme, wallpaper colours, accent, frosted glass |
| Notifications | bell | On or Off | Everything in Notifications below |
| Sync and data | refresh | Sync on open, or Off | Sync on open |
| Language | language | The chosen language | The language list |

Each sub-page uses `SubPageScaffold` with the row's name as its title, and new `Route`s:
`SettingsAppearance`, `SettingsNotifications`, `SettingsSync`, `SettingsLanguage`. The rows and their
contents are the existing ones, moved. Rows on Wallpaper or Glass that only exist on Android 12 and
later keep that rule.

### Notifications page

Top to bottom:

1. **Notify me**, with a bell icon.
2. **Check every**, with a clock icon, a dropdown of 15, 30 or 60 minutes.
3. A "What to notify" label, then the four category switches together in their own `RowGroup`: new
   grades, tests, absences and timetable changes, each with its icon.
4. A "VULCAN app" label, then **Watch VULCAN's notifications**, **Dismiss VULCAN's notification**, and
   the access row.

While Notify me is off, rows 2 and 3 are greyed out: drawn at reduced alpha, not clickable, and read by
TalkBack as disabled. The change uses the app's springs, no `tween()`. Dismiss is greyed out the same way
while watching is off.

Turning on watching while the app lacks notification access opens Android's access page instead of
setting the switch. The switch reads its state from the stored setting and the access together, and
the page re-reads access on resume, so returning with access granted shows watching on. Returning
without it leaves it off with a line saying access is needed.

### Bug: the permission dialog appears on the 2nd or 3rd tap

Reported on the Pixel (Android 17). The cause is not known. The fix starts with the
superpowers:systematic-debugging method on the phone: log, on the `.qa` build, each tap, whether the
launcher was called and what it returned, then fix the cause. The result is a test where one tap on
Notify me, with permission missing, asks once.

## Account page

### School section

- Journal number and current term sit side by side as two small tiles at the top of the section.
- One row holds the school's name and patron together, with the address under it.
- Educators and School information leave the account page.

### More menu

The navigation's More menu gains two entries, **Teachers** and **School information**, each opening its
own page. School information is the existing page, moved; it's hidden from the menu when there are no
rows.

### Teachers page

- A search field at the top. It matches a teacher's name or a subject, ignoring case and Polish
  diacritics, so `jezyk` finds `Język polski`.
- **Your teachers:** every teacher named on this account's lessons or grades, with the subjects they
  teach the pupil, built from those rows. Sorted by surname.
- **Everyone at school:** the rest of `mobile/teacher/byPeriod`, with the role VULCAN gives in
  `Description`. Sorted by surname.
- A teacher in both lists shows only under Your teachers.
- Names are matched to the school list as text, ignoring case and spacing. A name found on lessons but
  not in the school list still shows, with no role.

This needs `mobile/teacher/byPeriod`, so it becomes a sync domain, `Teachers`, stored in a new table
`teacher` (`id`, `name`, `surname`, `displayName`, `description`), with schema 5 adding only that table.
It's left out of the sync warning, as School information is. Names are school-wide data and appear in
logs as counts only.

### Picture crop

After a photo is chosen, a crop screen shows it under a circular frame that can be dragged and pinched,
with Cancel and Save. Save stores the area under the circle as the 512px JPEG, as now. The crop is kept
in memory only, and cancelling leaves the current picture. Large photos are sampled before showing, as
`AvatarStore` already does.

### Bug: pairing a parent account said the token was used

The token was fresh. VULCAN answered status 201 on the first Connect. The likely cause is OkHttp's
automatic retry: the first registration reached the server, the connection dropped before the reply,
and OkHttp sent it again, which used the token a second time. The user's device list also has the
official app's entry, so it neither confirms nor rules this out.

- Registration goes through a client with `retryOnConnectionFailure(false)`. Other requests keep
  retrying.
- The "token used" message adds a second line: check the device list on VULCAN's site and make a
  fresh token. In all three languages.

## Home

- Tests, timetable changes and new grades are grouped under date headers: "Today, Wed 5 Nov",
  "Tomorrow, Thu 6 Nov", then the date. The date leaves the cards.
- Within a day, changes are in lesson order and tests by time.
- A change whose lesson has ended disappears. A change with no end time disappears at the end of its
  day.
- A moved lesson shows on the day it moves to, with "Moved here from" and the source day.
- Bug: a changed lesson's number is now in the change colour, as on Timetable.

## Pages with a switch

Pages with a view switch, such as Grades and Term grades, get a gap between the switch and the content
when scrolled, matching the gap under the page title.

## Calendar

- **Day-off names:** the unfolded calendar shows a day off's name. A break across several days shows one
  label with its range, "Winter break, 19 Jan – 1 Feb".
- **Header animation:** the month name, arrows and today button fade and slide in and out with the
  springs as the calendar unfolds and folds.
- **Bug:** the weekday letters are drawn over the pull-to-refresh indicator. The calendar sits under the
  indicator instead.
- **Folded pull:**
  - The calendar follows the finger with growing resistance, and stops a short way past the handle.
  - Letting go past the stop springs it open. Letting go before the stop springs it back shut.
  - The opening bounce is limited so it never reaches the nav bar.

## Build

- Schema 5, adding only the `teacher` table, with a migration test from schema 4 holding a pairing row.
- Standing rules hold:
  - every string in `values`, `values-pl` and `values-uk`
  - no `tween()`
  - no hex colours outside `ui/theme`
  - CRLF source files
  - device tests look up text by resource, because the phone isn't in English

## Stages

1. **Settings and notifications:** categories, the Notifications page, the permission bug.
2. **Account page:** school section, More menu, Teachers, picture crop, pairing retry and message.
3. **Home:** date headers, ended changes, number colour, the gap under switches.
4. **Calendar:** day-off names, header animation, the overlap bug, the folded pull.

## Testing

- **Unit tests:**
  - search matching with diacritics
  - teacher list building and name matching
  - date grouping
  - hiding ended changes
  - day-off ranges
  - the pull's stop and release rule
- **`:vulcan-data:connectedDebugAndroidTest`:**
  - migration 4 to 5 keeping the pairing
  - the `Teachers` domain keeping rows on failure
  - registration not retried
- **`:app:connectedQaAndroidTest`:**
  - the Settings categories
  - greyed-out rows
  - Teachers search
  - the crop screen's Cancel and Save
  - Home headers
- **On the Pixel, `:app:installDebug`:**
  - the account is still there and all domains sync
  - the permission dialog appears on the first tap

Needed from the user: the feel check at each stage, and a fresh parent token to test parent accounts.
