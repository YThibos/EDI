# Delivery

EDI never merges: every change reaches the captain as a draft the captain merges, or in the captain's own checkout on request, and an operation with nothing to commit is delivered by its report ([delivery](decisions/delivery.md)).

## Delivery modes

A project's registry entry sets its `delivery` (see [Configuration](configuration.md#the-project-registry)):

- `draft-review`, the default: EDI's own validation pushes the validated head, opens a draft merge or pull request and marks it ready for review itself ([validation-checks](decisions/validation-checks.md)).
- `local-branch`: the work arrives in the project's `captainCheckout` by a ref-only fetch ([delivery](decisions/delivery.md)).
- `local-apply`, which one task may ask for with `--delivery local-apply`: the work arrives in the captain's checkout as an uncommitted patch.
- `report`, which one task may ask for with `--delivery report`, for an operation on the machine with nothing to commit: the worker's report in the task directory is the delivery, its done counts once the report exists and the copy holds no change, and EDI then retires the task.

Accepted work reaches the captain by its delivery mode ([delivery](decisions/delivery.md)).

## A ship's validation

A `draft-review` ship's brief gives `edi validate` and the intent EDI wrote, craft rules included, and has the worker merge the base in with a merge commit, never a rebase ([worker-brief](decisions/worker-brief.md), [pipeline-steps](decisions/pipeline-steps.md)).
The validation's reviewer runs on the model and effort of the dispatch rules' `pipeline` entry ([pipeline-agent](decisions/pipeline-agent.md)), and every commit and request title starts with the work key ([pipeline-commit-keys](decisions/pipeline-commit-keys.md)).
The intent carries the task's notes and the brief's spec, so the review judges the change against what the worker was asked for, and EDI rewrites it, with the brief, whenever the task is noted ([worker-brief](decisions/worker-brief.md)).
Its done counts only once its merge request is at the copy's head and either merged, or open, as a draft or ready for review, without a conflict with its target or a check failing on its head, and its branch adds no SNAPSHOT version ([delivery](decisions/delivery.md)).
`gh` and `glab` must be logged in for draft reviews (see [Tools EDI drives](tooling.md)).

## EDI's own validation

Every project is validated by EDI: a ship's worker runs `edi validate` once its change is ready, and every project's registry entry says `validation: edi`; an entry without it, or with any other value, is refused, naming the line to add or change ([validations](decisions/validations.md)).
Each validation runs its Verify stage in a worktree pinned at the head: the project's `quickChecks` and the publish check where its CI runs, and its `verify` command, its `nativeBuild` and the publish check where it does not.
Beside Verify, a reviewer that EDI launches and supervises reads the change in the same worktree and judges it against the intent and the project's review rules ([validation-reviewer](decisions/validation-reviewer.md)).
It only reads, takes the validation pipeline's model and effort, runs one at a time on the machine and never while a worker stands on the usage limit, and resumes at the reset when it hits the limit itself.
Of the reviews that wait, EDI takes the one whose task has the highest priority first, read from the `priority-` label of its GitHub issue, and among equals the one that has waited longest; a task without such a label counts as normal, and `edi validation status` says behind which validations a review waits and since when.
A reviewer that a restart of the core cut off, or that wrote nothing for `supervision.reviewerSilentAfter`, is ended and its review starts again at the same head; after a second silence the validation fails with that reason, and its worker is told that it may validate again.
On a project whose registry entry sets `endToEnd: true`, Verify ends with an end-to-end session: once its commands passed, EDI launches a session that starts the project in the same worktree, against a database and files made for that run, and tries what the change touches ([validation-end-to-end](decisions/validation-end-to-end.md)).
It waits in the reviewers' queue, publishes nothing, and its findings are Verify's, which the worker answers with `edi validation answer Verify`.
The review rules live in the project's `.edi/review.md`: each `##` section is headed by the path globs it applies to, in backticks, or `Everywhere`, and every finding keeps the commit of the rules it was judged against.
The reviewer's findings reach the worker as one inbox message.

A validation of record is the task's run of record: starting one on a delivered or ready task makes it changing again, because its head is validated again, a done is refused while it runs, and the request reads as ready for review only once it passed at the request's head ([task-lifecycle](decisions/task-lifecycle.md)).
The worker is told in its inbox when its validation passed, after EDI marked the request ready, and then reports done.
A shadow validation in the store is listed in `edi validation status` by its number, head and outcome, and moves no stage.

Each validation first checks that the head holds its target branch, and when it does not, tells the worker once per move of the target to merge it with a merge commit, never a rebase ([validation-fix-loop](decisions/validation-fix-loop.md)).
The worker fixes each finding with a commit on top and answers it, or dismisses it with a reason the next review round reads; a finding raised again after its dismissal goes to the captain.
A repair starts with the test that fails without it, or its commit message says why no test can show it, and that message names the other places that hold the same rule and whether each was changed or checked.
The reviewer raises a repair with neither that test nor a reason that holds, and one that names no other place where one exists; no answer is refused for it.
The next round reviews only what changed since the last reviewed head, or only the resolution of a merge of the target, while Verify runs in full.
On a `draft-review` ship of a project with a forge, a validation of record whose other stages passed then pushes the validated head on the project's bound account and opens or updates the draft, with a title and description EDI composes from the task's acceptance criteria, the Verify evidence and the worker's delivery note ([validation-publish](decisions/validation-publish.md)).
The next publication keeps a title, a release label or a draft state that a person changed on the forge, and always replaces the description ([validation-publish](decisions/validation-publish.md)).
Its Checks stage then reads the request's checks and mergeability at the published head in each delivery round: a failing check or a conflict with the target goes back to the worker to fix on top or to merge the target, and once the checks pass, or at once where the project's CI does not run, EDI marks the request ready for review and stops watching it ([validation-checks](decisions/validation-checks.md)).
That stage waits at most two hours, and then fails with a finding naming what it waited for ([validation-checks](decisions/validation-checks.md)).

```sh
edi validate                                        # a worker: validate the copy's head now
edi validation status fit-the-lamp                  # the task's validations, their stages, evidence, findings and reviewer
edi validation answer Review --fixed 1,3            # a worker: findings a commit on top fixed
edi validation answer Review --dismiss 2 --why "..." # a worker: a finding dismissed, with the reason the next round reads
edi review report --findings -                      # a reviewer: report its findings as JSON, once
```

## Drafts and merges

EDI records a task's merge request as soon as its validation publishes it or a worker's status finds it on the forge, whether it is a draft, ready for review or already merged ([merge-following](decisions/merge-following.md)).
EDI watches every open merge request, draft or ready for review, follows a merge into the base branch the forge reports by refreshing the clone before any follow-up work, and cleans up the task once its work is landed ([merge-following](decisions/merge-following.md), [cleanup](decisions/cleanup.md)).
A step after the merge says whom it needs: `Look (<reason>):` the captain's eyes, `Word (<reason>):` the captain's authority, and `Check:` only a command and its answer, which the primary runs and which never shows in the sitrep unless it could not be run.
A `Word` also names, in the list indented under it, `Where:` the act happens and how to `Undo:` it, or the done is refused; it is an entry of its own on the sitrep page, labelled `your word`, which the captain answers with "Do it", his word for that one act, which wakes the primary, "I do it myself" or "Not now" ([captains-list](decisions/captains-list.md)).
The looks of a ticket are one walk-through that each slice rewrites: its note repeats an open stop of another slice word for word, or leaves it out under `## Stops left out` with a reason, or the done is refused; while a slice of the ticket is at work the walk-through waits in a quiet line, which "Walk it now" opens ([captains-list](decisions/captains-list.md)).
When the item numbers its acceptance criteria, in the task's own record or else in the GitHub issue whose title opens with its work key, the note also holds `## Acceptance criteria` with one line per number, `1. <the test or the command that shows it>` or `1. Not met: <why>`; a done that leaves a number out is refused naming it, the reviewer checks each line against the change, and a criterion not met reaches the captain as a question with the delivery ([delivery](decisions/delivery.md)).
The other steps after the merge of a merged task come from its delivery note, show in the sitrep and in the outcome of `edi merged`, and stay until a check of the primary's that passed ticks one with its evidence, or the captain says he did it, which `edi tick step:<task>:<number>` records on his cited word, all in a delivery's box at once with `edi tick steps:<task>`, or all in a ticket's box with `edi tick ticket:<key>` ([merge-following](decisions/merge-following.md)).
A step the primary checked shows under "Checked for you" on the sitrep page with the command, its answer and its time, and the captain puts it back on his list there; a check that failed, or could not be made, leaves the step his with what the primary found, while a step that opens with `Check:` is the primary's until it passes and becomes his only when it could not be made ([captains-list](decisions/captains-list.md)).
A link in a step opens from the captain's browser: `#<heading>` opens that section of the note on the console, a relative path the repository's file on the forge at the merged commit, and an absolute path inside the task's directory that file from the console, while any other path on the machine shows as code with a button that copies its `file:` address ([captains-list](decisions/captains-list.md)).
A request that targets another branch, such as a slice branch, is named with its target on every surface, and its merge does not land the work, so the task stays in flight ([merge-following](decisions/merge-following.md)).

```sh
edi task add --kind ship --project EDI --title "Fit the lamp" --key EDI-14 --delivery local-apply
edi push                                            # a worker: have EDI check the branch and push it, when EDI asks
edi deliver fit-the-lamp                            # open the draft from the pushed branch when the validation did not publish
edi merged fit-the-lamp                             # the captain merged it: check the forge, refresh the clone, clean up
edi merged https://github.com/owner/repo/pull/7     # the same, by the draft's address
edi tick step:fit-the-lamp:1 --message 5            # close step 1 the delivery note listed for after the merge, on the captain's cited word
edi step checked step:fit-the-lamp:2 --command "edi health" --answer "the core is running" --verdict passed  # tick step 2 on a check, with its evidence
edi step not-checked step:fit-the-lamp:3 --because "The quay page is behind the captain's sign-in."        # leave step 3 the captain's, with the reason
edi cleanup fit-the-lamp                            # retire a landed task's copy, branch and workers
edi task recount-costs --since 2026-11-02           # recount the pipeline's spend of the task costs counted since that day
```

When a task's validation did not publish, its worker runs `edi push`, with which EDI checks the branch and pushes it under the bound account, and `edi deliver` then opens the draft ([delivery](decisions/delivery.md)).
`edi task show` names a task's stage and the stages it reached, a ship's draft, its latest validation of record, its active time and, once cleaned up, what it cost.
`edi task recount-costs` reads the pipeline's spend of each task cost counted since a day again and records every cost it changes ([cleanup](decisions/cleanup.md)).
A cleanup that finds unlanded work lists every uncommitted path and unlanded commit and changes nothing.

## The publish check

The publish check refuses outgoing commits that carry a secret, a term of a publish deny-list the project is checked against, a personal path, a `-SNAPSHOT` version in a `pom.xml` or a subject longer than 200 characters, and, for a project other than EDI, internal vocabulary in a commit message, a story file or a decision record ([publish-guard](decisions/publish-guard.md)).

```sh
edi publish-check --range origin/main..HEAD                                    # the publish guard over outgoing commits
edi publish-check --range origin/main..HEAD --excluding origin/feature/EDI-3   # leaving out what the remote branch holds
```

An isolated copy's `pre-push` hook checks only the commits a push adds to both its remote branch and the base, so a merged base or a rule tightened after an earlier push never strands the branch ([publish-guard](decisions/publish-guard.md)).

A push from a project's isolated copy, and the check in the project's registered clone, may still name that project's own forge host and account and, for a project tracked on JIRA, the tracker's host and the name of its keys file ([publish-guard](decisions/publish-guard.md)); every other term of the machine-wide deny-list applies to every project.
The deny-lists a project's registry entry names apply to that project alone and spare nothing, and one that is missing or holds no term refuses the check ([configuration](configuration.md#the-publish-deny-lists)).

A request's title and description pass the same check when `edi deliver` or a validation's Publish stage posts or records them, when a done is accepted, and again whenever EDI sees the request's head or text change; they also never carry a line that attributes the work to a tool, in any project, and a text that fails wakes the task's worker and keeps the request from reading as ready for review until its worker reports done again on a text that passes ([publish-guard](decisions/publish-guard.md)).
The worker rewrites its delivery note and validates again; a refused place in the title or an acceptance criterion, which the task holds, it raises with `edi status needs-decision`.
