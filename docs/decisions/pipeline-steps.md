# The validation never rewrites the worker's commits, the worker merges the base in itself, and a project whose CI does not run waits on no check

**Kind:** Design

## Context

An external validation pipeline used to rebase the branch onto its base in a step of its own, rewriting the worker's commits.
A run that failed after its own rebase refused every later run on that branch as work at risk of being lost; on 27/10/2026 two ships were stuck that way at once.
Its CI step waited for the forge's CI and rebased the branch when the base moved into a conflict with it, and on a project whose CI does not run it only ever waited.

## Decision

EDI's validation never rebases and never commits: its `BaseSync` stage only checks that the head holds `origin/<target>`, and a head behind it fails the stage and gets the worker one steer to merge the target in ([validation-fix-loop](validation-fix-loop.md)).
The brief tells the worker to fetch before each validation and, when the branch is behind `origin/<base>`, to merge it in with `git merge --no-ff` and a message that starts with the work key, and never to rebase (`BriefSections`).
The hard rules forbid merging into a base branch, not merging the base into the worker's own branch.
A project's registry entry says `ciRuns: false` when its forge's CI does not run: Verify then runs the verify command and the local native quick build in place of the quick checks ([validations](validations.md)), and the Checks stage reads no check before EDI marks the request ready ([validation-checks](validation-checks.md)).
On such a project the brief takes the local verification as the evidence of done in place of green CI: the project's verify command, or the JVM build and its tests when none is registered, plus the local native build when the change can reach the native image, reported in the task's report.
A brief for a project whose CI runs keeps waiting for green checks, which the Checks stage reads at the head EDI published.

## Why

A merge commit adds to the worker's history instead of rewriting it, so a failed validation leaves nothing the next one would refuse, and the captain asked for merges over rebases.
Deciding the evidence from the registry keeps a project with working CI waiting on its checks, while a project whose CI never runs has no validation that waits on nothing.

## Alternatives rejected

- Letting the validation rebase and recovering the branch after a failed run - every stuck run would need someone to clear it by hand.
- Merging the base in for the worker - the merge is part of the worker's change and goes through its own review; BaseSync only checks it.
- Waiting on checks a project's CI never runs - the request would never become ready.

## Consequences

- Good: no validation strands a branch, and the worker's commits reach the merge request as the worker wrote them.
- Bad: a validation checks the branch as the worker last merged it, so a base that moves during it is caught only by the next BaseSync or a followed merge's steer.
- Bad: a project whose CI starts running again needs `ciRuns: false` removed from its entry, or its validations keep reading no check.
- Bad: on a project whose CI does not run, nothing builds the full optimised native image before the merge; the local quick build is the only native evidence.

## When to revisit

When a project's validation needs the base merged in for it, or when a project whose CI does not run needs a full native build before the merge.

## How we got here

- 27/10/2026: runs that failed after their own rebase refused every later run on two branches, so every run skips the rebase step, a project whose CI does not run also skips the CI step and takes the local verification as the evidence of done, and the worker merges the base in (EDI-104).
- 17/11/2026: a request whose run never saw a CI result kept reading as changing, so a run that ended in or past its `ci` step no longer holds the request after an accepted done (EDI-265).
- 02/12/2026: for a project EDI validates of record, BaseSync now checks in EDI's own code flow that the head holds its target and steers the worker to merge it in, which meets part of this record's trigger to revisit ([validation-fix-loop](validation-fix-loop.md), EDI-146).
- 07/12/2026: EDI's own Checks stage reads a published request's checks in the delivery round and marks it ready, with no monitor and no rebase, which meets more of this record's trigger to revisit for a project EDI validates of record ([validation-checks](validation-checks.md), EDI-148).
- 07/12/2026: a project whose validation is EDI's gets no pipeline call, so none of its runs skips anything ([validations](validations.md), EDI-149).
- 29/12/2026: no-mistakes was removed, so no run skips a step any more: `PipelineStep` and the skip list went, and BaseSync, Verify and the Checks stage carry what the skipped steps stood for (EDI-350).
