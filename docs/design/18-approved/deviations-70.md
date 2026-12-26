# Deviations on #70's boards

Every difference between a board and the app that #70 knows of and does not fix: the element, the difference, why, and the issue
that owns it. #70 is built in two parts, and this list is part 1's: finished workouts as Strive JSON (ADR 0014). `ExportShotTest`
shoots into `/tmp/strive-board-shots`; `python3 tools/compare.py <ID>` renders the board beside them. dark-HC is compared first, then
dark. The pull request quotes this list.

**No board has been compared yet: the shot tests compile and have not run.** The rows are read from the code, the boards' markup and
`motion.json`. EL-13, EL-13-nothing and EL-13-exporting have a shot. EL-13-share is the system's own sheet and EL-13-custom is part 2,
so neither has one.

| Board | Element | Difference | Reason | Owner |
|---|---|---|---|---|
| EL-13, nothing, exporting | What | Missing | One kind exists: workouts | #70, part 2 |
| EL-13, nothing, exporting | Format | Missing. The card's line names Strive JSON | One format exists | #70, part 2 |
| EL-13, nothing, exporting | "GPX needs Runs or All." | Missing | It goes with Format | #70, part 2 |
| EL-13, nothing, exporting | Period: This week, This month and Custom | Missing | Only the last export and All are built | #70, part 2 |
| EL-13-custom | The whole board | Not built | A period with two dates is part 2 | #70, part 2 |
| EL-13, exporting | The card's title and the button's number | "8 workouts" and "Share 8 workouts…". The boards say "18 workouts, 9 runs" and "Share 18 workouts…" | The sample data holds 8, and runs are part 2 | #70, part 2, for the runs |
| EL-13, exporting | The card's line | The file's name, its own size and "Strive JSON, for the training log." The boards say "Workouts exports the 18 workouts. strive-2026-11-09.json, about 84 KB." The exporting shot's size is made up | The first sentence tells workouts from runs, which are part 2 | #70, part 2 |
| EL-13, nothing, exporting | All's second line | "Since October 2026". The boards say "Since March 2024" | It is the first workout in the sample data | Test data |
| EL-13-nothing | The card's line | "Pick All to export every workout again." The board says "Pick another period, or All." | All is the only other period | #70, part 2 |
| EL-13-nothing, exporting | The scroll | At the top, with a clear bar. The boards are scrolled 230 pt under a glassed one | Without What and Format the page fits the window | #70, part 2 |
| EL-13-exporting | The tab bar | Missing in the shot. The app has it | The shot draws the page alone, since the app is in this state for a quarter of a second | Test harness |
| EL-13-exporting | The spinner | Still in the shot. In the app it turns, but for Reduce Motion | The shot sets Reduce Motion, so it is the same every time | Test harness |
| EL-13's motion | The button's label | Changes to "Exporting…" at once. `motion.json` has it cross-fade | The shared `ActionButton` (`ui/Buttons.kt`) has no motion for its label | Carl to settle |
| EL-13-share | After the sheet | The app is back on Export. On Since last export it says "Nothing to export since…" once the share is reported; otherwise it looks as before. The board's close leads to EL-01 | The page then says what the share did | #70, by design |
| EL-01 | Export | A button on the placeholder, after All activities. The board has a row under Account | You is not built | #63 |
| None (no board draws it) | Before the first export | "No export yet" under Since last export, which then holds every finished workout | A period needs a start | #70, by design |
| None (no board draws it) | No finished workout | "No finished workouts yet" and "A finished workout can be exported from here." in EL-13-nothing's card, and no line under All | There is no date to name | #70, by design |
| None (no board draws it) | A share that could not start | "Could not export" and "Nothing was shared. Try again." in a card over the button, in EL-13-nothing's style. A new period or a new try takes it away | The failure has to be said | #70, by design |
| None (no board draws it) | A date in another year | The year is added: "10 Oct 2025" | "10 Oct" would read as this year's | #70, by design |
| None (no board draws it) | While the file is written | The button is faded and the card has no line, after the page opens and after a new period | Only a written file can be shared | #70, by design |
| None (the boards cover the page while exporting) | The periods while exporting | A tap on one does nothing for that quarter of a second | The file about to be shared is the old period's | #70, by design |
