# The worker brief and the pipeline intent are written from one template and the task's own facts, and rewritten when the task is noted, and the brief leaves the full build to CI where CI runs

**Kind:** Design

## Context

The brief has fixed sections in order and stays within 120 lines (I-35), and a worker never addresses the captain (I-01).
Project rules come from the registry: craft rules, the AI scaffolding posture, the ship brief rules, no legacy below 1.0.0 and no SNAPSHOT.
For a project flagged `craftRules`, the captain's craftsmanship rules ride in the pipeline intent verbatim with the task's acceptance criteria (I-34), and the pipeline takes its intent only as the value of `--intent`.
The pipeline's reviewer judges a change against that intent alone, so a requirement stated only in the spec, or in a scope note recorded after dispatch, read as scope creep.
Until the time-booking tool's continuous capture is confirmed, a worker's report ends with a `worked:` line.
The captain's rule for every project is that CI runs the big full builds and workers run smaller, localised builds, with the local build and validation as the fallback where CI does not run.
A full build and a native build on the worker's machine repeat what CI runs on the merge request anyway, and slow every other worker on the same machine.

## Decision

`claude/worker/brief-template.md` holds every fixed sentence of the brief with named placeholders; `WorkerBriefs` fills them from `BriefFacts`, which `GatherBriefFacts` collects from the task, its worker, the registry entry, the dispatch, the base, the paths and the craft rules, and a line holding only a placeholder that fills in empty is dropped (`BriefTemplate`).
The task's notes are the captain's intent and the dispatch's `--spec` is the spec; `BriefSections` writes the variable sections: project rules, validation and delivery per kind and delivery mode, the definition of done, and a mechanical task's files and limits.
A ship delivered as a merge request on a project whose CI runs (`ciRuns`) leaves the full build to CI: its brief tells the worker to run the tests the change touches and the change's own end-to-end checks, and neither the project's `verify` nor its `nativeBuild`, to validate early with `edi validate` as soon as those checks pass, so CI starts on the request EDI publishes, to take the merge request's CI run on its last commit as the full-build evidence, and to run a wider local build only to diagnose a CI failure; the merge request body names the CI run it rests on and the targeted checks run locally (`BriefSections.delivery`).
A mechanical task's brief there adds that EDI runs the project's `verify` itself when it checks the done, so the worker does not run it either.
Verify runs the project's `quickChecks` there, EDI's own being the fast profile, so the validation's local run stays targeted too ([validations](validations.md)).
Where the project's CI does not run, the brief has the worker run the local native build only when the change can reach the image, and Verify's run of the verify command and the native build is the evidence; where no merge request carries the change, the local verification stays the evidence, with the local native build where the change can reach the image ([pipeline-steps](pipeline-steps.md), [local-native-builds](local-native-builds.md)).
A `draft-review` ship's brief gives `edi validate`, has the worker merge the base before each validation, says that EDI reviews, verifies, pushes the validated head, opens the draft with a text it composes and marks it ready, that the worker never pushes or touches the request itself, and how to answer the findings each inbox message carries; the worker writes its delivery note before it validates, since the description carries it, and its done needs the validation passed at its last commit ([validations](validations.md), [validation-checks](validation-checks.md)).
Where the project names `releaseLabels`, the brief also lists them and tells the worker to name the one its change needs on a line `Release label: <label>` of the delivery note, or to leave the default ([validation-publish](validation-publish.md)).
It names `edi push` for when EDI asks for it because a validation did not publish, and, where the project registers a forge, the three reads `edi forge` serves and that the worker holds no login ([worker-user](worker-user.md)).
The pipeline intent is written for it, since EDI's reviewer judges the change against it.
A `draft-review` ship's definition of done asks its delivery note for a section headed `After the merge` with one numbered step per line, or the single line `Nothing.`, and for a `Merge order` section when the merge must keep an order ([delivery](delivery.md)).
A `draft-review` ship's brief also asks, in one line, that the worker looks at a change a person can see in the browser it was launched with, keeps screenshots of it in the task directory and names their files in the delivery note, or says there what was not looked at where no browser starts (`BriefSections.LOOKING_AT_THE_CHANGE`, [workers-browser](workers-browser.md)).
Every ship's brief carries one bullet under Hard rules: nothing a person would see or use beyond the item is built before it is asked with `needs-decision` and answered, the item is built meanwhile without stopping, an addition still unanswered at the done is left out, and every technical choice is the worker's; a scout's brief has none (`BriefSections.additions`).
Every ship's definition of done names the `Added beyond the item` section, the single line `Nothing.` or one line per addition naming the answered decision that allowed it, in the sentence that names `After the merge`, or for a `local-branch`, `local-apply` or `report` delivery in the sentence that names its note ([delivery](delivery.md)).
When the item numbers its acceptance criteria, the same place of the definition of done also asks for the `Acceptance criteria` section, with the numbers to account for and the form of a line, without a line more in the brief; the criteria are read outside the store's transaction (`GatherBriefFacts.withTheCriteriaOfItsItem`), and an item without numbered criteria is not asked ([delivery](delivery.md)).
The rule takes one line and the statement none, so the fixed text of a ship's brief grew by one line, the limit stays 120, and a test holds both.
It states whom a step may need with the reasons for each, what a done is refused for with the machine's cap on the looks of a ticket, the one fact a step may name, and the rule each step keeps, with five steps that pass and six that are refused, the same the core's tests and the ship skill hold, and lists the open steps of the other ships of its ticket, whichever round they belong to ([merge-following](merge-following.md)), or on an evergreen key of the other tasks on that key (`StepsAfterLanding.openBesideTheWalkThroughOf`), so the worker sees what the captain is already asked and does not ask it again ([merge-following](merge-following.md)); the open stops of the ticket's walk-through are listed apart, each to be repeated word for word or left out with a reason ([captains-list](captains-list.md)).
A project with `craftRules: true` and no `memory/craft-rules.md` is refused at launch, and the definition of done asks for the `worked:` line only while the machine profile's `time.requireWorkedLine` is true.
Every brief for a project other than EDI carries the rule that text bound for the project or its tracker, a commit, a merge request's title and body, a story file or a decision record, never says "captain" or "commander", never uses the word "brief" or "briefs", which names a worker's instructions, and never carries an internal decision or question code: the worker writes "developer", says what the change does instead of naming a brief, and says a question and its answer in plain words, which the publish guard enforces ([publish-guard](publish-guard.md)).
A ship's brief, when the project keeps a decision log, says to record each architecture or design decision in the project's log in its own form, and only those ([decision-log](decision-log.md)).
`PipelineIntent.of` composes `intent.md` from a `## Captain's intent` section with the notes, a `## Spec` section with the brief's Spec section, a `## Commits` section that names the work key the pipeline puts in front of its own commit subjects and title and asks for summaries and titles that never start with a work key ([pipeline-commit-keys](pipeline-commit-keys.md)), and the craft rules block verbatim when the project is flagged; the brief gives the one command that passes it to the pipeline unchanged, with the steps the project's runs skip ([pipeline-steps](pipeline-steps.md)).
`WrittenBriefs` writes `brief.md`, and `intent.md` for a `draft-review` ship, at every launch and whenever the task is noted: `NoteTask` calls `RewriteBrief`, which rebuilds the facts for the task's latest worker and rewrites both while the task is in flight.
`DispatchTask` refuses a dispatch whose brief would run past 120 lines before it saves or defers it, naming the longest of the template's sections as each renders, so the primary shortens that section or points the worker to a file (`BriefLength`).
The count takes the captain's intent as one line and leaves out the plan a piloted ship carries in from its research task ([research-first](research-first.md)) and the open steps and stops of the tasks beside it, since the primary can shorten none of them.
A relaunch or a rewrite after a note is never refused.
`edi brief <task>` prints the brief as it stands, or with `--category` the brief a dispatch would write, refused as that dispatch would be.

## Why

The wording of the brief can be read and reviewed in one Markdown file, and the code decides only which parts apply.
The worker no longer assembles the intent by hand, so the rules block cannot be paraphrased or forgotten, and the reviewer judges the change against what the worker was actually asked for.
Turning the worked line off is one edit of the profile, with no change to the harness.
An addition asked before the build costs a question, while one found by the review costs its build and, on the record, a review round in six cases of ten; a rule in the brief alone is soft, so the done makes the statement exist, and the worker's freedom over technical choices keeps the questions few ([EDI-489-specification-driven-work](../research/EDI-489-specification-driven-work.md)).
CI's run on the merge request's last commit is stronger evidence than a local run on the worker's machine, and a merge request is ready for review only once that run is green, so leaving the full build to it lowers no quality bar while freeing the shared machine.

## Alternatives rejected

- Building the brief in code, or a template language with conditional sections - wording scattered across literals, or a second language for a handful of variants.
- Passing every steer into the intent - most steers answer a gate and say nothing about scope.
- An `edi intent` command the worker calls, or rewriting from an event follower - a new endpoint for what one file already does, or an intent that changes after the pipeline started.
- Counting the captain's intent - notes only grow, so a task could become impossible to dispatch, and refusing it would refuse the captain's words.
- Keeping the full local verification beside CI - it doubles the heaviest run on the machine every worker shares, for evidence CI gives on the merge request's last commit.
- A section of its own in the brief for the rule on additions - a heading and a sentence of its own cost lines that most briefs have to spare by three at most.

## Consequences

- Good: the template leaves room within the 120 lines AT-35 counts, a spec that would push a brief past them is refused when it is written rather than found by a test, and AT-34 reads the very file the worker passes.
- Bad: a note recorded after a pipeline run started does not reach that run, and the intent travels as one argument, fine for a task's spec but not for fleet-sized data.
- Bad: a written brief can still run past 120 lines on the captain's intent or a research plan, which the count leaves out.
- Bad: a ship's spec has one line less within the 120.
- Bad: a failure the targeted checks miss is found by CI, a push later than a local full build would have found it.

## When to revisit

When the pipeline reads its intent from a file or standard input, or lets a running run take a new intent.

## How we got here

- 16/10/2026: slice S3 built the brief from one template; slice S5 had EDI write the pipeline intent with the craft rules verbatim.
- 17/10/2026: slice S6 made the worked line depend on the machine profile.
- 22/10/2026: reviewers flagged requirements the spec stated as scope creep, so the intent carries the spec and follows every note (EDI-30).
- 23/10/2026: the decision-log rule in the brief was limited to architecture and design decisions (EDI-42).
- 23/10/2026: the intent tells the pipeline's agents that the work key is put in front of their commit summaries and title, so they leave it out (EDI-21).
- 26/10/2026: only a test held the brief to 120 lines, and three of 70 written briefs ran past them, so a dispatch now refuses an overlong brief, counting neither the captain's intent nor a research plan (EDI-79).
- 27/10/2026: a fix summary that began with the key had it written twice, so the intent says a summary or a title never starts with a work key (EDI-50).
- 27/10/2026: the pipeline command skips the steps the project registry decides, and the brief has the worker merge the base in before each run instead of letting the pipeline rebase (EDI-104).
- 10/11/2026: full builds left the brief of a ship on a project whose CI runs: the worker runs targeted checks, pushes early and takes the merge request's CI run as the full-build evidence, with the local build as the fallback where CI does not run, and EDI's pipeline test step runs the fast profile (EDI-251).
- 24/11/2026: workers copied the captain from the brief into a project's story files, so a brief for any project but EDI tells the worker to write "developer" and leave internal codes out (EDI-237).
- 01/12/2026: the publish guard came to refuse "brief" and "briefs" in a project's text, so the brief's rule warns the worker of that word too (EDI-331).
- 03/12/2026: the delivery note's steps after the merge have a fixed heading and a `Nothing.` line, so the core can refuse a done without them and list them to the captain (EDI-267).
- 07/12/2026: on a project whose validation is EDI's, the brief no longer tells the worker to mark the request ready for review, since EDI's Checks stage does ([validation-checks](validation-checks.md), EDI-148).
- 07/12/2026: a project whose validation is EDI's gets `edi validate` and its inbox messages in place of the no-mistakes call, and its done needs the validation passed (EDI-149).
- 15/12/2026: steps after the merge pointed elsewhere or repeated a step another delivery of the same ticket had named, so the brief states the rule each step keeps and lists the open steps of the tasks beside it, outside the count of its length (EDI-395).
- 21/12/2026: the deliveries of one ticket gather into one box, so the brief lists the open steps of the other slices of its ticket, or on an evergreen key of the other tasks on that key, which leaves out a dropped task and a task that is no ship, and takes in a task on the plan's own key or on a slice's own key ([captains-list](captains-list.md), EDI-397).
- 29/12/2026: no-mistakes was removed, so every `draft-review` brief gives `edi validate` and none gives the pipeline call (EDI-350).
- 29/12/2026: reviews found changes that built what nobody had asked for, so every ship's brief has an addition a person would see or use asked before it is built, and its definition of done asks the note to say what was added beyond the item ([delivery](delivery.md), EDI-496).
- 30/12/2026: a step the captain put back in a ticket round that had ended was missing from the brief of a later ship of the ticket, so the brief lists the open steps of the other ships of its ticket, whichever round they belong to ([merge-following](merge-following.md), EDI-458).
- 30/12/2026: a project that releases by label got requests without one, so its brief asks the worker to name the label in the delivery note (EDI-535).
- 30/12/2026: the brief states whom a step after the merge may need, its reasons, what a done is refused for with the machine's cap on looks, and the examples the core's tests hold it to, because workers wrote steps nobody but a test or EDI had to do ([delivery](delivery.md), EDI-458).
- 01/01/2027: each slice rewrites its ticket's walk-through, so the brief lists the open stops it accounts for apart from the steps it may not repeat (EDI-458).
- 02/01/2027: the brief names the forge reads EDI serves and `edi push` (EDI-318).
- 02/01/2027: a step may name one fact the core reads, so the brief gives the closed list of facts and the form a step names one in ([merge-following](merge-following.md), EDI-458).
- 02/01/2027: a `Word` also says where the act happens and how to undo it, so the brief names both items and its example holds them ([delivery](delivery.md), EDI-458).
- 02/01/2027: workers were given a browser that starts, so the brief asks for screenshots in the request when a person can see the change ([workers-browser](workers-browser.md), EDI-458).
- 02/01/2027: a worker holds no forge login, so the brief asks it to keep its screenshots in the task directory and name them in the note instead of posting them ([workers-browser](workers-browser.md), EDI-318).
- 02/01/2027: a done is refused for a numbered criterion the note leaves out, so the brief of such an item asks for the account ([delivery](delivery.md), EDI-500).
