# 0014. Strive JSON, the training log's export

- Status: accepted
- Date: 2026-12-26
- Issue: #70

## Context

Carl's training log is kept in another repository. An entry there needs the workout's date, name,
session RPE and notes, and each set. Strive holds all of it, with every weight stored in its
exercise's unit (ADR 0007).

**The reader is in that other repository and is not built.** So the format is written down here,
with a sample file, for the reader to be built from.

## Options

- **The database file** (ADR 0010). Complete, and the app can already share it. A reader must know
  the schema, and follow it through every migration.
- **CSV.** Opens anywhere. A row per set, so the workout's and the exercise's notes repeat on each
  row. It is in part 2 of #70.
- **JSON.** Holds a workout, its exercises and their sets as they nest. Needs a format and a version
  of its own.

## Decision

**One JSON file, `strive-<date>.json`, named for the day it is made.** JSON because an entry is
nested, and because the schema can then change without the reader. The code is `export/Export.kt`:
`striveJson` writes the file and `forExport` picks its workouts. `docs/strive-json-sample.json` is
the format by example.

### The fields

| Field | In | Value |
|---|---|---|
| `format` | The file | Always `strive` |
| `version` | The file | 1 |
| `workouts` | The file | The workouts, oldest start first |
| `name` | Workout, exercise | Its name, as text |
| `start` | Workout | Time in the phone's zone at the export, to the second with the offset, as `2026-10-24T10:00:00+02:00`; the offset is `Z` at UTC. The entry's date is the first ten characters |
| `end` | Workout | As `start` |
| `rpe` | Workout | The session RPE, a whole number from 1 to 10. Left out when there is none |
| `note` | Workout, exercise | The note written in that workout, empty when there is none |
| `exercises` | Workout | The exercises, in the workout's order |
| `type` | Exercise | What its sets record: `weight_reps`, `bodyweight_reps`, `reps`, `distance` or `time` |
| `unit` | Exercise | `kg` or `lb`, for every `weight` in the exercise. The app default is filled in when the exercise has no unit of its own |
| `per_side` | Exercise | True when it is done one side at a time |
| `skipped` | Exercise | True when it was skipped in the workout |
| `superset` | Exercise | A number. Exercises next to each other with the same one were done as one. Left out when there is none |
| `sets` | Exercise | The logged sets, in order. Can be empty |
| `kind` | Set | `normal`, `warmup`, `drop` or `failure` |
| `weight` | Set | The weight, in the exercise's `unit`. Left out when there is none |
| `reps` | Set | The repetitions. Left out when there are none |
| `rir` | Set | Repetitions in reserve. Left out when there is none; 0 is written |
| `seconds` | Set | The time. Left out when there is none |
| `metres` | Set | The distance. Left out when there is none |

- **`version` is raised when a field is removed, renamed or changes meaning,** not when one is
  added. So a reader ignores fields it does not know.
- **`start` and `end` are in the zone the phone is in when the file is written.** Strive stores no
  zone with a workout. The same workout exported again after a flight can have another offset and
  another local time, so a reader matches `start` as an instant, not as text.
- **Known gap: the date can shift.** A workout exported in another zone than it was done in can have
  the date of the day before or after, and the file does not say so.
- **An exercise's `name`, `type`, `unit` and `per_side` are the library's at the export,** not what
  they were in the workout. Changing an exercise's unit converts no logged weight (ADR 0007). So a
  set exported as 80 in `kg` is 80 in `lb` in a file made after a change to lb.
- **On `bodyweight_reps`, `weight` is what was added to the body's own.** On an assisted exercise,
  such as Assisted Pull-Up Machine, it is the help taken off. The file cannot tell the two apart
  until #102.
- **`seconds` is per side when `per_side` is true and the type is `time`.** On the other types the
  app reads no value as per side.
- **A skipped exercise is listed,** and the app does not count its sets.

### What is left out

- **Planned and actual rest, the exercise's sticky note and sets never logged.** A log entry uses
  none of them.
- **The database's id.** SQLite reuses the highest one after a delete, so it does not name one
  workout for good.

### Since the last export

**A workout is offered when it ended after the newest workout the last shared export held.** The
last export is one setting, `last_export`: when it was shared, and the latest end it held. A value
that cannot be read counts as no export, and then every finished workout is offered.

- **A workout edited after it was exported is not offered again,** unless its end moves past that
  latest end.
- **A workout open during the export is offered once it is finished,** also when its end is then
  corrected, as long as the end stays after that latest end.
- **All holds every finished workout,** and sharing it also moves the last export.
- **Known gaps, where a workout is only in All:** on Android, an app was chosen and the sending then
  given up; the phone's clock was set back; or the workout's times were moved to before those of an
  older one that is already exported.

### When the last export moves

**When the phone reports the share, never when the sheet opens.** Neither phone promises that the
file arrived.

- **iOS:** when `completionWithItemsHandler` reports `completed` and no error. Apple says that
  `completed` is false "when the user dismisses the view controller without selecting a service"
  ([Apple](https://developer.apple.com/documentation/uikit/uiactivityviewcontroller/completionwithitemshandler-swift.typealias)).
- **Android:** when the chooser's `IntentSender` reports a chosen app. That is not proof that the
  app finished, and Android says that "this callback may never come"
  ([Android](https://developer.android.com/reference/android/content/Intent), under
  `EXTRA_CHOSEN_COMPONENT_INTENT_SENDER`).
- **Unreported means not moved.** A workout can then be offered twice, and is not skipped. The same
  holds when the share is reported but the last export cannot be written, as on a full phone. The
  app does not say so.

## Consequences

- **Easier:** the reader needs this record and the sample file, not Strive's schema.
- **Harder:** a change to the format is a change for a reader in another repository.
- **A backup carries the last export,** since it is a setting (ADR 0010). A restored log offers what
  was exported after the backup once more.
- **The same workout can reach a reader twice.** A reader matches it on `start`, so a corrected
  `start` reads as a new workout, and two workouts with the same `start` cannot be told apart by it.
- **Revisit when** the reader is built, and with part 2 of #70.

### What is proven, as of 2026-12-27

- **Tested on the JVM:** the writer, against `docs/strive-json-sample.json`, which is made up, and
  the rules for what is offered.
- **Tested on the JVM with a fake share sheet (`ShareExportTest`):** the last export moves to the
  newest end in the file when the share is reported, and stays when it is not reported or could not
  start, and when writing the last export fails.
- **On Carl's iPhone 13 Pro Max, the build of `116e3f1`:** a closed share sheet left the workouts to export,
  the file was saved to Files, and nothing was left to export after that.
- **Not proven:** the share sheet on Android, and that the training log can read the file.
