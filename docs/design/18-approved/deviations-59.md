# Deviations on #59's boards

Every difference between a board and the app that #59 knows of and does not fix: the element, the difference, why, and the issue
that owns it. Shots come from `HistoryShotTest` into `/tmp/strive-board-shots`; `python3 tools/compare.py <ID>` renders the board
beside them. dark-HC is compared first, then dark. The pull request quotes this list.

**No shot has been taken or compared yet.** The twelve boards (WO-21-records, expanded, plain; WO-24, WO-24-expanded; WO-25-edit,
dock, delete, unsaved; WO-26-all, strength, empty) have their tests, compiled and not run. Every row is read from the code, the
boards' markup and `motion.json`. WO-21-empty (#44), WO-26-running (#67) and MO-finish have no shot.

What the earlier files hold for shared parts is not repeated here: the glass's teal glow and hairline (deviations-42, -43), and the
34 pt the test window lacks at the foot, which puts WO-25-dock's dock and WO-25-unsaved's sheet that much lower.

| Board | Element | Difference | Reason | Owner |
|---|---|---|---|---|
| WO-21-records, empty | The headline's name | "Nailed it." and "Off-script." The boards say "Nailed it, Carl." and "Off-script, Carl." | The name comes from the profile, which is not built | #63 |
| WO-21-records | The headline in the app | "Off-script." after every workout. The shot reads "Nailed it." because the test gives the screen `fromTemplate = true` | Nothing in the app starts a workout from a template yet | #44 |
| WO-21-plain | The headline | "Off-script." The board says "Nailed it, Carl." | The issue's rule: a workout not started from a template is off-script. WO-21-empty draws the same workout with "Off-script, Carl." | #44; Carl may rule otherwise |
| WO-21-records, plain, empty | Sets | 14, 3 and 3. The boards say 15, 4 and 4 | The boards count the warm-up. O-25, WO-24 and the workout's own count leave it out | #59, by design |
| WO-21-empty | Save as template | Missing at the foot of the summary | Templates are not built | #44 |
| WO-21-records, expanded, WO-24, WO-24-expanded | Records | The tile reads "–" in grey, with no star and no sun edge. The list of records is missing, so what is under it sits higher on WO-21-records and WO-24, and the exercises and sets have no stars. The edge's glow and the stars' pop are not built either | Records are not built | #46 |
| WO-21-records, WO-24 | "goal 2–3" under Avg RIR | Missing, so the tiles are a line shorter | The goal is the template's | #44 |
| WO-21-expanded, WO-24, WO-24-expanded, WO-25-edit, dock, delete, unsaved | The week | The ISO week alone: "Week 45", and "46" and "45" in the Week row. The boards give the programme's: "Week 5 · Hypertrofi, block 1", "6 · Hypertrofi, block 1" and "5 · Hypertrofi, block 1" | Programmes are not built | #47 |
| WO-24, WO-24-expanded | The best sets' comparison | On every exercise with a last time: "same as last" on Bench Press BB, Incline Press DB and Tricep Pushdown, "↑ +1 rep vs last" on Tricep Dips. The boards compare Lateral Raise DB alone | No rule on the boards tells the bare rows apart, and WO-21 compares every row | #59, by design |
| WO-21-expanded, WO-24-expanded | The scrolled bar | Tinted as thick glass, but it does not blur. The content stops at its edge, as on the boards, so there is only the background to blur. The same on the edit and on History, which no board draws scrolled | `NavBar` (`ui/Bars.kt`) is a tint over its own row, as the open workout's bar is | #59 |
| WO-24-expanded | The name in the scrolled bar | Comes and goes at once. The open workout's bar fades its name | No motion note asks for a fade here | #59 |
| WO-21-expanded, WO-24-expanded | A set's badge | Its text has an 18 pt line box, the board's `.badge` 20. Both are centred in 22 pt | The text is body-small | #59 |
| WO-21, WO-24, WO-25, WO-26, scrolled to the end | The page's foot | 24 pt, plus the safe area after a workout or the bottom stack in a tab. The board's `.body` has 140 px | The page ends clear of what is really under it, also when an open workout's bar is there | #59 |
| WO-25-edit, dock, delete, unsaved | Save as template | Missing between Do it again and Delete workout, below the board's window | Templates are not built | #44 |
| WO-25-edit, dock, delete, unsaved | A superset's Add set buttons, below the board's window | "+", the letter, "Add set". The board has the letter first | `AddButton` (`workout/WorkoutScreen.kt`) is shared with the open workout and older than #59 | Carl to settle |
| WO-25-dock | The tab bar | Removed while the dock is open, where the board's dock covers it. It goes and comes back at once while the dock slides | The bottom stack lies over the tab's screens, so it would lie over the dock and take its taps | #59 |
| WO-25-delete, WO-25-unsaved | The glass over the edit | It blurs the edit's list, not the tab bar. WO-25-unsaved's sheet lies over the bar | The tab bar is outside the edit's glass source | Carl to settle |
| WO-25-unsaved | What is changed | Nothing on screen, as on the board. The test adds a rep to Tricep Pushdown's last set, below the window | The board draws every value it shows as it was | Not a difference |
| WO-26-all | Runs | No run rows, and the header says "4 workouts" without km, so week 45 has four rows and not six | Runs are not built | #67 |
| WO-26-running | Runs | "No runs yet". The board has two runs a week with their maps, and "2 runs · 22.3 km" and "2 runs · 21.3 km" in the headers | Runs are not built | #67 |
| WO-26-all, WO-26-strength | Record stars beside the chevron | Missing | Records are not built | #46 |
| WO-26-strength | "Extra" on Armar | Missing | What is extra is the programme's to say | #47 |
| WO-26-empty | Start a workout's width | Held to at least the board's 186 pt. A shorter label, as in Swedish, has more than the board's 32 pt each side. At larger text the label first grows into those sides, down to 16 pt each | The shared `ActionButton` has 16 pt each side | #59 |
| WO-21's motion | RPE segments | Fill at once. `motion.json` says 100 ms | The shared `Segments` (`ui/Controls.kt`) has no motion | Carl to settle |
| WO-25's motion | Delete | Back to History, where the workout is gone. `motion.json` has its row collapse over 350 ms | History is composed again on the way back, without the row | Carl to settle |
| None (WO-25 has no workout open) | An open workout's bar on the edit | Stands over the tab bar, as on every tab, and goes with it under the dock | The bar belongs to the tabs | #59 |
| None (no board draws it) | The comparison for a worse, timed or distance best | "↓ −1 rep vs last", "↑ +0:05 vs last". The arrow says better or worse, the sign more or less, so a faster carry is "↑ −0:05 vs last" | The first value that differs is named: weight, reps, metres, time | Carl to settle |
| None (no board draws it) | Do it again while a workout is open | An alert: "A workout is already open", "Finish or discard Push A first.", Cancel and Continue workout | Two workouts cannot run at once (Q46) | Carl to settle |
| None (no board draws it) | Done with sets not logged in the edit | WO-15's sheet with two answers, log them or save without them, and Keep editing. When no logged set would be left, the delete alert instead | An edit asks as Finish does | Carl to settle |
| None (no board draws it) | The time sheet over the summary and the edit | WO-08-time's sheet, titled Change start time or Change end time. Its caption is the day it will save, which changes as the wheels pass midnight | A corrected time can fall on another day | Carl to settle |
| None (no board draws it) | A skipped exercise | In the summary and the detail its name alone when it has no sets, opening to nothing. In the edit an overview card, one each for two that follow each other | The summary did so before #59. The edit uses the open workout's card | Carl to settle |
| None (no board opens the last exercise) | The hairline under an opened last exercise | Missing. The boards' opened block has a `border-bottom`, which would draw one at the card's edge | `ListBlock` (`ui/Lists.kt`) draws its hairlines between rows only | #59 |
| None (no board draws the empty text) | Running without runs | "No runs yet", grey and centred under the segments | The segment stands there before #67 fills it | #67 |
| None (no board draws it) | History's stuck week header, and a workout or week without volume | The header is opaque, with 8 pt over and under its text. The row leaves the volume blank, and the week in Strength shows its count alone | `motion.json` has the headers stick | Carl to settle |
| None (no board draws a large text size) | The tiles and History at large text | The four tiles go two and two over the standard size, and one by one over twice it. A History row's volume goes under the name over 1.5 times, and a week's sum goes under the week when it does not fit | A number wider than its tile would be covered by the next one | Carl to settle |
| None (Android) | An edit when Android recreates the activity: a rotation, a language change | The edit closes and its unsaved changes are lost. An exercise just removed can no longer be brought back with Undo, in the open workout too | The open screens are not restored, and `prepare()` runs then too: it writes a removal held for Undo and drops the edit's copy (ADR 0012) | Carl to settle |
