# The validation pipeline's agent runs on the route the dispatch rules give it, read at every reviewer launch

**Kind:** Architecture

## Context

The validation pipeline runs an agent of its own, the reviewer of each validation ([validation-reviewer](validation-reviewer.md)), and an agent started without a model or an effort runs at the harness's global defaults.
Effort has five levels, `low` to `max`, and `high` is EDI's ceiling (I-14), which only the captain's recorded word for one task lifts.
The pipeline's agent works on no one task, so its entry stays at or below `high`.

## Decision

`config/dispatch-rules.json` carries a `pipeline` entry, `{ "use": { "model", "effort" }, "why" }`, checked like a category ([dispatch-routing](dispatch-routing.md)): a reason is required, the model must be on the machine profile's allow-list, and the effort must be low, medium or high, or absent for a model that ignores it (`PipelineAgent`, `DispatchRules.validatedAgainst`).
The rules are refused without a `pipeline` entry, so the pipeline's agent never runs at the harness default; `examples/edi-home/config/dispatch-rules.json` routes it to Opus 5.5 at high effort.
`ReviewerLaunches` resolves the route from the rules at every reviewer launch, so an edit to the rules reaches the next review without a restart.
The reviewer runs under the guard and with the coding assistant's attribution switched off, through the settings `ClaudeLayer` gives it ([validation-reviewer](validation-reviewer.md)).
The migration from the old harness adds the example's `pipeline` entry to a rules file that lacks one (`DispatchRulesFile.withWhatItLacks`).
EDI's own reviewer of a validation runs on the `pipeline` route ([validation-reviewer](validation-reviewer.md)), and so does its end-to-end session ([validation-end-to-end](validation-end-to-end.md)).

## Why

The model and effort of every agent EDI depends on come from the one file the captain reads and edits, and the reviewer, the last judge before the captain's own review, never runs at whatever the harness defaults to.
Reading the route at each launch keeps the reviewer on the rules as they are when it starts, without a new command or a watcher.

## Alternatives rejected

- Leaving the pipeline's agent at the harness default - the captain asked for an explicit model and effort.
- Giving the reviewer the route of the task's own worker - the worker's route is chosen for writing the change, and the reviewer judges every project's changes alike.
- Reading the route once at core start - an edit to the rules would wait for a restart to reach the reviewer.
- Leaving the pipeline's agents at the assistant's default attribution - an external pipeline's request step wrote a "Generated with" line into a merged request's description on 24 November 2026.

## Consequences

- Good: one edit to the rules changes the reviewer at its next launch, and a missing or invalid `pipeline` entry refuses the dispatch, naming the file.
- Bad: the pipeline serves every project, so its reviewer runs on one route for all of them, and a review that has already started keeps the route it started with.
- Bad: an EDI home's rules file needs the `pipeline` entry before a core with this decision reads it, or every reader of the rules refuses, the outage list included.

## When to revisit

When a project needs a reviewer route of its own, or when the pipeline runs another agent than its reviewer.

## How we got here

- 23/10/2026: the pipeline's agent had run at the harness default, Opus at medium; the captain asked for an explicit model and effort from the dispatch rules, high effort either way, and Opus 5.5 stayed the model; a hand-written `agent_args_override` served as the stop-gap until EDI took the entry over (EDI-46).
- 23/10/2026: the rules for rewriting one entry of the pipeline's configuration moved to `PipelineConfiguration`, which the commit keys share (EDI-21).
- 18/11/2026: a validation's harness stopped the captain's tmux server, so the pipeline's agent runs under the guard through a settings file EDI writes (EDI-278).
- 19/11/2026: on the captain's answer to D138, the pipeline's agents stay behind the guard and wait while the core is down, at the cost of the guard's contact with the captain's core and its firings counted as the primary's (EDI-278).
- 01/12/2026: the pipeline's request step wrote the assistant's "Generated with" line into a merged request's description, so the settings file the agent's arguments name switches its attribution off too (EDI-331).
- 02/12/2026: EDI's own reviewer takes the `pipeline` route too (EDI-145).
- 29/12/2026: no-mistakes was removed, so EDI no longer writes its configuration or its agent's settings file, and the `pipeline` route serves EDI's own reviewer alone (EDI-350).
- 30/12/2026: a validation's end-to-end session runs on the `pipeline` route too (EDI-380).
