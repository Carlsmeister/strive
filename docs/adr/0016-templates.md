# 0016. Templates: a link and the workout's own copy of the goals

- Status: accepted
- Date: 2026-12-28
- Issue: #44

## Context

A template is a workout to start again and again: its exercises in order, with a cue, and target sets
with ranges of reps and RIR. A workout started from one shows the cue while it is done and the RIR goal
in its summary afterwards. The rep goal is stored and not shown yet (#45). The template changes: the editor
(#61) edits it, and its ⋯ can delete it. The workout must read the same after that, since a summary
says how it went against the goal that held that day.

The log is on a phone and has no other copy than its backups, so the migration may lose nothing.

## Options

- **Read the goals from the template.** No new columns on the workout. An edited template rewrites every
  old summary, and a deleted one leaves them without a goal.
- **Copy the goals to the workout when it starts.** Six new columns with the link, and every query that
  copies a workout carries them. The workout stands alone.
- **Version the template,** and link the workout to its version. Nothing is copied, but every change to a
  template stores a whole new one, a deleted template's versions must stay, and a swap or an added set
  makes the workout differ from its version anyway.

## Decision

**A workout keeps a link to its template and its own copy of the cue and the ranges.** The link is
`session.template_id`. The copies are `session_exercise.cue`, and `reps_min`, `reps_max`, `rir_min` and
`rir_max` on `workout_set`. The target weight, metres, seconds and rest need no column of their own: they
are the set's opening values.

**Three rules for later issues:**

- **A read never assumes that the template exists.** `template_id` stays when the template is deleted, and
  has no `REFERENCES`.
- **A deleted template's id is never used again.** `template.id` is `AUTOINCREMENT`, since a new template
  with an old one's id would take over its workouts.
- **An exercise in a template is never deleted.** A template counts as a use of the exercise, as a workout
  does (ADR 0015), so it can only be archived.

**An exception to ADR 0012:** a new column on `session` goes into `copySession` and `saveEdit`, but
`saveEdit` leaves `template_id` alone. It writes to the workout's own row, which keeps its link, and no
edit can change it.

The tables are in `Template.sq`, the workout's columns in `Session.sq`, the migration in `8.sqm`, and what
each write does with the cue and the goals in the KDoc of `Sessions` (`data/Sessions.kt`). `SqlTemplates`
(`data/Templates.kt`) makes the copies when a workout starts, and `usage` in `Exercise.sq` counts the
templates.

## Consequences

- **Easier:** changing or deleting a template needs no thought for the workouts done from it.
- **Harder:** a corrected goal never reaches a workout already started.
- **A new column for what a workout keeps** must be written when a template starts and carried by every
  way to copy a workout, or the start, an edit, Do it again or an added set loses it: on `session`, by
  `SqlTemplates.start`, `copySession` and `again`; on `session_exercise`, by `SqlTemplates.start`,
  `copyExercise` and `again`; on `workout_set`, by `insertPlannedSet`, `copySets`, `copyTargets` and
  `insertSet`.
- **Update, and an edit that changes the exercises, write the template's exercises and sets anew, under the same
  template id.** The workouts done from it keep their link. The id of an exercise or a set in a template does not
  last past either. An edit of the name or the note alone leaves them as they are.
- **What a workout changed is found at Finish and never stored.** It is held while the summary shows, so an
  app killed there never asks. Each exercise and set is matched to the template by its place: the start
  stores the workout's id and the row ids of its first exercise and its first set in Settings (`OPENED_KEY`),
  and the other rows follow in the template's order. That holds while the template's exercises are unchanged, so `Templates.edit` clears the
  key when it changes them while a workout from the template is open, and that workout asks nothing at Finish. Nor does one that is finished
  while the template is open in the editor under it: the editor's Done would write over the update.
- **Not built:** the step in weight from one time to the next (#45), which
  `template_exercise.progression` is for.
- **Revisit when** a template's own history should be shown, which this does not keep. Taking the copies
  out again costs a migration.
