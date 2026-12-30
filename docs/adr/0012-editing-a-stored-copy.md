# 0012. Editing a finished workout: a stored copy

- Status: accepted
- Date: 2026-12-25
- Issue: #59

## Context

A finished workout's edit offers its sets, exercises, their order and notes, and its times. The
workout's own note and RPE are not part of it: the summary and the detail write them straight to
the workout, so Cancel does not cover them. Its name cannot be changed once it is finished.
Cancel must leave the rest as it was, and an app killed halfway must not lose or half-change a
logged workout. Until #59 every write in `Sessions` went straight to the database, which is right for
the open workout and wrong for an edit.

## Options

- **A draft in memory.** Nothing in the database changes before Done. Every write in `Sessions`,
  with its rules for warm-ups, supersets and swaps, needs a second version that works on the
  draft.
- **Live writes, with a snapshot to restore.** The writes work as they are. History shows the
  edit before Done, and a killed app leaves the workout half changed until something restores it.
- **A stored copy of the workout, written back on Done.** The writes work on the copy as they
  are, and a killed app leaves the workout untouched. Every query over finished workouts must
  leave the copy out.

**How the copy is marked**

- **A `draft_of` column.** Says what it is. Costs a migration, and allows two copies of one workout.
- **The workout's id, negated.** No migration, and one copy per workout by construction. A rule
  the schema cannot enforce.

## Decision

**An edit is a stored copy of the workout with the id `-id`.** `Sessions.edit` makes it, and
every write takes that id as it takes a workout's. `saveEdit` moves the copy's content into the
workout in one transaction, and the workout keeps its id. `discard(-id)` is Cancel.

**The rule for later issues: a query over finished workouts says `id > 0`.** `finishedRows`,
`recentExercises`, `lastSetsOf`, `previousSets`, `previousNote` and `copyLastTime` do.

**"Last time" for a copy also leaves out its own workout, as `abs(id)`.** The last three queries
above do this, and it holds only while a copy's id is its workout's id negated. `id > 0` hides the
copy but not the workout it was made from, which would otherwise be its own last time once the
copy's start is moved later.

**A copy left by a killed app is deleted at the next start,** by `dropEdits` in
`AppGraph.prepare()`, and not offered again: the logged workout is whole. `prepare()` also runs
when Android recreates the activity, for a rotation or a language change. The app forgets its open
screens then, so no edit is on screen to lose its copy. An exercise removed in the edit may still
be held for Undo there, so `prepare()` writes that removal first. SQLite gives a dropped copy's ids
to the next rows, and a removal written later would delete another exercise.

**What belongs to the exercise is not in the copy:** its sticky note, step, bar and unit are saved
at once, in an edit too, and Cancel does not take them back.

## Consequences

- **Easier:** a new write in `Sessions` works in an edit without more code.
- **Harder:** a query that forgets `id > 0` counts a workout twice while it is edited. Records
  (#46), runs (#67) and later statistics must keep the rule.
- **A new column** on `session`, `session_exercise` or `workout_set` must be added to
  `copySession`, `copyExercise` or `copySets`, and one on `session` to `saveEdit`, or saving an edit
  loses it.
- **`saveEdit` gives the exercises and sets new ids.** Nothing may keep one across an edit. The
  running rest keeps a set's id, but only of the open workout. The Undo toast keeps a removed
  exercise's id, so whatever saves, cancels or drops an edit settles the toast first.
- **A copy never outlives its workout:** `discard(id)` deletes both. SQLite gives a new row the
  highest id plus one, so with only a copy left the next workout would get an id of 0 or below.
- **A backup made during an edit holds the copy.** It is deleted as soon as the restored
  log opens.
- **Revisit when** an edit or the open screens should survive a restart or a rotation, or two copies
  of one workout are needed. Moving to a column costs a migration.
