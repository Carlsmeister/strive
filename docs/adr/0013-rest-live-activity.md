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
  marks the activity as stale. Apple promises no exact second for that.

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
- **The rest's end is the stale date, and the card does not rely on it.** The view draws "Rest over"
  with the check when iOS draws it again after the end. iOS may do that late or not at all with the
  app away (see "What the phone round found"). So the line above the countdown is one iOS moves by
  itself: "Rest over in 43 seconds", then "Rest over 5 seconds ago". It stands where the boards say
  "Rest". It is SwiftUI's `Text(.currentDate, format: .reference(to:))`, whose data source Apple
  documents for Live Activities. The other way was fixed words, "Rest until 14:32": true both before
  and after, but nothing on the card would say that the rest has ended.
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

**2026-12-26, Carl's iPhone 13 Pro Max, the build of `e1cd16f`: the card did not change to
"Rest over" while Carl watched.** The rest ended with Strive swiped away and the phone locked, 2 of 2. The notification came
on time. The card stayed at "Rest" and 0:00 with an empty ring, also when the screen was turned off
and on. How long Carl waited was not noted.

- **What is known from the code:** the card can change its words only when iOS draws the view again.
  The spike and `e1cd16f` ask for that in the same way, with the rest's end as the stale date, and
  test the same `isStale`. No fault was found in the view's ended branch. So the fault was the design:
  words that are true only until the end, and a redraw iOS does not promise.
- **Why the spike changed at once is not proven.** Its rest was exactly 120 seconds. One developer with the same kind of timer sees the stale date applied one or two minutes late
  ([thread 851732](https://developer.apple.com/forums/thread/851732)). Others are quoted in web search
  results as saying that iOS applies none sooner than about two minutes after the start; their posts
  could not be opened. That would fit a rest shorter than two minutes, but the length of Carl's rests
  was not noted. Apple's documentation names no such limit. The spike was also started from the Mac,
  and no notification came at its end.
- **Not reproduced.** No simulator was started, so the change rests on the code, Apple's
  documentation and the phone's answer.

**SideStore's copy: not tested, since no SideStore copy of Strive runs.** ADR 0009 makes that copy
the daily app, so a yes from Xcode's copy will not settle it.

## Consequences

- **Easier:** a run's own activity (#65) joins `StriveLive` and needs no new identifier.
- **The extension's identifier, `se.carlsmeister.strive.live`, is not renamed.** It is an App ID of
  its own, and each new one takes one of the free account's 10 a week (ADR 0001).
- **The extension's signature lasts 7 days, as the app's does.** Two profiles have to be valid, not
  one, and they need not expire on the same day.
- **The card stays on the lock screen** when the rest ends with the app away, until Strive is
  opened, Carl swipes it away or iOS removes it. Until iOS draws it again it reads 0:00 and how long
  ago the rest ended, with no check.
- **The extension names its languages, `en` and `sv`, in its `Info.plist`,** as the app does, since
  iOS now writes some of its words.
- **No automated test covers the Swift code or `iosMain`.** CI builds the iOS app only on pull
  requests to `main`.
- **Part 2 of #97 is open and not planned:** the island's − 15 s, + 15 s and Skip, and WO-19-open.
  Until then the activity follows the rest alone.
- **Revisit when** part 2 is planned, when a SideStore copy is installed, or when the phone shows
  that the line above the countdown does not pass the end by itself. Then "Rest until 14:32" is next.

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
- **The line that passes the end has not run on a phone or in a simulator.** It is built and signed
  for a device in the Debug configuration. Its words were checked on a Mac, in Swedish and English,
  before, at and after the end.
- **Tested on the JVM:** what the owner tells the phone and when, `tidy()` included, with a fake
  phone, and the words of the next set's line.
- **Not known:** how any of it looks, since no board has been compared; whether VoiceOver reads a
  timer's time as it changes; and anything about the Dynamic Island, which Carl's phone cannot show.
  The differences from the boards that are known from the code are in
  `docs/design/18-approved/deviations-97.md`.
