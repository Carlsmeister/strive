# Deviations on #60's boards

Every difference between a board and the app that #60 knows of and does not fix: the element, the difference, why, and the issue
that owns it. #60 is built in three parts, and this list covers the first two: own and edited exercises (ADR 0015), and the library, the
picker and the Swap list. `OwnExerciseShotTest` and `LibraryShotTest` shoot into `/tmp/strive-board-shots`;
`python3 tools/compare.py <ID>` renders the board beside them. The pull request quotes this list.

**Part 1's nine boards were shot and compared on 2026-12-27, in dark-HC and dark:** EX-09-empty, filled, menu, muscles, picker;
EX-10-used, unused, archived; EX-03-created. Part 2 has since rebuilt the list on EX-03-created and behind EX-09's form, and that has not
been compared again. A difference under 1 pt is not listed, except a line's weight. What the shots cannot show, such as motion, the screen
behind the form and what is scrolled out of sight, is read from the code, the boards' markup and `motion.json`.

**Part 2's 16 boards have not been shot or compared yet:** EX-01, EX-01-chip, filter, mobility, nomatch, search, sort; EX-02-db, no, none;
EX-03-none, one, two, search; EX-04, EX-04-none. `LibraryShotTest` is compiled, not run. Their rows below are read from the code, the
boards and the sample data, and their measures are worked out, not measured.

"EX-01" to "EX-04", "EX-09" and "EX-10" below mean all of a kind, unless the row names one. "The form" is the sheet on EX-09 and EX-10
but EX-10-archived.

**Five boards are not built,** part 3, About: EX-05, EX-05-incline, mark, noillo, sheet. Nor is the drawn glyph on About for an exercise
without an illustration.

| Board | Element | Difference | Reason | Owner |
|---|---|---|---|---|
| EX-10 | The screen behind the form | The exercise's page as before #60, but for the bar at its top, now the shared `NavBar` (`ui/Bars.kt`) with ⋯. No drawn muscle figure | About is part 3 | #60, part 3 |
| EX-09-empty, menu, filled, picker | The name field's height | 46 pt against 44, so everything below it sits 2 pt lower | The field's own height by the CSS is 46: a line of 22, 10 above and below, and a 2 px border. The boards' form is a flex column that shrinks it to its `min-height` of 44. EX-10-unused's sticky note, inside a group, is 46 on the board too | Not a difference |
| EX-09-filled, picker, EX-10-unused | Secondary muscles | "Shoulders, Glutes". The boards say "Hip adductors, Obliques", which is wider, so on EX-09-filled and picker the board's title wraps and its row is 68 pt tall against 46. What is under it sits 20 pt higher in the app (22, less the name field's 2). EX-10-unused is scrolled past the row in both | The app has twelve muscles, and neither is among them | #60, by design |
| EX-10-used | Secondary muscles | "Triceps, Shoulders". The board says "Triceps, Front delts" | As above: no Front delts | #60, by design |
| EX-09-muscles | The list | 11 rows, with Shoulders and Glutes ticked. The board has 13, with Hip adductors and Obliques ticked | As above | #60, by design |
| EX-10-archived | Secondary muscles | "Triceps, Shoulders", after Chest in one line. The board says "Triceps, front delts" | As above: no Front delts | #60, by design |
| EX-01, EX-02, EX-09-muscles, EX-10-archived | The back chevron | Ink 8.4 × 15.4 pt against 7.4 × 13.4. Its label starts in the same place | `Back` (`theme/Icons.kt`) is a larger drawing than the board's `ic-chev-l`, as deviations-70's back chevron | Carl to settle |
| EX-01-sort, EX-09-menu, EX-09-muscles | The tick on a chosen row | Centred in its row. The boards have it 2 pt lower | `.ic` is `vertical-align: middle` in a line of 22 px, which puts it under the text's middle. `MenuRow` (`ui/Menus.kt`) and `Choices` (`library/ExerciseForm.kt`) centre it | Not a difference |
| EX-09-empty, EX-10-used | Unit | The chosen half is teal. The boards draw it surface-bright with an outline (`.segc`). The track is 44 pt tall against 40, and lighter: (58, 58, 60) against (44, 44, 46). The other half's label is regular against medium. On EX-09-menu the menu covers the control in both | The shared `Segments` (`ui/Controls.kt`), as WO-12's Unit | #60, by design |
| EX-09, EX-10 | "Reps, time and distance count per side" | The line is the board's, but the app reads only a time set as per side. For a logged exercise of another type, turning Per side on makes the next export say `per_side: true` for its old sets too | The export takes `per_side` from the library as it is then, not from the workout (ADR 0014) | #60, by design |
| EX-09-menu | Type's menu | 264 pt wide, 6 under its row with their right edges aligned, so 16 from the screen's edge, and the row's value stays in sight. The board's is 240 wide and 24 from the edge, and starts at 560 pt, over the Type row, whose value it hides | The shared `GlassMenu` (`ui/Menus.kt`), as WO-12's menus in deviations-58 | #86 |
| EX-09-menu | The row Time | Not highlighted. The board fills it | The fill marks the row the board's flow taps next | Not a difference |
| EX-09-menu | The glass's glow, dark only | Unit's teal half shows through the menu as a patch at x 230–306, y 715–767, up to (33, 55, 55) on (28, 28, 30), and Per side's knob as a grey one, (47, 47, 50) against (33, 33, 36). The board has no teal there | The chosen half is teal here and grey on the board, and the shared `Modifier.glass` lets such colour through, as deviations-58's teal glow | Carl to settle |
| EX-01 to EX-04, EX-09, EX-10 | Hairlines: between a list's rows, under a scrolled form's or list's head, and round the glass (EX-01-sort's and EX-09-menu's menus, the picker's bar, the tab bar) | 2 px (0.67 pt) against 1 px (0.33 pt), same colour, but for EX-10-archived's tab bar in dark: (40, 40, 41) against (51, 51, 54) to (58, 58, 60), as deviations-70's EL-13. Between the rows and under the head the second px is fainter: between the rows (76, 76, 79) after (124, 124, 128) in dark-HC and (42, 42, 44) after (56, 56, 58) in dark. The lines between the menu's rows are 1 px, as the board's | `StriveTheme.borders.hairline` is 0.5 dp, 1.5 px at 3x, which `ListBlock` and `BlockRow` (`ui/Lists.kt`), `HeaderSheet` (`ui/Dialogs.kt`) and `glass` (`theme/Glass.kt`) draw. As deviations-70's hairlines | Carl to settle |
| EX-09's motion | Save turning on | At once. `motion.json` has it fade over 150 ms | The shared `NavText` (`ui/Bars.kt`) has no motion for it | Carl to settle |
| EX-10-used | Merge data | No row | Merging is not built, and waits: the library has no duplicates | #60, not planned |
| EX-10-used | The line under Logging | "Locked: 8 sets are logged with it. To log it another way, create a new exercise." The board says "Locked: 46 sets are logged with it. Merge its data into a new exercise to change the type." | The sample data has 8, and merging is not built | Test data; #60 for the merging |
| EX-10-used | Instructions | The library's own words, such as "shoulder blades pulled together and down". The board's differ slightly | The text comes from `exercises.json` | Not a difference |
| EX-10-used, unused | The last line | "Only an exercise that is in no workout can be deleted." and "Copenhagen Plank is in no workout, so it can be deleted." The boards say "was never logged" | An exercise skipped in a workout has no logged set, and deleting it would leave the workout a row without an exercise | #60, by design |
| EX-10-used | The illustration on the page behind | Missing | No illustration is made yet | #40 |
| EX-10-archived | The name | The page's own headline-medium: 28 px, regular. The board has it bold, at 30 px. It also sits 15 pt higher, so the card under it starts at 148 pt against 167 | The page's head is part 3's | #60, part 3 |
| EX-10-archived | The card's second text | 2 pt higher in the card. The card's height, 138 pt, and the space between the lines are the board's | The board's `.cap` is a span on the baseline of a 17 px line; the app centres the smaller text in its line (`library/ExerciseScreen.kt`) | #60, part 3 |
| EX-10-archived | Restore | Centred in the card. The board has it about 6 pt lower | `.card .btn` gives the board's button a 12 px top margin (`bundle.css:179`), meant for a button under a card's text | Not a difference |
| EX-10-archived | The page under the card | As before #60: no muscle figure, plain sections in place of grouped lists, and no Unit under the settings. Step and bar say "kg" also for an exercise in lb (`library/ExerciseScreen.kt`, both weight rows), which is older than #60 | About is part 3 | #60, part 3 |
| EX-10-archived | The tab bar's fill | Darker: (26, 26, 28) against (29, 29, 32) in dark-HC, (16, 16, 17) against (34, 34, 36) in dark | The page is shorter than the board's, so the glass has only the background behind it, as deviations-70's EL-13 | #60, part 3 |
| EX-01 to EX-04 | The photo on Bench Press BB's row | The muscle glyph, as on every other row | No illustration is made yet | #40 |
| EX-01 to EX-04 | The exercises listed | The whole library, so others stand between the board's rows: Chest starts with Alternating Floor Press and Archer Push Ups, where the board starts with Bench Press BB. The field says 558, or 559 on EX-03-created with the new one, where the boards say 553 | The library has 558 exercises; a board draws a few of the 553 it names | Not a difference |
| EX-01-search | The matches for "row" | 35, where the board says 7. All 35 match by name, so no row shows a line such as the board's "also Inverted Row" | As above. The app has that exercise as Inverted Row | Not a difference |
| EX-03-search | The matches for "plank" | A Chest block stands first, with Push Up to Side Plank. The board has Core alone | As above | Not a difference |
| EX-01-nomatch | The search "zercher" | The shot deletes Zercher Squat first. In the whole library the search finds it | As above | Test data |
| EX-01-mobility | A row's second line | Starts with the movement pattern, such as "Core · Bodyweight". The board's starts with Stretch or Mobility | The pattern stands there on every other row. The data has the category mobility, but does not tell a stretch apart | #60, by design |
| EX-01-mobility | The chips' place | About 41 pt further right, worked out and not measured: Conditioning ends at 374, where the board has it end at 333 | The app's row stops with 16 after its last chip. The board shifts its chips 1240, past that stop | Not a difference |
| EX-01 to EX-04 | The last performances | Some differ, such as Overhead Press BB (50 × 8 against 52.5 × 6) and Deadlift BB (125 × 5 against 127.5 × 5). On EX-03-created only last Monday's Push A is finished: Bench Press BB reads 80 × 8 against 82.5 × 8, and exercises outside Push A have none | The sample data | Test data |
| EX-01-sort | The sort menu's width and place | 264 pt wide, 6 under its button with their right edges aligned, so 56 from the screen's edge and its top at 104. The board's is 230 wide, 16 from the edge, its top at 98 | As EX-09-menu: the shared `GlassMenu` | #86 |
| EX-01-search, EX-01-nomatch, EX-03-search | The search field's clear glyph | 18 pt, its middle 23 from the field's end. The board's is 20 pt, 30 from it | The shared `InputField` (`ui/Controls.kt`) draws every field's so | Carl to settle |
| EX-02, EX-03 | The filter sheet's content and the picker's bar | 34 pt lower | The test window has no home indicator | Test harness |
| EX-03-one, EX-03-two | The ticked rows | Incline Press DB is not in EX-03-one's shot: it is 28th under Chest. EX-03-two is scrolled to Lateral Raise DB, 23rd under Shoulders, so Shoulders' heading stands at the top and other rows are round it | The whole library, as above | Not a difference |
| EX-03-search | "A superset needs two exercises" | In a capsule, as on EX-03-one. The board has the words alone | A search that finds more puts rows behind the line | #60, by design |
| EX-03-created | Copenhagen Plank under Core | It stands under its own muscle too, further down. The board's list ends at Triceps, so it does not show | It is an exercise like any other there | #60, by design |
| EX-04 | Alternatives | The exercise's own alternative, then every other with its category and pattern, those of its type first, then those of its primary muscle, then A–Ö: 58 for Bench Press BB. The board has four, in an order of its own. **So the line under them and the faded Bench Press BB are below the screen, and no shot shows either** | The board draws a few of the library | #60, by design |
| EX-04-none | When the card shows | Only for an exercise with no alternative at all, so the shot takes away Lateral Raise DB's pattern. The board draws it for Lateral Raise DB, which has a pattern and so always has alternatives | Those with the same pattern are alternatives without being marked | #60, by design |
| EX-04-none | The card's words | "No alternatives to show. Edit Lateral Raise DB in the library: set In my programmes to Swap and choose its alternative." The board says "No alternatives set. Mark an exercise Swap with Lateral Raise DB as its alternative to see it here." | The app sets the alternative on the exercise being swapped, not on the other one | #60, by design |

**What no board draws, and the app has:**

| Where | What | Reason |
|---|---|---|
| The form, under the name | "You already have an exercise called Bench Press BB.", with ", archived" for an archived one. Save stays off | Two exercises may not have the same name, whatever the capitals |
| The form, on Cancel, back or a tap outside | "Discard your changes?" once something has changed. Archive and Delete ask it too | A half-filled form should not be lost to one tap |
| The form, on a tap on the rest's notification or its Live Activity | The open workout comes up and a half-filled form is lost, without the question above | Known gap: the draft lives in the form alone, which goes with the screen the workout replaces (the `shortcut:` comment above `App`, `App.kt`) |
| The form, on Delete exercise | An alert that asks first | It cannot be undone |
| The form, In my programmes set to Swap | A row Alternative, which opens a searchable list in the sheet, and the line "Swap: the alternative, …, is suggested first." | EX-05-noillo's line names an alternative, and it has to be chosen somewhere |
| The form, on a long Secondary muscles or Alternative value | Past 220 pt, its chevron included, it ends in an ellipsis: the secondary muscles of 46 of the 558 built-in exercises, on 390 pt in English. A tap on the row opens the list, which shows them whole | The title needs the rest of the row |
| The form, on an exercise a workout has sets of, none of them logged | "Locked: a workout has sets with it." under Logging, in place of the count | Type is locked by any set, and there is no logged one to count |
| The form, on a time exercise with sets | Per side is locked too | Changing it would reread the logged times, as a swap refuses to (#92) |
| The form, while an edit reads how the exercise is used | Type is locked, and Archive and Delete are missing | Neither may act before the app knows |
| The form, after a new unit on a logged exercise | "Weights already logged keep their numbers." | ADR 0007, as WO-12 says it |
| The form, on an archived exercise | No Archive. Delete only when no workout has it, so the last group can be missing | Restore is on the exercise's page |
| The library | An archived exercise is found by searching, with the badge "Archived". The picker and the swap list never show it | No board has a way to it |
| The library, Most used and Last used | They sort within each muscle, and the choice is not kept between app starts | The headings stay in every order |
| The library, the picker and the Swap list, when a chip, the filter or the archive hides what the search finds | "What matches is archived, or hidden by a chip or the filter.", and no Create | The board's line would say that no exercise has that name |
| The picker, when nothing matches | Create, with the search as the name, as in the library. The Swap list has none | A new exercise can be added at once |
| The picker's rows | A timed exercise done per side says "per side". The library does not say it | EX-03-search has it, and no board of the library does |
| The Swap list | The search, a chip and the filter narrow the alternatives too. The marks never hide the exercise's own | One search for the whole list |
| The Swap list, on an exercise the logged sets do not fit | The list closes, and a toast says "Logged sets don't fit that exercise" | The swap is refused after the tap (#92) |
| The library, the picker and the Swap list, at a font scale over 1.5 | The last performance stands under the name, and the picker's bar has Superset over Add | Side by side they leave each other no room. `LibraryFlowTest.thePickersBarFitsAtTheLargestTextSize` covers the bar; no shot covers any of it |
| Instructions | Written in the app's language, and read in the other when that one is empty. **So clearing them in one language shows the other's text** | The board has one field for two languages |
