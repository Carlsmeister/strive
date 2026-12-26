# 0013. The rest's Live Activity

- Status: proposed
- Date: 2026-12-26
- Issue: #97

## Context

The approved boards WO-19 and WO-20 show the running rest on the lock screen and in the Dynamic
Island. Only a widget extension can draw that: a second program inside the app, with its own
identifier and its own signature. Strive is signed with a free Apple ID (ADR 0001), and ADR 0001
says nothing about extensions.

So #97 begins with a spike: the smallest extension, `StriveLive`, and a made-up rest of 120
seconds that the app starts only with the launch argument `rest-spike`. This record holds what
the spike has answered so far. It is not the finished design.

## Options

- **The notification alone** (ADR 0011). Costs nothing more. The lock screen says when the rest is
  over, not how much is left.
- **A Live Activity without push, signed with the free Apple ID.** The app hands the phone the
  rest's start and end, and the phone counts down. Costs a second target to sign.
- **A Live Activity with push.** Push needs the Apple Developer Program (ADR 0001), $99 a year, and
  a server to send it. A rest's end is known when it starts, so there is little to send.

## Decision

**Proposed: a Live Activity without push, drawn by `StriveLive`.** Carl's phone accepts it, so the
real one is built next.

## What the spike found

**Signing, 2026-12-26: the free team signed both the app and `StriveLive`.** Xcode 27.3 (27C47),
with this command, which ended in BUILD SUCCEEDED:

```
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -destination 'generic/platform=iOS' -derivedDataPath build/xcode -jobs 2 -allowProvisioningUpdates build
```

- `StriveLive.appex` is inside `Strive.app`, and `codesign --verify --strict` calls each of them
  "valid on disk".
- Each has its own provisioning profile.
- Two runs on 2026-12-25 failed with "No Accounts". Xcode had no usable sign-in, so Apple was never
  asked. That was no answer about signing.

**Installs and starts, 2026-12-26: yes, on Carl's iPhone 13 Pro Max,** as he reported it, with the
build of commit `db890f5`:

- It installs over the app, the training log is intact, and Strive opens.
- Live Activities are allowed for the app (`enabled=true`), and exactly one activity shows on the
  lock screen, counting down from 2:00. A screenshot about 38 seconds after the start shows 1:22.
- **With the phone locked, the text changed to "Rest over (spike)" after 0:00.** How many seconds
  after was not noted.
- **With Strive swiped away in the app switcher, the one activity stayed, went on counting, and
  its text changed at once at 0:00.**
- The phone has no Dynamic Island, so the spike says nothing about it.

**SideStore's copy: not tested, since no SideStore copy of Strive runs.** ADR 0009 makes that copy
the daily app, so a yes from Xcode's copy will not settle it.

## Consequences

- **The extension's identifier, `se.carlsmeister.strive.live`, is not renamed.** Each new one takes
  one of the free account's 10 App IDs a week (ADR 0001).
- **Two profiles have to be valid, not one,** and they need not expire on the same day.
- **Revisit when** the real Live Activity is built: this record is then completed and accepted.
