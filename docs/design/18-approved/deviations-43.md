# Deviations on #43's boards

Every difference between a board and the app that #43 knows of and does not fix: the element, the difference, why, and the issue
that owns it. Shots come from `WorkoutShotTest` into `/tmp/strive-board-shots`; `python3 tools/compare.py <ID>` renders the board
beside them. dark-HC is compared first, then dark. The pull request quotes this list.

**No board has been compared with a shot for this list yet.** It is read from the code, the boards' markup, `motion.json` and the
motion board MO-rest. The nine shots (WO-06-round, free, last, ended; WO-07-menu, replace, custom; SH-08-notif-pre, denied) are
written and compiled, and taken in the full suite's run. The differences measured on them, and the count per board, are added
after that run.

What deviations-42 holds for the screen behind these boards, such as the Plan note that is not drawn (#44) and the 34 pt the test
window lacks at the foot, is not repeated here.

| Board | Element | Difference | Reason | Owner |
|---|---|---|---|---|
| MO-rest, WO-06's motion | The card's lime edge at 0:00 | It fades in on the win spring and keeps its size. The board pops ring and edge together, 1 → 1.14 → 1. The ring and the title do pop | At 1.14 the card, 358 pt wide, would be wider than the 390 pt screen | #43 |
| MO-rest, WO-06's motion | The ring while it counts | It steps once a second. `motion.json` has it "drain in 1 s linear ticks" | An animation that starts again every second can keep the UI tests from ever going idle | Carl to settle |
| MO-rest | Reduce Motion, the last three seconds | Ring and digits still turn teal, at once and without the pulse. MO-rest says "Only the digits change in the last seconds" | The approved texts disagree: `motion.json`'s WO-06 says "only the digits and colours change". Nothing moves in either | Carl to settle |
| None (no board draws both) | A toast while the rest card shows | It stands 8 pt above the card, and above SH-08's line when that shows; without a card, 40 pt above the foot as before | At 40 pt it lay over the card's foot (deviations-42) | #43 |
| WO-07-menu, WO-07-replace | The menu's place | 8 pt from the screen's left, where the board draws 16. The width, 264, is the board's. Its height on the screen is not measured yet | The shared `GlassMenu` aligns its right edge to its button and stops 8 pt inside the window, as on deviations-58's WO-08-menu | #86 |
| WO-07's motion | How the menu grows and closes | It grows from .9 on a 250 ms fade and closes the same way back. `motion.json` says from .96 on a 350 ms spring, and a tap outside fades it in 150 ms | The shared `GlassMenu` has one motion for every menu, older than #43. #86 is about its width and place, not this | Carl to settle |
| WO-07's motion | Where the menu grows from | Its own right corner. `motion.json` says the button, which here is near the menu's left | `GlassMenu` takes its right corner for the button's, which is wrong once the screen's edge has stopped it. The anchor #86 gives each menu decides the corner too, though the issue does not name it | #86 |
| WO-07-custom | The field's text | The prompt opens empty. The board shows 1:30 typed, and so does the shot, which types it | The board draws the prompt in use; the hint under the field gives the same example | Not a difference |
| WO-06's motion | The buzz at 0:00, on Android | One 300 ms vibration. `motion.json` asks for a long buzz and a success haptic; iOS is given both | Built so on purpose: #43's plan gives Android the sound and a 300 ms vibration. What either phone's feels like is for Carl's phone | Carl to settle |
| SH-08-notif-pre, SH-08-notif-denied | "15 s" between the rest card's − and + | 12 sp, label-medium. These two boards, and SH-08-notif-sys, draw it at 15 px | The boards disagree: WO-02-s3, whose card this is, and every WO-06 board draw it in label-medium, which is 12. The app has one rest card and follows those | Not a difference |
| SH-08-notif-denied | The line's entrance | After a no in the system's dialog, with the card already up, the line is there at once. A line that comes with the card rises and fades in with it | No board or motion note draws an entrance; `motion.json` says only that "the screen shows its inline state without an alert" | #43 |
| WO-18-lock, WO-18-banner | The notification | Not shot | The phone draws it, from the words and the time Strive gives it. Its words are tested; how it looks and when it comes is for Carl's phone | Carl's phone |
| SH-08-notif-sys | The system's dialog | Not shot | iOS draws it, and Android draws its own from Android 13. For Carl's phone | Carl's phone |
