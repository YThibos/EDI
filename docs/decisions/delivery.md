# Work is delivered as a merge request the captain merges, into the captain's checkout, or by its report, and a done counts only once its claims hold

**Kind:** Architecture

## Context

Workers do the work on their own branch and deliver a reviewable copy on the real repository; the captain merges by hand, and on some projects a merge to the main branch deploys.
EDI has no merge capability of any kind (I-03), and every merge request EDI or its pipeline opens is a draft (I-04).
Every merge request is ready for review by the time it is presented to the captain, and the captain may merge it before the worker's done arrives.
No pushed `pom.xml` may gain a SNAPSHOT version (I-11), and a delivery into the captain's checkout must leave their working tree as it was (I-07).
Some ships are operations on the machine with nothing to commit: no merge request can carry them, so their done was refused, and a `resolved` status left the task in flight with its worker and copy.
A busy worker receives a steer only when its turn ends ([steering](steering.md)), so a done reported inside that turn ran ahead of the steer, and its request was merged while the worker was still changing it.

## Decision

A project's delivery mode is `draft-review`, `local-branch`, `local-apply` or `report`, and a task may carry its own; the registry refuses `local-apply` and `report` as defaults, so both are asked for per task (`DeliveryMode.registryDefault`).
For `draft-review`, the worker runs `edi validate` against the intent EDI wrote ([worker-brief](worker-brief.md)); EDI's validation pushes the validated head and opens the request as a draft ([validation-publish](validation-publish.md)), marks it ready for review once its checks pass, or once Verify and Publish pass on a project whose CI does not run ([validation-checks](validation-checks.md)), the worker leaves the request to EDI, and the captain merges.
`RecordStatus` asks `DoneClaims` before it records any `done`; `DoneClaims` gathers what the done claims and the guard on the move to DELIVERED names every gap ([task-lifecycle](task-lifecycle.md)).
For a scout as for a ship, the done is refused while the task's inbox holds a message the worker has not acknowledged, naming every such message's number and how to acknowledge it, while the copy holds an uncommitted path, and while the task's run of record, its latest validation of record, is still at work ([task-lifecycle](task-lifecycle.md)).
For a ship it then checks that the branch adds no `-SNAPSHOT` word to any `pom.xml` line since `origin/<base>`, other than a module's parent reference to its own reactor's version ([publish-guard](publish-guard.md)) (`SnapshotVersions`), and for `draft-review` the open request from the task's branch, or else the latest merged one, comes from that branch, targets the base and shows the copy's head; it may be a draft, ready or merged, and a request closed without a merge, and an open one the forge shows conflicting with its target or with a check failing on its head, are gaps (`MergeRequestView.gapsAsTheHandOverOf`).
For `report` the task directory holds `report.md` (`Workplace.report`) and the copy holds no change, which `LandedWorkCheck` decides as it does for cleanup: nothing uncommitted, no nested repository and no commit beyond what `origin/<base>` holds.
For `draft-review` the task directory also holds `report.md` with a `## After the merge` section, which lists one numbered step per line or is the single line `Nothing.`; a done without that section is refused naming the heading, as a done without its request is (`DeliveryNote`, [merge-following](merge-following.md)).
Each step there opens with whom it needs: `Look (<reason>):` is for the captain's eyes, reason `signed in`, `looks`, `reads` or `own device`; `Word (<reason>):` is for the captain's authority, reason `server`, `credential`, `database`, `release`, `root`, `deletion` or `another team`; and `Check:` is EDI's, and holds a command in a code span, ` -> `, and the answer that passes (`StepKind`, `StepOpening`).
`StepNeedRules` makes a gap of the done of a step that opens with none of these, of a reason that is not one of its kind's, of a `Check:` without its command and its answer, of a fixed answer under `Look`, such as a status code or a test run, which a test proves, and, as never a step at all (`NeverAStep`), of an update of EDI, a choice, a story push and later work.
These rules on words are a second net and never the gate, which is the opening from a closed list, since a rule on words alone let a third of the wrong steps through and refused two of 25 right ones when it was measured on real steps.
So an update, a story push and later work are read only in how a sentence or an act opens (`ActOpening`), as in "Run `edi update` on the laptop", "Open the tracker and push the story" and "The next slice may start"; an act opens at the start of the step, behind a full stop, comma, colon or semicolon, or behind "and" or "then", with a lead-in such as "Please" or "After the merge" passed over.
An act behind any other opening gets through, as in "Open a terminal to run `edi update`", and that is the accepted limit of the rule, not a fault: a wrong step costs the captain a tick, and a look or a right refused by mistake is never asked.
On sentences mostly collected for being hard, the rule misses 47 of 109 wrong steps and refuses none of 144 right ones.
A choice is a step that opens with "Decide" or "Settle"; "Choose" and "Say whether" open a look at a page as often as a decision, so they get through, by the same limit.
A number is a status code only where it stands as an answer (`FixedAnswer`).
A note with a `Look` lists what was proven before the merge, and how, under `## Proven before the merge`, and the done is refused without it, for more looks than the walk-through of the ticket holds, for more than 2 asks for the captain's word, and for an ask that leaves out `- Where: <the place the act changes>` or `- Undo: <how to take it back>` in the list indented under it (`AsksOfTheCaptain`, `AskedAct`).
The note's looks are the whole walk-through of the ticket, so the done is also refused for each open stop of another slice of the running round that the note neither repeats word for word as a `Look` nor names under `## Stops left out` as `` - `step:<task>:<number>`: <why> `` (`WalkThroughRewrite`, `StopsLeftOut`, [captains-list](captains-list.md)).
A stop kept word for word keeps its links as well, so the rules below on the words and links of a step are not asked of it again, since its links open from the slice that first wrote it.
A walk-through holds 10 looks unless the machine profile sets `walkThrough.mostStops`, which is read at each done, and the refusal tells the worker to ask for a higher limit when every look still needs the captain's eyes, since what needs checking is checked.
A `Word` or a `Check` may also end with the one fact that shows it done, `` Met once: `<fact>`. ``, from the closed list of [merge-following](merge-following.md), and the core reads it at the done: a step that is already met is a gap that says what shows it (`StepsAlreadyMet`), and a fact outside the list, a second one, one that is not at the step's end and one written in any other way is a gap as well, since nothing would read it (`StrayFact`).
The rule is one: the step is read as its words only, a word being a run of letters and digits and everything else a separator, and outside that closing neither "met" followed by "once", nor "metonce", nor a code span with a fact of the list may stand in it, so no sign around the two words or between them hides them.

| Written in a `Word` or a `Check` | Outcome |
|---|---|
| `` Met once: `installed fit-lamp`. `` as the step's end, before its checklist | read as its fact |
| the same with a fact outside the list | refused, naming the list |
| the same twice, or with words after it | refused |
| the words in another case, without the colon or with another separator | refused |
| the words inside a code span, or with emphasis signs around either or both whole words | refused |
| the words in a sentence that names no fact | refused, and the worker words it otherwise |
| other words and a code span with a fact of the list | refused |
| other words, or the two words with a sign inside one of them or with letters or digits between them, as an HTML tag puts there, and no such code span: the stated limit of the rule | plain text, since nothing tells it from any other sentence |

A fact that does not hold yet, or that cannot be read, holds no done.
A fact on a `Look` is a gap, since only the captain's own tick closes a `Look`.
Each step also stands on its own, and `StepTextRules` makes every step that does not a gap of the done as well, each gap naming the step's number, the rule it breaks and a rewrite that would pass: one that holds, as a whole word in any case, "above", "below", "earlier", "previous", "the following", "that directory" or "this directory"; a `Look` or a `Word` with fewer than four words outside code spans and links; one that names a path ending in `.md`, `.html`, `.pdf`, `.png`, `.txt` or `.json` outside a link and a code span; one that links to a heading its note does not have; and one that asks the same as an earlier step of the note or as an open step of another ship of its ticket, whichever round that ship belongs to ([merge-following](merge-following.md)), or on an evergreen key another task on that key, its text and its checklist equal but for case and whitespace, and its kind the same unless either step is unmarked (`WrittenStep.asksTheSameAs`).
Every ship's note, whatever its delivery, also holds a `## Added beyond the item` section: the single line `Nothing.`, or one list line `- D<n>: <what a person sees or uses>` per addition, where `D<n>` is a decision of the task the captain has answered (`AdditionsStatement`).
The done is refused without that section, with it empty, with a line of another form, and with a line whose decision is open, belongs to another task or does not exist, each gap naming the line and the form it must take; whether the answer allowed the addition is for the review to read.
A question about an addition that is still open holds no done, since the addition stays out of the change, and a scout's done is not asked for the section, since a scout builds nothing.
Where EDI composes the request's description the note carries the section into it: on EDI's own repository as written, and on any other project with each addition in plain words and no decision code, and without the stops left out, since internal codes and calls stay invisible to a project's readers ([publish-guard](publish-guard.md), `DeliveryNote.asAProjectsReadersSeeIt`).
The rule is checked at the done alone, so a note written before it, on a delivery already past its done, is listed at the merge as it is.
A ship whose item numbers its acceptance criteria also accounts for each of them under `## Acceptance criteria`, whatever its delivery: one line per number, `<number>. <the test or the command that shows it>`, or `<number>. Not met: <why>` (`CriteriaAccount`).
A line opens at the margin and outside a code fence, as an item's own criteria do, so a number inside the evidence of one criterion is never the line of another.
The done is refused when a number has no line or a criterion is reported as not met without a reason, naming the numbers (`AccountedCriteria`); whether the named evidence shows the criterion is for the reviewer to judge ([validation-reviewer](validation-reviewer.md)).
`CriteriaOfTheItem` takes the criteria from the section headed `Acceptance criteria` of the task's own record, its notes and then its spec, and without one from the first issue, open or closed, whose title opens with the task's work key in the repository of its project ([forge-adapters](forge-adapters.md)).
Criteria count as numbered when every item of the section's list carries a number and they count on from 1, as `ops/backlog/backlog.mjs` reads them; bulleted ones ask nothing.
No issue is read for a project tracked elsewhere, such as in JIRA, for a follow-up on a key while an earlier ship on it stands, since that one accounts for the issue, or for a slice keyed on its plan's own umbrella, which builds only a part of it, so those account only for criteria their own record numbers.
A task that takes over from a dropped one is no such follow-up, so the earliest ship on a key that was not dropped always accounts for the issue.
An issue the forge cannot show at that moment holds the done like every other forge call of its claims, while a brief is written without the section and the refusal then says what is missing.
That holds for a launch that goes on: building work below the model for urgent work is refused while its item's priority cannot be read, unless the captain's word for a smaller model is recorded on the task ([dispatch-routing](dispatch-routing.md)).
A criterion reported as not met never refuses the done: as the done is accepted, `AskAboutCriteriaNotMet` raises one decision on the task in the core's name, with each such criterion, its reason marked as the worker's words ([worker-words](worker-words.md)), and the choice to have them met, to accept the delivery without them, or to accept it and queue them as an item of their own (`CriteriaNotMet`).
The open question holds its task like any other, so a `report` delivery is retired only once it is answered.
What an answer does follows from whether it accepts the delivery (`CriteriaNotMet.sendsItsTaskBack`), and only an option of the card accepts it, so words of his own that mean one are recorded with that option:

| The answer | The task delivered or ready | The task already changing | Its request merged | A later done that reports the same criteria not met |
|---|---|---|---|---|
| to have them met, or words without an option | its worker gets the answer, and the task is changing again ([task-lifecycle](task-lifecycle.md)) | its worker gets the answer | nothing is sent, and a follow-up task meets them | is asked again |
| to accept the delivery, without them or with an item of their own | stays as it is | stays as it is | stays as it is | is not asked again |
| closed as overtaken by another decision | stays as it is | stays as it is | stays as it is | is not asked again |

For a task of the primary's own the primary is woken instead of a worker.
A later done with the same account raises nothing twice, except as the table says; a changed account raises the question anew, and one that reports every criterion met says so in the question that is still open.
A scout's done claims only its findings: the task directory holds `report.md`, or the done is refused naming that path.
A refused done names every gap in one sentence, is recorded as `DeliveryRefused`, and leaves the worker's status as it was.
These claims are checked when the done is reported, and for a mechanical task the mechanical check then gates the delivery ([mechanical-tasks](mechanical-tasks.md)).
`DeliverAcceptedWork` then delivers by mode, and for `report` runs `CleanUpTask` at once, since the report is the whole delivery and nothing waits for the captain.
`local-branch` fetches the branch into the captain's checkout from the project's clone, which has fetched it from the copy ([isolated-copies](isolated-copies.md)), which moves one ref forward or is refused, and records `BranchDeliveredToCaptain` only when the checkout's branch holds the copy's head (`CaptainCheckouts`).
`local-apply` merges the base and the branch in memory with `git merge-tree`, writes the diff from the base to the result as `change.patch`, and applies it with `git apply` only when it touches no file with uncommitted work and deletes, renames or changes the mode of nothing; otherwise it records `ChangeNotApplied` with the patch's path.
A validation of record's Publish stage pushes the validated head and opens or updates the request ([validation-publish](validation-publish.md)), and once the Publish stage of the task's latest validation of record passed, the done's delivered head is the head it published.
When a validation did not publish, the worker runs `edi push`, with which the core fetches its branch, checks it and pushes it ([publish-guard](publish-guard.md)), and `edi deliver <task>` then opens the draft behind the same guards: the push checks of `PublishCheck.checkPush` ([publish-guard](publish-guard.md)), a draft only, the key and title as its title, a body without agent attribution (`DraftProposal`), and every claim above.
`edi push` is refused for a branch whose request was merged, and `edi deliver` for a clone that would push to another repository than the registered one.
The push itself is refused a SNAPSHOT version in any outgoing commit ([publish-guard](publish-guard.md)); the done checks the branch again, since a `local-branch` or `local-apply` delivery is never pushed.

## Why

The captain keeps the merge, which may deploy, in their own hands, and every delivery is reviewable before it lands.
The done checks what the captain needs, the work at its head on the forge from the right branch to the right base, whatever order the pipeline, the worker and the captain act in.
A message that waits unacknowledged, an uncommitted path and a validation still at work may each still change the work after the done, so the done waits for all three, and the refusal sends the worker to its inbox in its own terminal.
The captain's checkout changes only in the way they asked, and anything that could lose their work waits for their own look at the patch.
A machine operation is a property of one task, and a project defaulting to `report` would have every code ship refused at its done.
An operation finishes on what proves it, its report and a copy with nothing in it to lose, instead of staying in flight for want of a merge request.

The reviews of 178 branches raised 1,101 findings, and 398 of them said the change did not match what was asked, often an addition nobody had asked for that was built, reviewed and changed again ([EDI-489-specification-driven-work](../research/EDI-489-specification-driven-work.md)).
The core cannot see an addition in a diff, so it makes the statement exist and rest on an answered decision, the one record of the captain's word it can check, while the review reads whether the statement is true.

Whether a step is truly an act of the captain is a judgement the rule's words leave to the worker, while what code can check, a step that points elsewhere, is only a path or repeats an open step, it refuses, since a soft rule in the brief alone let such steps through.

## Alternatives rejected

- EDI merging green requests - forbidden by I-03.
- Checking claims later in the supervision round - the worker would stop believing its work delivered.
- Refusing only while a message waits unreceived - a worker that has read a steer but not yet acted on it would still report done ahead of it.
- Demanding, or restoring, the draft state at the done - it undoes the captain's own marking.
- Pushing into the captain's checkout, or cherry-picking into it - a push can move a checked-out working tree, and a cherry-pick commits.
- Sub-headings per kind of step - a word in front of each step says it in the step itself, and a heading of its own keeps the notes apart.
- A "same as" reference between steps - it points elsewhere, so the worker sees the open steps in its brief and a repeat is refused instead.
- A task kind for operations - an operation is a ship in every respect but how its work arrives, so a kind would repeat each ship rule in intake, dispatch, branches and briefs.
- Accepting an operation's done and leaving its retirement to `edi cleanup` - the task would stay in flight until someone remembered it, the failure the mode exists to remove.
- The statement in the pull request alone - where the pipeline composes that text the section is lost, and a local or report delivery has no request.
- An addition described in words without its decision - the core could check nothing, and the captain's word would not be on record.
- Holding the done until the question about an addition is answered - the item would wait on a question outside it.

## Consequences

- Good: nothing reaches a base branch without the captain's action, and a worker learns at once, in its own terminal, what keeps its work from being delivered.
- Bad: every delivery waits for the captain, a done waits for one forge call, and a forge outage refuses a done until the forge answers.
- Bad: a security-sensitive change that only adds or modifies files is applied locally like any other.
- Bad: a worker that acts on a message but forgets `edi inbox ack` is refused until it acknowledges it.
- Bad: every ship's note carries one more section, `Nothing.` on most deliveries.
- Bad: a `report` done fetches the clone's origin twice, for its claim and its cleanup, and closes the worker's window while its `edi status done` returns.

## When to revisit

Never for the merge authority; the claims are revisited when a delivery mode other than `draft-review` needs a review before it lands.

## How we got here

- 15/10/2026: the captain set the flow of drafts they merge; the specification had the pipeline open the draft itself.
- 16/10/2026: slice S3 fetched a `local-branch` ship into the captain's checkout by its ref; slice S5 added the claims of a done, `local-apply` and `edi deliver`.
- 21/10/2026: a done was refused because the captain had marked or merged its request first, so the done stopped demanding a draft (EDI-23).
- 23/10/2026: an operation with nothing to push could not report done, so the `report` delivery finishes a task on its report and a copy that holds no change, and the captain kept it out of the registry's defaults (EDI-41).
- 26/10/2026: a done reported inside a turn ran ahead of a steer that arrived at the turn's end, so a done waits until every message in the task's inbox is acknowledged, and the record now places the mechanical check after the claims, gating the delivery (EDI-52).
- 26/10/2026: the EDI-74 review found a scout's done accepted without its report, which only its cleanup asked for, so the done claims the report (EDI-77).
- 27/10/2026: the publish guard refuses a SNAPSHOT version at the push, and the done keeps its own check for deliveries that are never pushed (EDI-78).
- 27/10/2026: a project whose CI does not run skips the pipeline's CI step, so its worker marks the request ready once the pipeline passes, on the local verification (EDI-104).
- 03/11/2026: a module's parent reference to its own reactor's SNAPSHOT version no longer refuses a done (EDI-167).
- 25/11/2026: the claims became the guard on the move to DELIVERED, which also refuses a copy with uncommitted paths and a pipeline run still at work (EDI-86).
- 03/12/2026: a merged change needed a script run by hand on a test server, and its delivery note said so while the merge was recorded without anyone reading it out, so a `draft-review` done claims the note's "After the merge" section (EDI-267).
- 04/12/2026: a validation of record publishes the head and opens or updates the request itself, its published head becomes the delivered head, and `edi deliver` stays for a task whose validation did not publish (EDI-147).
- 07/12/2026: on a project whose validation is EDI's, EDI marks the request ready for review once its checks pass, or once Verify and Publish pass where CI does not run, and the brief leaves it to EDI ([validation-checks](validation-checks.md), EDI-148).
- 07/12/2026: on a project whose validation is EDI's, the done waits for its running validation of record as it waits for a running pipeline run (EDI-149).
- 14/12/2026: a ship's done is refused while the forge shows its open request conflicting with its target or a check failing on its head, a merged request being judged as before, while a draft is still delivered ([task-lifecycle](task-lifecycle.md), EDI-161).
- 15/12/2026: steps after the merge pointed elsewhere, were only a path, were no act of the captain or repeated an open step, so the done refuses a step that breaks the rule each step keeps (EDI-395).
- 21/12/2026: the deliveries of one ticket gather into one box, so a step is refused when it asks the same as an open step of another slice of its ticket, or on an evergreen key another task on that key, which leaves out a dropped task and a task that is no ship, and takes in a task on the plan's own key or on a slice's own key ([captains-list](captains-list.md), EDI-397).
- 29/12/2026: a local delivery fetches from the project's clone, which reads the copy by fetching (EDI-317).
- 29/12/2026: with no-mistakes removed, every `draft-review` request is pushed, opened and marked ready by EDI's validation, and a done waits only on the task's latest validation of record (EDI-350).
- 29/12/2026: 398 of 1,101 review findings said a change did not match what was asked, so every ship's note says what it added beyond the item, each addition naming a decision answered on its task, and a done without that is refused, while the description of a project other than EDI shows each addition without its code (EDI-496).
- 30/12/2026: a step the captain put back in a ticket round that had ended was open on his list while a later ship of the ticket could list it again, so a done is refused for a step equal to an open step of another ship of its ticket, whichever round that ship belongs to ([merge-following](merge-following.md), EDI-458).
- 30/12/2026: steps reached the captain that a test, EDI or nobody had to do, so a done accepts only a step that says whom it needs and why, refuses an update, a choice, a story push, later work and a fixed answer for the captain's eyes, asks for what was proven before the merge, and caps the asks, the looks of a ticket at 10 as a setting of the machine profile because the captain wanted no hard cap (EDI-458).
- 30/12/2026: a rule that read a whole step for an update, a story push or later work was corrected in six reviews and still misread new sentences, so it reads only how a sentence or an act opens and its misses are an accepted limit, as the captain chose (EDI-458).
- 01/01/2027: each slice of a ticket added its looks to those still open, so a note's looks are the ticket's whole walk-through, and a done that leaves out an open stop without a reason is refused (EDI-458).
- 02/01/2027: a worker holds no forge login, so `edi push` has the core push its branch before `edi deliver` opens the draft (EDI-318).
- 02/01/2027: two of the 77 steps of 23 December were already met when they were listed, so a done is refused for a step whose named fact already holds (EDI-458).
- 02/01/2027: four review rounds each found one more spelling of `Met once:` that no rule read, so the words of a step are compared with every sign read as a separator, and what that leaves unread is the last row of the table (EDI-458).
- 02/01/2027: the captain gives his word on the sitrep page from what the step says, so a `Word` also says where the act happens and how to undo it, and a done without them is refused ([captains-list](captains-list.md), EDI-458).
- 02/01/2027: a criterion of an item could stay unbuilt without anyone saying so, so a delivery accounts for every numbered criterion with its evidence, a done that leaves one out is refused, and one not met is put to the captain (Q4 A, EDI-500).
