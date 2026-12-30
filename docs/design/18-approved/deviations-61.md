# Deviations on #61's boards

Every difference between a board and the app that #61 knows of and does not fix: the element, the difference, why, and the issue
that owns it. #61 is the template editor, its range keypad, and the ways into it. `TemplateEditorShotTest`, and `TemplateActionShotTest` for
SH-04-none, shoot into `/tmp/strive-board-shots`; `python3 tools/compare.py <ID>` renders the board beside them. The pull request quotes this
list.

**No board has been compared yet, as of 2026-12-30.** The shot and flow tests are compiled and have not run. Every line below is read from
the code, the boards' markup and `motion.json`. No phone check and no Android check exists.

**Remaining differences per board** are counted from the shots once they are compared. Until then:

| Boards | Remaining differences |
|---|---|
| PL-05 | new, edit, discard, delete, added: not compared |
| PL-06 | reps, rir, same: not compared |
| EX-03 | tmpl: not compared |
| PL-01 | axlar: not compared |
| SH-03, SH-04 | first, none: not compared |

What other lists hold for the shared parts is not repeated here: deviations-60 for the picker behind EX-03-tmpl, such as the exercises listed and
the picker's bar, and deviations-44 for Plan behind PL-01-axlar, such as the page's place, the space under the Templates heading and the
toast's foot against the tab bar. #61 also closed lines there, which deviations-44 says. PL-06's dock has deviations-42's top edge and, in
dark, its teal glow, and its keys the outline that deviations-48 gives for the plate keys. The hairlines drawn 2 px where the boards' are 1,
and in dark what shows through the glass of PL-05-discard's sheet, are deviations-59's.

"All" below means the boards of that kind named above.

| Board | Element | Difference | Reason | Owner |
|---|---|---|---|---|
| PL-05-new | The name field's caret | Drawn, as the field has the focus. The board has the focus ring and no caret | A new template opens ready for its name | #61, by design |
| PL-05-added, PL-06, all | The estimated time | "about 20 min". The boards say "about 15 min". By the code and the CSS the line stands below the window, on the boards too | `estimatedMinutes` gives six sets with 2:00 of rest 16 minutes, and rounds up to five as on every card | #61, by design |
| PL-05-edit, discard, delete | Tricep Dips' target weight | A Target weight row with "+10 kg" over Progression. The boards have none. Only PL-05-delete is scrolled to it | The sample's template sets the weight, and a weight that is set shows its row | #61, by design |
| PL-05-edit, discard, delete | RIR on Tricep Dips' failure set and Tricep Pushdown's drop set | Blank. The boards say 0. Only PL-05-delete is scrolled to them | The sample's template has no RIR goal there | Test data |
| PL-05-delete | The alert's glass | Expected as on PL-03-delete: it blurs what is behind it, with an outline and a shadow. The board has none of the three | The app has one alert (`ui/Dialogs.kt`), as deviations-44 says of PL-03-delete | #44, by design |
| PL-05-delete | The page's end | 24 pt under Delete template against the board's 48, so what lies behind the alert sits 24 pt lower in the shot | The page ends 24 pt over the safe area, and the test window has none. A phone's home indicator adds its own height | #61, by design |
| PL-05's motion | Rows added, removed or moved without a drag | Add set, a removed set, Move up and down, and a new superset jump into place. `motion.json` says "As the workout's rows", and those close up and move (`animateItem`) | Not built | Carl to settle |
| PL-05-discard, PL-06-reps, rir | The sheet's and the keypad's foot | Expected 34 pt lower, as deviations-59's WO-25-unsaved and WO-25-dock | The test window has no home indicator | Test harness |
| PL-06-reps, rir | The bar | Clear. The boards draw it as glass | The bar turns to glass once the page is scrolled, and set 1 is clear of the keypad without a scroll | #61, by design |
| PL-06-same | What Same for the rest fills | The two sets below in Incline Press DB, and the toast says "2 sets: 8–10 @ 2". On the board Lateral Raise DB is filled too, and the toast says 5 sets | It fills one exercise. The next one can have another range, as in Push A's superset | #61, by design |
| PL-06-same | The filled cells' wash | Gone from the shot. The board draws it at full strength | It fades over 400 ms, and the shot waits until nothing moves | #61, by design |
| EX-03-tmpl | The last performances | Incline Press DB 26 × 9 and Lateral Raise DB 10 × 13. The board says 26 × 10 and 10 × 14. Incline Press DB's row is scrolled out of the window | The best sets of 2 November, the last finished Push A in the shot's log | Test data |
| EX-03-tmpl | The search field | "Search 558 exercises". The board says 553. The field is scrolled out of the window on both | The library has 558 | Not a difference |
| PL-01-axlar | The week and the programme | No week, no day card, no week ⋯ beside +, and no "Outside the programme". Axlar stands first in the one row of templates, and the page is not scrolled | Programmes are not built | #47 |
| PL-01-axlar | Axlar's muscles | "Chest · shoulders". The board says "Shoulders · chest" | A card names the muscles in the exercises' order, and Incline Press DB is first | #61, by design |
| PL-01-axlar | The toast's place | 8 pt over the tab bar. The board has it 108 from the screen's foot | The shared place on Plan, as deviations-44's PL-01-saved | #44, by design |
| PL-01-axlar | New template's dashed outline | The dashes are 3 and 2 line widths long, after Chrome's, and the outline lies inside the card's padding, where CSS puts its 1.5 px outside it | CSS leaves the dashes to the browser | #61, by design |
| PL-01-axlar | Exercise library's second line | "558 exercises". The board says 553 | The library has 558 | Not a difference |
| SH-03-first, SH-04-none | The screen behind | The Home placeholder, without the Welcome card | Home is not built | #71 |
| SH-03-first, SH-04-none | The halo round the bubbles' names | One soft glow of 6 pt. The board's is three laid over each other, of 2, 6 and 10 px | The shared `Bubble` (`ui/StartBubbles.kt`), as deviations-44's SH-04-four | #44, by design |
| EX-03's motion | Add | The new exercises stand in the editor at once. `motion.json` has them slide in, 40 ms apart | Not built | Carl to settle |
| None (no board draws it) | A distance or timed exercise | Its metres and time, or its time alone, in the place of Reps and RIR, under "m" and "Time" | The editor types the targets the exercise's type has | #61, by design |
| None (no board draws it) | The exercise's ⋯ | Cue, Rest for all sets, Target weight, Move up and down, Create superset or Remove from superset, and Remove exercise, each where it can be used | The boards draw the button and not its menu | #61, by design |
| None (no board draws it) | Same for the rest on the last set, a rest or a target weight | Missing | The last set has none below it. A rest has Rest for all sets in the exercise's ⋯, and a target weight goes to every working and failure set | #61, by design |
| None (no board draws it) | The Target weight row while the keypad types into it | The typed text in primary, or "From the log" while there is none | The row stands in for a field | #61, by design |
| None (no board draws it) | The keypad on a rest | The open rest line turns teal | As the rest line after the last logged set in a workout | #61, by design |
| None (no board draws it) | The grip on a template of one exercise or one superset | Missing | There is nothing to reorder | #61, by design |
| None (no board draws it) | An open cell | Shows what is typed so far, such as "8–". A range typed backwards turns round when the keypad leaves the cell | Turning it round while it is typed would move the digits under the keys | #61, by design |
| None (no board draws it) | A long range | Shrinks to fit its cell, which has 2 pt of padding at each side for the open cell's ring. The boards' cell has none | Otherwise it would lose a digit | #61, by design |
| None (no board draws it) | An edited template left without exercises | PL-05-new's card, under the template's name | Done needs an exercise there too | #61, by design |
| None (no board draws it) | Done without a real change | Closes the editor and writes nothing | A superset parted and joined again would read as a change in the store, and silence the question after the open workout | #61, by design |
| None (no board draws it) | Finish, with the workout's template open in the editor under it | Asks no update question | The editor's Done would write over the update | #61, by design |
