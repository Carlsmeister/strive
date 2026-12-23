# Roadmap

From `dev` at `f19db6d`, reviewed 2026-12-23, to the finished product. **This file holds the
order and what blocks what. The issues hold the scope.** It replaces the build order in the
comment on #2, whose per-step boards and risks still stand.

**Where we are:** steps 1–5 of 24 are built (#56, #57, #42, #58, #48). No run on the iPhone is
recorded since the rebuild to the approved boards, and checkpoint 1, a real gym session, was
never recorded as done.

**The change of plan:** a new phase 0 comes before step 6. The review found ways to lose or
corrupt logged sets, and the log has no export or backup of its own until step 23. Both get
worse with every real session logged.

Status: ☐ not started · ◐ partly built · ☑ done.

## Phase 0 · A log you can trust

Exit: **checkpoint 1.** Carl logs a real gym session on the iPhone, in the copy he will keep
using, and the session survives an app update. ADR 0009 calls that update unmeasured.

Counts are from Carl's own gym logs: 98 sessions to 2026-05-20 and 6 sessions in November 2026,
logged in another app. One real session in Strive is recorded (2026-10-30), before the rebuild.

| | Work | Why | How often | Issue |
|---|---|---|---|---|
| ☐ | **Logged sets stay as logged** (list below) | Loses or changes logged data | 0 of 1 Strive sessions; 2 of 6 logged sessions carry an RIR | #92 |
| ☐ | **A distance set holds weight and time as well as metres**, and the library gets the missing stations (wall balls, sandbag lunges) | Only metres can be logged, so a sled push or a farmer's carry cannot | 3 of 6 sessions | #93 |
| ☐ | **An added-weight field for bodyweight exercises** | The boards draw "+10 kg × 9"; no field writes it. Blocks #46 | 11 of 98 sessions | #94 |
| ☐ | **Back up and restore the database file** through the share sheet. Export formats stay in #70 | Lost data: the app has no copy of its own outside the phone, and it is how the log moves between the Xcode and SideStore copies | 0 of 1 | #95 |
| ☐ | **Store the unit with the logged weight** | Lost data once #63 ships a unit setting. Blocks #63 | 0 of 1 | #87 |
| ☐ | **A bar set to None can be set back** | One tap removes plates for that exercise until the database is reset | 0 of 1 | #89 |
| ☐ | **Run the iOS tests on `dev`, nightly** | They run only on pull requests to `main`. Confirm the macOS cost for a public repository, and raise the 30-minute limit | Ran on 0 of the 16 pull requests merged since 2026-10-27 | A commit, no issue |

### What #92 covers

Traced in the code, not reproduced on a phone. Kotlin paths are under
`shared/src/commonMain/kotlin/se/carlsmeister/strive/`.

Loses or changes data:

- RIR picked on the focus card is dropped when the set is logged from the row's ✓ or from the
  dock (`workout/WorkoutScreen.kt:272`, `:462`).
- Swapping to an exercise of another type keeps logged sets and reads them as the new type:
  100 kg × 5 becomes +100 × 5 on a bodyweight exercise (`App.kt:240`, `data/Sessions.kt:328`).
- Log sets, skip that exercise, finish: with no other exercise the only offer is to discard the
  workout (`workout/WorkoutScreen.kt:305`).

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
| ◐ | 6 Rest timer, notification, Live Activity | #43 | **Give the rest one owner first**, outside the composables, that starts, changes, ends and stores it. Fixes four defects: correcting a logged set restarts the rest; the buzz is missed unless the card shows; the rest outlives its set and its workout; a killed app loses it |
| ◐ | 7 Summary, session detail, History | #59 | Give the previous column its own query: every set written rereads all finished workouts, twice (`workout/WorkoutScreen.kt:252`, `:991`). Count RIR against working sets only. Settle #76 |
| ☐ | Strength export for the training log | #70, split | Moved up from step 23. The reader on the other side is not built |
| ◐ | 8 Library and own exercises | #60 | |
| ☐ | 9 Templates | #44 | |
| ☐ | 10 Template editor | #61 | The keypad is private to `workout/Dock.kt` and has to be extracted |
| ◐ | Exercise data | #40 | Fields and prompts exist for all 553. None is marked verified; start with the 91 marked as Carl's. No illustrations. Before corrections ship, keep Carl's step, bar and unit apart from the seeded fields: changing one sets `edited`, and that exercise then takes no more corrections |

## Phase 2 · Programme and progress

Exit: **checkpoint 3.** Carl's verdict on all of strength.

| | Step | Issue | Add to its scope |
|---|---|---|---|
| ☐ | 11 Hints and progression | #45 | |
| ☐ | 12 Programme and the week | #47 | |
| ☐ | 13 Programme screen | #62 | |
| ☐ | 14 You, Settings, plates | #63 | **Blocked by #87.** Its "bodyweight e1RM" criterion belongs to #46 |
| ☐ | 15 Records | #46 | Needs #94 |
| ☐ | 16 Progress · Strength | #64 | |

## Phase 3 · Running

Exit: a real run with the screen locked, within ±3 % of a reference (#5).

| | Step | Issue | Add to its scope |
|---|---|---|---|
| ☐ | 17 Record a run | #65 | **Smooth the fixes before summing distance.** The spike measured +9.7 % raw (#11), and #65 does not mention it. Save fixes as they arrive, so a killed app keeps the run |
| ☐ | 18 Devices and Apple Health | #66 | |
| ☐ | 19 Run summary | #67 | |
| ☐ | 20 Map and flyover | #68 | |
| ☐ | 21 Gear | #52 | |
| ☐ | 22 Progress · Running | #69 | |

## Phase 4 · Version 1 done

| | Step | Issue |
|---|---|---|
| ☐ | 23 The rest of export: runs, CSV, GPX | #70 |
| ☐ | 24 Home, onboarding, hints | #71 |
| ☐ | Visual leftovers | #73, #74, #77, #81, #86 |
| ☐ | Build warnings | #75 |
| ☐ | A full pass on Android: no run is recorded since PR #53 | Definition of Done |
| ☐ | `dev` to `main`, with the iOS checks green | Carl merges |

**Version 1 is done when** every gym session and run for two weeks is logged in Strive alone,
nothing is lost, and the training log reads the export without hand edits. This line is a
proposal until Carl approves it.

## After version 1

Import (#7), sync (#8), watches (#27), more activity types (#26), nutrition (#9). None is
broken into sub-issues yet.
