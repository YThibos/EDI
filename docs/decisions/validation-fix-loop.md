# The worker answers each finding on top of its commits, the next review reads only what changed, and a head behind its target is told once to merge it

**Kind:** Design

## Context

The reviewer judges a validation against the intent and the project's review rules ([validation-reviewer](validation-reviewer.md)), and on a validation of record its findings reach the worker.
A cold fix agent per finding costs about 26.8M weighted tokens over 85 calls, as the plan measured, although the worker already chooses which findings get fixed.
The captain chose the worker as the fixer in its own session, committing on top, on the condition that it stays safe and unbiased: the reviewer re-reads every fix as a delta, a dismissal carries a stored reason the reviewer reads, and a finding raised again after a dismissal goes to the captain.
A rebase rewrites a ship's commits and stranded two on 27/10/2026 ([pipeline-steps](pipeline-steps.md)), and EDI steers a delivered task to merge its base after a followed merge ([steering](steering.md)).
The captain also asked that a merge of the base and the commits that make it pass are reviewed as the resolution alone, while Verify still runs in full, with no cap on fix rounds.

## Decision

A validation of record starts with the `BaseSync` stage: once the clone has fetched, it passes when `origin/<target>` is an ancestor of the head, the target being the request's target branch.
When it is not, the validation fails at once on that stage, with a `fix` finding that names where the target moved to, and neither Review nor Verify starts.
The worker then gets the base-moved steer, which tells it to merge the target with a merge commit whose subject starts with the work key, never a rebase (`SteerWorker.baseMovedPast`).
`base_move_steer` records each target commit a task was steered about, from BaseSync and from a followed merge (`SteerWorker.baseMovedUnder`, by the request's landed commit) alike, so a worker gets one steer per move of its target, never a second, and a followed merge of a move already steered leaves its task where it is.

Each finding of the Review and Verify stages is numbered in its stage and keyed by its stage, validation and number, such as `review-12-3` (`FindingKey`).
The findings of either stage reach the worker as one inbox message when they call for action (`FindingsMessage`, `ValidationToTheWorker`).
That message says that a repair starts with the test that fails without it, or its commit message says why no test can show it, and that the commit message names the other places that hold the same rule, and for each whether it was changed or checked.
The worker answers them with `edi validation answer <stage> --fixed <numbers>` once a commit on top of the validated head fixes them, or `--dismiss <numbers> --why "<reason>"` (`AnswerFindings`).
`delivery.validation-answer` refuses an answer that names no finding, a dismissal without a reason, a dismissal of an `ask-captain` finding, an answer to a note, a second answer to a finding, a fix while the copy's head is not a descendant of the validated head, and a new validation of record while any `fix` finding of the task's latest one has no answer.
BaseSync takes no answer: the merge it asks for is the answer, and the next validation checks it.
A failed validation of record at the same head starts another round, so a worker that only dismissed findings has them judged again.

`V45__the_worker_answers_findings_on_top.sql` adds the review round and scope to `validation`, the BaseSync stage, a finding's answer, its reason and the dismissal it raises again, and `base_move_steer` (`BaseMoveSteerStore`).
Each validation of record carries its review round and its `ReviewScope`, which `ReviewScopes` decides from the last validation of record whose Review judged its head, passed or with findings that call for action (`ReviewHistory.lastJudged`).
Without one the round is 1 and the reviewer reads the whole change from the base commit.
With one the round is one more, and the commits new to the branch since its head, leaving out those of the target, decide the scope (`ReviewScope.after`):

- none of them merges the target: the delta, `git diff <reviewed> <head>`;
- the first merges the target directly onto the reviewed head and none after it is a merge: the conflict fix, the merge's diff against both its parents (`git show --cc`) and the commits after it;
- otherwise the whole change from the new base commit.

When the scope reads no path and the reviewed round passed, the Review stage keeps that approval and passes at once without a reviewer; Verify always runs in full on the head.
The reviewer's brief (`ReviewBrief`) says what to read for the scope, and lists every dismissal of the task's earlier validations of record with its reason, and the fixes the worker answered on the round before.
Where there is an answer to judge, it says that a repair without a test that fails without it is a finding, unless its commit message says why no test can show it and that reason holds, and so is a repair whose commit message names no other place that holds the same rule where one exists.
No answer is refused for lacking such a test, its reason or such a place: the reviewer judges all three.
Its review rules are the sections that apply to the changed paths and to the files of the answered findings, so a round whose scope leaves a dismissed finding's file untouched still judges that dismissal against the rule it rested on.
A finding the reviewer raises again names the dismissal's key in `raisedAgain`; `ReportReview` refuses a key no earlier round dismissed, and the finding becomes `ask-captain`, which the worker raises with `edi status needs-decision` and may never dismiss.
Fix rounds are not capped.

No code path rewrites history: `ArchitectureRulesTest` refuses any method of `adapter.git` that loads a word holding `rebase` or `--amend`, or a push with a force option or a refspec opening with `+` (`RewriteHistory`), and each validation's head descends from the one before it (`delivery.validation-lineage`, [validations](validations.md)).

## Why

The worker already knows the change, so a fix in its own session costs a fraction of a cold agent's, and the independence that catches mistakes stays with the reviewer, a fresh session that re-reads every fix.
A reason stored with each dismissal, read by the next round, and a finding raised again going to the captain keep the worker from arguing its way past a finding.
Reading only the delta, or only the resolution of a merge, keeps a fix round from paying for a review of the whole change again, while Verify on the whole head still catches what the merge broke.
Refusing a new validation while a fix finding has no answer keeps every finding accounted for, so none is dropped by validating past it.
Of the 363 defects that reviews found in EDI's own work, 95 came from the repair of an earlier finding, 23 of them in a place that held the same rule and was left, and 20 findings say that an existing test asserts the fault (`docs/research/EDI-509-causes-of-defects.md`); a test that fails without the repair, and a search for the other places, show both before the next round does.
Some repairs no test can show, such as a wrong sentence in a record or a badly named method, so they give their reason instead, which spares a round that no test could close.
The commit message carries the reason and the places because a fix is answered by its commit alone, and the reviewer reads that commit.
One record of each move of the target serves both steers, so neither the merge-follow nor BaseSync repeats what the other said.
A rule on the git adapter's own calls makes "merge, never rebase" a checked fact rather than a promise in a brief.

## Alternatives rejected

- A fresh fix agent per finding - the captain chose the worker (Q2 A), and the cold agent costs most of the pipeline's tokens.
- Matching a finding raised again by its file and text - reviewers word the same fault differently, so a match would miss some and catch others wrongly; the reviewer names the dismissal instead.
- Letting `edi validation answer --fixed` start the next validation - the worker may fix several findings in several commits, and `edi validate` already says when it is ready.
- A finding for every repair without a failing test, with no exception - a repair of a sentence or a name would be raised again until the worker dismisses it.
- Refusing a fix that names no failing test and no reason for having none - sentences come first, and a refusal follows only on the captain's word if the findings raised after a repair do not fall.
- A second, BaseSync-only steer text - the worker would read two ways of saying the same thing; both steers share one ending.
- Keeping the approval of a stage whenever its changed paths look unrelated - a judgement from paths, the classifier rejected in [local-native-builds](local-native-builds.md); only a scope that reads nothing keeps the approval.
- Running Review and Verify on a head behind its target - the review would be spent on a head the merge replaces.

## Consequences

- Good: a fix round reviews a fix, not the change again, and a merge of the target costs a review of its resolution alone.
- Good: every finding of a validation of record ends fixed, dismissed with a reason, or with the captain.
- Bad: the worker answers each Verify failure as well as each review finding before validating again.
- Bad: the reviewer, not EDI, decides that a finding repeats a dismissal; one it raises afresh without the key reaches the worker again.
- Bad: a followed merge whose forge reports no landed commit records no move, so BaseSync may steer once more for it.
- Bad: each repair costs a test or a reason, and a search for the other places, against a review round of about 0.9M weighted tokens.

## When to revisit

When a dismissed finding turns out to be one the captain wanted fixed, when the findings raised after a repair do not fall, or when the fix rounds of one validation grow long enough to cost the captain reviews.

## How we got here

- 02/12/2026: the fix loop, the delta and conflict-fix review scopes, BaseSync and the rule against rewriting history landed as the third slice of the plan in `docs/research/EDI-105-validation-pipeline.md` (EDI-146).
- 07/12/2026: the class that carries the findings to the worker also tells it when its validation of record passed, so it is named `ValidationToTheWorker` (EDI-149).
- 29/12/2026: every project moved to EDI and no-mistakes was removed, so the worker fixes every project's findings and the trigger to revisit on a cut-over is spent (EDI-350).
- 02/01/2027: a quarter of the defects on record came from the repair of an earlier finding, so the message to the worker asks for the failing test, or the reason no test can show the repair, and for the other places, and the reviewer's brief makes their absence a finding, with no refusal (EDI-523).
