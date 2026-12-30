# Architecture decision records

One file per decision that reaches beyond the issue that made it: a library, a storage
model, a project structure, a platform route. A choice that only affects one issue stays
in that issue's Design section.

Files are numbered in order: `NNNN-short-title.md`, starting at `0001`. A decision is
never edited after it is accepted; a new record supersedes it and says so.

## Index

- [0001. The iOS route](0001-ios-route.md) (#12)
- [0002. Project structure](0002-project-structure.md) (#31)
- [0003. Theme](0003-theme.md) (#30)
- [0004. Database: SQLDelight](0004-database.md) (#33)
- [0005. Dependency injection: by hand](0005-dependency-injection.md) (#33)
- [0006. The system layer](0006-system-layer.md) (#56)
- [0007. Weight unit](0007-weight-unit.md) (#58)
- [0008. The gym's plates and bars](0008-plates-and-bars-settings.md) (#48)
- [0009. The daily iPhone app: SideStore](0009-daily-app-sidestore.md) (#5)
- [0010. Backup and restore: the database file itself](0010-backup-and-restore.md) (#95)
- [0011. The rest's owner and its alerts](0011-rest-owner-and-alerts.md) (#43)
- [0012. Editing a finished workout: a stored copy](0012-editing-a-stored-copy.md) (#59)
- [0013. The rest's Live Activity](0013-rest-live-activity.md) (#97)
- [0014. Strive JSON, the training log's export](0014-strive-json.md) (#70)
- [0015. Own and edited exercises: the seed's name as the key](0015-own-and-edited-exercises.md) (#60)
- [0016. Templates: a link and the workout's own copy of the goals](0016-templates.md) (#44)
- [0017. Own step and bar: flags beside the values](0017-own-step-and-bar.md) (#40)

## Template

```markdown
# NNNN. Title

- Status: proposed | accepted | superseded by NNNN
- Date: YYYY-MM-DD
- Issue: #N

## Context
What forces the decision, and what we know and do not know.

## Options
Each option with what it costs and what it gives.

## Decision
What we chose, and why that over the others.

## Consequences
What becomes easier, what becomes harder, and what would make us revisit it.
```