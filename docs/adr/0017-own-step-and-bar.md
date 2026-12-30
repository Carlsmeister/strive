# 0017. Own step and bar: flags beside the values

- Status: accepted
- Date: 2026-12-30
- Issue: #40

Supersedes ADR 0015's rule that a changed step, bar or unit sets `edited`. The rest of 0015 stands.

## Context

An exercise with `edited` set takes no corrections from a newer seed. The settings sheet and the
dock's bar menu set it at every save, and the exercise form did when step, bar or unit changed. So an
exercise whose settings Carl had changed took no more corrections to anything, its instructions
included.

## Options

**How a step or bar of his own is known**

- **Two flags beside the values.** No query that reads a step or bar changes. The seed's own value is
  not kept in the log.
- **Nullable columns with his values.** Keeps both values, but null cannot mean "not changed": a null
  bar is the choice None (ADR 0008).
- **A table of his values.** Keeps both, and every query that reads a step or bar has to join it.
- **One flag for all.** One column less, but a bar picked in a workout then freezes the step too.

**Exercises edited before version 10 of the database (`9.sqm`)**

- **Leave them edited.** No code, but it shuts out the exercises whose settings he has changed.
- **Release those that differ from the seed in nothing but settings.** Few lines, and it has to guess
  whose a differing step or bar is.

## Decision

**`exercise.own_step` and `exercise.own_bar` say that the value is Carl's, and no seed writes over
it.** In the settings sheet and the dock, each is set when the value saved differs from the stored one.
In the form, it is set when the value differs from what saving the form untouched would store: that
drops a step or bar the exercise's type has no use for, and the drop alone sets no flag. A missing step
counts as 2.5, which is what every screen shows for it.

**A changed step, bar or unit no longer sets `edited`.** In the form, a change to any other field but
mark, alternative and note still does, and still ends every correction to that exercise.

**The unit needs no flag,** since no seeded exercise carries one and the seed never writes it. But the
seed's numbers are kg, so it writes no step or bar to an exercise whose own unit is lb. One without a
unit counts as kg. That is wrong if the app default is ever lb; ADR 0007 has #63 pin those units first.

**A bar turned with the unit is his:** Olympic 20 kg saved as 45 lb sets `own_bar`, and it stays set
when he goes back to kg. The step is not turned: unless he changed it, it takes corrections again in kg,
from the next seed on. One that came while the exercise was in lb is not made up for before that.

**The first seed from 5 on that a log takes releases exercises edited before version 10.** One whose
name and other seeded fields equal that seed's, step and bar aside, loses `edited`, and the step or bar
that differs becomes his. Any other stays edited, since the log does not say which field an edit
changed.

- **It happens once per log.** A restored backup that last took seed 4 or older goes through it as
  soon as the app shows the restored log. The seed's number is written after its transaction, so an app
  stopped between the two takes the same seed again at the next start, which changes nothing.
- **The comparison is with the seed bundled then.** An exercise whose other fields have been corrected
  since he edited it stays edited. In one that is released, where the seed has corrected a step or bar
  since, the log's old value is kept as his.

The code is `SqlExercises.seed`, `release`, `keepOwn`, `setSettings` and `update` in
`data/Exercises.kt`, the queries in `Exercise.sq`, and `9.sqm`.

## Consequences

- **Easier:** an exercise takes corrections to its other fields after Carl has changed its settings.
- **Those fields include type and per side, also where sets are logged.** The form refuses a change to
  how logged sets are read; `updateSeed` does not. The sets' rows are not touched, but they are then read
  by the new type. That was so already for every exercise not `edited`. No seed has changed either field
  yet, and whether one may is to be decided before the first type correction ships.
- **A value set back to the seed's stays his.** Nothing clears the flags, and no screen offers "back to
  the default".
- **An exercise edited under an older seed can keep that seed's step or bar as if it were his.** Seed 3
  corrected the EZ bar from 10 to 7.5 kg on eight exercises. Before version 10 a save in the settings
  sheet or the bar menu set `edited` even with nothing changed, so one of them saved before seed 3 with
  the bar at 10 keeps 10 as his own until he picks another bar. Whether his log has such an exercise is
  not checked.
- **A value he set before version 10 that the releasing seed also has is not known to be his,** so a
  later seed can correct it.
- **The check before a restore covers both columns,** since it reads every exercise through `library`
  (ADR 0010).
- **Strive JSON is unchanged:** it has neither step nor bar (ADR 0014).
- **Not run on a phone.**
- **Revisit when** a screen should offer "back to the default": it would read the seed's value from
  `exercises.json`. Going back from the flags costs a migration.
