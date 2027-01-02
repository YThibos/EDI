# Research before implementation is a piloted switch that queues a planning scout, and an item is read for what it leaves open before its ship is dispatched

**Kind:** Design

## Context

The captain wondered whether a researcher on a stronger model should always plan before a weaker implementer builds, and asked for the idea to be explored rather than imposed.
Work in `implementation-unplanned`, and bugs with an unknown cause, have no settled plan, while the other categories and the EDI project do not need one.
The reviews of 178 branches raised 1,101 findings, and 398 of them say the change did not match what was asked; 233 of the 420 questions those reviews asked could have been settled by a sentence in the item ([the EDI-489 report](../research/EDI-489-specification-driven-work.md)).
Task costs and the pipeline's review records already exist for each cleaned-up task ([cleanup](cleanup.md)).

## Decision

`researchFirst: true` is accepted only on `implementation-unplanned` and `bugfix`, and `edi dispatch --category bugfix --cause-unknown` says a bug's cause is not established; the project registered as EDI is exempt by name, and a researcher weaker than the implementer is refused ([dispatch-routing](dispatch-routing.md)).
At a ship's first dispatch, `DispatchRules.researchFirstFor` decides; when research comes first, `ResearchBeforeImplementation` records in one transaction a scout `Plan: <title>` with the ship's intent, project, key and base, the ship waiting for it, the ship's dispatch as `implementation`, and `ResearchQueuedFirst`, and prepares the scout's dispatch so a scout that cannot be dispatched refuses the whole dispatch.
The scout is asked for numbered steps naming files, classes and tests, the full acceptance criteria and how each is verified.
The ship's later dispatch waits until the scout is done and its report exists, and every launch of the ship opens its brief's Spec section with that report verbatim ([worker-brief](worker-brief.md)).
Every ship dispatched with unplanned work in an eligible category is recorded in `unplanned_ship`, with or without its research task, and cleanup records each ship's review rounds and first-round findings (`ReviewCounted`).
`ResearchFirstPilot` follows the event log, and once ten planned ships have finished it raises one decision on the captain item `research-first-pilot` with both groups' averages of tokens, review rounds, findings and review fixes, recommending the rule only when planned ships needed no more review or rework.

Before the first dispatch of a ship from an item, the primary reads the item against five points: what is left out, behaviour in the cases the criteria do not name, what a person will see, defaults, and what must not change; the `edi-ship` skill holds the points, and for an item whose feature keeps state the nine situations of [the EDI-509 report](../research/EDI-509-causes-of-defects.md) under the second one.
A criterion about behaviour that names no trigger, or no response a person can check, is an open point, and a technical choice never is.
It puts at most five questions to the captain in one round, each a decision raised on the ship, which holds the ship until it is answered, and writes each answer into the item as a requirement and into the task's notes.
`edi task questions <task> --asked D212,D213` records the round once every named decision of the task is answered, and `--none` records that the reading found nothing open; `RecordItemReading` records either as the event `ItemRead`, whose `asked` names the decisions and is empty when there were none.
`DispatchTask` refuses a first dispatch under `dispatch.item-read` while no `ItemRead` of the ship is recorded, and names the command; `edi brief` still shows the brief.
`ItemReading.isOwedBefore` says which ships owe a reading: every ship on the project registered as EDI, and on any other project a ship that carries a size, since a size comes from an item ([dispatch-routing](dispatch-routing.md)); a `mechanical` dispatch, a task of size XS and a scout owe none, and a ship dispatched before is never refused.
A plan's slice follows the same rule, and the round that cannot dispatch it wakes the primary with the command ([plans](plans.md)).

## Why

The policy is built as a switch, measured, and decided by the captain with numbers; the comparison uses only records EDI keeps anyway.
The plan reaches the implementer in the brief section kept for build instructions, and nothing new is needed to queue, block or launch either task.
Quality decides the recommendation and tokens are shown beside it, since quality is never traded for cost.
A question before the build costs one round, where the same question from a review costs a build and a review round as well.
The record is an event because the log already keeps what the steps after a merge are read from, so no table holds a fact that never changes ([store](store.md)).
The refusal makes the reading impossible to forget, and a record that says nothing was open keeps an item that is clear from waiting at all.

## Alternatives rejected

- Making it the default unmeasured, or leaving it out - the captain asked for it to be explored.
- Starting the ship automatically when the plan is written - nobody could look at the plan first.
- Alternating the switch between eligible ships - the switch would no longer mean what it says.
- Refusing every ship on every project until its item is read - a chat request or a ticket without an item has nothing to read against the five points.
- Leaving a plan's slices out, since the captain settled the plan - a slice's item leaves its own points open.
- Refusing the record while the item on the forge lacks the answers - the core reads no issue, so the skill says to write them back.

## Consequences

- Good: a piloted ship is an ordinary queued task blocked by an ordinary scout, visible everywhere.
- Bad: piloted ships take an extra task and an extra dispatch, and with the switch on from the first day the pilot has no baseline and recommends switching it off.
- Good: the questions a review would ask after the build reach the captain in one round before it.
- Bad: a ship on another project that comes from an item but was added without its size is not refused.
- Bad: the core knows that the reading was recorded, not that it was done well.

## When to revisit

When the captain answers the pilot's decision, or the record of questions before and after the build shows that the reading saves none.

## How we got here

- 15/10/2026: the specification made research first a piloted switch.
- 17/10/2026: slice S6 built the queued scout, the plan in the ship's brief and the pilot.
- 02/01/2027: an item is read for what it leaves open before its ship is dispatched, on the captain's answers of 29 and 30 December 2026, and the ships it covers are those of the EDI project and those that carry a size, on his answer of 2 January 2027 (EDI-501).
