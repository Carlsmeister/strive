# 0013. The rest's Live Activity

- Status: accepted
- Date: 2026-12-26
- Issue: #97

## Context

The approved boards WO-19 and WO-20 show the running rest on the lock screen and in the Dynamic
Island. Only a widget extension can draw that: a second program inside the app, with its own
identifier and its own signature. Strive is signed with a free Apple ID (ADR 0001), and ADR 0001
says nothing about extensions. So #97 began with a spike: the smallest extension, `StriveLive`, and
a made-up rest of 120 seconds.

The rest already has one owner, `Resting`, which reaches the phone only through `RestAlerts`
(ADR 0011). ActivityKit, Apple's library for Live Activities, can only be called from Swift. The
app may be asleep or killed when the rest ends.

## Options

**What the lock screen gets**

- **The notification alone** (ADR 0011). Costs nothing more. The lock screen says when the rest is
  over, not how much is left.
- **A Live Activity without push, signed with the free Apple ID.** The app hands the phone the
  rest's start and end, and the phone counts down. Costs a second target to sign.
- **A Live Activity with push.** Push needs the Apple Developer Program (ADR 0001), $99 a year, and
  a server to send it. A rest's end is known when it starts, so there is little to send.

**Who starts, changes and ends it**

- **Swift watches the rest itself.** No new interface. The rest then has two readers that decide
  what the phone shows, and no JVM test reaches the Swift one.
- **The owner, through `RestAlerts`.** One more interface, from Kotlin to Swift. When to show and
  when to take down is tested with the owner.

**How it ends with the app asleep or killed**

- **The app ends it at 0:00.** An app that is asleep or killed cannot.
- **A stale date.** The app gives iOS the end in advance, and the view draws "Rest over" once iOS
  marks the activity as stale. iOS did that about 2 minutes after the rest's start at the earliest.
- **AlarmKit, Apple's library for alarms (iOS 26).** The system moves the card to its alert at the
  exact time. It brings Apple's own alarm view, sound and vibration.
- **Both states drawn from the start, the ended one behind a mask that fills at 0:00.** Nothing has
  to be drawn again. Apple does not document a progress view used as a mask.

**Where its words come from**

- **A string catalogue in the extension.** The app hands over values alone. Strive's text then lives
  in two places.
- **Finished words from Kotlin.** One home for text, which `StringsTest` covers. A changed language
  shows at the next notice.

**All seven boards at once, or in two parts**

- **At once.** The expanded island's − 15 s, + 15 s and Skip run in a process that iOS may have
  started for that one tap. WO-19-open, a workout open without rest, needs an activity that follows
  the workout and not the rest. Carl's phone has no Dynamic Island to try the buttons on.
- **Two parts.** The first shows the running rest and leaves those two out.

## Decision

**A Live Activity without push, driven by the rest's owner through `RestAlerts` and drawn by the
extension `StriveLive`.** The spike showed that the free Apple ID signs such an extension and that
Carl's phone runs it, in Xcode's copy. The notification stays as it was.

- **`RestAlerts` stays the only way to the phone.** `IosRestAlerts` turns each notice into finished
  words and times, a `LiveRest`, and hands it to the interface `LiveRests`. Swift's `RestActivities`
  implements that with ActivityKit. The extension only draws, and holds no strings.
- **One activity at a time.** `RestActivities` updates the one there is, also one that a killed app
  left, and starts a new one only when there is none. It carries the calls out one by one, in order.
  With a task per call, a Skip could overtake the start before it.
- **The card changes at 0:00 through a mask, on the lock screen and in the expanded island.** The
  countdown lies underneath and the ended state on top, both from the rest's start. The mask on the
  top one is a system `ProgressView(timerInterval:)`, whose half second starts at the rest's end. Its
  track lets some of the top layer through before that, so the mask is applied six times.
- **The top layer needs an opaque colour, so the card has one of its own:** the boards' `surface`,
  white or near black, in place of the system's material. Its grey text is the boards' too.
- **The stale date stays, one second after the rest's end.** It is what changes the compact and the
  minimal island, and what VoiceOver reads. It also draws the ended state underneath, in case the
  mask stops working. The second keeps that drawing away from the change itself.
- **The line that counted past the end is gone.** "Rest over in 43 seconds" was the answer before the
  mask, and the board's "Rest" is back in its place.
- **VoiceOver never hears the top layer.** It reads the countdown underneath, and "Rest over" once
  iOS has drawn again. iOS offers no way to change what it reads without a new drawing, other than a
  text that counts by itself. So after 0:00 it can read "Rest" and 0:00 until then.
- **Reduce Motion gets the same change.** It is half a second, once per rest, and nothing on the card
  moves: an edge passes over it. Apple's pages on Live Activities name no rule for it.
- **An end seen in the app takes the activity down at once.** One that came while the app was away
  is taken down by the new `RestAlerts.tidy()`, which the owner calls when the app is on screen and
  no rest runs. The other way was for Swift to look for ended activities as the app opens, outside
  the owner and its tests.
- **A start that iOS refuses is not tried again** until the app hands the phone a new notice, as when
  the rest or the next set changes. iOS refuses when Live Activities are off for Strive, when the
  app is no longer in front, and when the phone has too many. The notification stands alone until
  then.
- **The text follows the phone's text size, up to xLarge.** It is the boards' 15, 13 and 34 pt at the
  default size. The cap is there because iOS may cut an activity above 160 pt. By Apple's type table
  the lock screen's rows take about 153 pt at the default size, 159 at xLarge and 166 one step
  above. That is calculated, not measured.
- **The compact island's countdown has a width for "59:59",** or for "9:59:59" from an hour, since a
  timer text takes all the width it is offered. It shrinks when iOS offers less.
- **A tap opens the workout,** through the same `AppHost.opening` as a tap on the notification.
- **One extension for every Live Activity,** named for Strive and not for the rest.
- **Two parts.** This record covers part 1, and nothing in it has to be undone for part 2.

A debug build started with the argument `rest-board` shows the boards' own values, so a board can be
compared with the same rest each time.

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

**Installs and starts, 2026-12-26: yes, on Carl's iPhone 13 Pro Max, in Xcode's copy,** as he
reported it, with the build of commit `db890f5`:

- It installs over the app, the training log is intact, and Strive opens.
- Live Activities are allowed for the app (`enabled=true`), and exactly one activity shows on the
  lock screen, counting down from 2:00. A screenshot about 38 seconds after the start shows 1:22.
- **With the phone locked, the text changed to "Rest over (spike)" after 0:00.** How many seconds
  after was not noted.
- **With Strive swiped away in the app switcher, the one activity stayed, went on counting, and
  its text changed at once at 0:00.**
- The iPhone 13 Pro Max is a model without a Dynamic Island, so the spike says nothing about the
  island.

## What the phone round found

**2026-12-26, Carl's iPhone 13 Pro Max, as he reported it.** Every rest ended with Strive swiped away
and the phone locked, and the notification came on time.

- **The stale date is applied late.** With the build of `e1cd16f` the card stood at "Rest" and 0:00
  after the end, 2 of 2, and changed 2 to 3 minutes later. A rest of 15 seconds changed after
  2 minutes. A rest of 2:00 changed at once, as the spike's did. So iOS applied it about 2 minutes
  after the rest's start at the earliest. **Why is an inference:** Apple's documentation names no such
  limit. One developer sees the same delay
  ([thread 851732](https://developer.apple.com/forums/thread/851732)).
- **The line that counts past the end worked, and was not enough.** With `a6d00b1` it read "Rest over
  5 seconds ago" above 0:00. Carl's requirement is that the card itself changes at 0:00, whatever the
  rest's length, with no alarm.
- **AlarmKit changed on time, and Carl refused it:** it brings Apple's own alarm view, sound and
  vibration.
- **Four ways were then tried side by side** in a throwaway build, `b13be95`: the mask with a progress
  bar (A1), the same with a timer text (A2), one activity for the whole workout (B), and a scheduled
  second activity (C). **Carl chose A1:** it worked well and its animation was nice, but the trial's
  cards were not pretty. He did not say whether it changed at the very second, or what it did with
  + 15 s.

**SideStore's copy: not tested, since no SideStore copy of Strive runs.** ADR 0009 makes that copy
the daily app, so a yes from Xcode's copy will not settle it.

## Consequences

- **Easier:** a run's own activity (#65) joins `StriveLive` and needs no new identifier.
- **The extension's identifier, `se.carlsmeister.strive.live`, is not renamed.** It is an App ID of
  its own, and each new one takes one of the free account's 10 a week (ADR 0001).
- **The extension's signature lasts 7 days, as the app's does.** Two profiles have to be valid, not
  one, and they need not expire on the same day.
- **The card stays on the lock screen** when the rest ends with the app away, until Strive is
  opened, Carl swipes it away or iOS removes it.
- **An iOS update may break the mask, since Apple does not document it.** If it never fills, the card
  shows "Rest" and 0:00 until iOS applies the stale date, and then "Rest over", as in `e1cd16f`. If it
  is full from the start, the card says "Rest over" during the rest. Check a short rest on the phone
  after each iOS update.
- **The compact and the minimal island still change late** after a rest under about 2 minutes. They
  are other views than the card, and Carl's phone cannot show them.
- **The card keeps its height at 0:00,** since only a new drawing can change it. So "Rest over" has a
  few points more air than on the board.
- **The extension names its languages, `en` and `sv`, in its `Info.plist`,** as the app does, so that
  VoiceOver can say a timer's time in Swedish. That has not been heard on a phone.
- **No automated test covers the Swift code or `iosMain`.** CI builds the iOS app only on pull
  requests to `main`.
- **Part 2 of #97 is open and not planned:** the island's − 15 s, + 15 s and Skip, and WO-19-open.
  Until then the activity follows the rest alone.
- **Revisit when** part 2 is planned, when a SideStore copy is installed, or when the mask
  stops working. Then the line that counts past the end, in `a6d00b1`, is the way back.

### What it changes in older records

- **ADR 0011, `RestAlerts`:** it gains `tidy()`, which does nothing on Android.
- **ADR 0011, the notice:** it now carries the whole rest, the workout's name and start, and the next
  set's values, one notice for both phones rather than a second for iOS. So any change to the next
  set, such as its weight, and any change to the workout's name or start now hands the phone a new
  notice. On Android that sets the alarm again, with the delay of up to 5 seconds near the end that
  ADR 0011 describes.

### What is proven, as of 2026-12-26

- **On Carl's phone, the build of `e1cd16f`:** the workout's name, the ring, the countdown and the
  next set; + 15 s, Skip and an end with the app open; and a tap that opens the workout, also with
  Strive swiped away.
- **The mask, in the trial `b13be95`:** it changed the card after a rest, on Carl's phone.
- **The real card with the mask, in the build of `ac7f4fe`, on Carl's iPhone 13 Pro Max:** a rest of 15
  seconds, one over 2:00, + 15 s and Skip. He reported that all of it worked and looked good. It has not
  run in a simulator. Its views were also drawn on a Mac with Mac Catalyst, before, during and after
  the end, light and dark, with the text sizes of the default and of xLarge. The ended state covered
  all of the countdown, and could not be seen before the end. With the trial's three masks it could,
  faintly, in dark mode.
- **Tested on the JVM:** what the owner tells the phone and when, `tidy()` included, with a fake
  phone, and the words of the next set's line.
- **Not known:** how it looks against the boards, since no picture has been compared; what VoiceOver
  reads; and anything about the Dynamic Island, which Carl's phone cannot show.
  The differences from the boards that are known from the code are in
  `docs/design/18-approved/deviations-97.md`.
