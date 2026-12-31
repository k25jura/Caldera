# Landscape and tablet layout

**Why:** the app only stretched its phone layout. Sideways, the bars and pickers left room for about one and a half lessons.

**Goals:** use the width for a second pane, keep the same look, springs and glass as upright, and keep content clear of the camera cutout.
**Not in scope:** moving parts of the interface around (the customization idea), and any change to upright phones.

## Approaches
1. One rail and two panes, built on the app's own components (chosen). Same look and motion, no new dependency.
2. Material's adaptive library. Less code of ours, but its panes and rail bring their own look and motion.
3. Only cap the content's width. Cheap, but wastes the space and keeps the bars that eat the height.

## Rules
- A window is wide from 640 dp. Below that nothing changes, split screen included.
- Home, wide: a floating glass rail holds the account, the tabs, More and refresh, and there is no top bar. It has labels from 840 by 600 dp.
- The rail is vertical, so tabs slide up and down with its indicator.
- Timetable, Tests, Attendance: the month stays open at the start; the day or week, and the year view, are beside it.
- Grades: subjects at the start, the shown subject's grades beside them.
- Today: the next lesson and new grades at the start, the rest beside them.
- Mail, School, Settings: list and opened page side by side. Pushed pages cover the rail, as they cover the pill upright, and both panes move as one card.
- Other pages are one centred column of at most 640 dp.
- What a pane shows changes with one shared motion, `paneSwap`.

## Home screen widget
- Shows what Today shows: the lesson on now or next, its room, the lessons after it and the lucky number. A taller widget has more of them, up to six lines, and goes on into the next school day. No grades, as anyone can see a home screen.
- RemoteViews, not Glance, so there is no new dependency. It takes the wallpaper's colours, and Google Sans by its system name, so a phone without it shows its own font.
- It updates when the diary changes, when a lesson starts, five minutes before one ends, at midnight and when the app is left.
- The alarm is inexact and doesn't wake the phone, so a change can come up to about ten minutes late. Exact ones need a permission.
