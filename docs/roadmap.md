# Roadmap

From `dev` at `f19db6d`, reviewed 2026-12-23, to the finished product. **This file holds the
order and what blocks what. The issues hold the scope.** It replaces the build order in the
comment on #2, whose per-step boards and risks still stand.

**Where we are:** steps 1–7 of 24 are built (#56, #57, #42, #58, #48, #43, #59). No run on the iPhone is
recorded since the rebuild to the approved boards, and checkpoint 1, a real gym session, was
never recorded as done.

**The change of plan:** a new phase 0 comes before step 6. The review found ways to lose or
corrupt logged sets, and a log with no backup of its own, only the phone's. Both get worse with
every real session logged. #95's backup is built and ran on Carl's phone on 2026-12-24. Strength export is
built in #70, part 1; the rest waits for step 23.

Status: ☐ not started · ◐ partly built · ☑ done.

## Phase 0 · A log you can trust

Exit: **checkpoint 1.** Carl logs a real gym session on the iPhone, in the copy he will keep
using, and the session survives an app update. ADR 0009 calls that update unmeasured.

Counts are from Carl's own gym logs: 98 sessions to 2026-05-20 and 6 sessions in November 2026,
logged in another app. One real session in Strive is recorded (2026-10-30), before the rebuild.

| | Work | Why | How often | Issue |
|---|---|---|---|---|
| ☑ | **Logged sets stay as logged** (list below). Built in #92 | Loses or changes logged data | 0 of 1 Strive sessions; 2 of 6 logged sessions carry an RIR | #92 |
| ☑ | **The dock takes every value a set has:** weight and time on a distance set, added weight on a bodyweight set. The library gets the missing stations (wall balls, sandbag lunges, burpee broad jumps, sled pull, rowing machine). Built in #93. A weight on a time exercise is not built | A sled push, a farmer's carry or a weighted dip could not be logged. Blocks #46 | 3 of 6 sessions; added weight in 11 of 98 | #93 |
| ◐ | **Back up and restore the database file** through the share sheet, and undo a restore. Built in #95, whose pull request holds the full suite's result, the iOS simulator tests included. Moving a log to a SideStore copy is not tested: none is installed. Export formats stay in #70 | Lost data: without it the app has no copy of its own outside the phone, and it is how the log moves between the Xcode and SideStore copies | 0 of 1 | #95 |

### What #92 covers

**Fixed in #92's pull request.** The list says what was wrong before it, with line numbers from
before the fix.

Traced in the code, not reproduced on a phone. Kotlin paths are under
`shared/src/commonMain/kotlin/se/carlsmeister/strive/`.

Loses or changes data:

- RIR picked on the focus card is dropped when the set is logged from the row's ✓ or from the
  dock (`workout/WorkoutScreen.kt:272`, `:462`).
- Swapping to an exercise of another type keeps logged sets and reads them as the new type:
  100 kg × 5 becomes +100 × 5 on a bodyweight exercise (`App.kt:240`, `data/Sessions.kt:328`).
- Log sets, skip that exercise, finish: with no other exercise the only offer is to discard the
  workout (`workout/WorkoutScreen.kt:305`).

Merged into it on 2026-12-23: Finish follows the working sets, as the header does (was #76); a
bar set to None can be set back (was #89); a swap across units is refused once a set is logged,
and the unit menu says that logged numbers stay (was #87). ADR 0007 stands: a unit per exercise,
and nothing is converted.

Small fixes in the same files, in the same pull request:

- A double tap on the focus card's Log also logs the next set (`workout/WorkoutScreen.kt:293`).
- The summary and History count a skipped exercise's logged sets; the workout does not
  (`workout/Logic.kt:55`).
- Back with the dock open minimises the workout and drops what was typed
  (`workout/WorkoutScreen.kt:541`).
- Two fast taps on Add in the picker add the exercises twice (`App.kt:228`).
- EZ-bar exercises are seeded with a 10 kg bar; the gym's is 7.5 (ADR 0008).

## Phase 1 · Strength, every day

Exit: **checkpoint 2.** Carl builds his real templates and trains from one, and no longer
needs another app for gym sessions.

| | Step | Issue | Add to its scope |
|---|---|---|---|
| ☑ | The type scale matches the boards. Built in #81 | #81 | First, because every new screen is compared with its board: about 39 of the 107 rows in `deviations-42.md` concerned text width or placement |
| ☐ | **Spike: read a Suunto run from Apple Health** | #66 | Depends on nothing, and decides whether #65 is in version 1. 5 of 7 logged runs carry watch or heart-rate data |
| ☑ | 6 Rest timer and notification. Built in #43, and not yet run on a phone | #43 | **The rest has one owner**, outside the composables, that starts, changes, ends and stores it (ADR 0011). It fixes four defects: correcting a logged set restarted the rest; the buzz was missed unless the card showed; the rest outlived its set and its workout; a killed app lost it. A release on Google Play has to settle the exact alarm permission first |
| ◐ | The rest's Live Activity. Part 1 is built: the running rest on the lock screen and in the Dynamic Island. It ran on Carl's iPhone 13 Pro Max on 2026-12-26, as built in ac7f4fe, with the card changing at 0:00 by itself. The Dynamic Island is not checked | #97 | Split from #43; nothing waits for it (ADR 0013). Part 2, not planned yet: the expanded island's − 15 s, + 15 s and Skip, and the lock screen for a workout open without rest |
| ☑ | 7 Summary, session detail, History. Built in #59; its flow and shot tests ran in the simulator on 2026-12-25, and nothing has run on a phone | #59 | The previous column has its own query, so a written set no longer rereads all finished workouts. Left to other issues: records and their stars (#46); the update alert (built since in #44, part 2); runs and km (#67); the programme's week, block and Extra tag (#47); the name in the headline (#63) |
| ☑ | Strength export for the training log. Built in #70, part 1 (ADR 0014). It ran on Carl's iPhone 13 Pro Max on 2026-12-27; Android is not checked. The reader on the other side is not built | #70, part 1 | Moved up from step 23 |
| ◐ | 8 Library and own exercises. Part 1 is built: creating, editing, archiving and deleting exercises (ADR 0015). It ran on Carl's iPhone 13 Pro Max on 2026-12-28. Part 2 is built: the library, the picker and the Swap list to their boards, with sorting and last performance. It was shot and compared with them in the simulator, and ran on Carl's iPhone, on 2026-12-28. Part 3 is built: an exercise's About to its boards, with a drawn figure of the worked muscles until #40's illustrations. It was shot and compared with them in the simulator on 2026-12-28, and has not run on a phone. Android is not checked for any part | #60 | No part is left to build; Carl runs part 3 on his phone. Merging two exercises waits: 0 duplicates among 558 names |
| ◐ | 9 Templates. Part 1 is built: saving a workout as a template, Plan's templates, the preview, and starting a workout from one, which shows its cue and, in the summary, its RIR goal (ADR 0016). The rep goal is stored and not shown yet (#45). Metres and time are targets too. Its 11 boards are compared in the simulator (2026-12-29). Part 2 is built: the ⋯ menus with Duplicate, Share, Archive, Delete and Restore (PL-03, PL-07), the templates under Start (SH-04), and the update alert after a workout (WO-22). Its 10 boards are compared in the simulator (2026-12-29). No phone check of either part is reported, and Android is not checked | #44 | Left: Carl's checks on his phone. Edit in the menus and SH-04 without templates are built in #61. Checkpoint 2 is not reached |
| ◐ | 10 Template editor. Built: the editor (PL-05), its range keypad (PL-06), and the ways into it from Plan, a template's menus, the preview and Start. Its 12 boards are compared in the simulator (2026-12-30). Neither a phone nor Android is checked | #61 | Left: Carl's checks on his phone. The workout and the editor share the keypad (`workout/Keypad.kt`) |
| ◐ | Exercise data | #40 | Fields and image prompts exist for all 558. None of 558 is marked verified; Carl checks step, bar and type on the 91 marked as his, and the rest when he meets a fault. No illustrations. A changed step, bar or unit no longer ends the seed's corrections to the exercise's other fields (ADR 0017); not run on a phone. A build with seed 5 has to run once on Carl's phone before any field in `exercises.json` is corrected, or an exercise edited before version 10 can miss that correction and later ones. Before the first type correction: decide whether a seed may change the type where sets are logged |

## Phase 2 · Programme and progress

Exit: **checkpoint 3.** Carl's verdict on all of strength.

| | Step | Issue | Add to its scope |
|---|---|---|---|
| ☐ | 11 Hints and progression | #45 | |
| ☐ | 12 Programme and the week | #47 | |
| ☐ | 13 Programme screen | #62 | |
| ☐ | 14 You, Settings, plates | #63 | No language setting and no default unit: 0 of 104 sessions use lb, and the phone sets the language |
| ☐ | Import the Strong history | #98 | New. 98 of 104 gym sessions are only there, and records without them are false. Take a backup (#95) first |
| ☐ | 15 Records | #46 | Needs #93 and #98. Takes bodyweight e1RM from #63 |
| ☐ | 16 Progress · Strength | #64 | |

## Phase 3 · Running

Exit: a real run is in Strive, its distance within ±3 % of a reference (#5).

**The spike in phase 1 decides the way in.** If a Suunto run arrives from Apple Health with its
route, #65 moves after version 1. If it does not, #65 comes first here. ADR 0001 says HealthKit is
allowed on the free account; that a route arrives, or that it works in the SideStore copy, is not
verified.

| | Step | Issue | Add to its scope |
|---|---|---|---|
| ☐ | 18 Apple Health | #66 | Takes over #27. Never writes a workout the watch has already saved |
| ☐ | 17 Record a run | #65 | **Only if the spike fails.** Smooth the fixes before summing distance: the raw sum was +9.7 % (#11). Save fixes as they arrive |
| ☐ | 19 Run summary | #67 | |
| ☐ | 22 Progress · Running | #69 | |

## Phase 4 · Version 1 done

| | Step | Issue |
|---|---|---|
| ☐ | 23 The rest of export: runs, CSV, GPX | #70, part 2 |
| ☐ | 24 Home. Onboarding and hints are out: 0 of 1 users is new | #71 |
| ☐ | Menus at the boards' width and place | #86 |
| ☐ | A full pass on Android: no run is recorded since PR #53 | Definition of Done |
| ☐ | `dev` to `main`, with the iOS checks green. `ios.yml` stops at 30 minutes and the tests took about an hour on Carl's Mac: raise the limit first | Carl merges |

**Version 1 is done when** every gym session and run for two weeks is logged in Strive alone,
nothing is lost, and the training log reads the export without hand edits. This line is a
proposal until Carl approves it.

## After version 1

The full-screen map and flyover (#68), gear (#52), and recording with GPS (#65) if the spike works.
Then import from other apps (#7), walks, hikes and rides (#26), and nutrition (#9).

Closed in the review on 2026-12-23: sync through a server (#8), since #95 gives a backup, and
#74, #75 and #77, which nothing in use meets. Each says why.
