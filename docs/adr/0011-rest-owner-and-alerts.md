# 0011. The rest's owner and its alerts

- Status: accepted
- Date: 2026-12-25
- Issue: #43

## Context

Until #43 the running rest was a value in memory that the workout's screens started, changed and
ended. Correcting a logged set started it again, the buzz came only while the card showed, it
outlived its set and its workout, and a killed app lost it. Nothing told a locked phone that rest
was over.

A rest has to end at the right second while the app is off screen, asleep or killed, and each
phone has its own way to say so. The Live Activity (#97) builds on the same rest, and a run's own
Live Activity (#65) goes through #97's.

## Options

**Who ends a rest whose set is gone**

- **Each place that un-ticks, deletes, skips, finishes or discards** tells the rest. No extra read.
  A new way to end a set has to remember it.
- **The rest watches the open workout.** Two more reads of the open workout per write to it,
  with or without a rest.

**How shared code reaches the phone**

- **`expect`/`actual` functions,** as #43's spec worded it. No argument to pass. iOS's notification
  centre throws in a test binary that has no app bundle, and a test cannot see the calls.
- **An interface the host hands in.** One argument on `AppHost` and `AppGraph`.

**Where a rest is stored**

- **A table.** Typed. Costs a migration, and a read in ADR 0010's check of a picked file.
- **Two values in Settings.** No migration. A small text format to parse.

**How Android ends a rest**

- **`setExactAndAllowWhileIdle`.** Android limits it to about one a minute, and fewer when idle.
- **A foreground service.** Keeps the process alive for the whole rest, for one signal at its end.
- **`setAlarmClock`.** "The system never adjusts" its delivery time, and it fires with the process
  dead. The phone shows its alarm icon meanwhile.

**Which permission the alarm uses**

- **`SCHEDULE_EXACT_ALARM` alone.** On Android 14 and later a new install does not have it, so the
  user must be sent to Settings.
- **`USE_EXACT_ALARM`.** Granted at install from Android 13, and the user cannot revoke it. Google
  Play limits who may declare it.

## Decision

**One owner, `Resting` in `workout/Resting.kt`, starts, changes, ends, stores and rings the rest.
It reaches the phone through one interface, `RestAlerts`.** The screens only draw the rest and
call its owner.

- **It watches the open workout** and ends the rest when its set is no longer logged there, so a
  new way to end a set needs no rest code.
- **Every log while the workout goes on passes through `Resting.save`,** which decides in one
  tested place whether a save is a log or a correction. The set is in the database's queue before
  `save` returns, so writes keep the order of the taps: a Finish right after a log cannot drop the
  set.
- **The rest is stored in Settings,** as `rest_running` and `rest_waiting`. The second is the latest
  rest after a set, kept until the next log stores how long it really was. A broken value reads as
  no rest.
- **Nothing starts until `resume()`, which only `AppGraph.prepare()` calls.** The graph that checks
  a picked file (ADR 0010) is never prepared, so a backup being checked cannot set an alarm.
- **The end is found on the wall clock,** read again at least once a second, because a `delay`
  stands still while the phone sleeps.
- **On screen the owner rings; otherwise the phone's notification does.** One sound, once. A
  rest that ended while the app was away is neither shown nor rung when it comes back.
- **A tap on the notification sets `AppHost.opening`,** which `App` reads and clears. The host
  exists before the first screen, so a tap that starts the app is kept.

**iOS** gets one local notification. Its delay is the time left, read as late as possible and at
least 0.1 s. `show` returns once the notification centre has answered, so a `clear` after it cannot
overtake it.

**Android** gets a silent countdown notification and an alarm set with `setAlarmClock`. The manifest
declares `USE_EXACT_ALARM`, and `SCHEDULE_EXACT_ALARM` up to API 32. Without exact alarms (API 31
and 32, where the user can turn them off) it falls back to `setAndAllowWhileIdle`. That the
notification question has been asked is an empty file in `noBackupFilesDir`: a preference would come
back with Android's backup, and a new install would then say alerts are off without ever asking.

## Consequences

- **Easier:** a test hands the owner a fake phone and a clock. #97 can extend the interface and use
  the same way in for its taps.
- **Every path that logs a set while the workout goes on must call `Resting.save`.** One that writes
  the set itself starts no rest, which is right for the finish sheet's "log as they stand".
- **A test that builds a graph by hand calls `resume()`,** or the owner only holds the rest.
- **The rest travels with a backup.** Moving it to a table later costs a migration.
- **While a rest runs,** the app wakes once a second if its process is awake, and Android shows
  its alarm icon.
- **A release on Google Play must settle `USE_EXACT_ALARM` first.** Play allows it only where the
  app's core function needs an exact alarm, names alarm, timer and calendar apps, and refuses to
  publish others. Whether a training app with a rest timer qualifies is not known. If not, the way
  out is `SCHEDULE_EXACT_ALARM` on every version, and asking the user for it from
  Android 14. An app installed outside Play is not affected.
- **Android can be late.** It holds every app alarm for at least 5 seconds from when it is set, and
  Strive sets it each time it hands the phone a notice, such as when the rest starts, not when the
  app leaves the screen. So an alarm set with less than 5 seconds left, as by − 15 s or a changed
  next set in the rest's last 5 seconds, may bring "Rest is over" up to 5 seconds late, and on
  Android 7 to 10 the countdown may pass zero for as long. On API 31 and 32 with exact alarms turned
  off it may be up to an hour late, or more in battery saver. Android also drops alarms when the phone
  restarts, and nothing sets this one again until the app is opened.
- **Revisit when** Strive goes to Play, when #97 needs more than one place to open, or when the
  5 seconds turn out to matter in a real session.

### What it changes in older records

- **ADR 0005:** the graph takes the phone's `RestAlerts` as an argument, `NoRestAlerts` by default,
  and holds an object that works on its own once `prepare()` has run.
- **ADR 0010:** a restore also calls `RestAlerts.clear`, so the replaced log's rest does not notify.
  Its check needs no new read: a rest it cannot read is no rest.

### What is proven, as of 2026-12-25

- **Nothing on a phone, iPhone or Android, and nothing on an emulator.** Open until Carl has run
  them: the notifications, their timing, the sound and buzz, the system's dialog, the way to
  Settings, and the tap, from a cold start too.
- **Tested on the JVM:** the owner on SQLite in memory with a fake phone and a clock the test sets,
  a restore on real files, a closing graph in memory, which look and exit the card is given at each
  moment, the English words, and what Android's permission answers mean. No test there draws the card.
- **Built, not run:** both apps, with `IosRestAlerts` and `AndroidRestAlerts`, which no automated
  test covers.
- **Compiled, not run when this was written:** the iOS flow tests and the board shots. The full
  suite's result is in #43's pull request. The differences from the boards are in
  `docs/design/18-approved/deviations-43.md`, and what the shots show beyond that list is in the
  pull request.
