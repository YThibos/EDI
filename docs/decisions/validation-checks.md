# A published validation reads its request's checks and mergeability in each delivery round, sends a failing check or a conflict back to the worker, and ends with EDI's ready mark

**Kind:** Design

## Context

A validation of a `draft-review` ship of a project with a forge ends with its Publish stage, which pushes the validated head and opens or updates the draft ([validation-publish](validation-publish.md)).
No-mistakes then watched CI with a monitor in its daemon, which ended with the daemon on a restart, rebased an open request when its base moved into a conflict, and waited on CI jobs that never started ([pipeline-steps](pipeline-steps.md)).
The plan in `docs/research/EDI-105-validation-pipeline.md` brings that watch into EDI's own pipeline as its fifth slice, the `Checks` stage, and the captain chose EDI, not the worker, to mark a request ready for review once its checks pass, or once Verify and Publish pass on a project whose CI does not run.
EDI already views every open request in its delivery round and keeps the checks the forge shows on its head ([merge-following](merge-following.md)), and a task enters READY only from that view of the forge ([task-lifecycle](task-lifecycle.md)).

## Decision

Once the Publish stage of a validation passed, `Validation.afterAStageFinished` starts its `Checks` stage, so a validation that publishes passes only once its request is ready for review.
`DeliveryRound` asks `ChecksStage` to read every validation whose Checks stage runs right after `FollowMerges` has viewed the open requests, every `edi.delivery.drafts`, and `ChecksStage` reads the task's stored `Delivery`, never the forge: the checks on its head (`HeadChecks`) and, new with this stage, its mergeability (`Mergeability`), which the forge's view now carries (`MergeRequestView.mergeability`, [forge-adapters](forge-adapters.md)) and `V49__edi_reads_a_published_requests_checks.sql` keeps in `delivery.mergeability`.
A validation whose task is closed, dropped or retired, ends its Checks stage as one that could not run, with a note naming the task's stage, before its stored request is judged or the forge is called, so only requests of tasks in flight are judged, the same ones `FollowMerges` views.
`ChecksVerdict` judges the stored request against the validated head, which is the head Publish pushed:

- a request no longer open ends the stage as one that could not run, with a note naming its state;
- a request whose head is another commit, whose checks are still running, or whose mergeability the forge has not computed is read again in the next round, until the stage's longest wait is over;
- a request that conflicts with its target fails the stage;
- a request whose checks failed fails the stage, but only where the project's CI runs (`ciRuns`);
- a request whose pipeline the forge reports as skipped (`HeadChecks.SKIPPED`: a skipped head pipeline on GitLab, every check skipped on GitHub) counts as passed on a project whose entry sets `skippedPipelinePasses: true`, and fails the stage with a finding that says so on any other;
- a request that is otherwise ready but carries none of the project's `releaseLabels` fails the stage with a finding naming them, so it is never marked ready without one (`Finding.ofAMissingReleaseLabel`);
- a request that merges cleanly, with every check passed where the project's CI runs, is ready for review.

The stage ends within `edi.validation.longest-wait-for-checks`, two hours, counted from the finish of the Publish stage in the task's timeline (`EventLog.finishOf`), so a core restart does not start the wait again.
Each round judges the request first, and only a stage that still waits after that time fails, with a `fix` finding naming what it waited for: the published head, the checks, the mergeability, a conflict the target's tip does not explain, or a reading that keeps failing, with its cause (`Finding.ofAWaitThatRanOut`).
The worker is told of a skipped pipeline, a missing label or a wait that ran out by a steer that moves its task to CHANGING (`SteerWorker.requestHeldBack`).

Where the project's CI does not run, no check is read and no CI finding is raised, so the request is ready once Verify and Publish passed and the forge shows it mergeable.
A failing check becomes a `fix` finding naming the request and the head (`Finding.ofFailingChecks`), and the worker is told by a steer that moves its task to CHANGING to fix it with a commit on top and validate again (`SteerWorker.checksFailOn`).
A conflict becomes a `fix` finding naming where the target is (`Finding.ofAConflictWithTheTarget`), and the worker gets the base-moved steer of the fix loop, once per move of the target, to merge the target with a merge commit (`TargetMoves`, [validation-fix-loop](validation-fix-loop.md)).
A conflict the forge shows while the validated head already holds the target's tip is a stale reading, read again in the next round until the longest wait is over.
The Checks stage takes no answer (`StageName.whyItTakesNoAnswer`): the next validated and published head answers it, and nothing rebases or forces the branch.
A request ready for review is marked ready on the forge first, when it is still a draft, through `Forge.markReady` (`gh pr ready`, or `glab mr update --ready`), then the stage passes, and the validation with it, and `FollowMerges.followTheRequestOf` views the request again, so the READY guard of the task's stage reads the forge's own view of the undrafted request ([task-lifecycle](task-lifecycle.md)).
A ready mark that fails leaves the stage running, so the next round tries again until the longest wait is over.
A request that is a draft after EDI saw it out of draft (`Delivery.wasPutBackToDraft`) was put back by a person, since EDI never makes a request a draft again, so the stage passes with a note and leaves it a draft, and the worker's message says so.
A passed validation is not watched any longer: nothing reads a request once its Checks stage has finished.
A shadow validation reads the checks the same way and records its verdict, but marks nothing ready and sends the worker nothing.
A worker's brief on a project whose validation is EDI's (`ValidationSetting.isEdisOfRecord`) tells the worker never to mark the request itself, since EDI marks it ready; a brief on a project validated by no-mistakes or in shadow still asks the worker to mark it ready, since no validation of EDI's publishes there.
On a validation of record the ready mark is followed by a message telling the worker its validation passed and its done is due (`PassedMessage`), and the done is refused until then, since the validation runs until its Checks stage has passed ([validations](validations.md)).
The pinned worktree is discarded once no running stage reads it, Review and Verify being the only ones that do (`StageName.readsThePinnedHead`), so a validation waiting on its checks keeps no worktree.

## Why

Reading the stored observation in the delivery round makes the watch a supervision reading instead of a monitor: a core stop loses nothing, since the stage's state is stored and the next round reads the request again.
A check or a mergeability read only at the head EDI pushed means a request is never marked ready for a commit no stage judged.
A wait with an end turns a pipeline that never starts, or a forge that never answers, into a finding someone can act on, and the two hours are a setting, for a machine whose pipelines run longer.
Whether a skipped pipeline is a pass is the project's to say: one that skips its pipeline on changes to its documents means it as a pass, and on another it hides that nothing ran.
Marking the request ready and then reading the forge's view again feeds the stage's READY guard instead of deciding READY beside it, so READY still needs the request out of draft, at its delivered head, with no failing check and a clean text.
A conflict sent through the base-moved steer keeps one way of telling the worker that its target moved, and one record of each move, so a followed merge, BaseSync and Checks never steer twice for the same move.
Answering a failing check with a new head, not with an answer, keeps the fix loop's rule that a fix lands on top and is validated again, and a check cannot be dismissed into a green one.
A project whose CI never runs has no check to wait for, and its full local build already ran in Verify.

## Alternatives rejected

- Viewing the forge again from the Checks stage - a second call per request per round for what `FollowMerges` has just read.
- Letting the stored stage's READY follow from the validation's pass alone - READY would bypass the forge's view the lifecycle rests on.
- A Checks stage the worker answers like Verify - a merge of the target is its own answer, and a failing check cannot be dismissed.
- Skipping the mergeability on a project whose CI does not run - a conflicting request would be marked ready for a merge that cannot happen.
- Keeping the pinned worktree until the validation settles - the Checks stage may wait hours on CI and reads no file.
- Telling the worker of no-mistakes and shadow projects to leave the request a draft now - nothing would mark their requests ready until those projects are cut over.

## Consequences

- Good: no long-lived monitor exists to be lost, nothing rebases, and a CI that never starts costs no agent's tokens, only a stage that keeps reading for two hours.
- Good: every request a validation of record publishes ends ready for review through the same guard as any other request.
- Bad: the stage reads the observation of the last delivery round, so a request is marked ready up to `edi.delivery.drafts` after its checks passed, and a push made between that observation and the ready mark is not seen until the next round.
- Bad: a pipeline that needs longer than two hours fails the stage while it still runs, unless `edi.validation.longest-wait-for-checks` is set higher.
- Bad: a project whose CI runs but reports no check on a request sees the stage fail after its longest wait; it needs `ciRuns: false`.

## When to revisit

When a project is cut over from no-mistakes to `edi` and its briefs drop the pipeline, or when the delay of a delivery round before the ready mark costs the captain reviews.

## How we got here

- 07/12/2026: the Checks stage, the request's mergeability, the ready mark and the brief that leaves it to EDI landed as the fifth slice of the plan in `docs/research/EDI-105-validation-pipeline.md` (EDI-148).
- 07/12/2026: the worker's done waits for the Checks stage of its validation of record, and the worker is told once the request is marked ready (EDI-149).
- 30/12/2026: a request whose pipeline was skipped waited without end and was marked ready by hand, so a skipped pipeline follows the project's rule, a missing release label holds the ready mark, and every wait ends within two hours with a finding naming what it waited for (EDI-535).
