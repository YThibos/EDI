# One fleet snapshot query sorts the open work, and every surface is a presenter over it

**Kind:** Design

## Context

The old harness had two overview commands, a text report and a board, each assembling the fleet state its own way, and passing that state through arguments failed once the backlog passed 133 KB.
EDI shows the fleet in the captain report, the console's sitrep page, the wake digest and the session-start digest.
Every open decision must appear in every report until it is answered (I-19), and fleet-sized data must stay small enough for any surface (I-36).

## Decision

The fleet state is one query, `FleetSnapshotQuery`, read from the store in one read transaction and never parsed from prose, reports or panes.
Each surface is a separate presenter over its `FleetSnapshot`.
The snapshot's first part, `WaitingOnTheCaptain`, holds everything that waits on the captain:

- `decisions`: every open decision in D-number order that no board in `boards` binds, whatever holds or blocks its task, each marked as stopping its worker (`OpenDecision.stopsItsWorker`) when it was raised for the open question of its task's latest worker or its task is in flight and held for a decision;
- `boards`: every listening research board with open questions or an open decision it binds, each with the open decisions it binds (`WaitingBoard.decisions`), because the captain answers those on the board ([research-boards](research-boards.md));
- `reviews`: every task READY ([task-lifecycle](task-lifecycle.md)) whose request is still open (`ReadyForReview`), until EDI sees it merged or closed, with how many steps its delivery note names for after the merge;
- `stepsAfterLanding`: every open step after the merge of a merged task (`StepAfterLandingWaiting`, from `StepsAfterLanding.open`), each with its task, from the merge's recording until the captain's tick closes it (`StepAfterLandingClosed`, [merge-following](merge-following.md)).

Then `FleetSnapshot.changing` holds, as ongoing work and outside what waits on the captain, the open request of every task DELIVERED or CHANGING (`ChangingRequest`), with why it is changing in words that name what moves, never only a pipeline step's name (`ChangingRequest.whyChanging`): for a CHANGING task the reason it was moved there ("a steer was sent", "its worker is back at work" or another status its worker reported after its done, such as "its worker is blocked", "a pipeline run started", "its head is validated again", "its request's head moved"), then "still a draft", "its checks are not green yet" while the pipeline waits on CI, "its pipeline is still at work in its review step", "its pipeline failed in its test step", or on a project whose validation is EDI's "its validation is still at work in its Review and Verify stages", "its validation failed in its Verify stage", "its validation passed at" a head other than the request's or "no validation of its head has passed yet" (`RunOfRecord.whatStillChanges`, [validations](validations.md)), "checks failing on its head", "its text refused by the publish check" while the publish check refuses its title or description ([publish-guard](publish-guard.md)), and the unacknowledged steers' numbers; a first-pass draft of a task still WORKING is in neither list.
`FleetSnapshot.comingBackOf` names the changing request of an ongoing task, so every surface lists that task under ongoing work, marked as coming back to the captain when it is ready.
`FleetSnapshot.dealtWith` (`DealtWith`) holds what no longer waits on the captain but stays on the captain's list until it is ticked: every answered decision no board binds, every board that put a question or a decision before the captain and no longer waits on him, a listening one once its round is answered and an ended or retired one, and every merged or closed request ([captains-list](captains-list.md)).

Then come `ongoing`, every task nothing holds that is WORKING or CHANGING (`TaskStage.isOngoing`), or a handed-over ship whose request is open and coming back, a draft or with checks failing or running (a `ChangingRequest` in `changing`), each an `OngoingTask` with its latest worker, its run of record ([task-lifecycle](task-lifecycle.md)) and its delivery and, when CHANGING, the reason it was moved there (`OngoingTask.whatMovedIt`); `finishing`, every task nothing holds whose work is done and that EDI still closes, each a `FinishingTask`: a delivered scout as "report ready", a handed-over ship without an open request, delivered to a local branch or copy, or whose request merged into another branch or closed, as "delivered", a MERGED task as "merged" and a LANDED one as "landed", or as "not landed" when its latest cleanup refusal names findings, shown as `edi cleanup` prints them, or else its merge left commits after the merged head, which it names (`FinishingTask.whatHasNotLanded`); every surface shows a finishing task's standing word, then the note on a request merged into another branch, then what has not landed; `parked` (every held task except one that waits only for its decision, with its D number and the open tasks it waits for, `ParkedTask.whyParked`); and `queued`, each in the store's row order, plus the tasks landed in the last seven days.
No task is both ongoing and ready for review: a READY task with its request open is only ever the latter.
`FleetSnapshot.whyChanging` gives every changing ongoing task its reason, its changing request's where it has one and the reason it was moved to CHANGING otherwise, so a task whose request was closed, or a scout back at work after its done, says why too; the sitrep page, the captain report and the session-start digest show a changing task with that reason, and the sitrep page shows it, and a finishing task that did not land, in the red of trouble ([console-look](console-look.md)).
Every surface lists the finishing tasks apart from ongoing work: the sitrep page under a Finishing head below its Ongoing list (`ConsoleSitrep.Finishing`), the captain report in a FINISHING section after ONGOING, and the session-start digest in its Finishing lines after its Ongoing lines.
EDI keeps observing the pipeline of every task a worker still serves, before and after its done (`ObservePipelines`), so a run started after the done is recorded and a run is seen to finish.
A handed-over request's latest run still changes it (`PipelineRun.stillChanges`), and so keeps it out of READY, while that run runs, unless its only running step is the CI watch on checks the pipeline has seen pass (`PipelineRun.checksPassed`).
The pipeline's last step keeps watching CI after the checks pass, until the request merges, and re-arms each time the base advances, so a request whose checks passed reads as ready while that watch runs; it reads as changing again when the watch sees CI on the head fail or pend again, starts a fix, or pushes a new head.
Once a run has ended it no longer changes the request, whatever its CI step ended in: passed, failed, cancelled, interrupted, handed off, or skipped on a project whose CI does not run ([pipeline-steps](pipeline-steps.md)).
The one exception is a run that failed in a step of its own, such as its review or its tests: `AxiStatus` reads the first row of the run's `steps` table that neither completed nor was skipped as the step it stopped in (`PipelineRun.step`), and a run that ended short of completion in any step but `ci` keeps the request changing, "its pipeline failed in its test step", until a later run passes it or the forge shows passed checks on the request's head (`Delivery.checks`).
A run whose own step was ended by a shutdown, crash or restart of the pipeline's service, which `AxiStatus` reads from the run's `error` line (`PipelineRun.stoppedByThePipelineService`), failed through no fault of the request and does not hold it.
A handed-over request whose head the forge shows with failed checks reads as changing, "checks failing on its head", whatever its last run did, so CI that turns red after the done and that the pipeline's watch gave up fixing holds the merge; checks the forge shows as pending, or no checks at all, hold nothing once no run watches them (`HeadChecks`: passed, failed or undecided).
The forge adapters read those checks with every view of the request ([forge-adapters](forge-adapters.md)), and the open drafts' watch keeps them current ([merge-following](merge-following.md)).
EDI keeps the request's draft flag as the forge shows it ([merge-following](merge-following.md)), so a request marked ready for review is seen out of draft.
Every surface names the target of a request that is not the base, as `targets <branch>, not the base: merging it does not land the work`, on its review or changing line and on its ongoing task, and notes a task whose request merged into another branch with `its request merged into <branch>, so the work did not land through its own request; once <branch> lands on the base and its worker is stopped, edi cleanup <task> retires it` (`WaitingWords`, [merge-following](merge-following.md)): a handed-over ship so merged is finishing, as "delivered", with that note on the sitrep page's Finishing row, not in red unless something has not landed, in the captain report's FINISHING section and the session-start digest's Finishing lines.
Every surface shows a changing request under ongoing work as "changing, back to you when it is ready" with why, never as ready for review and never among what needs the captain; the sitrep page badges its ongoing task `changing` in place of its worker's state.
`WaitingOnTheCaptain.count` counts each decision, review, board and open step after a merge once, a board together with every decision it binds as one, because the captain answers them in one place; a board that only binds decisions names no question count.
The sitrep page counts the same way and lists a decision as an entry of its own only when no board on the page binds it, so its list never shows a D number twice.
The snapshot is quiet only when nothing waits on the captain and nothing is ongoing or finishing.
A worker status of `needs-decision` or `blocked` is addressed to the primary (`StatusReport.isForThePrimary`), so the sitrep page shows its task as `with EDI` rather than waiting on the captain, and the acknowledged steer that resolves it settles it (`Worker.settledBy`, [steering](steering.md)).
`WaitingOnTheCaptain.workerQuestions` carries each such open question of an in-flight task's current worker with how long it has waited, outside `count`, until a steer that resolves its key is sent, acknowledged or not (`FleetSnapshotQuery`), so the sitrep shows it in the decision zone as waiting on EDI, and the sitrep page shows the question under its task's row in Ongoing or Finishing with how long it has waited, so a question of a worker whose task is finishing never vanishes from the page ([captain-report](captain-report.md)).
`WaitingOnTheCaptain.errorStopped` carries each in-flight task whose current worker is stopped on an error, with how long it has been stopped, outside `count`, and `FleetSnapshot.running` is `ongoing` without those tasks, so the captain report shows such a worker as a failure that needs EDI rather than as running work ([supervision](supervision.md)).
The sitrep page reads one document, `edi-sitrep.v1`, from `SitrepConsolePresenter`: the decisions with what each stops, the boards, the reviews with the steps after their merge, the open steps after a merge, what is dealt with and waits for its tick, the usage-limit stop, at most ten landed and twenty charted tasks with their totals, the machine, the address word, the zone and the presence, so a 2 MB backlog gives a document of a few kilobytes.
Each ongoing task (`ConsoleSitrep.Ongoing`) carries its work key from its intake as its own `key` field, null for an unkeyed task, and a title with a leading copy of that key taken off, together with the separator after it (spaces, a colon, a bar or a dash); the key counts as leading only when it ends where the title's word ends, so `EDI-31` never takes the start off a title beginning with `EDI-310`, and the match ignores case.
The console's `OngoingList` shows the key first in the mono face and the ion colour, then the title, and an unkeyed task shows its title alone, with no placeholder.
The sitrep draws the snapshot alone, with nothing recorded by the primary's turn ([captain-report](captain-report.md)).

## Why

One query keeps every surface consistent, separate presenters keep each format testable on its own, and large data travels through standard input and HTTP bodies, never arguments.
A work key in its own field lets the page style it apart from the title, and taking a leading copy off the title in the core means the key is never shown twice, whatever the console does.
The captain finds everything that needs them in one place on every surface, and no surface says "nothing open" while something waits.
A done reported inside a turn can run ahead of a steer that arrives only when the turn ends, a pipeline still running can push after the done, and a worker back at work after a steer changes the request again, so a request is ready only once its done stands and nothing still changes it.
The worker marks its request ready for review only on green checks, or on a passed local validation where CI does not run, and EDI accepts its done only with the request at its last commit, so a run that ended without a CI result says nothing against the request; a step of the run's own that failed does, until a later run or the forge's checks outweigh it, unless the pipeline's service stopping ended that step.
Failed checks on the head say something about the work, so they hold; this follows from the captain's answer to D131, which keeps ready meaning checked while dropping holds that say nothing about the work, and pending checks that no run watches would otherwise hold for ever.

## Alternatives rejected

- A separate query or overview command per surface - duplicated state assembly, the old arrangement, and two views that can disagree.
- Sorting in each presenter - the console, the brief and the report would drift apart.
- Keeping a blocked task's decision only under PARKED - the captain then misses it.
- Leaving a board's decision among the cards - the captain reads its full card in the report beside the board he answers it on.
- Each presenter working out which decisions a board binds - the report, the console and the briefs would drift apart.
- Gluing the work key into the ongoing title in the core - the page could no longer style the key, and every other surface reading the title would inherit the prefix.
- Leaving the work key out when the title already starts with it - the same task would show its key styled or unstyled depending on how it was titled.
- A work key on every block of the sitrep page - the captain asked for the Ongoing block only.
- Keeping a changing request in the zone as "Changing, hold the merge" - it does not need the captain yet, and listed beside what does it made the page say the opposite of what the captain may act on; under ongoing work, marked as coming back, it still warns him off the merge.
- Holding a request whose last run ended without passed checks - a project without CI, a head that skips CI and a watch ended by a restart never produce them, so finished requests read as "hold the merge" for days.
- Reading every ended run as ready - a run that failed its own review or tests after the done would pass for a finished request.
- Reading a run that ended in its `ci` step as ready whatever the forge shows - CI that turned red after the done would pass for a finished request.
- Holding pending checks as well as failed ones - checks that stay pending with no run watching them would hold the request for ever.
- Holding on a cancelled check - cancelling a check says nothing about the work, the same reason a stop of the pipeline's service holds nothing.
- Holding only on the checks the forge requires - the views the adapters read do not say which checks are required.
- Ongoing as every in-flight task nothing holds - a finished scout and a merged request whose cleanup was refused read as work underway, and a ready request was listed twice.
- A handed-over ship not ready for review as ongoing - a delivery to a local branch or copy, or a request merged into another branch, has no work underway, yet read as ongoing until it was cleaned up.
- A changing task in the calm ion blue - changing means hold off the merge, which is trouble for the captain, so it takes the colour of trouble.

## Consequences

- Good: a new surface is a new presenter, not a new query, and the classification is tested against a real store in milliseconds.
- Bad: the snapshot must carry everything any presenter needs, so its read touches the worker, pipeline, delivery and board stores, and a blocked task's decision appears both in the zone and under PARKED.
- Bad: an ongoing title on the sitrep page can differ from the stored title by its leading key.

## When to revisit

When a presenter needs data the snapshot cannot carry cheaply, the work board needs the full queue, something else starts waiting on the captain, or another block of the sitrep page should show work keys.

## How we got here

- 15/10/2026: the specification made the fleet state one query; slice S2 sorted the open work into decisions, ongoing, parked and queued for the captain report.
- 17/10/2026: slice S7 added ongoing work's worker and pipeline, landed work and recent answers for the console's sitrep page.
- 21/10/2026: a shadow run showed a blocked task's decision only under PARKED while the zone said nothing was open, and boards and ready requests not shown at all; everything that waits on the captain moved into one part of the snapshot, and a worker's question to the primary stopped looking like one to the captain.
- 23/10/2026: the captain could not tell which key a running task books on, so each ongoing task on the sitrep page leads with its work key (EDI-44).
- 26/10/2026: the report printed a scout's board decisions with their full cards beside the board the captain answers them on, so a waiting board carries the open decisions it binds and every surface shows each under its board (EDI-51).
- 26/10/2026: a request was merged while a steer its worker had not yet received was still changing it, so a handed-over request shows as changing, not ready, while its pipeline runs, a steer waits unacknowledged or its worker is back at work after an accepted done (EDI-53).
- 03/11/2026: a worker's question to the primary showed only as an ongoing task's `with EDI`, so it went unseen for an hour; the open questions joined the decision zone as waiting on EDI (EDI-154).
- 09/11/2026: every finished request read as changing for up to an hour while its pipeline only watched its green CI for the merge, so the captain either waited or merged past the sitrep; a CI watch on passed checks no longer counts as changing the request, a handed-off or interrupted run counts as ended, a run that ended without passed checks is read again until it no longer changes the request, and a request reads as ready only out of draft on passed checks (EDI-238).
- 12/11/2026: a run started after a done went unrecorded, so EDI observes a served task's pipeline whatever its worker reported (EDI-85).
- 13/11/2026: the primary records its turn's items with `edi turn` as they happen, and the reports merge them with the snapshot in place of the turn document given to `edi report` (EDI-269).
- 13/11/2026: two open decisions, each bound to its own board, were counted as four and the sitrep page showed a bound decision again as a card of its own, so a board and the decisions it binds count as one and the page deals no card for a decision a board binds (EDI-274).
- 16/11/2026: the turn report listed as waiting on EDI worker questions the primary had already answered in the same turn, so a question stops waiting once its resolving steer is sent, not only once it is acknowledged (EDI-292).
- 17/11/2026: a finished request on a repository that runs no merge request pipeline read "Changing, hold the merge: pipeline cancelled without passed checks" for two days, so an ended run holds a handed-over request only when it failed in a step of its own, not through a stop of the pipeline's service, and the forge shows no passed checks on its head (EDI-265, D131).
- 18/11/2026: a run that ended in its `ci` step on red checks would have read as ready, so failed checks the forge shows on a handed-over request's head hold it, following from the answer to D131 (EDI-265).
- 24/11/2026: a request that targets another branch than the base names its target on every surface, and a request merged into another branch shows as not landed through its own request, naming `edi cleanup` as the next step (EDI-244).
- 24/11/2026: the captain decides from the sitrep page alone, so a changing request moved out of what waits on the captain into ongoing work, marked as coming back when it is ready, on every surface; the snapshot marks the decision that stops a worker and carries what is dealt with until the captain ticks it, in place of the answers of the last 24 hours (EDI-330).
- 25/11/2026: on 2 November three ready requests read "Changing, hold the merge (pipeline ci)" for over an hour while the pipeline only watched them, and the captain merged one believing the warning was noise, so ready for review is the stored READY stage, a changing request is a DELIVERED or CHANGING task's, and why it changes names what moves, never only a pipeline step's name (EDI-86, EDI-157).
- 01/12/2026: a request whose text the pipeline's agent rewrote after the done with an attribution line still read as ready, so the stored READY stage needs a text the publish check passes, and a request whose text it refuses reads as changing (EDI-331).
- 02/12/2026: three of nine tasks listed as ongoing at one moment were not, two finished scouts and a merged request whose cleanup was refused, so ongoing reads the stage, WORKING and CHANGING and a handed-over ship whose request is open and coming back; a delivered scout reads "report ready", a handed-over ship without an open request "delivered", and a merged or landed task finishing, naming what has not landed, on every surface the return brief included, and every changing task shows in red with its reason (EDI-65).
- 02/12/2026: a worker still serving a merged task asked EDI a question that the sitrep page drew nowhere, because only ongoing rows carried questions, so the page shows a worker's question under its task's row in Finishing too (EDI-65).
- 03/12/2026: a merged change's step for a test server was recorded without being read out, so each open step after a merge waits on the captain as a part of its own, counted once, until he ticks it (EDI-267).
- 07/12/2026: on a project whose validation is EDI's, a changing request names what its validation of record still does (EDI-149).
- 07/12/2026: an ongoing task carries its run of record (`OngoingTask.runOfRecord`), so on a project whose validation is EDI's the sitrep's activity reads "validation" and its stages at work, as it reads "pipeline" and its step elsewhere (EDI-149).
- 14/12/2026: the turn report and the return brief went from the chat, so `WaitingOnTheCaptain.changingAgain` went with the hold-the-merge line it fed, and a worker question is no longer marked escalated (EDI-385).
- 15/12/2026: the captain answered D187, so `edi turn` went and the sitrep draws the snapshot alone (EDI-385).
