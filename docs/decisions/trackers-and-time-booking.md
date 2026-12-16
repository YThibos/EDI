# The tracker port has three adapters, the captain chooses each ticket, the core alone books worked time, and the fleet ledger keeps the old lifecycle records

**Kind:** Architecture

## Context

`Tracker` is one of the six ports, because JIRA on the work laptop and EDI's own keys elsewhere are two production implementations ([ports-and-architecture-rules](ports-and-architecture-rules.md)).
Every block of work lands on a ticket (I-08), no ticket is created without the captain's answer, and every field is filled after creation.
A tracker can be unreachable, refuse a call, or a crash can fall between creating a ticket and recording it, and none of these may create a second ticket.
Secrets are read at call time and never printed (I-32).
The old harness kept an activity ledger, one JSON record per line, from which tools outside EDI read a task's lifecycle, and they must keep working across the cutover.

## Decision

`Tracker` offers `kind`, `findExisting`, `create`, `fill`, `verified`, `found`, `addToCurrentSprint`, `link` and `book`; `found` answers no ticket where `verified` refuses one JIRA has nothing for, and `book` writes one worklog, whole minutes from a start in the machine's time zone with a comment, which the EDI-native and GitHub adapters refuse, since their keys hold no worklog, and `NoTracker` takes without a word, since a machine without a tracker books no time.
Each registry entry names its tracker with `tracker.kind` (`jira`, `edi`, `github` or `none`), and `Trackers` refuses a project on an external tracker the machine profile does not name.
The profile's `tracker` section holds everything a JIRA instance differs in, such as its URL, credentials, evergreen tickets, workflow statuses, the `workingStatus`, `readyForReviewStatus` and `mergedStatus` a ticket moves to with its task, and issue type; `Trackers` reads each status from the profile at the moment of the move, and a status the profile does not name refuses the move under `tracker.configured`.
`JiraTracker` speaks REST version 2 and the agile API through `JiraCalls`, with the proxies the environment names (`EnvironmentProxies`); `EdiNativeTracker` issues keys and keeps no tickets; `NoTracker` issues none.
`JiraTracker.book` reads the ticket's worklogs first and posts nothing when one already starts in the same minute with the same time spent and the same comment, so a booking retried after JIRA stored it but answered with a timeout or a gateway error, or after a crash before its `WorkBooked` record, is never booked twice.
`Trackers.serving` hands every project on an external tracker other than EDI its tracker wrapped in `PlainlyWordedTracker`, which refuses under `tracker.text-clean`, before the call, a ticket's summary, a line of its description or a link's title that carries "captain", "commander", "brief" or an internal decision or question code, naming each place and what to write instead, by the check the publish guard applies to a push ([publish-guard](publish-guard.md)); a refused creation raises the ticket decision again with the refusal in its context, and a refused link is recorded as a refused ticket update.
`JiraCalls` reads the token from the keys file at every call, sends it only in the `Authorization` header, and writes `[secret]` for it in any message (`KeysFile`).
At intake `AddTask` asks `TaskKeys`: a given key must belong to the project and exist; unkeyed work on an EDI-native project gets the next key; unkeyed work on a project keyed by its GitHub issues is refused, since its key is its issue's number and comes with `--key`; on JIRA, `TicketProposals` raises a decision with up to three matching tickets and a drafted new one.
The answer settles the ticket outside the transaction: an existing ticket keys the task; a new one is created after the attempt is recorded, then filled; an interrupted creation first adopts an open ticket with exactly the drafted summary; a refused choice raises a new decision on the task with the refusal in its context, the answered one kept ([captain-decisions](captain-decisions.md)); an unreachable tracker is retried every supervision round.
The ticket card also offers to drop the task, the option that authorises `drop`; choosing it settles the proposal without a ticket and leaves the drop to `edi task drop`.
A task's ticket decision is its latest decision carrying the proposal's title, so another question raised on the task neither carries out the ticket choice nor closes in its place.
The captain's drop word on a task whose ticket decision is open, and no other decision, drops it and answers that decision with the same words, and a drop settles an unsettled proposal without a ticket, so no later round creates a ticket for a dropped task.
`edi task key <task> <KEY>` keys a task after intake, verified as a key given at intake is; on a task whose ticket decision is open, the key answers it with the captain's words cited, settles the proposal on the key and releases the task.
A ticket decision is never closed as overtaken by another decision's answer, since that would leave its proposal unsettled: the close is refused under `decision.ticket-choice` naming its options, the key and the drop word, and the wake about another answer naming it offers those and `edi decision keep` ([captain-decisions](captain-decisions.md)).
`Tracker` also offers `walk` and `ticketsOf`: `edi tracker walk <KEY> "<state>"` moves a ticket of a JIRA project to a state, as the primary only, and `edi tracker drift <project>` compares the project's tickets with its repository.
`JiraWalk` learns each issue type's workflow as a graph: JIRA offers a ticket's transitions only from its current status, so at every status the ticket reaches, the transitions offered there replace what the store tables `workflow_status` and `workflow_transition` held for that status, and the walk takes the first step of the shortest known path to the target.
With no path known, it heads for the nearest status never seen, trying a status outside the profile's workflow only when no unseen status of the workflow is reachable, the profile's status order breaking a tie toward the target.
A step the tracker refuses, a status from which no path is known and no unexplored status is reachable, or twice as many steps as the profile's workflow has statuses stops the walk, and the stopped walk refuses with the steps taken so far (`TicketWalk`).
A tracker that cannot be reached or answers with a server error in the middle of a walk does not stop it: the outage is raised to the caller, so the follower tries the walk again in its next round from wherever the ticket stands, and `edi tracker walk` answers with the error.
`TicketDrifts` reports four kinds of drift on a project, each from `DriftRules`: work on the base branch, found by the work key that opens a commit subject, while the ticket is before the profile's `mergedStatus`; a story or bug in the profile's `doneStatus` whose key has not reached the project's `production` branch; a ticket in a profile `reviewStatuses` status with no open request, whose source branch carries its key; and a ticket in a profile `implementedStatuses` status with no commit on the base branch.
Evergreen tickets are left out, and a check the profile or the registry entry gives no means to make is listed under "Not checked" in the report, never passed in silence.
`FollowTickets` follows the event log for tickets that are not evergreen, and a ticket's status follows its task's stored stage through the walk: the first dispatch adds the ticket to the one active sprint and walks it to `workingStatus`, forward from a fresh ticket and back from a ticket a later slice finds past it; a recorded draft is linked once under its address; the task entering READY walks the ticket on to `readyForReviewStatus` and adds it to the active sprint where it joined none; and a followed merge into the base walks it on to `mergedStatus`.
A move toward `readyForReviewStatus` or `mergedStatus` is left out when the ticket has reached that status in the profile's workflow, so a story the captain moved on is never moved back, and none moves a ticket further, so a story stays open until the captain closes it; an evergreen ticket is never placed, linked or moved.
Each move made is recorded as `TicketTransitioned`, and a walk that stops, a move the tracker refuses or a status the profile does not name is recorded as `TicketUpdateRefused`, which wakes the primary, who tells the captain in the reply (`RefusedTicketUpdates`); an unreachable tracker holds the follower, which tries again in its next round, and the refusals of an event's other updates are recorded only once none of them met an outage, so the retry records each once.
`BookWorkedTime`, in the same follower, books the time of a keyed task first dispatched after the core began booking, which `V51__the_core_books_work_dispatched_after_it_began.sql` marks as the last event logged before it (`WorkBookingCutOver`), so a task open at the cut-over stays under the hand booking it had and is never booked twice.
It books at two moments, its accepted done, the task entering DELIVERED from WORKING or CHANGING, never a request falling back from READY, and its clean-up: each time it measures the task's active time from its timeline up to that moment (`WorkedTime`), takes its whole minutes, and books what the task's earlier `WorkBooked` events have not yet booked as one worklog (`UnbookedWork`), starting at the first stretch of work after the last booking, in `Clock.zone`, with the task's title as its comment and nothing else, since the ticket already names the work.
So the done books the minutes up to it, a done after a fix round books that round, the clean-up books only what was worked since the last done, and a second clean-up books nothing; each booking is recorded as `WorkBooked` with its ticket, minutes, start and the moment it measured to.
A task on a project whose tracker is the machine's JIRA books on its own ticket, an evergreen one included; a task on any other project, such as an EDI key, books on the profile's evergreen ticket named `tooling`, which `TrackerSettings.toolingTicket` names, and a profile without it refuses the worklog; a machine whose profile names no tracker books nothing.
Every worklog goes through `PlainlyWordedTracker`, so its comment passes the vocabulary check, and `AddTask` refuses under `tracker.text-clean` a task whose title carries internal vocabulary, as `DispatchTask` refuses the first dispatch of one queued before that check, so a title never stops a booking later ([task-intake](task-intake.md)); a refused worklog is recorded as `TicketUpdateRefused` for "the worklog", and its minutes stay unbooked, so the next booking moment books them.
`PushStory` runs once the clone holds a task's merge, which `FollowMerges` knows when it cleans the task up: on a project whose tracker is JIRA and whose registry entry names a `storyDirectory`, for a task keyed on a ticket that is not evergreen, it lists that directory on the freshly fetched `origin/<base>` and takes the one Markdown file named after the work key, whose `key:` line must name the same key (`StoryLookup`), then writes its text unchanged to the ticket's description through `Tracker.describe`, so `PlainlyWordedTracker` checks it as it checks every other description.
A missing file, several files, a file without the key line or with another key is recorded as `StoryNotPushed` with the reason, and no ticket is created or written for it; a lookup the registry or the tracker settings refuse, such as a project no longer registered or a JIRA entry without its `projectKey`, is logged, pushes nothing and never holds up the clean-up; a push the tracker refuses or cannot take is recorded as `TicketUpdateRefused` for "the story's description", which wakes the primary, who tells the captain in the reply; a push is recorded once per task, and `MergedWork` carries the recorded outcome, so the line `edi merged` prints says what was pushed, skipped or refused.
`WorkedTime` measures a task's active time over its timeline: `WorkedTimes` reads the event log into `WorkMark`s, where a first dispatch starts the wall clock, a working or resolved status, a received steer, a relaunch or a resume typed after a usage limit starts a stretch, and the next mark of any other kind ends it, whether a non-working status, a decision raised, a hold, a fresh dispatch, a usage limit reached, a stop on an error, the end of the worker's turn, or its session end or death.
`WorkerHooks.stopping` records the end of a turn as `WorkerTurnEnded` when the worker stops with no message waiting.
When a hook was missed, `NoticeMissedStops` dates each of its three stops at the time the transcript shows the turn ended: `idle` records `WorkerTurnEnded`, `stoppedOnAnError` records `WorkerStoppedOnAnError`, and `parked` records `UsageLimitReached` at the `LimitStop` that `WorkerRuntime.usageLimitStopIn` reads.
`WorkedTime` orders the marks by time before measuring, since a stop noticed late is dated before its recording.
`WorkedTime.within` measures the same marks inside a window, so `WeekOfWork` splits each task's active and wall-clock time at the machine's midnight into the days of a week, Monday to Sunday in `Clock.zone`, whose days sum to what `edi task show` prints; `GET /api/week`, the current week or the one `from` names, serves them to the console's Week view and the primary, never a worker, together with the week's cost and review yield per effort of its ship tasks ([cleanup](cleanup.md)).
The Week view shows each task against the ticket the core books it on, by the same rule (`Trackers.bookedOn`), and against none where the core books nothing, on a machine without JIRA or for work outside it when the profile names no `tooling` ticket; it is a read-only summary, since the core alone books worked minutes.
A stretch still open runs up to the moment measured, which is the task's closing or now; `edi task show` prints "Worked: active <h>h<mm>m of <h>h<mm>m" against the wall clock since the first dispatch.
`EmitFleetLedger` appends the old harness's lifecycle records, under their own event names, to `state/fleet-ledger.jsonl` while `time.fleetLedger` is on: `task.dispatched` with the key, `task.status`, `task.pr_ready`, `task.merged` and `task.cleaned_up`, each stamped with its event's time.
The ledger carries no worked minutes, since the core is the only one that books them.

## Why

The rules that decide which ticket work books on live in the domain and the use cases, and only the adapters know a tracker's wire format, so the same use cases serve both machines.
Every answer ends with the task keyed on exactly one ticket or with the question back before the captain.
Keeping the old ledger's own event names lets a tool that reads a task's lifecycle from it keep its existing reader, and leaving the booking of worked minutes to the core alone books each minute once.
Measuring from the event log, which already records every status with its time, books the time a worker worked and leaves out the time the task waited on the captain, which the worker's own estimate in its report includes.

## Alternatives rejected

- Pushing the story from an event follower of the clone refresh - it runs after the command returns, so `edi merged` could not say what was pushed.
- Pushing from the task's isolated copy or the captain's checkout - either can be behind the base branch, as the clone is not once its refresh is verified.
- Finding the story by scanning every file's `key:` line - a file named after one ticket with another's key could then never be told from the right one, and the registry would not need to name a directory.
- Reading the whole workflow from the tracker in one call - JIRA's REST version 2 offers a ticket's transitions only from its current status, so the graph can only be learnt by visiting statuses.
- Checking the tracker text at each use case that writes it - a later writer, such as a comment or a worklog, would have to remember the check.
- JIRA's Java client library - a large dependency with reflection for the eight calls EDI makes.
- A workflow walk hard-coded to one JIRA instance - would name an employer's workflow in tracked code.
- Creating the ticket at intake and asking afterwards - against asking first.
- Writing the ledger inside each use case - every command would need to know about time booking.
- The worker's own `worked:` line - a wall-clock estimate that counts the waits on the captain.
- A new store table of active stretches - the event log already holds every status change, so a second record could only drift from it.
- Booking only at clean-up - the minutes of a task that waits long for its merge would be booked days after they were worked.
- Each booking's own minutes rounded to the nearest - two roundings could book a minute twice or lose one, where the whole minutes of the running total book each minute once.
- A follower of its own for the worklogs - a new follower reads the event log from its start and would book every past task again.
- Moving a ticket forward only, as the walk's predecessor did - a later slice could never take a ticket back to its working status.
- Booking from the worker's report or the primary's script - the worker's figure counts the waits, and the script depends on the primary remembering it.
- Booking every open task at the cut-over - its time booked by hand before would be booked again, and a title from before the intake check would be refused at every booking moment.
- Recording a pending booking before the post and reconciling it on the next round - a new event and more code for what one read of the ticket's worklogs settles.
- Keeping `task.worked` in the ledger beside the core's worklogs - a tool reading the ledger would book the same minutes twice.
- A copy control in the Week view that puts timesheet lines on the clipboard - a pasted line books minutes the core has already booked.
- The work key and the request's address in the worklog comment - the ticket already names the work, and a title checked at intake can never refuse a booking later.

## Consequences

- Bad: a ticket drafted from a task whose notes quote the captain is not created until the text says "developer", since the draft is taken from them.
- Good: a new tracker, such as the future work board, is one adapter and one registry word, and a renewed token takes effect at the next call.
- Good: a stretch runs from what sets the worker going, a working status, a received message, a relaunch or a limit resume, until its turn ends or another stop EDI records.
- Bad: a worker that wakes on its own background job's completion, with neither a message nor a status, books nothing until its next status.
- Bad: a worker whose turn ends without EDI ever noticing it keeps its stretch open until its next mark, so that idle time counts as active.
- Bad: intake on a JIRA project fails while JIRA cannot be reached, the profile must list the workflow's statuses, and a ledger record can repeat after a crash, which its reader tolerates.
- Bad: a walk over a workflow it has not yet learnt can enter a dead-end status on its way and leave the ticket there, which the refusal says, and the profile's workflow keeps that rare by trying its statuses, the nearest first, before any outside it.
- Bad: a story push the tracker could not take is not tried again, so the primary pushes that one by hand from the wake that names it.
- Good: a path learnt by one walk serves every later walk of the same issue type, and a status whose transitions change is relearnt the next time a ticket reaches it.
- Bad: `edi tracker drift` fetches the project's clone and reads every ticket of the project, so it takes as long as the tracker pages take.
- Good: a ticket's status, sprint and worklogs follow the stored stage and the measured time without the primary, and a refused call wakes the primary.
- Bad: every worklog is preceded by a read of every worklog its ticket holds, one call per hundred, which grows with the tooling ticket's history.
- Bad: a task whose title carries internal vocabulary is refused at intake, and one queued before the check at its first dispatch, until `edi task title` rewords it.
- Bad: the tasks open at the cut-over are booked by hand once, since the core books none of them.
- Bad: a profile without `workingStatus` or `readyForReviewStatus` wakes the primary at every dispatch or readiness until it names them.

## When to revisit

When EDI talks to a second external tracker, JIRA retires REST version 2, or a tool outside EDI needs a task's worked minutes.

## How we got here

- 17/10/2026: slice S6 built the tracker port, keying at intake, ticket follow-ups, hidden secrets and the fleet ledger, choosing the old harness's `task.pr_ready` over the specification's shorthand `task.ready`.
- 22/10/2026: a refused ticket choice is asked again as a new decision, since an answered decision is never rewritten ([captain-decisions](captain-decisions.md), EDI-40).
- 26/10/2026: EDI measures each task's active minutes from its timeline, shows them in `edi task show` and books them as `task.worked` at cleanup (EDI-54).
- 28/10/2026: the port gained `found`, so `edi memory stow-list` tells a ticket JIRA has nothing for from one it cannot be asked about ([primary-startup-context](primary-startup-context.md), EDI-81).
- 04/11/2026: a task queued without its key raised a ticket decision whose only option created a ticket, which neither an answer nor a drop could close; the card now offers the drop, the captain's drop word closes the decision, and `edi task key` keys a task after intake, with migration `V21__a_ticket_proposal_settles_without_a_ticket.sql` letting a proposal settle with no key (EDI-179).
- 04/11/2026: EDI's own backlog moved into GitHub issues, so the `github` tracker kind keys a project's work by its issue numbers, served by `GitHubIssuesTracker`, which never allocates a key (EDI-176).
- 06/11/2026: the Week view shows each task's active time per local day against the ticket it books on, an EDI-native task against the profile's tooling ticket, and copies a task's days as minute-exact timesheet lines in JIRA's notation, on the captain's answers to EDI-62's questions (EDI-62).
- 20/11/2026: `GET /api/week` also serves the week's cost and review yield per effort of its ship tasks ([cleanup](cleanup.md), EDI-97).
- 24/11/2026: text EDI writes to a project's tracker never carries "captain", "commander" or an internal decision or question code, on the captain's word of 9 November 2026 (EDI-237).
- 24/11/2026: a task waits on several decisions at once, so its ticket decision is the one carrying the proposal's title, and a drop goes through only when that decision is the task's only open one (EDI-87).
- 25/11/2026: the primary walks a ticket to a named state along the shortest path of a learnt workflow, and lists the tickets that disagree with the repository, with migration `V39__the_tracker_workflow_is_cached.sql` provisionally numbered (EDI-163).
- 01/12/2026: text EDI writes to a project's tracker never says "brief" either, which the vocabulary check gained with the publish guard ([publish-guard](publish-guard.md), EDI-331).
- 02/12/2026: a ticket decision another answer named was offered a close as overtaken that the ticket choice refuses, so it is never closed that way and the wake offers the key, the drop or keeping it (EDI-273).
- 03/12/2026: a merged task's story file is pushed to its JIRA ticket's description from the freshly fetched base branch, once, with its outcome in the line `edi merged` prints, on the captain's word of 12 November 2026 (EDI-264).
- 14/12/2026: the core books each keyed task's measured minutes at its accepted done and at its clean-up, on its ticket or the tooling ticket, and walks its ticket to the profile's working, ready-for-review and merged statuses as its stage moves, so neither depends on the primary or its script, on the captain's words of 2 and 3 November 2026 (EDI-161, folding in EDI-94).
- 14/12/2026: the turn report went from the chat, so a story push the tracker refused reaches the captain through the primary's reply, and the primary pushes it by hand from the wake that names it (EDI-385).
- 15/12/2026: the worked minutes left the fleet ledger and the Week view lost its copy control on the captain's word of 15 December 2026 (D188), so a double booking is impossible; a worklog's comment is the task's title alone and a title carrying internal vocabulary is refused at intake (D190); the core books only a task first dispatched after `V51__the_core_books_work_dispatched_after_it_began.sql` marked the cut-over, on the primary's answer of 15 December 2026 to EDI-161's question on the tasks open at the cut-over, from the captain's D188 word; the Week view shows the ticket the core books on, or none; and a request falling back from READY to DELIVERED is no done and books nothing (EDI-161).
- 16/12/2026: a worklog JIRA already holds with the same start minute, time spent and comment, stored before a timeout, a gateway error or a crash, is never posted again, so another task's worklog on the shared tooling ticket never stands in for it, on the primary's answer of 16 December 2026 from the captain's D188 word (EDI-161).
- 16/12/2026: a walk stopped on an outage as on a refused step, so a ticket move the follower makes would have been recorded as refused and never tried again; the walk raises it and the follower walks on from where the ticket stands in its next round, recording the refusals of the event's other updates only once none met an outage so the retry never records them twice, on the primary's answer of 16 December 2026 to EDI-161's review (EDI-161).
