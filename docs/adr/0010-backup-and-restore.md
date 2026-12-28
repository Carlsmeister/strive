# 0010. Backup and restore: the database file itself

- Status: accepted
- Date: 2026-12-24
- Issue: #95
- Amended: 2026-12-26, #60, and 2026-12-28, #44 (what the check of a picked file reads)

## Context

The whole log lives in one file, `strive.db` (ADR 0004). Until #95 the app could not copy it
out, and nothing moved it between the Xcode and SideStore copies (ADR 0009).

**The file alone can lack the latest sets.** iOS runs SQLite with a write-ahead log, so a set
can sit in `strive.db-wal` until a checkpoint moves it into the file. `VACUUM INTO` would write
one complete copy, but Android API 24, the oldest Strive supports, does not have it.

A restore replaces everything, so an app killed in the middle of one must not lose a log.

## Options

**What a backup is**

- **The database file.** Holds everything, settings and notes included, and the migrations
  already bring an older file up to date. Only Strive reads it as a log.
- **A JSON format.** Readable elsewhere. Needs a reader, a writer and a version of its own.

**When a restore is applied**

- **At once.** The app must close its database and build everything on it again while it runs.
- **At the next launch.** No swap in a running app. Sets logged between the choice and the
  relaunch would be missing from the restored log.

**What happens to the log it replaces**

- **Nothing is kept.** The least code. A wrong pick loses the log.
- **A copy is made first.** A kill can leave the copy half written.
- **The files are renamed.** Each rename is one step, and the names on disk show how far a
  killed swap came. For a moment there is no `strive.db`.

## Decision

**A backup is the database file, chosen in #95. A restore is applied at once, by renames.** It
can be undone, one step back (Carl, 2026-12-24). The code is `AppHost` in `data/Backup.kt`.

The file over a JSON format, because it is the smallest thing that saves everything, and the
migrations already handle an older one. At once over the next launch, because no set can then be
logged between the choice and the swap. Renames over a copy, because a copy can be half written,
while the names on disk always say how far a killed swap came.

- **Backup:** the write-ahead log is emptied into the file, then the file is read. If that
  cannot finish, no backup is made and the app says so.
- **A picked file is checked on a staged copy, `restore.db`.** Its header is read first: it must
  be SQLite's, with a schema version this app knows. Then the copy is written, opened, migrated
  and run through `quick_check`, and an `AppGraph` on it reads what the app reads: the seed
  version, every exercise, archived ones included, the open workout, the history, the templates and
  the deleted seed names. So a missing column, or a muscle or type this app does not know, is found
  in them before the swap and not by a crash at every start. A file that fails is refused, and the
  current log is untouched.
- **The log a restore replaces is kept as `kept.db`.** An undo is a restore of that file,
  through the same staged copy and checks, so the two logs trade places. `kept.db` is only read,
  never opened: opening migrates it, and Android deletes a file it finds corrupt.
- **The swap is three renames:** `strive.db` to `aside.db`, `restore.db` to `strive.db`,
  `aside.db` to `kept.db`. `settle` does the last one, and runs again at every start. If a kill
  came after the new log was in place, it ends the swap. If it came before, it takes the swap
  back. A rename that fails in `settle` is not caught: it stops the swap or the start, and the
  next start tries again. A staged copy that cannot be deleted stops neither: the app goes on
  with the log in place, and the leftover copy is never swapped in.
- **One query at a time per graph.** The repositories share one serial dispatcher, so whoever
  holds it knows that no other query runs. The backup's copy and the swap's close rely on it.
  A query waiting its turn cannot be cancelled: a dialog closes in the tap that saves, and its
  write must still be made.

## Consequences

- **One step back, no more.** The next restore drops the log kept before it.
- **Disk:** the database folder holds two logs after a restore, and a third while the next
  restore or an undo runs.
- **A backup holds only the current log,** never the kept one.
- **A kill loses neither log. A power cut might:** the staged copy's bytes are forced to disk
  before the swap, but nothing forces the renames, so the moments after a swap are not guarded.
- **Nothing may open `strive.db` before `settle` has run.** Opening a missing file creates an
  empty log, and `settle` would then take that for the new one. `AppHost` runs it first, and
  each platform builds one `AppHost` per process.
- **Every new repository in `AppGraph` takes `io`,** the serial dispatcher made not cancellable.
  One that does not can query during a backup or a swap, and can lose a write when its screen
  closes.
- **The header check needs no change when the schema version rises:** it reads the version from
  the generated schema.
- **A new table or repository needs a read in `AppHost`'s private `stage`,** which `pick` and
  `undo` both use, unless the reads there already cover it, as they do a table joined into the
  workouts. Nothing fails if it is forgotten; the check just does not read that data.
- **Revisit when** a log is too big to hold in memory, since a backup and a restore both read
  the whole file, or when one step back is not enough.

### What it changes in older records

- **ADR 0001 and 0004:** the phone and its own backup are no longer the only place the log can
  be. A backup file can be saved elsewhere.
- **ADR 0005:** the graph is no longer built only when the app starts. `AppHost` holds it, and
  builds it again after a restore or an undo. It also builds one for a moment to check a staged
  copy.
- **ADR 0009:** a backup is the way to move the log between the Xcode and SideStore copies,
  before export (#6).

### What is proven, as of 2026-12-24

- **Tested on the JVM with real files:** the copy, the check, the swap, the undo, and a kill
  before each file operation of a restore and of an undo.
- **Not run on Android's own driver yet:** the JVM tests open the files with `JdbcSqliteDriver`,
  the phone with `AndroidSqliteDriver`.
- **On the iOS simulator:** the full suite runs the same shared tests and the UI flow
  `RestoreFlowTest` there. Its result for this branch is in #95's pull request.
- **On Carl's iPhone 13 Pro Max, 2026-12-24:** the backup.
- **Not proven until Carl has run them on a phone:** the file picker, the undo, Android's share sheet,
  and the move between the Xcode and SideStore copies. No SideStore copy of Strive is installed
  yet, so the move waits for one.
