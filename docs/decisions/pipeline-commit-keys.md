# Every commit and request title of a delivery starts with the work key, because only its worker and EDI write them

**Kind:** Design

## Context

Every commit subject starts with its work key (I-10), and the captain never squashes, so each commit on a task's branch lands on the base as it is.
An agent that commits fixes or titles requests from templates of its own puts its name or a summary in front of the key, repeats the key or writes a whole report into the subject, as commits on main from 23 and 27 October 2026 show.
EDI's own validation commits nothing and writes the request's title itself ([validation-fix-loop](validation-fix-loop.md), [validation-publish](validation-publish.md)).

## Decision

Only the task's worker commits on its branch: a finding a validation raises is fixed by the worker with a commit on top, never by a fix agent of the pipeline ([validation-fix-loop](validation-fix-loop.md)).
The copy's `commit-msg` hook refuses a commit whose subject does not start with the task's work key ([isolated-copies](isolated-copies.md)), so every subject on the branch is keyed exactly once.
The same hook, and the publish check at every push, refuse a subject longer than 200 characters, so a report is never a subject, whoever commits ([publish-guard](publish-guard.md)).
The Publish stage titles the request with the work key and the task's title (`DraftProposal.titleOf`), and checks that the title is one line that starts with the key before it posts it ([validation-publish](validation-publish.md)).
The pipeline intent carries the captain's intent, the spec and the craftsmanship rules, and no section about commit subjects, since no agent of the pipeline writes one (`PipelineIntent.of`).

## Why

The key is put in front where the subject is written, by the one writer that knows the key, so no commit needs a rewrite afterwards and no other tool's configuration has to be kept in step.
A title EDI composes from the task's record cannot repeat the key or carry a report, whatever an agent would have written.

## Alternatives rejected

- Writing a repository override into an external pipeline's configuration at every launch - a summary its fix agent began with the key still reaches the subject with the key twice.
- Rewriting commit subjects after a run - the commits are pushed by then, and the captain asked for the fix at the source.
- Letting the reviewer commit its own fixes - the captain chose the worker to fix findings, with its context and its keyed commits (Q2 A of the plan in `docs/research/EDI-105-validation-pipeline.md`).

## Consequences

- Good: every commit and title on a delivery starts with the key exactly once, with nothing written into another tool's configuration.
- Bad: a worker that forgets the key is refused at commit time and has to write the subject again.

## When to revisit

When an agent other than the worker commits on a task's branch, or when a delivery's title should carry more than the key and the task's title.

## How we got here

- 23/10/2026: a shadow run's fixes were committed as `no-mistakes(test): ...` and `no-mistakes(document): ...`, and earlier subjects on main repeated the key or held a whole report; the captain chose to have EDI write a repository override at every draft-review launch, alongside the pipeline's agent route, and to add the commits line to the intent (EDI-21).
- 23/10/2026: a review found that replacing the whole entry would delete any other field the captain set in it; the captain chose to have EDI set only its three fields, remove `commit.branch_replacement`, and merge the other spellings' entries under the exact URL, with the entry under the exact URL winning a field both set (EDI-21).
- 27/10/2026: on PR 46 two fix commits were titled `EDI-49 EDI-49 ...`, because the fix agent began its summary with the key; the captain chose to keep the fix inside EDI, with no change to no-mistakes and no wrapper around its agent, so the intent now says a summary never starts with a work key and the remaining gap waits for EDI's own pipeline (EDI-50, EDI-105).
- 07/12/2026: a project whose validation is EDI's gets no commit keys, since no-mistakes commits nothing there ([validations](validations.md), EDI-149).
- 29/12/2026: no-mistakes was removed, so EDI writes no commit keys into any configuration and the intent drops its Commits section; the worker's keyed commits and the title EDI composes are the only writers left (EDI-350).
- 31/12/2026: the pipeline's fix agent had committed whole reports as subjects, and its fix-message template went with no-mistakes, so no template needs a change and the hook and the publish check refuse a subject over 200 characters instead (EDI-478).
