# Deviations on #44's boards

Every difference between a board and the app that #44 knows of and does not fix: the element, the difference, why, and the issue
that owns it. #44 is built in two parts. Part 1 is saving a workout as a template, Plan's templates, the preview, and a workout started
from one. Part 2 is a template's menus, the archived templates, the templates under Start, and the question after a workout that differs
from its template. `TemplateShotTest`, `TemplateActionShotTest` for part 2, and `HistoryShotTest` for WO-21-records, WO-21-plain and WO-24, shoot
into `/tmp/strive-board-shots`; `python3 tools/compare.py <ID>` renders the board beside them. The pull request quotes this list.

**Part 1's eleven boards and part 2's ten were shot in the simulator and compared on 2026-12-29, in dark-HC and dark.** PL-01-saved and PL-04
were shot again with part 2's ⋯ on them, and that added no difference. No phone check is reported, and Android is not checked. What a
shot cannot show, such as motion and a longer note, is read from the code and `motion.json`. A difference under 1 pt is not listed.

**Remaining differences per board,** the same in dark-HC and dark but for WO-22's glass, which is dark's alone. A board counts the lines
below that name it, those of its whole kind ("all") included where it draws the element. "Not a difference", motion, and lines whose board
is "None" are not counted. 61 in all: 35 on part 1's boards and 26 on part 2's.

| Boards | Remaining differences |
|---|---|
| PL-01 | saved 8 · notmpl 5 |
| PL-04 | pusha 4 · pulla 2 · never 5 |
| WO-02 | s1 1 · benA 2 · pulla 2 |
| WO-21, WO-23 | 21-empty 0 · 23-summary 3 · 23-edit 3 |
| PL-03 | menu 2 · delete 1 · archived 2 |
| PL-07 | list 3 · empty 3 |
| SH-04 | four 3 · many 4 · none 2 |
| WO-22 | one 3 · several 3 |

Beside them, the goal under Avg RIR is one line each on WO-21-records and WO-24, and Save as template one on WO-21-plain, all three #59's
boards.

SH-04-none is not built, so its shot shows Start's two bubbles. **PL-03-share has no shot,** as the sheet is the system's: its one line, on the
text, is read from the code. PL-02-templates has no shot either, and its line is worked out from the CSS. Neither is in the numbers above.

What deviations-59 holds for the summary and the edit, such as the name in the headline, the sets without the warm-up and the programme's
week, is on WO-21-empty and behind WO-23's prompts and WO-22's question too, and is not repeated here. Nor is what the PL-01 lines say of
Plan, which is behind PL-02-templates and PL-03 too, or what deviations-42 holds for the shared parts:
hairlines drawn 2 px where the board's are 1, the weaker teal glow behind glass in dark (on SH-04-many it is the stronger one instead, round Push B,
where the Home placeholder's button shows through), and, on the WO-02 boards, the small drift of the rows below the focus card. How a menu grows and closes, on PL-02, PL-03 and PL-07, is deviations-43's line on WO-07's motion.

"All" below means the boards of that kind named above.

| Board | Element | Difference | Reason | Owner |
|---|---|---|---|---|
| PL-01-notmpl | The large title | "Plan" sits 2.3 pt higher (74.7–99.0 against 77.0–101.3) | The board's ⋯ and + make the title's row taller | #47, #61 |
| PL-01, all | The week and the programme | No week card, day card, or ⋯ in the title and the bar. All templates stand in one row, newest first. The boards order them by the programme and have a second row, "Outside the programme", with Workout 9 Nov and Armar | Programmes are not built | #47 |
| PL-01, all | Making a template by hand | No + in the title and the bar, no Create template on the first-use card and no New template card last in the row. Start empty workout is the first-use card's one button | The template editor is not built | #61 |
| PL-01-notmpl | The first-use card's line | "Finish a workout and save it as one." The board says "Make one, or start empty and save it when you finish." | The line says what works without the editor | #61 |
| PL-01-notmpl | The first-use card's glyph and padding | A glyph of 44 pt and padding of 32 and 16. The board has 32, and 24 and 20 | The shared `EmptyState` (`ui/Cards.kt`), which follows the CSS's `.empty` | #44, by design |
| PL-01, all | Exercise library's second line | "558 exercises". The boards say 553 | The library has 558 | Not a difference |
| PL-01-saved | The hairline over Import from Strong | At full strength. On the board it is fainter, as it fades with its row. It is below PL-01-notmpl's window | `ListBlock` (`ui/Lists.kt`) draws it outside the row that is dimmed | Carl to settle |
| PL-01-saved | The page's place | At its top, under the large title. The board is scrolled, with the title in a glass bar and the day card's end under it | Without the week and the day card the page is shorter than the screen, so it does not scroll | #47 |
| PL-01-saved | The space under the Templates heading | 16 pt. The board has 8 | The page has one gap between all its parts | #44, by design |
| PL-01-saved | Workout 9 Nov's muscles | "Chest". The board says "Chest · triceps" for a bench press alone | A card names each exercise's primary muscle, which is what the other cards on the board show | #44, by design |
| PL-01-saved, PL-03-archived | The toast's place | 8 pt over the tab bar, 91 from the screen's foot. The board has 108 | It goes by the height of what stands under it, so it also clears an open workout's bar | #44, by design |
| PL-01-saved, PL-03-archived | The toast's foot and the tab bar's top edge | The same on both. The bar's shadow greys the toast's lowest 8 pt, from (255, 255, 255) to (241, 241, 241) in dark-HC and from (242, 242, 247) to (232, 232, 236) in dark. The toast shines through the bar's glass, by up to 5 levels in dark-HC and 26 in dark. On the board neither touches the other | The toast stands 8 pt over the bar (`plan/PlanScreen.kt`), inside its shadow and its blur | Carl to settle |
| None (read from the code) | The scrolled bar on Plan, on a smaller screen or at larger text, and on the preview | A tint that does not blur, under a status bar in the plain background. PL-01-saved draws thick glass on both | `NavBar` (`ui/Bars.kt`) is a tint over its own row, as deviations-59's scrolled bar is | Carl to settle |
| PL-04, all | Edit | Missing | The template editor is not built | #61 |
| PL-04, all | How the preview opens | It rises from the bottom, and sinks on X. `inventory.md` and `motion.json` have the card zoom open and shrink back | It moves as the open workout and the picker do (`rise`, `App.kt`) | Carl to settle |
| PL-04's motion | Start workout | The workout rises over the preview. `motion.json` has the preview's content cross-fade into it over 250 ms | The open workout has one way in, from everywhere | Carl to settle |
| PL-04-pusha, never | "rest 1:30" on Tricep Dips and Tricep Pushdown | Written, whole on a second line where it does not fit: under both on pusha, under Tricep Pushdown on never. Such a row is 12 pt taller and moves what is under it. The boards write the rest on Bench Press BB alone | An exercise outside a superset says its rest when the template sets one. The sample sets 1:30 on both, which is not the default of 2:00, so leaving it out would hide it | #44, by design |
| PL-04-never | Tricep Dips' "+10 kg" | Missing: "2 × 8–12 @ 2 · set 2 to failure · rest 1:30" | A template saved from a workout takes no weight for sets counted in reps. They open with last time's | #44, by design |
| PL-04-pusha, never | The superset's A and B | 2 pt higher, in the middle of the row as the numbers are | The board's tag hangs on its text's baseline, which sets it below the middle | #44, by design |
| PL-04, all | Start workout's place | 22 pt lower: 12 pt under the button against 34 | The test window has no home indicator. On a phone its inset takes the place of the 12 | Test harness |
| WO-02-s1 | Bench Press BB's sets 1 and 2 | 77.5 × 8 and 80 × 8, as last time. The board has 80 × 8 and 82.5 × 8 | The step from one time to the next is the progression rule | #45 |
| WO-02-benA, pulla | The working sets, and Previous beside them | Ben A opens with 107.5 × 6 three times and Pull A with 125 × 5, as last time, whose sets have no RIR. The boards have 107.5 × 7 twice and 105 × 7, and 127.5 × 5, and other sets under Previous | The sample's last Ben A and Pull A, on 3 and 5 November, and no progression rule | Test data; #45 for the step |
| WO-02-benA, pulla | The warm-up | No weight, reps or Previous, and no plates line under it, and Log warm-up is grey. The boards have 60 × 10 and 60 × 5 with 20 per side. What is under the warm-up sits higher for the missing line | The template gives the warm-up no reps, and the sample's last workouts logged none, so there is nothing to open with | Test data |
| WO-21-records, WO-24, WO-22, all | The goal under Avg RIR | "goal 1.8–2.3". The boards say "goal 2–3" | The mean of the goals of the sets with a logged RIR, 1.75 to 2.25 in the sample, as the number above it is the mean of what was logged. 2–3 is Bench Press BB's alone; the other four exercises aim lower, and against 2–3 WO-24's 1.8 would read as too hard though it is on target | #44, by design |
| WO-21-plain | Save as template | At the foot of the summary. The board has none | WO-21-empty draws the same workout with it | #44, by design |
| WO-23, all | The name | Not selected, with the caret at its end and a clear glyph that empties it. An emptied name saves the suggestion. The boards draw the name selected and no glyph | The shared `TextPrompt` (`ui/Dialogs.kt`), as Rename's | Carl to settle |
| WO-23, all | The field's caret | 22 pt tall against 20 (412.0–434.0 against 413.3–433.3), and 1.3 pt further left | The shared `InputField` (`ui/Controls.kt`), as deviations-58's and -60's caret: Compose draws the cursor as tall as the line | #42 |
| WO-23-summary | The headline behind the prompt | "Off-script.", with the day and then the times. The board says "Monday 9 November", with the times and "Week 46" | WO-21-empty, the same screen before the tap, draws it as the app does | #44, by design |
| WO-23-edit | Save | Stays in the edit, with the toast "Saved as template". The board goes to Plan | The edit can hold unsaved changes | #44, by design |
| WO-23's motion | The new card on Plan | The row stands at its start, where the new card is. `motion.json` has the row scroll to the card, whose border pulses once in teal over 600 ms | Not built | Carl to settle |
| None (no board draws it) | A template's note longer than a line, as its workout opens | Up to four lines, in a toast with 20 pt corners, held twice as long as the others. WO-02-s1's note is one line, where 20 pt corners are the board's capsule | A capsule's round ends would cut into the text | Carl to settle |
| None (no board draws it) | Start workout on the preview while a workout is open | The alert "A workout is already open", with Cancel and Continue workout | As deviations-59's Do it again: two workouts cannot run at once (Q46) | Carl to settle |
| PL-02-templates | The menu's place | 6 pt under the 44 pt button. The board's is about 12 pt lower, worked out from the CSS | The shared `GlassMenu` (`ui/Menus.kt`) | #86 |
| PL-03-menu | The menu's place | Its right edge is ⋯'s, at about 266 pt, and it opens 6 pt under ⋯. The board's ends at 286, and opens 14.7 pt under its ⋯ | The shared `GlassMenu`, as above | #86 |
| PL-03-menu | Edit | Missing, so the menu has four rows | The template editor is not built | #61 |
| PL-03-share | The text | It states "rest 1:30" on Tricep Dips and Tricep Pushdown, and "+10 kg" on Tricep Dips. The board leaves them out | The preview and Share write an exercise's targets with one function (`targets`), so a template reads the same in both | #44, by design |
| PL-03-delete | The alert's glass | Blurs what is behind it, with an outline and a shadow. The board has none of the three, so Start workout, Edit and Push A show sharp through its alert | The app has one alert (`ui/Dialogs.kt`). The other alerts' boards, such as WO-25-delete, draw it as the app does | #44, by design |
| PL-03's motion | Archive | The card fades without shrinking. `motion.json` has it shrink too | The row's own `animateItem` (`plan/PlanScreen.kt`) fades and closes the gap, and does not scale | #44, by design |
| PL-07-list | The menu's place | Its right edge is ⋯'s, 16 pt left of the board's: 358 against 374. It opens 6 pt under ⋯, 3 pt higher than the board's, 169 against 172 | The shared `GlassMenu`, as above | #86 |
| PL-07, all | The back chevron | 8.3 × 14.7 pt, with its left edge 1 pt further left. The board's is 7.3 × 13.3 | The shared `Back` (`theme/Icons.kt`), as on deviations-60's and -70's boards | Carl to settle |
| PL-07-list | Last done | "last done Mon 14 Sep". The board says "last done 14 Sep" | A date is written as on Plan's cards | #44, by design |
| PL-07-empty | The glyph, the padding and the text's width | A glyph of 44 pt without a mark behind it, padding of 32 and 16, and 8 between the parts. The board has a glyph of 32 in a round mark of 72, padding of 24 and 20, and 12 between the parts. The text is at most 283 pt wide against the board's 318, so it takes three lines against two, the last one "history." alone | The shared `EmptyState` (`ui/Cards.kt`), as the app's other empty lists | #44, by design |
| PL-07-empty | The title | Title-medium, 600 17/22. The board has 700 22/28 | As above | #44, by design |
| PL-07's motion | Restore and Delete | The row goes at once. `motion.json` has a restored row slide out over 250 ms | `ListBlock` (`ui/Lists.kt`) draws a plain column, which cannot hold a row that is gone | Carl to settle |
| SH-04-four | Armar | Archived for the shot | The board has four templates and the sample five | Test data |
| SH-04-many | The three oldest dates | "Mon 14 Sep", "Thu 20 Aug" and "Thu 13 Aug". The board says "14 Sep", "Aug" and "Aug". The days in August are the shot's own | A date is written as on Plan's cards | #44, by design |
| SH-04-many | The grid's top edge | Fades only once the grid is scrolled. The board fades it, and the foot, all the time | An edge fades while there is more past it (`ui/StartBubbles.kt`) | #44, by design |
| SH-04-four, many | The halo round the bubbles' names and dates | One soft glow of 6 pt. The board's is three laid over each other, of 2, 6 and 10 px, tighter and darker: 1 px left of "Back" in dark-HC (35, 35, 36) against (20, 20, 21) | The shared `Bubble` (`ui/StartBubbles.kt`), as Start's other bubbles: a text in Compose takes one shadow | #44, by design |
| SH-04-none | The whole board | Not built. With no template to offer, Start has no From template, so nothing leads to a grid with only Create template in it | The template editor is not built | #61 |
| SH-04, all | The screen behind | The Home placeholder | Home is not built | #71 |
| WO-22, all | The changes | Drawn as on the board, but given to the shot by hand. WO-22-several adds Tricep Dips, which the sample's Push A already has | The shots show the question, not how the changes are found | Not a difference |
| WO-22, all, in dark | The question's glass | A patch of teal at its upper right, up to (33, 50, 51), and on WO-22-one faint grey bands. The board's glass is even | The glass (`theme/Glass.kt`) blurs what is behind it, here the summary's chosen RPE, which lies further down on the board, under the records | Carl to settle |
| WO-22, all | The headline behind the question | "Nailed it.", with the day and then the times. The board says "Monday 9 November", with the times and the week | WO-21-records, the same screen before the tap, draws it as the app does | #44, by design |
| PL-03's, WO-22's and WO-23's motion | How an alert opens | Without the scale from 1.05 to 1 over 250 ms that `motion.json` gives every alert and prompt (WO-08). Whether Compose's own dialog window fades it in is not looked at | The shared `DialogWindow` (`ui/Dialogs.kt`) adds no motion, for any alert, and is older than #44 | Carl to settle |
| WO-22's motion | Update | Closes the summary as Done does. `motion.json` has it slide down over 350 ms | The summary has one way out | Carl to settle |
| WO-22, all, and in Swedish, which no board draws | The two actions | **Not known yet; to be looked at on a screen, in both languages.** Each label has 89 pt. "Keep as it is" may not fit there beside Update, and "Behåll som den är" probably does not beside "Uppdatera". The two would then stack, Update on top. The boards have them side by side | `AlertActions` (`ui/Dialogs.kt`) stacks when a label does not fit its half on one line | #44, to check |
| None (no board draws a large text size) | WO-22's question at large text | The question, the list and the line about weights scroll together, and the two actions stay under them | Large text would otherwise push the actions out of the window | #44, by design |
| None (no board draws it) | Plan with every template archived | The empty card says "All templates are archived" and "Open ⋯ and Show archived to restore one.", over Start empty workout | "No templates yet" would be false | #44, by design |
| None (no board draws it) | A workout started with Do it again | Never asks to update its template | It copies a finished workout, whose sets not reached are gone, and they would read as removed | Carl to settle |
