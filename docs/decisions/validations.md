# A validation is a stored record whose Verify stage runs the project's checks in a worktree pinned at the head, in shadow first

**Kind:** Design

## Context

No-mistakes validates every ship's change before it reaches its merge request ([pipeline-steps](pipeline-steps.md)), and EDI only observes its runs ([supervision](supervision.md)).
The plan in `docs/research/EDI-105-validation-pipeline.md` brings that pipeline into EDI's own code in slices, and keeps no-mistakes validating every change until the last slice cuts a project over, so the new pipeline never validates the code replacing it in the same run.
Its first slice needs a record a later stage, a stop of the core and the captain can all read back, and the first stage that needs no agent: running the project's own checks.

## Decision

`domain/validation` holds the record: a `Validation` has its task, the head commit, its target branch and the base commit it shares with it, the intent it is judged against, a `ValidationRole` (`record` or `shadow`), its `ValidationStage`s in order and a `ValidationOutcome` (running, awaiting the worker, awaiting the captain, passed, failed or superseded).
A stage keeps a `CommandEvidence` per command, with its exit, duration and log path, and its `Finding`s, each with a severity, a file and line where it has one, a description and a `FindingAction` (fix, ask-captain or note).
`V42__validations_are_recorded.sql` adds `validation`, `validation_stage`, `validation_evidence` and `validation_finding`, and `ValidationStore` saves and reads them.
The events `ValidationStarted`, `StageFinished`, `FindingsRaised`, `FindingsAnswered`, `ValidationPassed` and `ValidationFailed` carry the task, so the task's timeline shows them; they wake nobody (`WakeRule`).
A project's registry entry sets `validation` (`ValidationSetting`): `no-mistakes` by default, `shadow`, or `edi`, and `quickChecks`, its fast checks.
On a project set to `shadow`, `ObservePipelines` hands each new or changed run with a head to `StartValidation.shadow`, which starts a shadow validation of that head; a refusal there is logged and changes nothing else.
`edi validate`, from a worker, validates its copy's head on a project set to `shadow` or `edi`, and is refused under `delivery.validated-by-edi` on one no-mistakes validates.
`edi validation status <task>` prints a task's validations with their stages, evidence and findings (`TaskValidationsText`).
A validation's target is the request's target branch, the task's base or the branch it is stacked on (`Delivery.target`), and its base commit is the head's common ancestor with that branch on the origin.
A head that does not descend from the head of the task's previous validation is refused under `delivery.validation-lineage`, naming each commit it would drop (`DroppedCommits`), and a new validation supersedes a running one.
`VerifyPlan` decides the stage's commands from the registry entry: the quick checks where the project's CI runs; where it does not, the verify command and the native quick build when the project registers one; and always `edi publish-check` over the base commit to the head, which `VerifyStage` runs in the core on the project's clone.
The plan's wording, the native quick build "when `NativeImageInput` says the change can reach the image", could not be applied by code: `NativeImageInput` is a list a worker judges, and a path classifier is rejected ([local-native-builds](local-native-builds.md)), so the captain chose to run the native quick build on every Verify of such a project.
`VerifyStage` runs the other commands through `ProjectBuild` in a detached worktree pinned at the head (`EdiHome.pinnedWorktreeOf`), writes each log under the task's `validations/<n>` directory and records each command's start and exit as it happens.
On a project whose entry sets `endToEnd: true`, a Verify stage whose commands all passed stays running until its end-to-end session reported, and that session's findings are the stage's ([validation-end-to-end](validation-end-to-end.md)).
`PinnedWorktrees` keeps the pinned worktree while a running stage reads it, Review or Verify, so the reviewer judges the same commit in it ([validation-reviewer](validation-reviewer.md)), and a validation superseded before it resumes goes through the queue once more, so its worktree is discarded.
`ValidationQueue` runs one Verify at a time on the machine, on its own virtual thread, and `SupervisionRound` hands it every running validation whose Verify stage still runs in every round, so after a core start a stage a stop cut short runs again only the commands without a recorded exit.
A validation settles once every stage has finished, Verify and the reviewer's Review ([validation-reviewer](validation-reviewer.md)), a validation of record's BaseSync before them, and, on a validation of a `draft-review` ship of a project with a forge, Publish, which starts once every other stage passed ([validation-publish](validation-publish.md)), then Checks, which starts once Publish passed ([validation-checks](validation-checks.md)), and fails when any stage failed; a validation of record also carries its review round and scope, and its findings take the worker's answers ([validation-fix-loop](validation-fix-loop.md)).
A shadow validation only records: it moves no stage, refuses no done and sends the worker nothing, and its project's briefs keep the no-mistakes call.
On a project set to `edi`, a validation of record is the task's pipeline run for the stored stage ([task-lifecycle](task-lifecycle.md)): its start moves a DELIVERED or READY task to CHANGING because its head is validated again (`ChangeCause.HEAD_VALIDATED_AGAIN`), the done is refused while it runs, and the READY guard reads it as passed only at the request's head (`RunsOfRecord`, `Validation.stillChanges`).
Before a `draft-review` ship's first validation of record, its run of record is `NoValidationYet`, which reads as not passed: READY waits for a validation of the request's head, and the done is refused with "no validation of record has passed yet: run `edi validate`", so neither a task in flight when its project moves to `edi` nor a request opened by hand reaches READY without EDI's pass.
The resume handover, `edi task show`, the worker detail, the request chip of the task links and the sitrep's activity read the run of record too, and each takes its words from it (`RunOfRecord`): on a project set to `edi` the validation's number, whether it runs, passed or failed and its stages at work or failing, such as "validation Review and Verify" in the sitrep, or that no validation has run yet, and never a no-mistakes run left from before the cut-over.
There the brief gives `edi validate` in place of the no-mistakes call ([worker-brief](worker-brief.md)), EDI neither observes nor configures no-mistakes for the project (`ObservePipelines`, `BriefFacts.deliversThroughNoMistakes`), and a worker waiting on its running validation is never stale ([supervision](supervision.md)).
When a validation of record passes, its worker is told in its inbox, after the ready mark when it published, so it knows its done is due (`PassedMessage`, `ValidationToTheWorker`).
A project moves to `edi` by its registry entry alone, one project at a time after its shadow period, and moves back the same way; the setting decides, so a task whose project falls back reads its no-mistakes run again.

## Why

Making the validation of record the stage's pipeline run, rather than a second state beside it, keeps one answer to where a task is, and every guard the stage already had applies to EDI's own pipeline unchanged.
Deciding the run of record from the project's setting, not from which runs exist, keeps no-mistakes one setting away as the fallback.
A stored record with its evidence lets a later slice judge a done, resume a stage after a stop and answer the captain without running anything again.
Running in shadow beside no-mistakes compares the two on real changes before any project depends on the new pipeline.
A worktree pinned at the head checks exactly the commit validated, while the worker keeps changing its copy.
One Verify at a time keeps two validations' builds from slowing each other down, as overlapping native builds and test runs once did ([local-native-builds](local-native-builds.md)).
Refusing a head that drops commits keeps a rewritten history from hiding work an earlier validation saw.
The native quick build runs on every head because the blind spot of a judgement from paths, reflection-bound types in ordinary source files, is exactly what the build exists to catch, and a check left out is weaker evidence than the captain's quality bar accepts; its cost is no reason to drop it.

## Alternatives rejected

- Keeping the evidence in the stage's row as text - a stop between two commands could not tell which ones exited.
- Running the checks in the worker's own copy - the worker may change it while the checks run, so the evidence would not belong to one commit.
- Running the publish check as a child `edi` process - it needs the core's publication targets, and a child process would run a second time against the same core.
- Letting validations run their checks at once - two full builds on one machine slow each other more than they gain.
- Reading whichever of a task's runs started last as its run of record - a project that falls back to no-mistakes would still be held by the validation it left.
- Steering the worker when its own validation moves its task to CHANGING - it started that validation itself, so the steer would only tell it what it just did.
- Deciding the native quick build from the changed paths - the rejected path classifier, blind to the reflection-bound types the build exists to catch.
- Leaving the native quick build out of Verify until a later stage can judge it - a check recorded as not run is weaker evidence than the captain's quality bar accepts.

## Consequences

- Good: every head a shadow project's pipeline validates gets EDI's own evidence beside no-mistakes' result, at no risk to the delivery.
- Good: the record, the events and the queue are what the reviewer, the fix loop and the cut-over build on.
- Bad: a shadow project runs its checks twice per head, once in no-mistakes and once in EDI, so its machine spends twice the build time.
- Good: on a project set to `edi`, a request reads ready for review only once EDI's own validation passed at its head, through the same guards as before.
- Bad: on a project set to `edi`, the worker's done waits until its validation has passed, after the Checks stage on a request EDI publishes, so the worker idles while CI runs.
- Bad: the native quick build runs on every Verify of a project whose CI does not run and that registers one, a quick native build per head even when the change cannot reach the image.

## When to revisit

When EDI's own repository moves to `edi` after its shadow deliveries, when a validation of record proves weaker than the no-mistakes run it replaces, or when a project's native quick builds per head cost more than its machine can give.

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
- 30/12/2026: the Verify stage of a project that opts in ends with an end-to-end session ([validation-end-to-end](validation-end-to-end.md), EDI-380).
