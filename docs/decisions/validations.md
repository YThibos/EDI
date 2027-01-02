# A validation is a stored record whose Verify stage runs the project's checks in a worktree pinned at the head, and every project is validated by it

**Kind:** Design

## Context

Every ship's change is validated before it reaches its merge request, and a pipeline that validates the code replacing it in the same run proves nothing about that code.
The plan in `docs/research/EDI-105-validation-pipeline.md` builds the validation into EDI's own code in slices, each validated by a pipeline it does not change.
Its first slice needs a record a later stage, a stop of the core and the captain can all read back, and the first stage that needs no agent: running the project's own checks.

## Decision

`domain/validation` holds the record: a `Validation` has its task, the head commit, its target branch and the base commit it shares with it, the intent it is judged against, its `ValidationStage`s in order and a `ValidationOutcome` (running, awaiting the worker, awaiting the captain, passed, failed or superseded).
A stage keeps a `CommandEvidence` per command, with its exit, duration and log path, and its `Finding`s, each with a severity, a file and line where it has one, a description and a `FindingAction` (fix, ask-captain or note).
`V42__validations_are_recorded.sql` adds `validation`, `validation_stage`, `validation_evidence` and `validation_finding`, and `ValidationStore` saves and reads them.
The events `ValidationStarted`, `StageFinished`, `FindingsRaised`, `FindingsAnswered`, `ValidationPassed` and `ValidationFailed` carry the task, so the task's timeline shows them; they wake nobody (`WakeRule`).
Every registered project is validated by EDI: a registry entry's `quickChecks` names its fast checks, and its `validation` key must say `edi`.
An entry without the key, or with any other value, is refused under `core.configuration-valid`, naming the project and the line to add or change (`RegisteredProject.requireValidationByEdi`), when the registry is read and at `edi-core check-start`, so an update on a machine whose registry still names another validation, or none, refuses before it replaces the installed build, while a registry the check cannot read is left to the core ([isolated-copies](isolated-copies.md)).
`edi validate`, from a worker, validates its copy's head; a validation of the same head that runs or passed answers it, unless its review could not run, or it passed and the publish check now refuses the open request's text, and then a new one starts.
`edi validation status <task>` prints a task's validations with their stages, evidence and findings (`TaskValidationsText`), and says of a review that waits behind which validations and since when, and of one that was cut off why ([validation-reviewer](validation-reviewer.md)).
A validation's target is the request's target branch, the task's base or the branch it is stacked on (`Delivery.target`), and its base commit is the head's common ancestor with that branch on the origin.
A head that does not descend from the head of the task's previous validation is refused under `delivery.validation-lineage`, naming each commit it would drop (`DroppedCommits`), and a new validation supersedes a running one.
`VerifyPlan` decides the stage's commands from the registry entry: the quick checks where the project's CI runs; where it does not, the verify command and the native quick build when the project registers one; and always `edi publish-check` over the base commit to the head, which `VerifyStage` runs in the core on the project's clone.
The plan's wording, the native quick build "when `NativeImageInput` says the change can reach the image", could not be applied by code: `NativeImageInput` is a list a worker judges, and a path classifier is rejected ([local-native-builds](local-native-builds.md)), so the captain chose to run the native quick build on every Verify of such a project.
`VerifyStage` runs the other commands through `ProjectBuild` in a detached worktree pinned at the head (`EdiHome.pinnedWorktreeOf`), writes each log under the task's `validations/<n>` directory and records each command's start and exit as it happens.
On a project whose entry sets `endToEnd: true`, a Verify stage whose commands all passed stays running until its end-to-end session reported, and that session's findings are the stage's ([validation-end-to-end](validation-end-to-end.md)).
`PinnedWorktrees` keeps the pinned worktree while a running stage reads it, Review or Verify, so the reviewer judges the same commit in it ([validation-reviewer](validation-reviewer.md)), and a validation superseded before it resumes goes through the queue once more, so its worktree is discarded.
`ValidationQueue` runs one Verify at a time on the machine, on its own virtual thread, and `SupervisionRound` hands it every running validation whose Verify stage still runs in every round, so after a core start a stage a stop cut short runs again only the commands without a recorded exit.
A validation settles once every stage has finished, Verify and the reviewer's Review ([validation-reviewer](validation-reviewer.md)), a validation of record's BaseSync before them, and, on a validation of a `draft-review` ship of a project with a forge, Publish, which starts once every other stage passed ([validation-publish](validation-publish.md)), then Checks, which starts once Publish passed ([validation-checks](validation-checks.md)), and fails when any stage failed; a validation of record also carries its review round and scope, and its findings take the worker's answers ([validation-fix-loop](validation-fix-loop.md)).
Every validation is of record: `ValidationStore` writes `record` in the role column and reads only such rows as validations, so a shadow validation in the store never moves a stage, is never resumed and is never counted in a cost; `edi validation status` lists each one by its number, head and outcome, a running one as abandoned (`ShadowValidation`).
A shadow validation still under way when this build is installed, or one whose reviewer is still open, is ended by the next supervision round, in a step of its own so that a failure there leaves the reviewers of record supervised: `SuperviseReviewers.endTheShadowsLeftOpen` closes its reviewer's window and records the reviewer ended (`ReviewerStore.reviewingInShadowOf`), and discards its pinned worktree (`PinnedWorktrees.discardTheShadow`), so no reviewer is launched beside it.
Each shadow is ended on its own and once for each start of the core: one that cannot be ended is logged once and keeps none of the others from being ended, and the next start tries it again, since its reviewer is recorded ended only once its worktree is discarded and a shadow under way never settles.
A validation of record is the task's pipeline run for the stored stage ([task-lifecycle](task-lifecycle.md)): its start moves a DELIVERED or READY task to CHANGING because its head is validated again (`ChangeCause.HEAD_VALIDATED_AGAIN`), the done is refused while it runs, and the READY guard reads it as passed only at the request's head (`RunsOfRecord`, `Validation.stillChanges`).
Before a `draft-review` ship's first validation of record, its run of record is `NoValidationYet`, which reads as not passed: READY waits for a validation of the request's head, and the done is refused with "no validation of record has passed yet: run `edi validate`", so neither a request opened without a validation of EDI's nor one opened by hand reaches READY without EDI's pass.
The resume handover, `edi task show`, the worker detail, the request chip of the task links and the sitrep's activity read the run of record too, and each takes its words from it (`RunOfRecord`): the validation's number, whether it runs, passed or failed and its stages at work or failing, such as "validation Review and Verify" in the sitrep, or that no validation has run yet.
The brief gives `edi validate` ([worker-brief](worker-brief.md)), and a worker waiting on its running validation is never stale ([supervision](supervision.md)).
When a validation of record passes, its worker is told in its inbox, after the ready mark when it published, so it knows its done is due (`PassedMessage`, `ValidationToTheWorker`).
The store's `pipeline_run` table stays, and nothing reads it; a task's costs already recorded in `task_cost` stay readable.

## Why

Making the validation of record the stage's pipeline run, rather than a second state beside it, keeps one answer to where a task is, and every guard the stage already had applies to EDI's own pipeline unchanged.
One validation for every project removes a second pipeline to configure, observe and keep in step, and a fallback that kept another tool's configuration, proxy settings and state readings alive.
The captain made the switch for every project at once and dropped the plan's condition of five deliveries per project before it ("We're doing the switch. No need to count deliveries per project."), once both machines validated every project with EDI and the end-to-end session that runs a project as its user would had landed ([validation-end-to-end](validation-end-to-end.md)).
A stored record with its evidence lets a later slice judge a done, resume a stage after a stop and answer the captain without running anything again.
Refusing a registry that still names another validation, before an update replaces the build, keeps a machine from running a core that would quietly validate a project differently from what its registry says.
A worktree pinned at the head checks exactly the commit validated, while the worker keeps changing its copy.
One Verify at a time keeps two validations' builds from slowing each other down, as overlapping native builds and test runs once did ([local-native-builds](local-native-builds.md)).
Refusing a head that drops commits keeps a rewritten history from hiding work an earlier validation saw.
The native quick build runs on every head because the blind spot of a judgement from paths, reflection-bound types in ordinary source files, is exactly what the build exists to catch, and a check left out is weaker evidence than the captain's quality bar accepts; its cost is no reason to drop it.

## Alternatives rejected

- Keeping the evidence in the stage's row as text - a stop between two commands could not tell which ones exited.
- Running the checks in the worker's own copy - the worker may change it while the checks run, so the evidence would not belong to one commit.
- Running the publish check as a child `edi` process - it needs the core's publication targets, and a child process would run a second time against the same core.
- Letting validations run their checks at once - two full builds on one machine slow each other more than they gain.
- Keeping the external pipeline as a per-project fallback - every project is validated by EDI on both machines, so the fallback would keep a port, an adapter, a proxy guard and run observation alive for no project.
- Dropping the `validation` key from the registry, or reading a missing key as `edi` - a machine whose registry still names another validation, or relied on the old default, would then run that project on EDI's validation without its captain changing the line.
- Accepting a registry that names another validation and logging it - the captain would not see that the line no longer means anything until a delivery behaved differently.
- Steering the worker when its own validation moves its task to CHANGING - it started that validation itself, so the steer would only tell it what it just did.
- Deciding the native quick build from the changed paths - the rejected path classifier, blind to the reflection-bound types the build exists to catch.
- Leaving the native quick build out of Verify until a later stage can judge it - a check recorded as not run is weaker evidence than the captain's quality bar accepts.

## Consequences

- Good: the record, the events and the queue are what the reviewer, the fix loop and the publication build on.
- Good: a request reads ready for review only once EDI's own validation passed at its head, through the same guards as before.
- Bad: there is no other pipeline to fall back to: a project EDI's validation cannot serve waits for a change to EDI.
- Bad: an update refuses on a machine whose registry still names another validation, until its captain changes that line.
- Bad: the worker's done waits until its validation has passed, after the Checks stage on a request EDI publishes, so the worker idles while CI runs.
- Bad: the native quick build runs on every Verify of a project whose CI does not run and that registers one, a quick native build per head even when the change cannot reach the image.

## When to revisit

When a validation of record proves weaker than the captain's review needs, when a project needs a validation EDI cannot give, or when a project's native quick builds per head cost more than its machine can give.

## How we got here

- 02/12/2026: the record, the Verify stage, `edi validate`, `edi validation status` and the `shadow` setting landed as the first slice of the plan in `docs/research/EDI-105-validation-pipeline.md` (EDI-144).
- 02/12/2026: the captain chose to run the native quick build on every Verify of a project whose CI does not run and that registers one, since the plan's "when `NativeImageInput` says" could not be applied by code (EDI-144).
- 02/12/2026: the Review stage runs beside Verify, the validation settles once both have finished, and the pinned worktree is kept until then (EDI-145).
- 02/12/2026: a validation of record starts with BaseSync, carries its review round and scope, takes the worker's answers to its findings, and starts another round on a head it failed at ([validation-fix-loop](validation-fix-loop.md), EDI-146).
- 04/12/2026: a validation whose other stages passed ends with the Publish stage ([validation-publish](validation-publish.md), EDI-147).
- 07/12/2026: a validation that publishes ends with the Checks stage, and the pinned worktree goes once no running stage reads it ([validation-checks](validation-checks.md), EDI-148).
- 07/12/2026: on a project set to `edi` a validation of record became the task's pipeline run for the stored stage, the brief gives `edi validate`, and the worker is told when its validation passed; the shadow had not run, so the captain chose to build the cut-over behind the setting and to move EDI's own repository to `edi` only after ten shadow deliveries and their comparison (D173 A, EDI-149).
- 07/12/2026: the end-to-end test session of Verify, for projects that opt in (Q3 A), moved out of the cut-over into an item of its own ahead of slice 7, where the choice of where it runs and what it may run is made (D174 C, EDI-149).
- 07/12/2026: on a project set to `edi`, a task with no validation of record reads as not passed rather than passed, and the handover, the task and worker details, the task links and the sitrep show the validation of record in place of the stored no-mistakes run (EDI-149).
- 29/12/2026: on the captain's word, every registered project is validated by EDI and no-mistakes is removed: the `validation` key keeps only `edi`, any other value refuses the registry and the update, shadow validations are no longer started and pipeline runs are no longer read (EDI-350).
- 30/12/2026: on the primary's answer to the first review, a registry entry without the `validation` key is refused too, with the line to add, and the shadow role and its branches are removed, a stored shadow validation staying readable as such and one left under way having its reviewer closed and its worktree discarded (EDI-350).
- 30/12/2026: the Verify stage of a project that opts in ends with an end-to-end session ([validation-end-to-end](validation-end-to-end.md), EDI-380).
- 30/12/2026: the captain dropped the condition of five deliveries per project and made the switch for every project at once, both machines validating every project with EDI (EDI-350).
- 01/01/2027: `edi validation status` tells a waiting review from a running one, and a head whose review could not run may be validated again at once (EDI-540).
- 02/01/2027: a worker cannot edit its request on the forge, so a passed head whose request's text is refused is validated again, which publishes the text anew (EDI-318).
