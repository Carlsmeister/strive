# Deviations on #97's boards

Every difference between a board and the app that #97 knows of and does not fix: the element, the difference, why, and the issue
that owns it. #97 is built in two parts, and this list is part 1's (ADR 0013).

**No board has been compared yet.** The Live Activity has run on Carl's phone, in the builds of `e1cd16f` and `a6d00b1`, and on
2026-12-26 in that of `ac7f4fe`, where the card changes by itself at 0:00. He reported that it worked and looked good, and no picture was
compared with a board. It has not run in a simulator. The rows are read from the code, the boards' markup, `motion.json`
and pictures of the card's views drawn on a Mac, which do not show the system's ring. A debug build started with the argument `rest-board`
shows the boards' own values. The Dynamic Island can be compared only in a simulator that has one: Carl's phone, an iPhone 13 Pro Max, does not. That was tried on
2026-12-26 and failed: Xcode 27.3's iOS 27.1 simulator on the Mac used runs only the iPhone Duo, which has a Dynamic Island, and
refuses the iPhone 16 Pro. On two iPhone Duo devices the first start ended in "Data Migration Failed" with a black screen, and Strive
was never seen running.

| Board | Element | Difference | Reason | Owner |
|---|---|---|---|---|
| WO-20-expanded | − 15 s, + 15 s and Skip | Missing, so the island ends with the next set's line | They act on the rest from a process iOS may have started for that one tap, and Carl's phone cannot show them | #97, part 2 |
| WO-19-open | The whole board | Not built. A workout open without rest starts no activity | It needs an activity that follows the workout; part 1's follows the rest | #97, part 2 |
| WO-19-counting, WO-20-compact, minimal, expanded | The ring's line width and cap, its track's colour and its exact diameter | The system's. The board's ring has round ends and is 43 pt across with a 5.2 pt line on the lock screen, inside a box of 52 | Only the system's ring moves without the app; a drawn one would stand still | #97, by design |
| WO-20-ended, WO-20-minimal | When the ended state shows | Only once iOS draws the activity again, about 2 minutes after the rest's start at the earliest. Until then compact has an empty ring and 0:00, and minimal only the ring | They are other views than the card, whose change at 0:00 would have to be fitted to each, and Carl's phone cannot show them (ADR 0013) | #97 |
| WO-19-ended | The height | A few points more air around "Rest over": the card keeps the counting one's height | Only a new drawing by iOS can change it, and the change at 0:00 has none | #97, by design |
| WO-19-counting, WO-19-ended | The background | The boards' surface colour, opaque, with the system's corners, not the board's glass | The ended state lies over the countdown and has to hide it | #97, by design |
| WO-19-ended | The notification under the activity | Missing in a debug start with `rest-board`, which starts the activity alone. A real rest sends it where notifications are allowed | It is #43's (WO-18-lock) | #97, by design |
| WO-20-compact, WO-20-ended | The island's width | The system's, not the board's 220 pt. The time has a width for "59:59", or for "9:59:59" from an hour, and it and "Rest over" shrink, to half at the least, when iOS offers less | iOS sets the island's size | #97, by design |
| WO-20-minimal, WO-20-expanded | The island's size and corners | The system's, not the board's 37 pt circle, and 370 pt width with 44 pt corners | iOS sets the island's size | #97, by design |
| WO-20-expanded | The head | It lies on each side of the camera, inside the system's margins, so a long workout name is cut sooner | iOS keeps the middle of the island's top for the camera | #97, by design |
| WO-19-counting, WO-19-ended, WO-20-compact, minimal, expanded, ended | What VoiceOver reads | In compact and minimal the rest's title, such as "Rest", with the time as its value, and "Rest over" once iOS has drawn again. The lock screen and expanded have no label of their own, only their texts: the countdown's until iOS draws again, also when "Rest over" already shows. WO-19's boards label the whole activity "Strive Live Activity", and WO-20's say "Rest 1:43, back to the workout" and "Rest over, back to the workout" | A free rest has its own title, and a timer text gives the time. What is read changes only with a new drawing. Not heard on a phone | #97 |
| WO-19's motion | The change at 0:00 | The ended card comes in from the left over the countdown in half a second, in the expanded island too. `motion.json` says the system's content transition | That needs a new drawing, which iOS does not make on time. Carl chose this way on 2026-12-26, in a trial with plain cards | #97, by design |
| None (the boards draw one text size) | Larger text | The text follows the phone's setting up to xLarge and no further. At the default size it is the boards' 15, 13 and 34 pt | iOS may cut an activity above 160 pt. The lock screen's rows take about 153 pt at the default size, 159 at xLarge and 166 one step above, calculated from Apple's type table and not measured | #97, by design |
| None (no board draws a long name) | Long names | The next set's line is cut in the middle, so its values stay, and the workout's name at its end | Each has one line | #97, by design |
| None (no board draws them) | The minimal and the expanded island once the rest is over | Minimal shows the check at 18 pt. Expanded follows WO-19-ended, with the ring in a box of 48 pt | They follow WO-20-ended and WO-19-ended | #97, by design |
| WO-20-minimal | The whole board | Not checked | iOS shows it only beside a second app's activity | #97 |
| WO-19-counting, MD-WO-19-counting, WO-19-ended | The whole board | Not compared yet | The card with its own colours ran on Carl's iPhone 13 Pro Max on 2026-12-26 and looked good to him, but no picture was compared with the board | Carl's phone |
| WO-20-compact, MD-WO-20-compact | The whole board | Not compared | No simulator tried ever showed Strive running (see above) | #97 |
| WO-20-expanded | The whole board, but for the buttons | Not compared | As WO-20-compact | #97 |
| WO-20-ended | The whole board | Not compared | As WO-20-compact | #97 |
