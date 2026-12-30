# Strive

A personal training app for iPhone and Android from one Kotlin codebase: strength
sessions, GPS runs, and export of everything to Carl's own training log.

**Strength logging, early.** The app runs on Carl's iPhone: four tabs around a Start button,
text in Swedish and English (#31), themed from the design tokens and following the phone's dark
mode, contrast, transparency and text size (#30), on a local database (#33). Built so far: the
exercise library with 558 exercises (#41), and logging a workout from Start, with its summary
and History (#42). The system layer from the approved design (#56) is built: moment accents,
Unbounded for celebration numbers, 79 icons, buttons, cards, controls, lists and title bars. The
shell is built to the boards SH-01, SH-03, SH-05 and WO-17 (#57): the floating tab bar, Start's
bubbles, the minimised workout's bar and Food's placeholder. The built screens' menus, dialogs,
sheets, segmented controls and back labels are the system's components. Plates are built (#48):
the plates per side under the next set, the dock's bar line and bar menu, plate keys for typing a
weight, an added warm-up taking the next rung of the ladder, and the gym's plates and bars stored
with Carl's defaults. The Settings screen that shows and edits them is #63.
Backing up the log, restoring a backup and undoing a restore are built, from You (#95, ADR 0010). The
backup ran on Carl's iPhone 13 Pro Max on 2026-12-24; no restore from there is recorded. Not checked on Android.
The rest timer is rebuilt (#43, ADR 0011): one owner keeps the rest when the workout is minimised or
the app is killed, and on both phones a notification says when it is over. Not yet run on a phone.
On iPhone the running rest is also a Live Activity, on the lock screen and in the Dynamic Island (#97,
ADR 0013). It ran on Carl's iPhone 13 Pro Max on 2026-12-26, as built in ac7f4fe, where the card changes to
"Rest over" at 0:00 by itself. The Dynamic Island is not checked.
The summary, a past workout's page and History are rebuilt to their boards (#59): best sets against
last time, start and end times that can be corrected, and weeks with segments. A past workout can be
edited, repeated and deleted; an edit is a copy until Done (ADR 0012). Its flow and shot tests ran in the
simulator on 2026-12-25. Not yet run on a phone.
Finished workouts can be exported from You as Strive JSON, since the last export or all (#70, part 1,
ADR 0014). It ran on Carl's iPhone 13 Pro Max on 2026-12-27, saved to Files. Not checked on Android, and
the training log's reader is not built.
Own exercises are built (#60, part 1, ADR 0015): create one from the library or while adding exercises to
a workout, edit, archive and restore any, and delete one that no workout has. It ran on Carl's iPhone 13 Pro
Max on 2026-12-28. Not checked on Android. The library, the picker and the Swap list are built to their boards,
with sorting and last performance (#60, part 2), and were shot and compared with them in the simulator on
2026-12-28. They ran on the same iPhone that day, and are not checked on Android. An exercise's About is built to its
boards (#60, part 3), with a drawn figure of the worked muscles until illustrations exist (#40). It was shot and
compared with them in the simulator on 2026-12-28. Not yet run on a phone.
Templates are built (#44, ADR 0016): save a workout as one from its summary or its edit, see them on
Plan, and start a workout from one. The workout shows its cue and the summary its RIR goal; the goal for reps is stored
and not shown yet (#45). An exercise that a template has can no longer be deleted. Duplicate, share, archive, restore and delete
a template, start one from Start, and update it after a workout that differs from it. Its 21 boards were shot in the
simulator and compared on 2026-12-29 (`docs/design/18-approved/deviations-44.md`). No phone check is reported yet, and
nothing of it has been checked on Android.
The template editor is built (#61): make a template by hand from Plan or Start, or change one, with ranges of reps and RIR, set types,
rests, cues, a target weight, supersets and reordering by drag. Its flow and shot tests are compiled and have not run. No board of it is compared yet
(`docs/design/18-approved/deviations-61.md`), and it is not checked on a phone or on Android.
Not yet: the buttons in the expanded Dynamic Island and the lock screen for a workout open without rest
(#97, part 2), hints, records, programmes, runs, and the
export of runs, CSV and GPX (#70, part 2). Home and You remain placeholders. Plan has its templates and leads to
the library, without the week and the programme (#47). You leads to History, export, backup, restore and its undo.
Run still opens a placeholder.
CI checks every pull request (#32). The design is prototyped in `docs/design/`.
Beside those, this repository holds the plan: issue templates, the
Definition of Done and the architecture decision records.

| | |
|---|---|
| Stack | Compose Multiplatform (Kotlin), local database first, Supabase sync later |
| iPhone | Built and installed from Xcode with a free Apple ID (7-day signing) |
| CI | Linux on every pull request, required to merge: shared tests, Android build, lint (shared included), a Kover report. macOS on pull requests to `main`: iOS simulator tests and an unsigned build (#32) |
| Branches | Work happens on `dev`. `main` is for release-ready work only |
| Predecessor | `Carlsmeister/mobile-exercise-app-kotlin-strive`, Android only, archived. Used as a specification, not as code |

## Version 1

1. Spike: background GPS on iPhone with a free Apple ID
2. Design: the whole of version 1 as browser prototypes in `docs/design/` (runs in parallel with the spike)
3. Foundation: project structure, local database, design system, tests and CI
4. Strength training
5. Running
6. Export

**The order today and what blocks what:** [`docs/roadmap.md`](docs/roadmap.md).

After version 1: import, Supabase sync, nutrition. Each step is a parent issue; its
sub-issues are written when it is next, not before.

## Build and run

- **Android:** `./gradlew :androidApp:installDebug` with a device or emulator attached.
- **iPhone, over Wi-Fi:** the team ID lives in `iosApp/Configuration/Config.xcconfig`, never
  in Xcode's Signing pane (ADR 0001). `xcrun devicectl list devices` gives the phone's UDID.

  ```sh
  xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -destination id=<UDID> \
    -derivedDataPath build/xcode -allowProvisioningUpdates build
  xcrun devicectl device install app --device <UDID> build/xcode/Build/Products/Debug-iphoneos/Strive.app
  xcrun devicectl device process launch --device <UDID> se.carlsmeister.strive
  ```

  The free Apple ID signs for 7 days; reinstall at least weekly. This is the development
  copy, and as of 2026-12-24 the only Strive on the phone. SideStore is the route chosen for the
  copy in daily use, refreshed on the phone (ADR 0009), but no such copy is installed yet. It will
  be a different app with its own data. A backup from You, restored in the other copy, moves the
  log between them (#95). The backup has run on the phone; the move waits for that copy.
- **Tests:** `./gradlew :shared:testAndroidHostTest` (JVM), `./gradlew :shared:iosSimulatorArm64Test`
  (iOS simulator).
- **Lint:** `./gradlew lint`, both modules. **Coverage:** `./gradlew :shared:koverHtmlReport`, report
  only; `iosMain` is never in the number.
- **A new language** touches three places: a `values-<code>/strings.xml` under
  `shared/src/commonMain/composeResources`, `androidApp/src/main/res/xml/locales_config.xml`,
  and `CFBundleLocalizations` in `iosApp/iosApp/Info.plist`. A test checks only the first.
- **A schema change:** edit the `CREATE` in the `.sq` file and add `<n>.sqm` beside it, the
  migration from version n. `./gradlew :shared:verifySqlDelightMigration`, which CI runs, fails
  when they disagree with the released `databases/<n>.db`. When the new version ships, keep its
  schema with `./gradlew :shared:generateCommonMainStriveDatabaseSchema` (ADR 0004). A new table
  or repository also needs a read in `AppHost`'s `stage` (`data/Backup.kt`), which checks a backup
  before it is restored, unless the reads there already cover it (ADR 0010).

## How work is written down

- **Issues** follow `.github/ISSUE_TEMPLATE/`. A sub-issue states its design choice,
  acceptance criteria, test plan and how it is evaluated.
- **Definition of Done:** [`docs/definition-of-done.md`](docs/definition-of-done.md).
- **Architecture decisions:** [`docs/adr/`](docs/adr/README.md).
