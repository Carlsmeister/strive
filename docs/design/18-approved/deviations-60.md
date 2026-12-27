# Deviations on #60's boards

Every difference between a board and the app that #60 knows of and does not fix: the element, the difference, why, and the issue
that owns it. #60 is built in three parts, and this list is part 1's: own and edited exercises (ADR 0015). `OwnExerciseShotTest`
shoots into `/tmp/strive-board-shots`; `python3 tools/compare.py <ID>` renders the board beside them. The pull request quotes this list.

**No shot has been compared yet.** As of 2026-12-27 the shot tests compile and have not run. The rows below are read from the code and
the boards' markup, so they name what is known to differ and measure nothing. What the shots show is added once they have run.

Part 1 has nine boards: EX-09-empty, filled, menu, muscles, picker; EX-10-used, unused, archived; EX-03-created. "EX-09" and "EX-10"
below mean all of a kind. "The form" is the sheet on every one but EX-10-archived and EX-03-created.

**21 boards are not built:**

- **Part 2, the library, the picker and the swap list:** EX-01, EX-01-chip, filter, mobility, nomatch, search, sort; EX-02-db, no, none;
  EX-03-none, one, two, search; EX-04, EX-04-none.
- **Part 3, About:** EX-05, EX-05-incline, mark, noillo, sheet.

The drawn glyph for an exercise without an illustration is part 2 on the rows and part 3 on About, and sorting and last performance are
part 2: none of them is built.

| Board | Element | Difference | Reason | Owner |
|---|---|---|---|---|
| EX-09, EX-10 | The screen behind the form | As before #60, but for the bar at its top, now the shared `NavBar` (`ui/Bars.kt`): the library's has +, the picker's New and the exercise's ⋯. No Sort beside the +, thumbnails, last performance or drawn muscle figure | The library is part 2, About part 3 | #60, parts 2 and 3 |
| EX-09-filled, picker, EX-10-unused | Secondary muscles | "Shoulders, Glutes". The boards say "Hip adductors, Obliques" | The app has twelve muscles, and neither is among them | #60, by design |
| EX-10-used | Secondary muscles | "Triceps, Shoulders". The board says "Triceps, Front delts" | As above: no Front delts | #60, by design |
| EX-09-muscles | The list | 11 rows, with Shoulders and Glutes ticked. The board has 13, with Hip adductors and Obliques ticked | As above | #60, by design |
| EX-10-archived | Secondary muscles | "Triceps, Shoulders", after Chest in one line. The board says "Triceps, front delts" | As above: no Front delts | #60, by design |
| EX-09-muscles, EX-10-archived | The back chevron | A larger drawing than the board's `ic-chev-l` | `Back` (`theme/Icons.kt`), as deviations-70's back chevron | Carl to settle |
| EX-09-empty, menu, EX-10-used | Unit | The chosen half is teal. The boards draw it surface-bright (`.segc`) | The shared `Segments` (`ui/Controls.kt`), as WO-12's Unit | #60, by design |
| EX-09, EX-10 | "Reps, time and distance count per side" | The line is the board's, but the app reads only a time set as per side. For a logged exercise of another type, turning Per side on makes the next export say `per_side: true` for its old sets too | The export takes `per_side` from the library as it is then, not from the workout (ADR 0014) | #60, by design |
| EX-09-menu | Type's menu | 264 pt wide, 6 under its row with their right edges aligned, so 16 from the screen's edge, and the row's value stays in sight. The board's is 240 wide and 24 from the edge, and starts at 560 pt, over the Type row, whose value it hides | The shared `GlassMenu` (`ui/Menus.kt`), as WO-12's menus in deviations-58 | #86 |
| EX-09-menu | The row Time | Not highlighted. The board fills it | The fill marks the row the board's flow taps next | Not a difference |
| EX-09, EX-10 | Hairlines: between a list's rows, and under a scrolled form's head | `StriveTheme.borders.hairline`, 0.5 dp, which is 1.5 px at 3x. The boards' are 1 px | As deviations-70's hairlines | Carl to settle |
| EX-09's motion | Save turning on | At once. `motion.json` has it fade over 150 ms | The shared `NavText` (`ui/Bars.kt`) has no motion for it | Carl to settle |
| EX-10-used | Merge data | No row | Merging is not built, and waits: the library has no duplicates | #60, not planned |
| EX-10-used | The line under Logging | "Locked: 8 sets are logged with it. To log it another way, create a new exercise." The board says "Locked: 46 sets are logged with it. Merge its data into a new exercise to change the type." | The sample data has 8, and merging is not built | Test data; #60 for the merging |
| EX-10-used | Instructions | The library's own words, such as "shoulder blades pulled together and down". The board's differ slightly | The text comes from `exercises.json` | Not a difference |
| EX-10-used, unused | The last line | "Only an exercise that is in no workout can be deleted." and "Copenhagen Plank is in no workout, so it can be deleted." The boards say "was never logged" | An exercise skipped in a workout has no logged set, and deleting it would leave the workout a row without an exercise | #60, by design |
| EX-10-used | The illustration on the page behind | Missing | No illustration is made yet | #40 |
| EX-10-archived | The name | The page's own headline-medium: 28 px, regular. The board has it bold, at 30 px | The page's head is part 3's | #60, part 3 |
| EX-10-archived | Restore | Centred in the card. The board has it about 6 pt lower | `.card .btn` gives the board's button a 12 px top margin (`bundle.css:179`), meant for a button under a card's text | Not a difference |
| EX-10-archived | The page under the card | As before #60: no muscle figure, plain sections in place of grouped lists, and no Unit under the settings. Step and bar say "kg" also for an exercise in lb (`library/ExerciseScreen.kt`, both weight rows), which is older than #60 | About is part 3 | #60, part 3 |
| EX-03-created | The list | No thumbnails, last performance, coloured marks or blocks round the rows. Its headings are teal, not grey, and a chosen row has a plain ✓, not a filled circle | The picker's list is part 2 | #60, part 2 |
| EX-03-created | The search field | "Search", without the glyph and the count, beside the word Filter. The board has "Search 553 exercises" and a filter glyph | As above | #60, part 2 |
| EX-03-created | The pattern chips | Material's `FilterChip`, outlined and without a fill. The board's are filled capsules, 36 pt tall | As above | #60, part 2 |
| EX-03-created | The bar with Superset and Add | A plain fill of `glass.thick`. The board's is glass, with a hairline edge, blur and a shadow | As above | #60, part 2 |
| EX-03-created | "A superset needs two exercises" | Missing over the bar | As above | #60, part 2 |
| EX-03-created | Copenhagen Plank under Core | It stands under its own muscle too, further down. The board's list ends at Triceps, so it does not show | It is an exercise like any other there | #60, by design |
| EX-01 | The large title | headline-medium, 28 px regular. The board's is headline-large, 34 px bold | The library is part 2 | #60, part 2 |
| EX-03-none | The bar with Superset and Add | Missing until something is ticked. The board has it, faded | The picker is part 2 | #60, part 2 |
| EX-04 | The swap list | The exercise's own alternative now comes first. Everything else is as before: the title "Swap exercise", no line under the alternatives, others with the same pattern only when marked Swap, and the exercise being swapped is not faded | The swap list is part 2 | #60, part 2 |

**What no board draws, and the app has:**

| Where | What | Reason |
|---|---|---|
| The form, under the name | "You already have an exercise called Bench Press BB.", with ", archived" for an archived one. Save stays off | Two exercises may not have the same name, whatever the capitals |
| The form, on Cancel, back or a tap outside | "Discard your changes?" once something has changed. Archive and Delete ask it too | A half-filled form should not be lost to one tap |
| The form, on a tap on the rest's notification or its Live Activity | The open workout comes up and a half-filled form is lost, without the question above | Known gap: the draft lives in the form alone, which goes with the screen the workout replaces (the `shortcut:` comment above `App`, `App.kt`) |
| The form, on Delete exercise | An alert that asks first | It cannot be undone |
| The form, In my programmes set to Swap | A row Alternative, which opens a searchable list in the sheet, and the line "Swap: the alternative, …, is suggested first." | EX-05-noillo's line names an alternative, and it has to be chosen somewhere |
| The form, on an exercise a workout has sets of, none of them logged | "Locked: a workout has sets with it." under Logging, in place of the count | Type is locked by any set, and there is no logged one to count |
| The form, on a time exercise with sets | Per side is locked too | Changing it would reread the logged times, as a swap refuses to (#92) |
| The form, while an edit reads how the exercise is used | Type is locked, and Archive and Delete are missing | Neither may act before the app knows |
| The form, after a new unit on a logged exercise | "Weights already logged keep their numbers." | ADR 0007, as WO-12 says it |
| The form, on an archived exercise | No Archive. Delete only when no workout has it, so the last group can be missing | Restore is on the exercise's page |
| The library | An archived exercise is found by searching, with the badge "Archived". The picker and the swap list never show it | No board has a way to it |
| Instructions | Written in the app's language, and read in the other when that one is empty. **So clearing them in one language shows the other's text** | The board has one field for two languages |
