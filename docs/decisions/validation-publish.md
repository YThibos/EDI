# A validation of a draft-review ship publishes its validated head from the project's clone on the bound account and posts the request text EDI composed

**Kind:** Design

## Context

A validation records its stages and settles once they have finished ([validations](validations.md)), and the reviewer and the fix loop judge the head ([validation-reviewer](validation-reviewer.md), [validation-fix-loop](validation-fix-loop.md)).
The plan in `docs/research/EDI-105-validation-pipeline.md` brings the push and the request into EDI's own pipeline as its fourth slice, `Publish`, so the push goes out on the project's bound account, never under whichever `gh` account is active.
A text an agent writes can carry attribution lines, home paths and internal codes copied from a task's notes ([publish-guard](publish-guard.md)), so the plan has EDI compose the request's title and description from the task's record and check them before it posts them.
Landing compares the merged head with the head a done delivered ([merge-following](merge-following.md)), and the plan makes that the head EDI published.

## Decision

A validation publishes only when its task follows a request, a `draft-review` ship of a project that registers a forge (`Workplace.followsARequest`); `StartValidation` decides that when the validation starts and stores it on the validation (`Validation.publishes`), and any other validation settles once Review and Verify have finished, with no Publish stage.
Once every other stage of a validation that publishes has passed, `Validation.afterAStageFinished` starts its `Publish` stage, and `SupervisionRound` hands every validation whose Publish stage runs to `PublishStage` in each round, so a stop of the core resumes it.
`PublishStage` composes the request's text first (`RequestDescription`):

- the title is the work key once and the task's title, so a key the task's title already opens with, with or without a colon or a dash after it, is not written again (`DraftProposal.titleOf`, `WorkKey.leftOutOfTheOpeningOf`, the rule the console's titles follow too);
- the description holds the acceptance criteria, the body under the first "Acceptance criteria" heading of the task's notes or else of its dispatch's spec (`AcceptanceCriteria`);
- then each check Verify ran, in plain words such as "the project's quick checks" (`VerifyCheck.forTheRequestsReaders`), with its result and duration, at the validated head, and never its command, a commit range or the harness's name;
- then the worker's delivery note, the task directory's `report.md`, when it holds one;
- and nothing else of the record: neither the intent nor the rest of the notes or the spec, and no log path.

`V47__edi_publishes_a_validated_head.sql` adds whether a validation publishes, false for every validation started before it, the `Publish` stage and `validation_publication`, which keeps the composed text and the published head (`Publication`, `ValidationStore.savePublication`); `edi validation status` prints them (`TaskValidationsText`).
On a validation of record the text must pass the request-text check, whose refusal names its place, such as `line 12 of the description` (`PublishCheck.requireACleanText`); in EDI's own repository that check keeps sparing EDI's decision and board codes, as for a push ([publish-guard](publish-guard.md)).
The draft's own rules, a one-line title that starts with the work key and no attribution line, are checked next (`DraftProposal`), so a title they refuse, such as one of two lines, fails the stage as one that could not run before anything is pushed.
The outgoing commits beyond the target as the forge holds it at that moment, or beyond the project's own base once the target is gone from the forge (`BaseOnTheForge`, [publish-guard](publish-guard.md)), must pass the push checks on the push URL of the project's registered clone (`PublishCheck.requireACleanPush`): `PublicationTargets` finds the project from its registered clone as from an isolated copy, so the registered-target and `workflow`-scope checks apply to the clone too.
The forge's account check must pass before anything is pushed (`Forge.requireTheBoundAccount`): on GitHub `gh` must hold the bound account's token, and on GitLab `glab` must be logged in to the host as the bound account, so a GitLab publication is refused before anything leaves the machine while `glab` is logged in as someone else.
An open request from the branch that is already merged refuses the publication before anything is pushed (`DeliveryRecords.openRequestFrom`).
On a project whose registry entry names `releaseLabels`, the request carries the label the delivery note names on a line `Release label: <label>` of its own, or the project's default (`ReleaseLabels.chosenBy`), and a named label that is none of the project's refuses the publication under `publish.release-label` before anything is pushed.
`Git.publishHead` then pushes the validated head's commit to `refs/heads/<branch>` on the clone's `origin`, never with a force and never prompting for a credential, on GitHub through the clone's credential helper, which asks `gh` for the bound account's token whatever account is active, and on GitLab, which binds no helper, through the machine's git credential for the host ([forge-adapters](forge-adapters.md)); a branch that cannot take the head without a force refuses the push.
The pushed head is recorded on the validation as its published head, and EDI opens the draft through `Forge.openDraft`, with its release label, or updates the open request's text and labels in one call through `Forge.update` (`gh pr edit`, or `glab mr update` with `--draft` for a draft, since GitLab keeps a draft's state in its title), and records the request as `DraftOpened` or `DraftRecorded` by the core.
What a person repaired on the forge since the last publication is kept, judged against the task's last published validation of record (`PersonsRepairs`, `ValidationStore.lastPublishedOf`):

- the title on the forge is kept when the composed title is the one composed last time, and it is checked like the composed one before anything is pushed; a composed title that changed, or a first publication, replaces it, and GitLab's draft mark is no part of a title (`GitLabForge.textOf`);
- a release label on the forge is kept when the composed label is the one published last time, or when the last publication set none; a composed label that changed, or a first publication, replaces the project's other release labels, a request that carries none gets the composed one, and a label that is no release label is never touched;
- the draft state is never changed by a publication: a request a person took out of draft stays out, and one put back to draft after it was seen out of draft stays a draft ([validation-checks](validation-checks.md));
- the description is always replaced by the composed one, since it carries the evidence of the head it is published with, so a change to it belongs in the delivery note.

`V61__a_request_is_ready_as_it_stands.sql` adds the published release label to `validation_publication`, and to `delivery` the request's labels and whether it was ever seen out of draft.
The done's delivered head is the published head of the task's latest validation of record when its Publish stage passed, whether or not its Checks stage has finished ([validation-checks](validation-checks.md)), and the request's head otherwise (`DeliveryRecords.deliveredAt`, `ValidationStore.publishedHeadOf`).
A refusal, from the checks or from reading the task's record, such as a project no longer registered, fails the Publish stage, and so the validation, with a `note` finding that names the cause, such as `Publish was refused: This work is published only to ...` (`Finding.ofARefusal`); a draft the record cannot make, a forge failure or a git failure fails it as a stage that could not run, and the worker answers neither (`StageName.isAnsweredByTheWorker`).
A validation whose publication fails in any other way is logged and left to the next round, and the round goes on to the next validation.
`edi deliver` still opens a draft by hand for a task whose validation did not publish, behind the same checks ([delivery](delivery.md)).

## Why

The core pushes from the project's clone, which carries the bound credential helper and no worker's settings, while a worker may set its copy's own push URL and the copy's `pre-push` hook calls the core back; the clone shares the copy's objects, so it holds the validated commit.
Pushing the validated commit, not the copy's branch, publishes exactly what Verify and the reviewer judged, while the worker may already have committed on top.
A person repairs a title or a label because the composed one was wrong for that request, and composing the same value again carries no new intent, while a changed one does; comparing with the last composed value tells the two apart without asking anyone.
The readers of a project's forge know its checks by what they check, not by the harness's commands, so the description says what ran and how it ended in their words.
A text composed from the record alone, in the project's own words, cannot carry the worker's instructions or the notes' internal codes, and a text EDI checks before it posts is never seen on the forge in a state the check refuses.
A refusal comes from the text the record gave or from the repository's settings, which a commit on top does not answer, so the cause is named and the validation fails instead of sending the worker findings.
Landing compares the merged head with the head EDI published, so a commit the worker pushed after it is named instead of counted as validated.

## Alternatives rejected

- Publishing for every validation of record, whatever the task's delivery - a `local-branch`, `local-apply` or `report` task, a scout or a project without a forge would get a push and a draft it never asked for, or fail at Publish.
- Refusing EDI's decision and board codes in EDI's own request texts too - in EDI's own repository they are its own words, as for its commits.
- Pushing from the worker's isolated copy - its `pre-push` hook calls the core back, and the worker may point the copy's own push URL elsewhere.
- Pushing the copy's branch - it may hold commits that no stage judged.
- Composing the description from the pipeline's intent - the intent carries the task's notes as written for the worker, with its instructions and internal codes.
- Leaving an open request's text as the pipeline wrote it - that text is what the request-text check found unclean.
- Answering a refusal as a finding the worker fixes on top - the cause is the record's text or a setting, not the head.
- Choosing the release label by reading the change - what a change means for a release is a judgement of the worker or the reviewer, and the delivery note is where it is named.
- Keeping a description a person changed - it would show the evidence of a head that is no longer the request's.
- Taking the request's head at the done as the delivered head - landing would compare the merge with a head no validation published.

## Consequences

- Good: every request a validation of record publishes carries a text EDI composed and checked, and every push it makes goes to the registered repository, on GitHub on the bound account.
- Bad: on GitLab the push goes on the machine's git credential for the host, which nothing checks against the bound account; only `glab`'s login is checked before it, so a stored credential of another user would still push.
- Good: the published head is what landing compares with, so the delivered head is a head EDI validated.
- Bad: the Publish stage starts only in the next supervision round after the other stages passed, up to its interval later.
- Good: a title, a release label or a draft state a person set on the forge survives the next publication.
- Bad: an open request's description written by hand is replaced by the composed text on every validation of record that publishes, and so is its title on the first one.
- Bad: a refused publication reaches the worker only through `edi validation status` and the task's timeline, and a new validation is needed once the cause is fixed.
- Bad: a delivery note that names a machine path or an internal code is refused at Publish rather than at the worker's done.
- Bad: an EDI task's request may carry a decision or board code copied from its spec or delivery note.
- Bad: a validation running when V47 is applied publishes nothing, and its task is delivered by hand or validated again.

## When to revisit

When a project publishes to more than one repository.

## How we got here

- 04/12/2026: the Publish stage pushes the validated head from the clone on the bound account, posts or updates the request with the text EDI composed and checked, records the published head as the delivered head, and in shadow only composes and checks the text beside no-mistakes' (EDI-147).
- 04/12/2026: the captain chose that only a validation of a `draft-review` ship of a project with a forge publishes, and that EDI's own request texts keep EDI's codes, as its commits do (D162 A, EDI-147).
- 04/12/2026: the captain chose that the bound account is checked before the push, so a GitLab publication is refused before anything leaves the machine while `glab` is logged in as someone else, and left binding GitLab's git transport to its own item (EDI-147).
- 07/12/2026: the Checks stage follows Publish and marks the request ready ([validation-checks](validation-checks.md)), so the delivered head is the published head once Publish passed rather than once the whole validation passed (EDI-148).
- 29/12/2026: with the external pipeline removed, every request of a draft-review ship is published here, and its verification page went (EDI-350).
- 30/12/2026: the shadow branch went with the shadow role, so the text already posted beside a shadow validation's is no longer kept or printed (EDI-350).
- 30/12/2026: requests on a GitLab project were repaired by hand before each review, for a missing release label, a doubled work key and a description naming the harness's commands, so EDI sets the label, writes the key once, describes the checks in plain words and keeps a person's title, label and draft state (EDI-535).
- 02/01/2027: a copy no longer pushes on the machine's git credential, since a worker holds no forge login (EDI-318).
- 02/01/2027: a base deleted on the forge stayed in the clone and its commits went out unjudged, so the push checks start from what the forge holds (EDI-318).
