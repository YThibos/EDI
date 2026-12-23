# What needs the captain is one list of entries that leave it only by the captain's tick

**Kind:** Design

## Context

The sitrep page showed what needs the captain as a deck of cards, one at a time with a "card x of y" counter, and beneath the deck separate lines for boards, reviews, changing requests and worker questions.
The block was capped to the window's height and scrolled inside itself, the captain could not see at a glance what stops a worker, and an answered card vanished after 24 hours while the steps that remain after a merge lived only in chat messages.
A request whose worker was still changing it was listed as needing the captain although it did not need him yet.
The captain decides from the sitrep page alone, so what it shows as ready must be ready, and what the page shows must be the store's facts, never browser-only state.

## Decision

The block "Needs your decision" is `CaptainsList`, one list of entries built by `entriesOf` from the `edi-sitrep.v1` document, each one line when collapsed.
Entries come in this order: the decisions that stop a worker (`OpenDecision.stopsItsWorker`, [fleet-snapshot](fleet-snapshot.md)), each saying which work it stops, then the other decisions, the boards, the reviews, the merged deliveries with open steps after the merge, the ticket boxes, what is dealt with, and at the foot the quiet lines.
The steps after a merge of one delivery are one entry, a box keyed `steps:<task>` (`CallKey.OfTheSteps`), and the delivery's merged request is that entry, never a second one: `edi-sitrep.v1` carries each merged delivery with open steps under `mergedDeliveries`, with every step of its latest listing and whether it is done (`StepsOfALanding`), and leaves its settled request out of what is dealt with.
A box is folded when the page opens and folds as a decision does; folded, it reads the delivery's title, "n tests · m to-dos", "k of n done" with one mark per step, and its projects, and unfolded, each step with its kind as a word in front of it, its checklist as sub-items under it and its own tick, then the task's link chips, then the notes under "Good to know after the merge" of its delivery note, folded apart, with no tick and in no count.
The deliveries of one ticket gather into one ticket box: `Tickets.gather` in the domain groups the ships on one work key, or the slices of one plan under the plan's key together with every task on the plan's key or on a slice's own key, into a `Ticket`, leaving a dropped ship out, so the plans row of EDI-93 reuses the same grouping, and `TicketsQuery` gathers the tickets around the tasks it is given, the same ticket whichever of its tasks it starts from.
A ticket holds the ships of its current round only: a round ends at the last moment at which every ship that joined its key earlier was complete, merged with every step of its latest listing ticked or dropped (`SliceCompletion`), and the ships that joined its key after that moment are the next round, so a follow-up on a finished ticket starts afresh and an old round's ticked steps never come back.
A ship joins its key when it is filed on it, or when it is keyed onto it later (`TaskKeyed`, `SliceMoments`), so a task filed unkeyed long ago and keyed onto the key now joins the current round and never pulls finished ships back in.
A slice completes at the later of its merge and the tick of its last open step, both read from the recorded events, and a slice that completes while its round is still open stays in the box with its steps struck through.
An evergreen key of the machine profile (`TrackerSettings.evergreen`) never forms a ticket: each of its ships stays a delivery box, no quiet line is ever shown for it, and `ticket:<key>` on it is refused, its deliveries ticked one by one with `steps:<task>`.
`BoxesOfSteps` sorts the listings: a ticket with more than one slice is a ticket box while one of its merged slices has an open step, and a ticket with one delivery stays a delivery box.
A ticket box is titled by its key and the names of its slices, reads folded as a delivery box does and names the slices still to be merged, those neither merged nor closed; unfolded, it shows the tests of the feature, then the to-dos, each naming its slice and its step number, and not slice by slice, then a step listed before kinds existed under its slice's name, then one line per slice with its link chips, then the notes of its deliveries.
Its tick, `ticket:<key>` (`CallKey.OfATicket`), closes every open step of the ticket's merged slices at once with one message of the captain's, one `StepAfterLandingClosed` per step, and ticks the merged request of every slice the box holds, a slice whose listing carries only notes included, so none comes back as an entry of its own; a step's own tick and a partly ticked ticket box behave as in a delivery box, and the step tick that closes the box's last open step ticks the merged requests of every slice the box holds as well.
A ticket with nothing open while a slice of it is still to be merged stays as a quiet line at the foot of the list, under "Nothing yours now", naming the slices still to merge, with no tick and no notification, counted neither in "need you" nor in "n waiting"; it becomes a box again when the next merge brings steps, and leaves the list once its last slice is merged or closed.
Each step's wording reaches the page as pieces, `StepText` reading its code spans and links and `StepTextPresenter` giving each the address it opens from the captain's browser: a link to `#<heading>` opens that section of the note on the task panel's report tab, by the anchor `NoteHeadings` gives every heading of the note for the served page and the step rule alike, a relative link the repository's file on the forge at the commit the delivery landed as (`TaskLinks.filesAsLanded`), a link to an absolute path inside the task's directory that file from the console, and any other path on the machine, linked or in a code span, shows as code with a "copy as address" button.
The button copies a `file:` address `FileAddresses` builds at run time: `file://wsl.localhost/<distribution>/<path>` when the core runs under WSL, the distribution named by the machine profile's `console.wslDistribution`, else by WSL's `WSL_DISTRO_NAME`, both read at each address, and `file://<path>` on a plain Linux machine, since a browser follows no `file:` link from a web page but opens a pasted one.
A note whose steps section cannot be read lists one step that links to that section of the note and to the request, and names no path.
A step's tick, `step:<task>:<number>` (`CallKey.OfAStep`), closes that step alone, and the box's tick closes every open step in it at once with one message of the captain's; both are live while a step waits, because the captain's tick is how he says he did it ([merge-following](merge-following.md)).
A partly ticked box shows its tick half set and its done steps struck through, until its last open step is ticked, one by one or by the box's tick, and the box leaves the list.
A decision shows its number, title, what it stops and how long it waits, and expands to its context, its options with the recommended one marked and the answer controls of `DecisionCardView`; a board and a review show the line they showed before, and a review expands to the steps that remain after the merge and its merge order when its task's delivery note has them.
`DeliveryNotesQuery` reads those from the task's `report.md` through `DeliveryNote`: the items under the heading titled exactly "After the merge" or "Steps that remain after the merge", the first of them when both exist, and the text under one that names "merge order"; the brief of a draft-review ship asks for both headings, the first holding one numbered step per line or the single line `Nothing.`, and the core refuses a done without it ([delivery](delivery.md)).
The first entry that stops a worker is open when the page opens, one entry is open at a time, and every entry closes again.
The header counts the entries waiting and the entries dealt with, a box as one entry however many steps and slices it holds and a quiet line not at all, the line beside "Needs your decision" adds the steps open across all boxes, folding changes no count, and the list is as tall as its entries.
An entry never leaves the list by itself: a decision answered, a listening board whose round is answered, a board ended or retired, and a request merged or closed stay on it as dealt with (`DealtWith`), green and with a live checkbox, until they are ticked.
A decision answered on a board that binds it is carried by that board's entry, and a tick on the board also ticks it, so it stays off the list once a new round no longer binds it.
A decision answered in the console or the chat is its own dealt-with entry until it is ticked, whatever board binds it and whether that board ended, was retired or was ticked.
A board dealt with reads "round answered", badged "answered", while it still listens, and "the board ended", badged "ended", once it ended or was retired.
A tick is stored in `call_tick` (`CallTickStore`, migration V35) under the entry's call, `CallKey`: a D number, `board:<number>` or `review:<task>`, a review's tick also names the request it was given for, so a later request of the same task that settles is listed again until it is ticked, and posting a new round on a board (`BoardStore.postRound`) clears its tick, so a later round waits on the captain and, however it ends - answered on the board, its bound decision answered elsewhere, the board closed unanswered or retired - lists the board again until it is ticked; `TickACall` refuses to tick an entry that still waits (`decision.ticked-when-dealt-with`), a board while it listens with open questions or an open decision it binds, records `CallTicked` in the task's event log, and the stream refreshes every open page.
A tick on a step is not stored in `call_tick`: it records `StepAfterLandingClosed` with his message, since a step is closed once and has no later request to be listed again; a box's tick records one `StepAfterLandingClosed` per open step, each with the same message, and is refused when the task, or for a ticket box the ticket, has no open step, as a step's number that is not open is.
Whichever tick closes a delivery's last open step also ticks its merged request (`review:<task>`) in the same act, so the request never comes back as an entry of its own once its box leaves.
The captain ticks on the page through `POST /api/calls/{call}/tick`; the primary ticks with `edi tick <call>` only with the captain's words cited, as an answer in the chat is.
V35 ticks everything already dealt with when it runs, so only what is dealt with afterwards waits for a tick.
`DealtWith` reads the store with each snapshot, so the page, `edi sitrep` and every browser agree; the boxed captain report lists the entries under `DEALT WITH, WAITING FOR YOUR TICK` by their call ([captain-report](captain-report.md)).
When nothing waits and nothing is left to tick, the block shrinks to a strip that says everything is ticked off, and at work takes the room ([console-look](console-look.md)).
A changing request is ongoing work marked as coming back to the captain when it is ready, and a worker's question to EDI shows under its task's row in At work or Standing still ([fleet-snapshot](fleet-snapshot.md)); neither is an entry.
While workers stand still on a usage limit (`Worker.limitPark`), the document carries `usageLimit` with the earliest reset and the tasks that wait for it, the page names the moment in the machine's zone above the glance, each stopped task reads `usage limit` under standing still with its reset, and the notice goes once a prompt reaches the worker again.

## Why

The captain reads every open call at a glance, sees first what holds a worker up, and keeps the steps after a merge beside the request until he is done with them.
Deriving what is dealt with from the stored answers, boards and deliveries keeps one source of truth, and storing only the tick keeps the list in step for every browser, the reports and the primary.
Refusing a tick on what still waits keeps every open decision in every report until it is answered (I-19).

## Alternatives rejected

- Keeping the deck and adding the lines beneath it - the captain still pages and scrolls inside the block.
- Letting an answered or merged entry go by itself after a while - the steps after a merge and the answer leave before the captain is done with them.
- Keeping the ticks in the browser's storage - another browser and the reports would disagree, and the page would no longer reflect the store.
- Recording each entry when it first appears - a write on every read of the snapshot, for a fact the answers, boards and deliveries already hold.
- Letting a tick remove an entry that still waits - an open decision would leave the reports before it is answered.
- Serving any file of the machine from the console - a page signed in as the captain could read every file his account reads.
- Linking a path elsewhere on the machine with a `file:` link - a browser refuses to follow one from a web page.

## Consequences

- Good: the page is the one place the captain decides from, and an entry he has not ticked survives a restart, another browser and a new primary session.
- Bad: a merged or closed request of a task that never waited for review also lands on the list as dealt with, one tick to clear.
- Bad: a ship that joins a key while an earlier ship on it is still open joins that ship's round, so a follow-up keyed before the last step of the round is ticked shows in the same box.
- Bad: a relative link opens nothing on the forge until the delivery's landed commit is recorded, so until then it shows as code.
- Bad: the dealt-with entries grow until the captain ticks them, and a delivery note's headings are read by their words, so a note that names its steps differently shows none.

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
