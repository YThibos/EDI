# Delivery

EDI never merges: every change reaches the captain as a draft the captain merges, or in the captain's own checkout on request, and an operation with nothing to commit is delivered by its report ([delivery](decisions/delivery.md)).

## Delivery modes

A project's registry entry sets its `delivery` (see [Configuration](configuration.md#the-project-registry)):

- `draft-review`, the default: the validation pipeline pushes the branch and opens a draft merge or pull request, which the worker marks ready for review once its checks are green, or once the pipeline passes on a project whose CI does not run ([pipeline-steps](decisions/pipeline-steps.md)); on a project whose validation is EDI's, EDI's own validation pushes the validated head, opens the draft and marks it ready itself ([validation-checks](decisions/validation-checks.md)).
- `local-branch`: the work arrives in the project's `captainCheckout` by a ref-only fetch ([delivery](decisions/delivery.md)).
- `local-apply`, which one task may ask for with `--delivery local-apply`: the work arrives in the captain's checkout as an uncommitted patch.
- `report`, which one task may ask for with `--delivery report`, for an operation on the machine with nothing to commit: the worker's report in the task directory is the delivery, its done counts once the report exists and the copy holds no change, and EDI then retires the task.

Accepted work reaches the captain by its delivery mode ([delivery](decisions/delivery.md)).

## A ship's validation

A ship's brief names the exact validation pipeline call with the intent EDI wrote, craft rules included ([worker-brief](decisions/worker-brief.md)), and the steps the run skips: always the rebase, since the worker merges the base in with a merge commit instead, and the CI wait on a project whose CI does not run ([pipeline-steps](decisions/pipeline-steps.md)).
EDI observes the pipeline ([supervision](decisions/supervision.md)) and, beyond those skipped steps, sets nothing in it but its agent's model and effort ([pipeline-agent](decisions/pipeline-agent.md)) and the work key in front of its own commit subjects and pull request titles ([pipeline-commit-keys](decisions/pipeline-commit-keys.md)).
The intent carries the task's notes and the brief's spec, so the pipeline's review judges the change against what the worker was asked for, and EDI rewrites it, with the brief, whenever the task is noted ([worker-brief](decisions/worker-brief.md)).
Its done counts only once its merge request is at the copy's head and either merged, or open, as a draft or ready for review, without a conflict with its target or a check failing on its head, and its branch adds no SNAPSHOT version ([delivery](decisions/delivery.md)).
`gh` and `glab` must be logged in, and the validation pipeline must be installed for draft reviews (see [Tools EDI drives](tooling.md)).

## EDI's own validation, in shadow and of record

A project whose registry entry sets `validation: shadow` keeps no-mistakes as its validation pipeline, and EDI also validates each head a no-mistakes run validates, only recording what it finds ([validations](decisions/validations.md)).
Each validation runs its Verify stage in a worktree pinned at the head: the project's `quickChecks` and the publish check where its CI runs, and its `verify` command, its `nativeBuild` and the publish check where it does not.
Beside Verify, a reviewer that EDI launches and supervises reads the change in the same worktree and judges it against the intent and the project's review rules ([validation-reviewer](decisions/validation-reviewer.md)).
It only reads, takes the validation pipeline's model and effort, runs one at a time on the machine and never while a worker stands on the usage limit, and resumes at the reset when it hits the limit itself.
On a project whose registry entry sets `endToEnd: true`, Verify ends with an end-to-end session: once its commands passed, EDI launches a session that starts the project in the same worktree, against a database and files made for that run, and tries what the change touches ([validation-end-to-end](decisions/validation-end-to-end.md)).
It waits in the reviewers' queue, publishes nothing, and its findings are Verify's, which the worker answers with `edi validation answer Verify`.
The review rules live in the project's `.edi/review.md`: each `##` section is headed by the path globs it applies to, in backticks, or `Everywhere`, and every finding keeps the commit of the rules it was judged against.
A shadow validation moves no stage, refuses no done and sends the worker nothing; `edi validation status` shows its reviewer's findings beside no-mistakes' findings for the same head.
On a validation of record the reviewer's findings reach the worker as one inbox message.

A project whose registry entry sets `validation: edi` is validated by EDI alone: its worker's brief gives `edi validate` in place of the pipeline call, and EDI neither observes a no-mistakes run for it nor writes the pipeline's commit keys ([validations](decisions/validations.md)).
There a validation of record is the task's pipeline run: starting one on a delivered or ready task makes it changing again, because its head is validated again, a done is refused while it runs, and the request reads as ready for review only once it passed at the request's head ([task-lifecycle](decisions/task-lifecycle.md)).
The worker is told in its inbox when its validation passed, after EDI marked the request ready, and then reports done.
A project moves to `edi` after its shadow period, and back to `no-mistakes` with the same one-line change.

On a project EDI validates of record, each validation first checks that the head holds its target branch, and when it does not, tells the worker once per move of the target to merge it with a merge commit, never a rebase ([validation-fix-loop](decisions/validation-fix-loop.md)).
The worker fixes each finding with a commit on top and answers it, or dismisses it with a reason the next review round reads; a finding raised again after its dismissal goes to the captain.
The next round reviews only what changed since the last reviewed head, or only the resolution of a merge of the target, while Verify runs in full.
On a `draft-review` ship of a project with a forge, a validation of record whose other stages passed then pushes the validated head on the project's bound account and opens or updates the draft, with a title and description EDI composes from the task's acceptance criteria, the Verify evidence and the worker's delivery note; a shadow validation only composes and checks that text, and `edi validation status` shows it beside the text no-mistakes posted ([validation-publish](decisions/validation-publish.md)).
Its Checks stage then reads the request's checks and mergeability at the published head in each delivery round: a failing check or a conflict with the target goes back to the worker to fix on top or to merge the target, and once the checks pass, or at once where the project's CI does not run, EDI marks the request ready for review and stops watching it; a shadow validation reads them and marks nothing ([validation-checks](decisions/validation-checks.md)).

```sh
edi validate                                        # a worker: validate the copy's head now
edi validation status fit-the-lamp                  # the task's validations, their stages, evidence, findings and reviewer
edi validation answer Review --fixed 1,3            # a worker: findings a commit on top fixed
edi validation answer Review --dismiss 2 --why "..." # a worker: a finding dismissed, with the reason the next round reads
edi review report --findings -                      # a reviewer: report its findings as JSON, once
```

## Drafts and merges

EDI records a task's merge request as soon as a pipeline run or a worker's status finds it on the forge, whether it is a draft, ready for review or already merged ([merge-following](decisions/merge-following.md)).
EDI watches every open merge request, draft or ready for review, follows a merge into the base branch the forge reports by refreshing the clone before any follow-up work, and cleans up the task once its work is landed ([merge-following](decisions/merge-following.md), [cleanup](decisions/cleanup.md)).
A step after the merge says whom it needs: `Look (<reason>):` the captain's eyes, `Word (<reason>):` the captain's authority, and `Check:` only a command and its answer, which the primary runs and which never shows in the sitrep unless it could not be run.
The other steps after the merge of a merged task come from its delivery note, show in the sitrep and in the outcome of `edi merged`, and stay until a check of the primary's that passed ticks one with its evidence, or the captain says he did it, which `edi tick step:<task>:<number>` records on his cited word, all of a delivery's at once with `edi tick steps:<task>`, or all of a ticket's merged slices with `edi tick ticket:<key>` ([merge-following](decisions/merge-following.md)).
A step the primary checked shows under "Checked for you" on the sitrep page with the command, its answer and its time, and the captain puts it back on his list there; a check that failed, or could not be made, leaves the step his with what the primary found, while a step that opens with `Check:` is the primary's until it passes and becomes his only when it could not be made ([captains-list](decisions/captains-list.md)).
A link in a step opens from the captain's browser: `#<heading>` opens that section of the note on the console, a relative path the repository's file on the forge at the merged commit, and an absolute path inside the task's directory that file from the console, while any other path on the machine shows as code with a button that copies its `file:` address ([captains-list](decisions/captains-list.md)).
A request that targets another branch, such as a slice branch, is named with its target on every surface, and its merge does not land the work, so the task stays in flight ([merge-following](decisions/merge-following.md)).

```sh
edi task add --kind ship --project EDI --title "Fit the lamp" --key EDI-14 --delivery local-apply
edi deliver fit-the-lamp                            # open the draft from the pushed branch when the pipeline could not
edi merged fit-the-lamp                             # the captain merged it: check the forge, refresh the clone, clean up
edi merged https://github.com/owner/repo/pull/7     # the same, by the draft's address
edi tick step:fit-the-lamp:1 --message 5            # close step 1 the delivery note listed for after the merge, on the captain's cited word
edi step checked step:fit-the-lamp:2 --command "edi health" --answer "the core is running" --verdict passed  # tick step 2 on a check, with its evidence
edi step not-checked step:fit-the-lamp:3 --because "The quay page is behind the captain's sign-in."        # leave step 3 the captain's, with the reason
edi cleanup fit-the-lamp                            # retire a landed task's copy, branch and workers
edi task recount-costs --since 2026-11-02           # recount the pipeline's spend of the task costs counted since that day
```

`edi deliver` opens the draft the pipeline, or a validation, did not ([delivery](decisions/delivery.md)).
`edi task show` names a task's stage and the stages it reached, a ship's draft, its latest pipeline run or, on a project set to `edi`, its latest validation of record, its active time and, once cleaned up, what it cost.
`edi task recount-costs` reads the pipeline's spend of each task cost counted since a day again and records every cost it changes ([cleanup](decisions/cleanup.md)).
A cleanup that finds unlanded work lists every uncommitted path and unlanded commit and changes nothing.

## The publish check

The publish check refuses outgoing commits that carry a secret, a term of the publish deny-list, a personal path or a `-SNAPSHOT` version in a `pom.xml`, and, for a project other than EDI, internal vocabulary in a commit message, a story file or a decision record ([publish-guard](decisions/publish-guard.md)).

```sh
edi publish-check --range origin/main..HEAD                                    # the publish guard over outgoing commits
edi publish-check --range origin/main..HEAD --excluding origin/feature/EDI-3   # leaving out what the remote branch holds
```

An isolated copy's `pre-push` hook checks only the commits a push adds to both its remote branch and the base, so a merged base or a rule tightened after an earlier push never strands the branch ([publish-guard](decisions/publish-guard.md)).

A push from a project's isolated copy, and the check in the project's registered clone, may still name that project's own forge host and account and, for a project tracked on JIRA, the tracker's host and the name of its keys file ([publish-guard](decisions/publish-guard.md)); every other term applies to every project.

A request's title and description pass the same check when `edi deliver` or a validation's Publish stage posts or records them, when a done is accepted, and again whenever EDI sees the request's head or text change; they also never carry a line that attributes the work to a tool, in any project, and a text that fails wakes the task's worker and keeps the request from reading as ready for review until its worker reports done again on a rewritten text ([publish-guard](decisions/publish-guard.md)).
