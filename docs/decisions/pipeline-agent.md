# The validation pipeline's agent runs on the route the dispatch rules give it, which EDI writes into the pipeline's configuration at every launch

**Kind:** Architecture

## Context

The validation pipeline (no-mistakes) runs its own Claude Code agent for its review, test, documentation, lint and pull request steps, and started it with `claude -p` without a model or an effort, so it ran at the harness's global defaults.
On no-mistakes 1.84.0 the only way to give that agent a model and an effort is `agent_args_override.claude` in the pipeline's global `config.yaml`; the key is global-only, `axi run --model` and `--effort` serve the Pi agent only, and the daemon runs every step in its own environment ([docs/verification/no-mistakes.md](../verification/no-mistakes.md)).
Until this decision EDI only read the pipeline's state ([supervision](supervision.md)).
Effort has five levels, `low` to `max`, and `high` is EDI's ceiling (I-14), which only the captain's recorded word for one task lifts.
The pipeline's agent works on no one task, so its entry stays at or below `high`.

## Decision

`config/dispatch-rules.json` carries a `pipeline` entry, `{ "use": { "model", "effort" }, "why" }`, checked like a category ([dispatch-routing](dispatch-routing.md)): a reason is required, the model must be on the machine profile's allow-list, and the effort must be low, medium or high, or absent for a model that ignores it (`PipelineAgent`, `DispatchRules.validatedAgainst`).
The rules are refused without a `pipeline` entry, so the pipeline's agent never runs at the harness default; `examples/edi-home/config/dispatch-rules.json` routes it to Opus 5.5 at high effort.
`LaunchWorker` resolves the pipeline's route from the rules at every launch, the first and every later one, and hands it to the `Pipeline` port's `runAgentOn`, because a worker drives the pipeline and every launch reads the rules as they are then.
`NoMistakesPipeline.runAgentOn` sets `agent_args_override.claude` in `<pipeline home>/config.yaml` to `--model <model>`, followed by `--effort <effort>` when the route names one, and then `--settings` naming `state/pipeline/settings.json` in the EDI home, which `PipelineAgentSettings` writes at the same time, replacing the file atomically and only when it no longer holds what it should: the coding assistant's attribution for commits and pull requests switched off, an empty `commit` and `pr` and a `sessionUrl` of `false` ([publish-guard](publish-guard.md)), and a `PreToolUse` hook on `Bash`, `Monitor` and `Read` that runs `edi hook pre-tool-use` with `EDI_HOME` set to the home, so every agent of the pipeline runs under the primary's guard ([pre-tool-guard](pre-tool-guard.md)), as a caller holding the home token without the primary's launch key, which the core answers only at the tool guard ([api-access](api-access.md)).
`AgentArguments` writes it through `PipelineConfiguration`, which rewrites only that top-level entry, keeps every other agent's arguments within it and every line of the file outside it, comments included, replaces the file atomically with its permissions, and writes nothing when the arguments already match; the pipeline's commit keys are written the same way ([pipeline-commit-keys](pipeline-commit-keys.md)).
A configuration EDI cannot read as YAML or cannot replace refuses the launch, naming the file, and leaves no temporary file beside it.
EDI never creates the pipeline's configuration: a pipeline home without `config.yaml` is left alone.
EDI owns `agent_args_override.claude`, so a hand edit to it lasts only until the next launch.
The migration from the old harness adds the example's `pipeline` entry to a rules file that lacks one (`DispatchRulesFile.withWhatItLacks`).
EDI's own reviewer of a validation runs on the same `pipeline` route ([validation-reviewer](validation-reviewer.md)), and so does its end-to-end session ([validation-end-to-end](validation-end-to-end.md)).

## Why

The model and effort of every agent EDI depends on come from the one file the captain reads and edits, and the pipeline's reviewer, the last judge before the captain's own review, never runs at whatever the harness defaults to.
Writing at launch keeps the pipeline on the rules as they are when the worker that drives it starts, without a new command or a watcher.

## Alternatives rejected

- Leaving the pipeline at the harness default - the captain asked for an explicit model and effort.
- Keeping a hand-written `agent_args_override` - the rules file and the pipeline's configuration would drift apart without anything noticing.
- Passing the model and effort through `axi run` or the worker's environment - `axi run` takes them only for Pi agents, and the daemon does not see the caller's environment.
- Rewriting the whole configuration through a YAML mapper - the captain's comments and every other setting's layout would be lost.
- Creating the configuration when it is missing - EDI never creates another tool's configuration, and the first launch after the pipeline is set up writes the entry.
- Writing at core start or every supervision round - a launch is when a worker that will drive the pipeline appears, and it already reads the rules.
- The guard hook in the pipeline's own configuration or in the project's committed `.claude/settings.json` - the pipeline has no key for hooks, and a project's settings would guard every session opened in it, not only the pipeline's agent.
- Leaving the pipeline's agents at the assistant's default attribution - its request step wrote a "Generated with" line into a merged request's description on 24 November 2026.

## Consequences

- Good: one edit to the rules changes the pipeline's agent at the next launch, and a missing or invalid `pipeline` entry refuses the dispatch, naming the file.
- Good: tests use `FakePipeline`, and the native tests give the core a pipeline home of their own, so no test writes the developer's pipeline configuration.
- Bad: EDI writes into another tool's configuration, so a change to that key on a later no-mistakes version needs `AgentArguments` to follow.
- Bad: the pipeline is shared by every project, so its agent runs on one route for all of them, and a run that has already started keeps the arguments it started with.
- Bad: an EDI home's rules file needs the `pipeline` entry before a core with this decision reads it, or every reader of the rules refuses, the outage list included.
- Bad: the guard reads the pipeline agent's own commands, not the scripts they run, so a harness script that calls tmux without a socket or `kill-server` is caught only when the agent types it.
- Bad: the guard alone of the pipeline's agents talks to the captain's core, with the home token and no launch key, so the core answers it only at the tool guard, and the refusals it records count as the primary's firings.
- Bad: the settings file serves every project's validation, so while the core is down, at `edi down`, in the restart of `edi update` or with EDI stopped, the guard refuses every tool call of every validation agent, which waits for the core; the captain chose that over a pipeline that runs unguarded.

## When to revisit

When no-mistakes takes a model and effort per run or per repository for Claude Code, or a project needs its own pipeline route.

## How we got here

- 23/10/2026: the pipeline's agent had run at the harness default, Opus at medium; the captain asked for an explicit model and effort from the dispatch rules, high effort either way, and Opus 5.5 stayed the model; a hand-written `agent_args_override` served as the stop-gap until EDI took the entry over (EDI-46).
- 23/10/2026: the rules for rewriting one entry of the pipeline's configuration moved to `PipelineConfiguration`, which the commit keys share (EDI-21).
- 18/11/2026: a validation's harness stopped the captain's tmux server, so the pipeline's agent runs under the guard through a settings file EDI writes (EDI-278).
- 19/11/2026: on the captain's answer to D138, the pipeline's agents stay behind the guard and wait while the core is down, at the cost of the guard's contact with the captain's core and its firings counted as the primary's (EDI-278).
- 01/12/2026: the pipeline's request step wrote the assistant's "Generated with" line into a merged request's description, so the settings file the agent's arguments name switches its attribution off too (EDI-331).
- 02/12/2026: EDI's own reviewer takes the `pipeline` route too (EDI-145).
- 30/12/2026: a validation's end-to-end session runs on the `pipeline` route too (EDI-380).
