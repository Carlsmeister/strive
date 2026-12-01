# 0009. The daily iPhone app: a SideStore copy, refreshed on the phone

- Status: accepted
- Date: 2026-12-01
- Issue: #5

## Context

ADR 0001 chose Xcode over Wi-Fi, reinstalled from the Mac at least every 7 days, and left
SideStore on trial until 2026-11-02: if it kept refreshing, a new record could make it the
daily route. #5's Open list holds the question: SideStore for automatic re-signing, once the
app is in daily use.

**SideStore refreshes through an automation and a shortcut in the Shortcuts app on the
phone, and it works well** (Carl, 2026-12-01). That is not on its own in the background, as
ADR 0001 put it, but it needs neither the Mac nor a weekly reinstall.

Not known: since when the automation has run, or how many refreshes it has made. Also not
known: how a new Strive build reaches a SideStore copy, and whether such an update keeps the
copy's database. None of it is measured.

## Options

**A. Stay with Xcode** (ADR 0001). The phone needs a reinstall from the Mac, on the same
Wi-Fi, at least every 7 days. Apple's own tools only.

**B. A SideStore copy of Strive for daily use, with Xcode kept for development.** The copy is
refreshed on the phone by the automation. It depends on the three community projects and the
third-party anisette server named in ADR 0001, which Apple broke on 2026-10-14. It takes an
app slot, and the copy is a different app with its own data.

**C. The Apple Developer Program**, $99 a year for one-year signing (ADR 0001). Nothing in
version 1 needs it yet.

## Decision

**B. The Strive Carl uses every day is installed through SideStore and refreshed on the phone
by the Shortcuts automation. Xcode over Wi-Fi stays the development route.** This replaces
ADR 0001's weekly reinstall for the app in daily use. The rest of ADR 0001 stands, signing
through `Config.xcconfig` with the free team included.

B over A, because the automation does the weekly chore that A costs, and the trial showed it
holds. B over C, because version 1 still needs nothing that C pays for.

## Consequences

- **Easier:** the app in daily use needs no weekly trip to the Mac.
- **The SideStore copy is a different app with its own database** (ADR 0001: the bundle ID
  is the data), so it starts empty. Training logged in the Xcode copy stays there. Nothing
  moves it until export (#6) or sync (#8) exists.
- **The phone already holds 3 of the free account's 3 own apps** (#31): SideStore,
  StriveSpike through SideStore, and Strive from Xcode. One of them has to go before the
  SideStore copy fits. StriveSpike was installed for the trial.
- **Check the first update while the copy holds little:** how the build gets into SideStore,
  and whether the copy's data survives it.
- **If SideStore breaks again**, as it did on 2026-10-14, the daily copy stops opening once
  its 7 days run out. The way back is A, and A's copy is a different app with its own data.
- **Revisit when** SideStore or its anisette server stays broken past a refresh, someone else
  should run the app (C), or export (#6) and sync (#8) let the data move between copies.
