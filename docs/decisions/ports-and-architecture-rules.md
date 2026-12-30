# Exactly six ports, and the architecture rules are tests

**Kind:** Architecture

## Context

EDI has one user, one bounded context and a small domain; its real difficulty is the dozen external tools it drives and the safety rules that must hold whatever those tools do.
Two of those integrations differ per machine, and several cannot run inside a fast test.
Every incident in the old harness came from a safety rule that drifted, and a rule written only in prose drifts.
ArchUnit checks package dependencies, calls, field access and annotations of compiled classes, but cannot read string constants.

## Decision

A light ports-and-adapters split, nothing more.
The `domain` package holds plain Java: entities with behaviour where a rule lives, and value objects that make invalid states impossible to build.
Ports are interfaces in `application.port` at exactly two kinds of boundary: where two production implementations exist (`Forge`, `Tracker`) and where the real thing cannot run inside a fast test (`WorkerRuntime`, `ResearchBoardHost`, `Clock`, `Speech`).
`PortInventoryTest` counts them, and a seventh port needs a new decision record; `Speech` is recorded in [speech](speech.md).
Everything else is a concrete class used directly: the store, git, the ledger writer, the notifier and the controllers.

`ArchitectureRulesTest` checks on every build, over hand-written classes only (`HandWrittenClasses`), that:

- the domain depends only on itself and the core Java library, and touches no process, system, thread or reflection API;
- only `adapter.process` starts programs, each external program is a constant of the closed enum `Program`, and each constant is used only by the adapter that owns it, such as `GIT` by `adapter.git`, `GH` and `GLAB` by `adapter.forge`, and `SPEECH` by `adapter.speech`;
- every time read and every read of the machine's time zone goes through the `Clock` port, outside `adapter.clock` ([time-zones](time-zones.md));
- no class or method names a merge operation (`NameAMergeOperation`), which `CommandArchitectureRulesTest` applies to `edi-cli` too ([delivery](delivery.md));
- no method of `adapter.git` runs a git command that rewrites history: a rebase, an amend or a forced push (`RewriteHistory`, [validation-fix-loop](validation-fix-loop.md));
- nothing loads classes at runtime, and nothing chooses machine differences at build time;
- every interface in `application` is a port, only adapters implement ports, adapters reach the application only through ports, and nothing depends on the web layer;
- every type a controller's answer reaches is a record, an enum or a sealed interface, which the native binding follows (`AnswerWithAPartTheBindingCannotFollow`, [answer-binding](answer-binding.md)).

## Why

The safety rules must be testable in milliseconds without a process in sight, and every volatile integration must change in one adapter instead of rippling through services; six ports are the smallest structure that gives both.
A rule that fails the build cannot drift, and a closed enum of programs gives ArchUnit something it can see, so "who runs what" is a checked fact.

## Alternatives rejected

- Full domain-driven design with aggregates and repositories everywhere - too much ceremony for one small domain.
- A transaction-script application calling processes from services - rules testable only by starting real tools, the old harness's hours-long, flaky cycle.
- Searching source text for program names, or review-only rules - text matching proves nothing about behaviour, and prose rules drift.

## Consequences

- Good: the port count cannot creep, and there are no repository interfaces, mapping layers or interfaces with one implementation.
- Bad: adding an external program means adding a `Program` constant and its owner, which is deliberate friction.

## When to revisit

When a third production implementation or a new untestable integration appears, or a rule blocks a legitimate design; either is a change to this record, not a quiet exception.

## How we got here

- 15/10/2026: the captain asked whether hexagonal architecture and domain-driven design suit the harness without creating complexity; slice S0 declared the six ports, empty, so the inventory held from the first commit, and each later slice gave its port operations with their first caller.
- 22/10/2026: the time zone joined the `Clock` port and its rule (EDI-33).
- 02/12/2026: the git adapter's calls are checked for any that rewrites history (EDI-146).
- 28/12/2026: `Speech`, the speech program the core starts, became the seventh port, since a model and a sound server cannot run inside a fast test and the gate that speaks replies needs a fake ([speech](speech.md), EDI-464).
- 29/12/2026: the `Pipeline` port and its no-mistakes adapter, with the `NO_MISTAKES` program, were removed once every project was validated by EDI, leaving six ports; the validation item counted five, and the code, confirmed when the port went, held seven before it (EDI-350).
- 30/12/2026: an answer that reaches an interface that is not sealed, or a class that is neither a record nor an enum, fails the build, since the native image binds an answer's parts only through record components, enums and the subclasses a sealed type permits ([answer-binding](answer-binding.md), EDI-477).
