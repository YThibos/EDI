# A task moves through one stored stage at a time, the reasons it waits are a set beside the stage, and its worker's condition is a machine of its own

**Kind:** Design

## Context

A task's place in its life is worked out each time from four enums, two hold records, about twelve timestamps across nine tables and a derived worker health ([store](store.md), [fleet-snapshot](fleet-snapshot.md)).
`TaskState` knows only queued, in flight, done and dropped, and done means cleaned up, so everything between a dispatch and a cleanup is inferred from the latest worker's done check, the delivery row, the latest pipeline run and the hold.
Four defects in one week came from checks that each read one of those and ignored the rest: a done accepted while a steer waited unread and a pipeline ran, after which the captain merged a head without the steer's commit; an answer to a finished scout's decision that put it back under Ongoing; a squash merge whose cleanup depended on the base not changing the same lines again; and a request shown ready for review while its pipeline still ran.
A task can wait on the captain, be parked for the night and have a dead worker at the same time, so these are three questions, not one.

## Decision

`domain/task/TaskStage` holds where a task is in its life: QUEUED, WORKING, DELIVERED, CHANGING, READY, MERGED, LANDED, RETIRED and DROPPED, stored in `task.stage`.
`domain/task/StageTransitions` is the only place a stage changes: `move` takes the stage and a `StageTrigger` carrying the facts its guard reads, and either refuses, naming every gap, or returns the `StageChange` a `StageChanged` event is to record, with the stage before and after and the reason.

| From | To | Trigger | Guard |
|---|---|---|---|
| QUEUED | WORKING | `edi dispatch`, or a plan dispatching its next slice (`Dispatch`) | not a captain item, no hold, every wait met ([plans](plans.md)), the project's and the plan's capacity free |
| QUEUED (a ship) | WORKING | `edi task take` on the captain's `do-it-yourself` word (`TakenByThePrimary`, [do-it-yourself](do-it-yourself.md)) | no hold, every wait met, one project that EDI does not validate, no live worker; the primary changes its isolated copy alone |
| WORKING, CHANGING | DELIVERED | the worker's `edi status done` (`DoneReported`) | the copy is clean, no SNAPSHOT is added, no message waits unacknowledged, the run of record holds no done; a ship's request is open at the copy's head, draft or not, does not conflict with its target, and has no check failing on its head, or is merged; a scout's `report.md` exists |
| WORKING, CHANGING (a task the primary took) | DELIVERED | `edi task finish` (`FinishedByThePrimary`) | the done claims a worker's done must meet |
| DELIVERED | READY | the core, observing the forge (`ForgeObserved`) | a ship's request, out of draft, its run of record passed, no check failing on its head, its head is the delivered head, and the publish check passes its text |
| READY | DELIVERED | the core, observing the forge (`ForgeObserved`) | the request no longer passes the guard into READY |
| DELIVERED, READY | CHANGING | the core: a steer is sent, a validation of record starts, the worker reports any status but done, the request's head or the base moves, or the request is closed (`Change`, `ChangeCause`) | none |
| WORKING, DELIVERED, CHANGING, READY | MERGED | the core following the forge, or `edi merged` (`RequestMerged`) | the forge reports the request merged into the base branch; the merged head is recorded, with the commits after it |
| MERGED | LANDED | the core (`LandingObserved`) | the commit the merge landed is in the base and no commit follows the merged head; a commit after it keeps the task MERGED and is named |
| LANDED | RETIRED | the core's cleanup, retried each delivery round until it holds (`CleanUp`) | the copy, branch, workers and boards are retired (`Leftover`) |
| DELIVERED (a scout) | RETIRED | `edi cleanup`, or the core once the scout is promoted or the captain's answer authorised its promotion (`CleanUp`) | the report exists, and the copy, branch, workers and boards are retired |
| QUEUED (a captain item) | RETIRED | the answer to its decision, or `edi release` once one is answered (`CaptainItemAnswered`) | its question is answered and nothing else holds it |
| any but RETIRED and DROPPED | DROPPED | `edi task drop` (`Drop`) | the captain's word, and the work landed unless discarding it is part of that word |

A task's run of record is the run its stage reads (`RunOfRecord`, `RunsOfRecord`): the latest validation of record of the task ([validations](validations.md)).
A validation is at work while it runs, and keeps a request out of READY until it passed at the request's head, which is the head its Publish stage pushed (`Validation.stillChanges`); a validation left in shadow before every project moved to EDI is never a run of record.
The READY guard names what the run of record still holds in its own words (`RunOfRecord.whatHoldsTheReview`): what its validation still does, such as "its validation failed in its Checks stage" or "no validation of its head has passed yet", in the refusal and in the reason a READY task is moved back for.
A `draft-review` ship with no validation of record yet reads as not passed, never as passed (`NoValidationYet`): it keeps the request out of READY, so a task delivered through an external pipeline before every project moved to EDI waits for a validation of its head, and it holds the done until `edi validate` passes, while it is not at work, so its worker is judged as usual.
Dependants and plan slices wait on a named stage of another task, MERGED or LANDED (`Wait`, `AwaitedStage`): a blocker named with `--blocked-by` until it has landed, and a slice as its plan names ([plans](plans.md)).
`domain/task/Holds` is the set of reasons a task waits, beside its stage and never changing it: each open decision (`Hold.OpenDecision`), a deferral, an approval, a wait on someone outside (`Hold.OutsideWait`), an outage entry and, once parking for the night exists, a night's park.
A hold added never replaces another, a hold of each kind is held once (a decision once per number), an answer removes only its own decision, and a decision is released only by its answer.
`Task.holds` carries the set and `task_hold` stores it, one row per hold with its kind, its decision or outage entry number, the outside party it waits on, why it holds, until when and since when; a decision's row references its decision, so no task waits on a decision that does not exist.
`edi hold` adds a deferral or an approval (`Hold.setByTheCaptain`), or with `--kind outside --on <party>` a wait on a named person or team outside, which lasts until the captain's word (`Hold.outside`), `edi release` releases every hold but the open decisions, and the outage hold list adds and removes only its own entry's hold (`Hold.Outage`), whatever else holds the task.
A captain item is retired once its question is answered and nothing else holds it, whichever comes last: by the answer that leaves it holding nothing, or by the release that frees it after its answer.
`WorkerHealth` stays the worker's own condition, derived from the worker row as today; a stage transition may read it, but it is never a stage.
`FleetSnapshotQuery` reads the stage and the holds instead of combining the done check, the delivery and the run: Ongoing is WORKING and CHANGING (`TaskStage.isOngoing`), with a handed-over ship whose request is open and coming back, ready for review is READY with its request open, "report ready" is a delivered scout, "delivered" a handed-over ship without an open request, and a MERGED task with a commit not landed shows in red with the commit named ([fleet-snapshot](fleet-snapshot.md)).
A merge with commits after the merged head, whatever the stage before it (`StageChange.raisesAFollowUpDecision`), raises one decision on the task naming those commits, unless another decision or hold is on the task ([merge-following](merge-following.md)): deliver them through a follow-up task on a new branch, or discard them, both options authorising `discard-work`.
The stored stage is the one answer: `TaskState` (queued, in flight, done, dropped) is only its coarse projection (`TaskStage.state`) for the readers that still ask it.
Every application service that changes a task's stage moves it through `StageTransitions` and `TaskStages`, which records a `StageChanged` event with the stage before and after, the reason and any commit not landed, and `edi task show` prints the stages a task reached.
`V26__the_stage_is_stored.sql` derived the stage of every task once from the facts stored before it, with a `StageDerived` event for each task in flight: merged when its request was merged, naming as not landed the heads its pipeline runs reached after the merged head; delivered when its latest worker's done stands; changing when an earlier done no longer does; working otherwise.
A ship cleaned up without a followed merge, such as one delivered to the captain's checkout, is recorded merged at the branch head that landed before it becomes landed.
`DoneClaims` gathers what a done claims into `DoneReported`: the copy's uncommitted paths, the SNAPSHOT versions the branch adds, the messages waiting unacknowledged, what of the run of record still holds the done in its own words (`RunOfRecord.whatHoldsTheDone`), "its validation is still running" or "no validation of record has passed yet: run `edi validate`", and the ship's request or report gaps or the scout's report.
The gap of a done without a request says that `edi validate` opens it as a draft once its validation passes, and never names `edi deliver` or the pipeline.
`StageTransitions.deliveryGapsOf` names the gaps, so the done the claims refuse and the move the stage refuses are one rule.
`HandoverStages.delivered` reads the waiting messages again inside the transaction that moves the task to DELIVERED, so a steer stored while the other claims were gathered refuses the move.
A mechanical worker's done check gathers the done's claims before its verify build, and a gap the guard names refuses the mechanical change as a change beyond its brief is refused, handing it to an implementation worker; otherwise the build runs.
Each trigger into CHANGING fires where EDI sees it: `SteerWorker` on a steer it stores, `StartValidation` on a validation of record it starts, with the reason "its head is validated again", `RecordStatus` on the worker reporting any status but done, `RequestStages` on an open request whose head is no longer the delivered head, `FollowMerges` on a request it sees closed, and `BaseMoves` on every other DELIVERED or READY task with an open request on the same base when `FollowMerges` follows a merge into it; `BaseMoves` also steers a CHANGING task with such a request, which keeps its stage.
When the core moves a DELIVERED or READY task to CHANGING without its worker, because its request's head moved or its request was closed, it steers the task's serving worker once for that move through `SteerWorker.changedWithoutItsWorker`, telling it to check its request and report done again once it holds.
A validation of record starts only from its worker's own `edi validate`, so the move it makes steers nobody.
The core's own carry-on steer after a missed stop (`NoticeMissedStops`, `SteerWorker.carryOn`) is not a trigger and never moves a task to CHANGING; a decision's answer carried to its worker still is.
A status after an accepted done names what the worker reported (`ChangeCause.ofItsWorkerReporting`): "its worker is back at work" for working or resolved, "its worker reported failed", "its worker is blocked", "its worker asks a question" or "its worker paused"; the way back is still only its next done.
The base moving steers differently from the other changes: `SteerWorker.baseMovedUnder` names the merged request and its target, and tells the worker to merge that branch into its own with a merge commit whose subject starts with the work key, never a rebase, to validate again and to report done again, so each merge sends each DELIVERED, READY or CHANGING task with an open request on the moved base one steer, and two merges in a row send two, whether or not the worker reported done between them; a merge whose landed commit BaseSync already steered the task about leaves it where it is and steers it no more ([validation-fix-loop](validation-fix-loop.md)).
The moves and their steers are stored in one transaction after the one that records the merge, and only a merge recorded for the first time runs them, so a merge seen again steers nobody again; a delivery round records all the merges it sees before it runs the moves of any, so no task whose own request merged in that round is steered.
The delivered head is the request's head at the accepted done, which the delivery guard made the copy's head; the request keeps it (`Delivery.deliveredHead`, `delivery.delivered_head`), so any commit pushed after the done shows as the request's head moving (`Delivery.movedPastItsDeliveredHead`).
`V40__a_request_keeps_its_delivered_head.sql` moved every DELIVERED or READY task holding an unacknowledged message, or whose latest worker had withdrawn its done with a later status other than done, to CHANGING, with a `StageChanged` event saying a steer was sent or naming that status as the live trigger does, and no delivered head, and took the head of every other DELIVERED or READY task's open request as its delivered head.
Every accepted done, and nothing else, writes the delivered head from its claimed request's head, in the transaction that moves the task to DELIVERED or, for a re-done of a task already DELIVERED or READY, that records the done (`HandoverStages.delivered`, `DeliveryStore.saveDeliveredHead`).
The accepted done's follow writes the same head again once it finds or records the request (`FollowMerges.followTheAcceptedRequest`, `DeliveryRecords.deliveredAt`), so a request first recorded by another path after the done still holds it.
Recording or observing the request keeps it, and `RequestStages` judges the delivery as stored, so a watch that read the request before the done neither wipes the head nor sees a re-done short of it.
`RequestStages` reads the forge each time the core observes a delivered or ready task's open request, at the done, when a validation of record starts and in the open drafts' watch: it moves a DELIVERED task to READY once the guard holds, and a READY task back to DELIVERED once it no longer does, such as when the checks on its head turn red or a validation of its head starts again, so READY means safe to merge for as long as the core can see.
A validation that has not passed at the request's head, failed checks on the head, or a title or description the publish check refuses keep a delivered request out of READY (`Validation.stillChanges`, `Delivery.checksFailed`, `Delivery.textRefused`, [fleet-snapshot](fleet-snapshot.md), [publish-guard](publish-guard.md)).

## Why

Each question has one answer in one place: the stage says where the work is, the holds say why it waits, the worker's health says how its process is.
A guard that reads the stage and the facts its trigger carries cannot forget a field it was never told to read, and each of the four defects becomes one transition test.
Before V40 a steer or a status after an accepted done left its task DELIVERED, so the head such a task's request holds was never verified by a done; moving it to CHANGING keeps that head out of READY until its worker reports done again.
A mechanical worker is never asked to fix its own change, so a mechanical done whose claims fail at its check is refused before a build that would be wasted, and the refusal is recorded instead of a check that fails again every round.
What the sitrep calls ready is ready, and "Changing" means hold off, in the captain's standing words of 04/11/2026, so a worker that reports failed, blocked, a question or a pause after its done has withdrawn it as surely as one back at work.
A core-made change leaves the worker idle since its done, so without a steer the task would read "hold the merge" with nobody working on it; one steer per move hands it back, and the carry-on steer is exempt because it changes nothing in the work.
Recording every transition as an event gives the timeline, active time and the report's "since you last looked" one source.

## Alternatives rejected

- One flat list of states that includes held, parked, stopped and dead - it needs a state for every combination, such as delivered and parked with a dead worker.
- Keeping today's fields and fixing each defect where it appeared - every new zone or guard would again combine the fields in its own way.
- Computing the stage on demand from today's fields - transitions would still have no single owner, and nothing would record when the stage changed.

## Consequences

- Good: the sitrep page, the boxed report, the digest and `edi task show` agree, because they read one stored stage.
- Good: a merge can never be presented as safe while the work is changing.
- Bad: every application service that changed a task's state now goes through `StageTransitions`, and a migration derives the stage of every open task once.
- Bad: the core keeps observing validations and request heads after a done, which costs one forge call per delivered task per round.

## When to revisit

When a delivery mode appears whose work is neither merged nor reported, or when a task needs two deliveries at once.

## How we got here

- 26/10/2026: the EDI-74 scout traced four defects of week one to state inferred from several fields, and proposed the stages, the holds as a set and the worker's own machine; the captain chose it as D43.
- 27/10/2026: `TaskStage`, `StageTransitions` and `Holds` entered the domain with the transition table and the four defects as tests, and a captain item's answer became its own transition to RETIRED, since a captain item never gets a worker (EDI-84).
- 27/10/2026: the captain widened Q6 A so a merge while the task was still working also asks: any merge with commits after the merged head raises the follow-up decision, whatever the stage before it (EDI-84).
- 12/11/2026: `task.stage` replaced `task.state`, derived once for every task; every service moved it through `StageTransitions` with a `StageChanged` event, and `ObservePipelines` and `FollowMerges` kept observing a delivered task's runs, head and draft flag (EDI-85).
- 13/11/2026: waits read the stages: a blocker is waited for until it has landed and a plan's slice as its plan names, and the QUEUED to WORKING guard cites the `plans` record (EDI-88).
- 24/11/2026: only a merge into the base branch moves a task to MERGED, so a request merged into a slice branch keeps its task in flight ([merge-following](merge-following.md), EDI-244).
- 24/11/2026: MERGED to LANDED counts every commit up to the merged head as landed however the forge merged it, a merge with commits after its head raises the follow-up decision, and the core retries a refused clean-up every round; a follow-up after a merge is a new task, since EDI follows one request per task ([cleanup](cleanup.md), EDI-70).
- 24/11/2026: `Holds` replaced the single `captain_hold` row: `V38__the_reasons_a_task_waits_are_a_set.sql` moved every hold into `task_hold`, gave each open decision of an open task its own hold and the outage hold its own kind instead of an approval recognised by its reason, so a decision no longer overwrites a deferral and an answer releases only its own decision (EDI-87).
- 24/11/2026: `edi release` retires an answered captain item it leaves holding nothing, as the answer does, so a captain item deferred before its answer is not left queued for good (EDI-87).
- 25/11/2026: the delivery guard reads the copy, the inbox and the running pipeline run in place of the claims checked beside it, the triggers into CHANGING fire where EDI sees them, READY is entered only from the forge's view, and a READY request the forge no longer shows ready goes back to DELIVERED, so a request is never shown safe to merge while it changes or its checks fail (EDI-86, folding in EDI-157).
- 25/11/2026: the captain chose that V40 moves a delivered or ready task with a waiting steer to CHANGING, that a mechanical done check gathers the claims before its build and refuses on their gaps, and that the core steers the worker once after a change it makes, the carry-on steer exempt and the base moving left to EDI-67 (EDI-86).
- 01/12/2026: the captain chose that any status a worker reports after an accepted done other than done itself moves its task to CHANGING with a reason named after the status, not only working, and that V40 moves a delivered or ready task whose worker had already withdrawn its done the same way (EDI-86).
- 01/12/2026: a request's text the pipeline's agent rewrote after the done with an attribution line would still have read as safe to merge, so READY also needs a text the publish check passes, read again whenever the request's head or text changes (EDI-331).
- 02/12/2026: a followed merge into the base moves every other DELIVERED or READY task with an open request on that base to CHANGING, steers it and every CHANGING task with such a request once to merge the base and re-run its pipeline, which closes the base-moved trigger EDI-86 left open (EDI-67).
- 02/12/2026: the page, the report and the digest read the stage: a delivered scout is "report ready" and no longer comes back under Ongoing once its decision is answered, and a merged task names the work that has not landed (EDI-65).
- 02/12/2026: the base-moved steer names the work key its merge commit's subject starts with, and a followed merge of a move BaseSync already steered a task about neither moves nor steers it again (EDI-146).
- 03/12/2026: the core retires finished work itself, with a reason on the stage change, and a ship delivered to the captain's checkout or by report passes through MERGED and LANDED to RETIRED the same way once its delivery is confirmed, and a scout that raised no decision, or whose answers authorised no promotion, and was never promoted stays DELIVERED, shown as report ready, until the captain promotes, drops or cleans it up (EDI-156, [cleanup](cleanup.md)).
- 07/12/2026: on a project set to `edi`, the latest validation of record is the task's run of record, so starting one on a delivered or ready task moves it to CHANGING because its head is validated again, a done is refused while it runs, and READY needs its pass at the request's head, while a shadow validation moves nothing (EDI-149).
- 07/12/2026: on a project set to `edi`, a `draft-review` ship with no validation of record reads as not passed, so READY waits for a validation at the request's head and the done is held until `edi validate` passes, and the done's refusals speak of the validation, never of the pipeline or `edi deliver` (EDI-149).
- 07/12/2026: the READY guard takes its gap from the run of record, so where EDI validates a request held back or moved out of READY names what its validation still does, never a pipeline run (EDI-149).
- 14/12/2026: a ship's done is refused while the forge shows its open request conflicting with its target or a check failing on its head, a merged request being judged as before since no new commit could mend it, which `MergeRequestView.gapsAsTheHandOverOf` names, while a draft is still delivered and out of draft with green checks stays the guard into READY (EDI-161).
- 21/12/2026: the primary takes a queued ship on the captain's `do-it-yourself` word with `edi task take` and hands it over with `edi task finish`, which moves it as a worker's done would, and once the captain's word is no longer in the primary session `edi dispatch` hands the task the primary took, in whatever stage it is, to a worker in its isolated copy (EDI-433).
- 22/12/2026: a task can wait on a named person or team outside, a hold of kind `outside` whose party `V54__a_task_waits_on_someone_outside.sql` stores in `task_hold`, so the board names whom it waits on from the store and never from the hold's free text (EDI-276).
- 29/12/2026: no-mistakes was removed, so a task's run of record is always its latest validation of record, no pipeline run moves a task to CHANGING, and `ObservePipelines` no longer reads a run at the done (EDI-350).
