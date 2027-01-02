# The boxed captain report keeps the old renderer's layout, sized to the caller's pane

**Kind:** Design

## Context

The captain confirmed the old harness's boxed report design, and the specification requires `CaptainReportPresenter` to reproduce the old renderer byte for byte on the same inputs, with its test cases as golden files (AT-42).
The old harness had two overview commands, and only `/sitrep` was kept.
The report is 120 columns wide, narrowed to the pane width less the two columns Claude Code indents a message by, and never below 60.
Only a process in the captain's pane knows that pane, while the core runs in the background and drives only its own tmux server.

## Decision

`edi sitrep` prints the boxed captain report, rendered by the core from the fleet snapshot ([fleet-snapshot](fleet-snapshot.md)); `/sitrep` is the only overview command and is read-only, and `/sitrep board` also opens the console's sitrep page ([console](console.md)).
The chat carries no report of its own: the sitrep and the console's sitrep page are where the captain reads what waits on him ([chat-and-sitrep](chat-and-sitrep.md)).
`CaptainReportPresenter` ports the old rules one for one: the decision zone (`DecisionZone`), sections with counts, an 18-column project column with Fleet first (`ProjectColumn`), word wrapping with hanging indents that never breaks a word (`WordWrap`), CHARTED NEXT with the five newest-filed queued tasks while the snapshot is quiet, and no trailing spaces.
The golden files in `edi-core/src/test/resources/captain-report/` were produced by running the old renderer on every case of its suite, and `ReportGoldenCases` builds the same state through EDI's use cases.
Three old inputs have no counterpart in EDI and are adapted openly: a hold that is not for the captain becomes a deferral until the captain's word, drawn as the old `- on hold`; a decision deferred to a date becomes a task deferred without a card on both sides; and the old `--` call, held without a card, is not ported, because EDI holds a task for a decision only with its card.
Text keeps every character the old renderer accepted, and replaces any other with `?` (`Glyphs`), so stored data can never stop a report.
The zone draws a decision bound to a listening research board as one line under that board, its number and title only, because the captain answers it on the board; every other decision keeps its full card: its title, its context, each option on a row of its own with a dotted rule between options, and the recommended answer on a row of its own, a blank line separating every part and every decision, and the zone's count counts each decision, review and board once, a board together with every decision it binds as one ([fleet-snapshot](fleet-snapshot.md)).
Below the zone, AT WORK marks a task whose request is still changing as coming back to the captain when it is ready, and no section lists what no longer waits on the captain, so the report agrees with the sitrep page ([captains-list](captains-list.md)).
AT WORK draws a plan underway as one item under its project, "EDI-74 plan 3 of 24 landed, slices 4 to 6 working", in place of its slices among the ongoing tasks, and names each slice stopped on an error, left out of the working ones ([fleet-snapshot](fleet-snapshot.md)), and each changing slice with its reason after it ([plans](plans.md)).
Below the zone the report follows the flow of the work, in the sitrep page's groups and words ([fleet-snapshot](fleet-snapshot.md)): AT WORK lists only what a worker or a validation pipeline runs, with "Nothing running" when nothing does; WAITING ON OTHERS, STANDING STILL and RESEARCH DONE follow only while they hold something; CHARTED NEXT counts the held and queued work and lists the held items.
WAITING ON OTHERS names each task or plan slice that waits on someone outside, "Order the lens - waits on the harbour board for 3 days: the permit for the lens".
STANDING STILL lists the in-flight work nothing runs, a handed-over ship without an open request as "delivered" and a merged or landed task as such, each followed by the note on a request merged into another branch and what has not landed, then by whom it waits on and for how long, "waits on nobody for 2 days, stale" once a day has passed without a move.
RESEARCH DONE lists a scout whose report is ready and whose board asks nothing more with its next step, "promote its plan, or retire it".
`WaitingEntries` builds the zone's entries: every open decision, every research board with questions or bound decisions, and every request ready for the captain's review with its full address, naming the branch a request targets when it is not the base ([merge-following](merge-following.md)).
A ready review whose delivery note lists steps after the merge says how many of them are the captain's, "(2 steps follow the merge)", and the steps after a merge are one line per box, the same box as on the sitrep page ([captains-list](captains-list.md)): "Yours after the merge: <title> - 3 steps open (steps:<task>)" for a delivery and "Yours after the merge: <key> - 5 steps open (ticket:<key>)" for a ticket, and an ask for his word is a line of its own, "Asks for your word after the merge: <title> - answer it on the sitrep page (step:<task>:<number>)", each counted once among the open items (`DecisionZone.StepsBox`) and under the projects of every slice it holds, until `edi tick` on its call, or on a step's call, or a check of the primary's that passed (`edi step checked`), closes the last open step; a ticket's quiet line, with nothing open while a slice is still to merge or with a walk-through that waits while a slice is at work, is no entry.
A worker whose question the primary has not answered gets a `Waiting on EDI` entry (`DecisionZone.WorkerWaiting`): the task's title, then the question's first twelve words as the worker's words ([worker-words](worker-words.md)) and how long it has waited, each on a row of its own; it counts as nothing open for the captain and goes once the steer that resolves the question's key is sent ([fleet-snapshot](fleet-snapshot.md)).
The zone prints `Nothing waiting on you` only when no entry waits.
The report shows what waits on the captain and what is being built, nothing about the last turn: it has no done or next section, and every task shows under its own title and projects ([chat-and-sitrep](chat-and-sitrep.md)).
The captain's last look is kept in the one row of `captains_look`, with where it came from: the sitrep shown in a turn the captain typed, which `PrimaryHooks.sitrepShown` records, or the console's sitrep page in view, which the page reports through `POST /api/captains-look` when it opens, regains focus or comes back into view (`RecordTheCaptainsLook`).
`CaptainsDeltaQuery` lists from the event log what changed for the captain since that look: a landing, a request becoming ready, a scout's report becoming ready, a task changing with its reason, a failure, a block, and a decision answered in the console or on a board; a worker's routine status is none of them, nor a ship handed over before its request is ready, and with no look recorded yet every such change counts.
The command measures its own pane: `TmuxPane` asks tmux, naming the socket from `TMUX` with `-S` and waiting at most two seconds, and sends `paneWidth`; `ReportWidth.forPane` applies the rule, and without a width the report is 120 columns.
The report heads itself with the presence when it is not plainly present, with an unreadable calendar's line while one lasts ([presence](presence.md)), with a `Windows:` line while the notifications are on and no `powershell.exe` is found, unless the calendar's line already names the setting that would fix it ([windows-side](windows-side.md)), and with a `Builds:` line while several workers run native builds or test runs at once ([local-native-builds](local-native-builds.md)).

## Why

Golden files written by the old renderer test what it really did, and byte equality shows that nothing in the approved design drifted.
The pane is a property of the caller's terminal, so the caller measures it, and the core never runs a program against the captain's own tmux server.

## Alternatives rejected

- Porting the old assertions as fragments - every byte they did not mention could drift unseen.
- Refusing unknown characters, as the old renderer did - one emoji in a stored title would block every report.
- The core asking tmux for the caller's pane, or a `--width` option - the core would run tmux on a server that is not EDI's, or the primary would measure its pane every turn.

## Consequences

- Good: any change to the layout fails a golden file.
- Bad: the golden files cannot be produced again once the old harness is archived, so a deliberate change edits them by hand; `parked-calls` and `wrapping` already differ, because a blocked task's decision now shows in the zone, and every file lost the old done and next sections.

## When to revisit

When the captain asks for a change to the report's layout, or the report is read somewhere other than a tmux pane.

## How we got here

- 15/10/2026: the captain chose `/sitrep` as the only overview command; slice S2 ported the renderer with golden files and had the command measure its pane.
- 21/10/2026: everything waiting on the captain joined the decision zone, which changed two golden files on purpose.
- 26/10/2026: a scout's board decisions showed their full cards beside the board, so a board-bound decision became one line under its board (EDI-51).
- 26/10/2026: a request still changing after its done joined the zone as "Changing, hold the merge" with why, counted like a review (EDI-53).
- 27/10/2026: the report began heading itself with the heavy runs that several workers run at once (EDI-99).
- 28/10/2026: `edi report` became the turn report, the captain's attention list, and this layout stayed the sitrep's, which `edi sitrep --turn -` gives a state-changing turn's items (EDI-133).
- 03/11/2026: an open worker question joined the zone as "Waiting on EDI", counted as nothing open, and `Nothing waiting on you` stopped printing while one waits (EDI-154).
- 13/11/2026: the primary records the turn's items with `edi turn` as they happen, and the sitrep draws the recorded items in place of `edi sitrep --turn -` (EDI-269).
- 13/11/2026: a board and the decisions it binds count as one in the zone's header, where each bound decision had counted once more (EDI-274).
- 24/11/2026: a changing request moved from the zone to ONGOING, marked as coming back to the captain, and the dealt-with entries waiting for the captain's tick gained their section below the zone (EDI-330).
- 02/12/2026: ONGOING lists only work underway, and a delivered scout and a merged task moved to FINISHING, naming what has not landed (EDI-65).
- 03/12/2026: the captain's last look is recorded, from a report shown in a typed turn and from the console page in view, and a query lists the news since it, the foundation for the report that shows only what changed; a delivered scout counts as news, its report ready, since the report already shows it waiting for the captain, while a delivered ship waits until its request is ready (EDI-90).
- 03/12/2026: the captain asked for more whitespace, a clear separation between the possible answers and a separate row for the recommended answer, so the golden files gained a rule between options and a blank line after a title (EDI-272).
- 14/12/2026: the turn report went from the chat, so the sitrep's zone alone draws the entries that wait on the captain, the captain's last look comes from a sitrep shown in a typed turn, and `edi turn` stays only for the sitrep's done and next (EDI-385).
- 15/12/2026: the captain answered D187 and the report lost its done and next sections, with `edi turn` and the turn's rewording of a task, so the golden files dropped both sections by hand and `project-groups` and `latin-text` moved their items to the backlog (EDI-385).
- 21/12/2026: ONGOING groups the slices of a plan underway into one item with how many have landed and which are working (EDI-93).
- 22/12/2026: a plan's slice whose worker is stopped on an error does nothing, so ONGOING names it as stopped on an error and leaves it out of the plan's working slices (EDI-370).
- 22/12/2026: the report follows the flow of the work in the sitrep page's groups and words: ONGOING became AT WORK, holding only running work, FINISHING became STANDING STILL and RESEARCH DONE with who each item waits on, PARKED and BACKLOG became CHARTED NEXT, and WAITING ON OTHERS names the outside party a task waits on (EDI-276).
- 22/12/2026: the steps after a merge were one line per step, 50 lines on 8 December, so the zone draws one line per box with its count of open steps and its call, as the sitrep page folds them (EDI-399).
- 22/12/2026: the report listed a delivery's merged request under DEALT WITH while its box was open, which the page never does, so both draw it only once its box is ticked (EDI-399).
- 29/12/2026: a decision answered, a board answered and a request merged or closed left the report only once the captain ticked them, so the section for them is gone and each leaves with the sitrep page's list (EDI-458).
- 29/12/2026: the primary ticks a step it checked itself, so such a step leaves its box's count, and the box its line, without the captain's tick (EDI-458).
- 31/12/2026: a machine with notifications and no calendar failed every notification silently when `powershell.exe` was not found, so the report names the setting in a `Windows:` line (EDI-508).
- 01/01/2027: a ticket's walk-through waits while a slice is at work, so its stops are in no line of the report until then ([captains-list](captains-list.md), EDI-458).
- 02/01/2027: an ask for the captain's word is an entry of its own, so the zone draws one line per ask that says where he answers it ([captains-list](captains-list.md), EDI-458).
