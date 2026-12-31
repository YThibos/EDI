# What needs the captain is one list of entries that leave it when they no longer wait, and the steps after a merge by his tick or by a check that shows its evidence

**Kind:** Design

## Context

The sitrep page showed what needs the captain as a deck of cards, one at a time with a "card x of y" counter, and beneath the deck separate lines for boards, reviews, changing requests and worker questions.
The block was capped to the window's height and scrolled inside itself, the captain could not see at a glance what stops a worker, and an answered card vanished after 24 hours while the steps that remain after a merge lived only in chat messages.
A request whose worker was still changing it was listed as needing the captain although it did not need him yet.
The captain decides from the sitrep page alone, so what it shows as ready must be ready, and what the page shows must be the store's facts, never browser-only state.

## Decision

The block "Needs your decision" is `CaptainsList`, one list of entries built by `entriesOf` from the `edi-sitrep.v1` document, each one line when collapsed.
Entries come in this order: the decisions that stop a worker (`OpenDecision.stopsItsWorker`, [fleet-snapshot](fleet-snapshot.md)), each saying which work it stops, then the other decisions, the boards, the reviews, the merged deliveries with open steps after the merge, the ticket boxes, and at the foot the quiet lines.
The steps after a merge of one delivery are one entry, a box keyed `steps:<task>` (`CallKey.OfTheSteps`): `edi-sitrep.v1` carries each merged delivery with open steps under `mergedDeliveries`, with the steps of its latest listing that are the captain's, whether each is done and what the primary's check of it found, and without the steps a check ticked (`StepsOfALanding`).
A box is folded when the page opens and folds as a decision does; folded, it reads the delivery's title, how many steps of each kind it holds, as in "n looks · m asks for your word", "k of n done" with one mark per step, and its projects, and unfolded, each step with its kind and its reason as words in front of it, as in "look (signed in)", its checklist as sub-items under it and its own tick, then the task's link chips, then the notes under "Good to know after the merge" of its delivery note, folded apart, with no tick and in no count.
The deliveries of one ticket gather into one ticket box: `Tickets.gather` in the domain groups the ships on one work key, or the slices of one plan under the plan's key together with every task on the plan's key or on a slice's own key, into a `Ticket`, leaving a dropped ship out, so the plans row of EDI-93 reuses the same grouping, and `TicketsQuery` gathers the tickets around the tasks it is given, the same ticket whichever of its tasks it starts from.
A ticket holds the ships of its current round only: a ship that joins the key once every ship of the running round is complete, merged with every step of its latest listing ticked or dropped (`SliceCompletion`), starts the next round, so a follow-up on a finished ticket starts afresh and an old round's ticked steps never come back.
What counts is how the ships stood when the next one joined, so a step the captain puts back in a round that ended reopens no round: it waits in the box of its own delivery, the running round keeps its own ships, and no ship of that round may list the same step again (`Ticket.shipsOfEveryRound`, [merge-following](merge-following.md)).
A ship joins its key when it is filed on it, or when it is keyed onto it later (`TaskKeyed`, `SliceMoments`), so a task filed unkeyed long ago and keyed onto the key now joins the current round and never pulls finished ships back in.
A slice completes at the later of its merge and the tick of its last open step, a `Check` of the primary's included, both read from the recorded events, and a slice that completes while its round is still open stays in the box with its steps struck through.
An evergreen key of the machine profile (`TrackerSettings.evergreen`) never forms a ticket: each of its ships stays a delivery box, no quiet line is ever shown for it, and `ticket:<key>` on it is refused, its deliveries ticked one by one with `steps:<task>`.
`BoxesOfSteps` sorts the listings: a ticket with more than one slice is a ticket box while one of its merged slices has an open step, and a ticket with one delivery stays a delivery box.
A ticket box is titled by its key and the names of its slices, reads folded as a delivery box does and names the slices still to be merged, those neither merged nor closed; unfolded, it shows what to look at, then what needs the captain's word, then a check handed to the captain, then the tests and the to-dos of listings written before a step said whom it needs, each naming its slice and its step number, and not slice by slice, then a step listed before kinds existed under its slice's name, then one line per slice with its link chips, then the notes of its deliveries.
Its tick, `ticket:<key>` (`CallKey.OfATicket`), closes every open step of the ticket's merged slices at once with one message of the captain's, one `StepAfterLandingClosed` per step; a step's own tick and a partly ticked ticket box behave as in a delivery box.
A ticket with nothing open while a slice of it is still to be merged stays as a quiet line at the foot of the list, under "Nothing yours now", naming the slices still to merge, with no tick and no notification, counted neither in "need you" nor in "n waiting"; it becomes a box again when the next merge brings steps, and leaves the list once its last slice is merged or closed.
Each step's wording reaches the page as pieces, `StepText` reading its code spans and links and `StepTextPresenter` giving each the address it opens from the captain's browser: a link to `#<heading>` opens that section of the note on the task panel's report tab, by the anchor `NoteHeadings` gives every heading of the note for the served page and the step rule alike, a relative link the repository's file on the forge at the commit the delivery landed as (`TaskLinks.filesAsLanded`), a link to an absolute path inside the task's directory that file from the console, and any other path on the machine, linked or in a code span, shows as code with a "copy as address" button.
The button copies a `file:` address `FileAddresses` builds at run time: `file://wsl.localhost/<distribution>/<path>` when the core runs under WSL, the distribution named by the machine profile's `console.wslDistribution`, else by WSL's `WSL_DISTRO_NAME`, both read at each address, and `file://<path>` on a plain Linux machine, since a browser follows no `file:` link from a web page but opens a pasted one.
A note whose steps section cannot be read lists one step that links to that section of the note and to the request, and names no path.
A step's tick, `step:<task>:<number>` (`CallKey.OfAStep`), closes that step alone, and the box's tick closes every open step in it at once with one message of the captain's; both are live while a step waits, because the captain's tick is how he says he did it ([merge-following](merge-following.md)).
A partly ticked box shows its tick half set and its done steps struck through, until its last open step is ticked, one by one or by the box's tick, and the box leaves the list.
A decision shows its number, title, what it stops and how long it waits, and expands to its context, its options with the recommended one marked and the answer controls of `DecisionCardView`; a board and a review show the line they showed before, and a review expands to the steps that remain after the merge and its merge order when its task's delivery note has them.
`DeliveryNotesQuery` reads those from the task's `report.md` through `DeliveryNote`: the items under the heading titled exactly "After the merge" or "Steps that remain after the merge", the first of them when both exist, and the text under one that names "merge order"; the brief of a draft-review ship asks for both headings, the first holding one numbered step per line or the single line `Nothing.`, and the core refuses a done without it ([delivery](delivery.md)).
The first entry that stops a worker is open when the page opens, one entry is open at a time, and every entry closes again.
The header counts the entries waiting, a box as one entry however many steps and slices it holds and a quiet line not at all, the line beside "Needs your decision" adds the steps open across all boxes, folding changes no count, and the list is as tall as its entries.
A decision leaves the list the moment it is answered, a board once its round is answered, ended or retired, and a request the moment its merge or closing is recorded: each is read from the stored answers, boards and deliveries with every snapshot, so none is ticked, none is counted as dealt with, and no setting brings one back.
A board comes back as an entry the moment a later round asks something: it waits whenever it listens with an open question or with an open decision it binds (`WaitingBoard`), and a decision answered on a board is the board's to carry.
A decision answered in the console or the chat leaves the list at once, whatever board binds it; the Landed tab lists what merged and the task panel shows the answers, so nothing becomes unreadable.
A decision, a board and a request carry no tick: `CallKey` names only a step, a delivery's steps and a ticket, `step:<task>:<number>`, `steps:<task>` and `ticket:<key>`, `CallKey.parse` refuses any other call, and `TickACall` closes the steps a call names or refuses it when none is open (`delivery.steps-after-landing`).
A tick on a step records `StepAfterLandingClosed` with his message; a box's tick records one `StepAfterLandingClosed` per open step, each with the same message, and is refused when the task, or for a ticket box the ticket, has no open step, as a step's number that is not open is.
The captain ticks on the page through `POST /api/calls/{call}/tick`; the primary ticks with `edi tick <call>` only with the captain's words cited, as an answer in the chat is.
`FleetSnapshotQuery` reads the store with each snapshot, so the page, `edi sitrep` and every browser agree, and the boxed captain report draws the same entries ([captain-report](captain-report.md)).
The primary ticks a step it checked itself with `edi step checked <step>`, which takes the command it ran, the answer it gave and a verdict, `passed` or `failed`, and is refused without all three (`StepCheck`, `delivery.step-evidence`); it records `StepAfterLandingChecked`, and any open step takes one, whatever its kind and however long ago it was listed; a `Check` is not on this list until the primary could not check it ([merge-following](merge-following.md)).
A check that passed takes the step out of its box and its counts and folds it under "Checked for you" (`CheckedForYou`), beneath the columns and also when nothing waits, with the command, the answer and the time; the section shows every such step, however long ago it was checked, the latest first, has no tick and is in no count.
`edi-sitrep.v1` carries only how many there are (`checkedForYouTotal`), and the page reads the steps with their evidence from `GET /api/checked-for-you` (`CheckedForTheCaptainQuery`) when the captain unfolds the section, and again at each refresh while it is open.
A check that failed ticks nothing: the step stays open in its box with the failed check under it, until a later check passes or the captain ticks it.
`edi step not-checked <step> --because` records `StepAfterLandingNotChecked` for a step the primary could not check, which stays the captain's with the reason under it.
"Put it back on my list" sends `POST /api/calls/{call}/put-back`, the captain's alone, and records `StepAfterLandingPutBack`: the step is open again in its box with the check he did not take and its time under it, and every later check of it is refused, so only his own tick closes it.
How each step stands is `StepStanding`, read from the step's recorded events, the last one deciding (`StepsOfALanding`), so no table holds it; a ticket whose steps were all checked for the captain has no box and no quiet line, and a slice also completes at its last check (`SliceCompletion`).
An update of EDI is never an entry and never a step: one line above the lists says "An update is worth it: n changes wait" and unfolds to the titles of the merged changes of EDI that the installed build lacks (`UpdateWorth`, `UpdateWorthQuery`).
`InstalledBuild` reads the commit `edi update` recorded in `state/installed-build`, and a merged change of EDI is lacking when its delivery's landed commit is not an ancestor of that commit in the clone `edi.checkout` names, which git answers in one call for every change not judged yet.
A change counts as EDI's when EDI is the first project of its task, the project its delivery is made in.
The line has no tick, is in no count and is not an entry: `edi-sitrep.v1` carries it as `update`, null when nothing is lacking, `FleetSnapshot` carries it beside the waiting entries, and it goes once the installed build holds every change.
The session-start digest prints the same line, with each title beneath it (`UpdateWords`).
A look at EDI itself waits for its change: while the installed build lacks the change a merged delivery of EDI brought, `StepsAfterLanding.landings` holds back that delivery's looks, so no box, count, tick, report or merge outcome holds them, and its steps that ask for the captain's word are listed at once.
A held-back look still counts toward the looks of its ticket at a worker's done, so the walk-through cap holds once the build holds the change.
When no build is recorded, nothing is counted and nothing is held back.
When the clone does not know the recorded commit or git cannot run in it, no line shows, the looks of a change not judged yet are shown and what was judged before stays held back, and a tick that would close steps of a change it cannot judge is refused with the reason, so the list shows a look early at worst and never closes one unseen.
When nothing waits and nothing is left to tick, the block shrinks to a strip that says nothing needs the captain, and at work takes the room ([console-look](console-look.md)).
A changing request is ongoing work marked as coming back to the captain when it is ready, and a worker's question to EDI shows under its task's row in At work or Standing still ([fleet-snapshot](fleet-snapshot.md)); neither is an entry.
While workers stand still on a usage limit (`Worker.limitPark`), the document carries `usageLimit` with the earliest reset and the tasks that wait for it, the page names the moment in the machine's zone above the glance, each stopped task reads `usage limit` under standing still with its reset, and the notice goes once a prompt reaches the worker again.

## Why

The captain reads every open call at a glance, sees first what holds a worker up, and keeps the steps after a merge until he is done with them; the request they follow leaves when it merges.
Deriving what waits from the stored answers, boards and deliveries keeps one source of truth, so the list is the facts and the page, the reports and the primary agree.
An entry that settles leaves at once, so the captain's tick only ever says that he did a step, never that something already settled happened; every open decision still stays in every report until it is answered (I-19).

## Alternatives rejected

- Keeping the deck and adding the lines beneath it - the captain still pages and scrolls inside the block.
- Keeping an answered, merged or closed entry until the captain ticks it - 159 of his ticks between 2 and 21 December only cleared such entries, and the Landed tab and the task panel already show them.
- Keeping the ticks in the browser's storage - another browser and the reports would disagree, and the page would no longer reflect the store.
- Recording each entry when it first appears - a write on every read of the snapshot, for a fact the answers, boards and deliveries already hold.
- A quiet line that counts what was dealt with today, or leaving after a day - the list holds only what waits, and the pages for what landed and what was answered hold the rest.
- Serving any file of the machine from the console - a page signed in as the captain could read every file his account reads.
- Linking a path elsewhere on the machine with a `file:` link - a browser refuses to follow one from a web page.
- Ticking a step on a failed check, with the bug beside it - the step would leave the list although what it asks for does not hold.
- Letting the primary check again a step the captain put back - the same evidence would take it off his list against his word.
- The core running a step's command itself - a worker's text would run on the captain's machine unread.
- Showing a check for a number of days only - its evidence and the way to put the step back would leave the page unasked.
- Carrying every checked step in `edi-sitrep.v1` - the document and the work of each read would grow for the life of the store, for a section that is mostly folded.

## Consequences

- Good: the page is the one place the captain decides from, and what waits survives a restart, another browser and a new primary session.
- Bad: a merged request, an answer or a round the captain has not looked at yet is gone from the list, and only the Landed tab and the task panel hold it.
- Good: the captain reads what was checked and how, and one press makes a step his again.
- Bad: the primary's answer is its own words, so the evidence is as honest as the primary, and only the captain's reading of it catches a wrong one.
- Bad: the section only grows, and so does what unfolding it reads, so it stays folded and the page document holds only its count.
- Bad: a step put back in a round that ended shows in the box of its delivery, apart from the ticket's running round.
- Bad: a ship that joins a key while an earlier ship on it is still open joins that ship's round, so a follow-up keyed before the last step of the round is ticked shows in the same box.
- Bad: a relative link opens nothing on the forge until the delivery's landed commit is recorded, so until then it shows as code.
- Bad: a delivery note's headings are read by their words, so a note that names its steps differently shows none.
- Good: an update is one line that says what it brings, so the list holds no step to run it.
- Bad: a change the clone has not fetched is counted as lacking, and a recorded build the clone no longer holds shows no line.

## When to revisit

When the list grows long enough to need grouping or search, or another kind of entry starts waiting on the captain.

## How we got here

- 24/11/2026: the captain asked for one list of collapsible entries he ticks off himself, sized to its content, with what stops a worker first and a changing request moved to ongoing; the usage-limit notice joined it on his word the same day (EDI-330).
- 24/11/2026: a listening board whose round the captain answered dropped off the list until its session ended and could not be ticked meanwhile, so on his word it is dealt with once its round is answered and its tick names that round (EDI-330).
- 24/11/2026: a later round that ended without being counted as answered, its bound decision answered elsewhere, the board closed unanswered or retired, left the list without a tick, so on his word posting a round clears the board's tick instead (EDI-330).
- 24/11/2026: a decision answered on a ticked board came back as dealt with once the board was armed again without it, so a board's tick also ticks the answered decisions it binds (EDI-330).
- 24/11/2026: a decision bound to an ended board the captain had ticked left the list unticked once it was answered, so only a board without a tick hides the answered decisions it binds, and a waiting board's entry is keyed by its own call (EDI-330).
- 24/11/2026: a decision bound to an ended board that was not yet ticked still left the list once the captain answered it on the page, so only a decision answered on a board is carried by that board, and every other answer is its own entry until it is ticked (EDI-330).
- 02/12/2026: a worker's question to EDI whose task is finishing sits under that task's Finishing row, so it no longer vanishes from the page (EDI-65).
- 03/12/2026: the steps a merged change's delivery note names after the merge are entries on this list, ticked as the others are, so the captain decides from one page (EDI-267).
- 15/12/2026: a step after a merge carries its kind and its checklist, which its entry shows on its one line until a later slice gives them a place of their own (EDI-395).
- 17/12/2026: on 8 December the list held 53 entries, 3 boards and 50 steps from 13 deliveries, each step repeating its task's title, so the steps of one delivery fold into one box with its merged request, its own tick that closes every open step and a tick per step, and the counts count boxes (EDI-396).
- 21/12/2026: on 8 December four steps pointed to material "above" in their note and nine were only a file path, so a step's links open from the captain's browser and a path elsewhere on the machine is copied as an address, which the research of EDI-382 chose over serving any file of the machine (EDI-398).
- 21/12/2026: on 8 December one ticket had seven deliveries in two projects shown as seven groups, so the deliveries of one ticket gather into one box with the feature's tests before its to-dos, its own tick `ticket:<key>`, and a quiet line while a slice is still to merge; the grouping lives in the domain for the plans row to reuse, a ticket holds the ships that joined its key in its current round only, and an evergreen key never forms a ticket (EDI-397).
- 22/12/2026: the captain report and the session-start digest listed every step on its own line, so both give one line per box, with its count of open steps and its call, and a ticket's quiet line is in neither; the report's full-once-then-one-line layout of the turn report went with the turn report (EDI-399).
- 29/12/2026: 159 of the captain's ticks between 2 and 21 December only cleared a merged request, an answered decision or an answered board, so each leaves the list the moment its merge or closing is recorded, its answer is given or its round is answered, a board comes back when a later round asks something, the ticks for them and the table `call_tick`, dropped by migration V56, are gone with no setting to bring them back, and the counts hold only what waits; the steps after a merge keep their ticks until a later slice changes them (EDI-458).
- 29/12/2026: 29 of the 77 steps open on 23 December were a machine's to check or the primary's to do, and the captain answered the board of EDI-458 that the primary ticks such a step only with the command, its answer and a verdict, so it does with `edi step checked`, the page folds every one of those steps under "Checked for you" in no count, he puts one back with one press, and a step that failed its check or could not be checked stays his with what the primary found (EDI-458).
- 30/12/2026: putting a step back made a finished ship open again and pulled its ended round into the running one, for good once he ticked it, so a round is read from how its ships stood when the next ship joined, and the step waits in the box of its own delivery (EDI-458).
- 30/12/2026: a step says whom it needs and why, so a box groups and counts looks and asks for the captain's word, and a check is not on the list at all (EDI-458).
- 31/12/2026: seven wordings of "run the update" stood among the 77 steps of 23 December, so an update is one line above the lists that says how many merged changes of EDI the installed build lacks and unfolds to their titles, has no tick and is in no count, a look at EDI itself waits until the installed build holds its change, and the session-start digest prints the same line (EDI-458).
