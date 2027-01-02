# Behaviour a person sees is specified in Cucumber scenarios, played at the application layer, and everything else stays with small tests

**Kind:** Design

## Context

The reviews of 178 branches raised 1,101 findings, and 398 of them say the change did not match what was asked ([EDI-489](../research/EDI-489-specification-driven-work.md)).
Of 363 defects sorted by cause, 129 show only when a sequence of events is played through the application, and 96 of those fall under nine situations that recur ([EDI-509](../research/EDI-509-causes-of-defects.md), section 3.3).
The stand-ins to play such a sequence existed, but what EDI does for a person was written only in test code, where nobody but a programmer reads it and no acceptance criterion can point at it.

## Decision

Behaviour a person sees and uses is written as scenarios in a feature file under `edi-core/src/test/resources/behaviour`, one file per feature, in the words a person uses for it.
A scenario is for what EDI shows, accepts, refuses or remembers for a person, above all over a sequence of events.
Technical behaviour, internal structure, parsing, edge values and shell scripts get no scenario and stay with small, quick tests, as does every further example of a rule a scenario already shows.

For each feature that keeps state, each of these nine situations is asked, and each that applies becomes a scenario:

- a later step fails after an earlier one was recorded;
- the same thing happens a second time: a second run, a second raise or a repeated event;
- a stored copy is read after the world moved on;
- the task takes another route than the usual one: merged elsewhere, kept local, handed over, dropped or taken by the primary session;
- the core or a session stops and comes back: a restart, a resume, a relaunch or an update;
- there are two of a kind on one task: two decisions, two holds, two boards or two sessions;
- one of several fails, and the rest must go on;
- two things happen at once, or in another order;
- the store already holds rows from before the change.

`BehaviourAtTheApplicationLayerTest` plays every scenario on the application's own services through `TestHome`, without Spring, Docker or an external program.
The forge, the tracker, the worker runtime and the clock are in-memory stand-ins, and the store is the real SQLite store in a throwaway directory, since the store is no port ([ports-and-architecture-rules](ports-and-architecture-rules.md)).
`BehaviourOverHttpTest` plays the scenarios tagged `@over-http`, at most two in all, from the same feature file through a Spring core and real HTTP.
The steps speak to `PlayedEdi`, which `EdiAtTheApplicationLayer` and `EdiOverHttp` implement, so a scenario reads the same on both.
Both suites are ordinary test classes of `./mvnw verify`, and the first is in the fast profile too.

The build fails when a scenario does not hold and when a step has no definition, which `BehaviourGuardsTheBuildTest` proves on the two feature files under `behaviour-that-fails`.
Every scenario has a name of its own, which the same test checks, so a numbered acceptance criterion can name its scenario.
The command in [development](../development.md#scenarios) plays one scenario by its name, and `PlayedScenarios` fails a run that played none, so a misspelt name never passes.

Cucumber-JVM is a test dependency of `edi-core` alone, pinned by `cucumber.version` in the root `pom.xml`, which Renovate follows like every other version there ([dependency-upkeep-and-scanners](dependency-upkeep-and-scanners.md)); `BehaviourGuardsTheBuildTest` refuses another scope in any module.

## Why

A scenario says what a person gets in words the person can check, and the build holds EDI to it.
At the application layer a scenario usually takes tens of milliseconds and the slowest about half a second, so the outer tests stay cheap, and two over HTTP show that the same behaviour reaches the console.
The nine situations come from EDI's own defects, so asking them puts scenarios where faults were found.
Scenarios for technical behaviour would add a layer of wording between a programmer and a test that only programmers read.

## Alternatives rejected

- Every scenario through Spring and HTTP - two to five seconds each instead of tens of milliseconds, for the same rule.
- Scenarios for everything, in place of unit tests - each further example costs a step definition and reads worse than a table in a unit test.
- Keeping behaviour in JUnit tests with long names - the names say one sentence and hide the steps, and a criterion cannot be read beside them.
- A specification kit such as Spec Kit - its ideas are used, and nothing of it is installed ([EDI-489](../research/EDI-489-specification-driven-work.md)).
- Tagging each scenario with the item and the criterion it shows - a scenario outlives the item, so the criterion names the scenario instead.
- Selecting a scenario by its line in the file - the line moves with every edit above it.

## Consequences

- Good: an acceptance criterion, a delivery and a scenario can carry the same name.
- Good: breaking a rule the scenarios cover names the broken behaviour in the build's own output.
- Bad: each feature needs its own step definitions, several times as many lines as its first scenarios.
- Bad: a scenario on behaviour that runs git, such as the following of a merge, needs fixture repositories, so it cannot be played without an external program as these are.

## When to revisit

When the step definitions cost more to keep than the scenarios find, or the scenarios take a noticeable part of the build.

## How we got here

- 29/12/2026: the captain asked for the behaviour a person sees to be agreed in scenarios, and for today's behaviour to be covered afterwards; Cucumber counts as an established test library beside JUnit, ArchUnit and AssertJ.
- 30/12/2026: the nine situations of EDI-509 became the questions asked of each feature, and the record of findings the order in which features are covered.
- 02/01/2027: the trial covered the captain's decisions with 13 scenarios, two of them over HTTP too; of eight rules broken on purpose the scenarios noticed all eight, and the other tests run against them missed two, one failed ticket holding up the next and an open question lost by an update (EDI-502).
- 02/01/2027: urgent work became the second feature, with six scenarios on the model a brief names, the captain's word for a smaller one and the single wake; launching and relaunching run git, so they stay with `UrgentWorkTest` (EDI-546).
- 02/01/2027: the face behind the terminal became the third feature, with seven scenarios on EDI speaking, which wait for what the visor shows by itself; each other way a speech ends stays with `SpeakingOnTheVisorTest` (EDI-527).
- 02/01/2027: the replies read aloud became the fourth feature, with ten scenarios on the kinds the captain chose, news that arrives while EDI writes or is read aloud, a restart and an update (EDI-511).
