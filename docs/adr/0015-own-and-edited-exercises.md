# 0015. Own and edited exercises: the seed's name as the key

- Status: accepted; its rule for step, bar and unit is superseded by [ADR 0017](0017-own-step-and-bar.md)
- Date: 2026-12-26
- Issue: #60

## Context

Every exercise came from `files/exercises.json`, and a newer seed found its row by the exercise's
name. With #60 Carl makes his own exercises, and renames, edits, archives and deletes the built-in
ones. By name alone, the next seed would insert a renamed or deleted exercise again, and write over
one of his own that has the same name as a new seed row.

The log is on a phone and has no other copy than its backups, so the migration may lose nothing.

## Options

**How a seeded exercise is known**

- **A `custom` flag beside the unique name,** as #60 proposed. Says whether an exercise is his, but
  not which seed row a renamed one came from, so the next seed inserts it again under its old name.
- **The seed's own name in a column, `seed_name`,** null for one Carl made. Answers both questions.

**A deleted built-in exercise**

- **Let the next seed bring it back.** Nothing to store, but the delete does not last.
- **Offer Delete on Carl's own only.** Nothing to store, but #60 says that an exercise never used can
  be deleted.
- **Keep the deleted names in a table.** One small table, which the seed must read.

## Decision

**`exercise.seed_name` is the name `exercises.json` has the exercise by, and null for Carl's own.**
The seed finds its row by it, so a renamed exercise is not inserted again under its old name. `7.sqm`
sets it to the name on every exercise already in the log, since all of them came from the seed.

**`deleted_seed` holds the seed names of deleted built-in exercises.** The seed inserts a row only when
its name is in neither place, and when no exercise in the log has that name in any capitals: with both
in the log, the form would refuse to save either.

**A form save that changes anything but mark, alternative and note sets `edited`,** and that exercise
then takes no more seed corrections. Step, bar and unit already work so (the roadmap's Exercise data
row, #40). Mark, alternative and note are never in the seed, so they need no protection from it.

The code is `SqlExercises.seed`, `update` and `delete` in `data/Exercises.kt`, the queries in
`Exercise.sq`, and `7.sqm`.

## Consequences

- **Easier:** renaming, deleting and making exercises needs no change to the seed file.
- **Harder:** a correction to a built-in exercise that Carl has edited never reaches him.
- **A seed row renamed in `exercises.json` arrives as a new exercise,** as before, and the old one
  stays. Renamed only in its capitals it is not inserted, and the exercise it was then takes no more
  corrections.
- **A new seed row with the name of one of Carl's own is left out,** also in later seeds, for as long as
  his has that name.
- **A renamed built-in exercise will lose its picture** once there are pictures (#40): `imagePath`
  (`library/Names.kt`) builds an illustration's path from the exercise's name.
- **The check before a restore reads `deleted_seed`** (`AppHost.stage`, ADR 0010), so dropping the table
  means changing both that and the seed.
- **Revisit when** corrections should reach an edited exercise field by field. Going back from either
  the column or the table costs a migration.
