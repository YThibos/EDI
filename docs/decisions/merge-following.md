# Merges are observed from the forge, never performed, and follow-up work waits for the refreshed clone

**Kind:** Design

## Context

After the captain merges, EDI must refresh the project clone before briefing follow-up work, move tickets and clean up (I-29).
A merge on the forge's website leaves the local clone stale, which once let follow-up work start on outdated code.
The captain may mark a request ready and merge it before the worker reports done, and a branch name is reused by every task on the same work key.

## Decision

`Forge.mergeRequestsFrom` lists every request from a branch, and `DeliveryRecords.requestFrom` takes the open one as the task's, or a merged one only when it was merged at or after the task's dispatch and EDI has not recorded it for another task.
A `draft-review` ship's request is recorded as soon as it exists: by the Publish stage that opens or updates it (`DraftOpened`, `DraftRecorded`, [validation-publish](validation-publish.md)), and by `FollowMerges` each time its worker reports a status and when a done is accepted.
Once it is recorded, each such run change and status report views the open request again, so EDI keeps its draft flag as the forge shows it and follows a merge or a closure it finds (`FollowMerges.followTheRequestOf`).
`DeliveryRound` asks `FollowMerges` every `edi.delivery.drafts` (PT10M by default) to view each open delivery of a task in flight, on the account its project binds now; only an exact `merged` state counts.
Each view of an open request saves its head, draft flag, head checks and mergeability as the forge shows them, so the request stays current after the done as before it, and the validation's Checks stage reads them from there right after ([validation-checks](validation-checks.md)).
Each recording and each view of an open request also reads its title and description, and checks them again whenever its head or text changed, so a text the pipeline rewrites after the done is caught and its worker woken ([publish-guard](publish-guard.md)).
A request counts as the task landing only when the forge shows it merged into the task's base branch (`MergeRequestView.isMergedIntoTheBase`).
Each request is saved with the branch it targets when that is not the base (`Delivery.stackedOn`, null otherwise), and a merge into any other branch is saved as merged but not landed (`Delivery.isLanded`): no `DraftMerged`, no stage move, no clone refresh and no wake, so the task stays in flight and its isolated copy stays.
`edi merged` refuses such a merge, naming the branch it landed on, and `edi deliver` opens a fresh draft to the base past it, refusing only a request already merged into the base.
EDI does not watch that branch reach the base, so the refusal and every surface say the work did not land through its own request and name `edi cleanup <task>` as the next step once that branch lands on the base and the task's worker is stopped, where the clean-up's landed-work test decides.
Only a merge into the base hands the work over, so the clean-up refuses while the worker still works, and the worker's done stays refused while its request targets another branch.
Like a closed request, a request merged elsewhere is no longer the task's followed delivery (`DeliveryRecords.followedDeliveryOf`), so the task's next request from its branch is recorded as soon as it exists, while the merged one, unchanged on the forge, is not recorded again.
A followed merge into the base moves the task to MERGED ([task-lifecycle](task-lifecycle.md)) and names the branch's commits after the merged head as not landed.
A commit counts as not landed only when the task made it after the merged head, which a commit that reached the copy through a merge of the base never is, and only while the base lacks the copy's content: when the base's tree equals the tree of the copy's head, or equals the tree of merging that head into the base with the merged head, merged with the base commits the copy took in, as the merge base, none is named, whatever their ids, and the stage change's reason says the commits after the merged head hold nothing the base lacks (`LandedWorkCheck.commitsAfter`).
Each commit after the merged head is compared with the base by its change, and one whose change the base or the merged head already carries is not named.
A merge carries no change of its own that comparing changes can find, and a merge of the base may add content of its own, so while the base lacks some of the copy's content every merge the task made after the merged head is named beside the commits whose change the base lacks, and the decision is still raised.
The decision and the clean-up's landed-work test read the same rule (`LandedWork.unlandedCommits`), so a follow-up held back while the task was held never lets the clean-up discard such a merge once the hold is gone.
That merge base is the merged head when the copy took no base in, because after a squash merge the default one is the fork point, which would take a later commit undoing the task's own merged change for no change at all.
When the copy took the base in, the merged head alone would hold none of what it took, so a base that later changes the same lines again would conflict and look like content the base lacks; merging the merged head with the base commits the copy took in counts only what the copy added of its own.
When that merge conflicts, or cannot be made, the copy counts as holding content the base lacks, so the decision is raised and the clean-up refuses.
The clean-up of a task whose request merged, and the check that a follow-up task's branch carries what the card named, prove the content the same way (`Git.holdsTheContentAfter`).
An uncommitted or untracked change is no commit, so the clean-up's landed-work test still refuses it.
Once the merge is recorded, every other DELIVERED, READY or CHANGING task whose open request, in the same repository, targets the branch the request merged into gets one steer naming the merged request, to merge that branch and re-run its pipeline (`BaseMoves`).
A DELIVERED or READY one also moves to CHANGING, while a CHANGING one keeps its stage, so a worker still at work after one merge also hears of the next.
A delivery round records every merge it sees before it moves any other task, so a request merged in the same round is already recorded as merged and its task is never steered.
A scout waiting for its clean-up, a task without an open request, a request stacked on another branch, a task on another base and a task whose base EDI cannot look up are all left as they are.
When there are any, whatever the stage before the merge, the core raises one decision on the task naming them (`WorkAfterTheMergedHead`): deliver them through a follow-up task on a new branch, which lands by its own merged head, after which the task's copy of them is discarded, or discard them at once; both options authorise `discard-work` ([cleanup](cleanup.md)).
A follow-up after a merge is a new task, since EDI follows one request per task.
The decision is raised only while the task holds no open decision and no hold, because a raised decision still replaces the task's one hold; otherwise `FollowUpHeldBack` records the commits and wakes the primary, and the core raises its own card in a later delivery round as soon as no decision and no hold is on the task, reading what is pending from the event log, so no card of the primary's can reach a discard; the wait goes once the holds become a set (EDI-87).
A merge records `DraftMerged` with the commit it landed and a `CloneRefresh`; a closed request records `DraftClosed`; both wake the primary.
The same recording lists the steps of the task's delivery note after the merge (`StepsAfterLanding`, `StepsAfterLandingListed`), taken from the `After the merge` section of its `report.md`, numbered from 1; a note that says `Nothing.` lists none.
Each step is listed with its kind, `Look`, `Word` or `Check` as the step opens, or unmarked when it opens with none (`StepKind`), the reason of a `Look` or a `Word`, its text without that opening, and its checklist (`WrittenStep`), and the listing carries the bullets of the note's `Good to know after the merge` section, which are notes, never steps, never counted and never ticked.
A listing written before kinds holds its steps as plain texts, and reads as unmarked steps without a checklist, and one written before a step said whom it needs holds the kinds `Test:` and `Do:` without a reason, so its open steps and their numbers stay as they were and tick as they did.
A `Check` is the primary's and never on the captain's list, in no box and in no count (`StepsOfALanding.openForThePrimary`): the merge wakes the primary with the call and text of each check its facts left open (`ChecksLeftToThePrimary`, `WakeKind.CHECKS_TO_RUN`), `edi merged` names them apart from the captain's steps, the session-start digest lists every one that is open or failed until it is ticked ([primary-startup-context](primary-startup-context.md)), `edi step checked` ticks one with its evidence, one that failed stays the primary's, who files the bug and tells the captain, no tick of the captain's list closes one, and one the primary could not check, or whose check the captain put back, is the captain's from then on.
A `Word` or a `Check` may end, before its checklist, with `` Met once: `<fact>`. ``, the one fact that shows it done, from a closed list the core reads itself (`StepFact`, `StepFactReader`):

| Fact | Holds once | Cannot be read when |
|---|---|---|
| `installed <task>` | the installed build holds the commit the task's change of EDI landed as | the task is unknown or changes another project, no build is recorded, or the checkout of EDI cannot say what the build holds |
| `story <task>` | EDI pushed that task's story to the tracker | the task is unknown |
| `merged <the request's full URL>` | the request is merged into its base, as EDI recorded it or as the forge shows it | no registered project holds the request, or the forge does not answer |
| `setting <file> <key> = <value>` | `machine.yaml`, `projects.yaml` or `personal.yaml` in the `config` directory holds that one value under that key, an entry of a list found by its `name` | the file is no readable YAML, or the key holds more than one value |

The listing keeps the fact beside the step's text, and nothing a worker wrote is ever run: a fact is matched against the list, and only a task id, a request's address parsed for its registered repository, or a file of the list with a key in it is looked up.
The core reads the facts just before it records a merge and ticks each step that is met in the same transaction as its listing, so it never shows, and it reads the facts of every open step that names one again in each delivery round, after the merges and the clone refreshes (`JudgeStepsByTheirFacts`).
A step whose fact holds is ticked with `StepAfterLandingMet`, which carries the fact, what shows it and the time, whatever a check of the primary's found.
A `Look` names no fact: it is there for the captain's own eyes, which no fact can speak for, so a done that names one on a `Look` is refused, and no reading of a fact ticks one (`WrittenStep.factToRead`).
A fact that cannot be read ticks nothing and never holds up a merge or a done: `StepFactUnreadable` records why, once per reason, `StepFactReadable` that it can be read again, and the page says it beside the step, or the session-start digest for what is the primary's, a `Check` and an act the captain said do it to.
A step the captain put back is never ticked on its fact again, since he did not take what it shows: only his own tick closes it, or for an ask for his word also the primary's check after a new "Do it" ([captains-list](captains-list.md)).
The section is all numbered items, an indented list item under a step, bulleted or numbered, which is that step's checklist, an indented line continuing the step or its last checklist item, a fenced block indented under a step, which is code of that step and joins it as a code span (`StepsSection`), or exactly `Nothing.`; any other line, a lead-in, a bullet, `None.` or `Nothing.` beside a step, refuses the done and names that line, because reading a lead-in as a step would be a silent failure (`DeliveryNote.linesOutsideTheStepsFormat`).
A fenced block ends at its closing fence, whatever that fence's indentation, or, when its opening fence is indented, at the first line less indented than that fence, as a forge ends it with the list item, and the note's sections, its headings and its steps all read a fence by that one rule (`CodeFence`), so a fence left open under a step neither drops a later step nor hides a later heading.
The words of each step are checked at the done as well, and a step equal to an open step of another ship of its ticket, whichever round that ship belongs to, or on an evergreen key another task on that key (`StepsAfterLanding.openBesideTheWalkThroughOf`, `Tickets.gather`, [captains-list](captains-list.md)) is refused there, so an act is asked once ([delivery](delivery.md)); an open stop of another slice of the running round is the exception, since repeating it is how the note keeps it in the ticket's walk-through.
At the merge the note's listing takes over every stop it accounts for, one `StopReplaced` per stop, and lists none the captain ticked after the slice's latest hand-over (`ListStepsOnceMerged`); a note whose steps cannot be read takes over nothing.
The outcome of the merge and the message to the primary leave out the stops that wait while another slice is at work, and say that they wait.
A note written before the format, whose section is present but fails it, yields one open step instead of its steps when the merge is recorded: that the steps could not be read as a numbered list, with the note's path and the request's address, so the captain reads the note itself; it closes like any step, and a note without the section yields none (the section is the one titled exactly `After the merge` or `Steps that remain after the merge`, case-insensitive, the first when both exist, and a heading that merely contains those words is not taken), so no step is dropped without notice and none is guessed.
`edi merged` prints the task's open steps on the captain's list in its outcome, its asks for his word apart, and, for a delivery in a ticket of several slices, the ticket's total of open steps on the list with its call `ticket:<key>`, a step stays on the captain's list in every report until a check of the primary's that passed ticks it with its evidence (`edi step checked`, `CheckSteps`), or `edi tick step:<task>:<number>` closes it on his cited word (`StepAfterLandingClosed`, kept with his message), or `edi tick steps:<task>` closes every open step the delivery has in its box with one message, or `edi tick ticket:<key>` every one in the ticket's box, one closing event per step and never an ask for his word or a stop of a walk-through that waits, as the same ticks on the console's list do, the merged request leaving the captain's list when its merge is recorded, whatever its steps ([captains-list](captains-list.md)), and the core lists a step and never runs it ([captain-report](captain-report.md)).
Only a `draft-review` ship records a merge, so a local delivery lists no steps.
`edi merged <task|url>` asks the forge at once, so the captain's word is followed the same way and never taken alone; a task delivered to the captain's checkout goes straight to its clean-up, whose landed-work test decides.
`CloneRefreshes` fetches the clone and verifies a refresh once the merge commit is an ancestor of `origin/<base>`; `DispatchTask` refreshes the project before it launches anything there, refuses while a refresh is unverified, and keeps a deferred dispatch deferred.
Once its refresh is verified, a merge's clean-up is tried at once and again in every round while its task is in flight ([cleanup](cleanup.md)); a refused one wakes the primary with its findings whenever they differ from the last refusal's.
Each delivery and each clone is followed on its own, so one the forge or git cannot answer is logged while the others go on.
Nothing in the domain names a merge as an act: `MergeRequestView`, `DraftMerged` and `MergedWork` observe, and `NameAMergeOperation` keeps it so ([ports-and-architecture-rules](ports-and-architecture-rules.md)).

## Why

Neither the captain's word nor a stale view can make EDI treat unmerged work as merged, and no merge into a slice or any other branch passes for work on the base, because every merge it follows is one the forge reports, whatever order the pipeline, the captain and the worker act in.
No brief is written on a base that lacks the work just merged, however the merge was noticed.

## Alternatives rejected

- The captain's word only, or without asking the forge - forgotten merges leave clones stale, and a mistyped task id would retire live work.
- Forge webhooks - a service reachable from the forge.
- Asking the forge about every task in each round - one call per task every ten minutes, when a run change or a status already says when to look.
- Taking any merged request as the landing and leaving the target to the clone refresh - the task would be marked merged, and the sitrep would call a request landed on a slice branch, as happened on 6 November 2026.
- Fetching on every dispatch and trusting it - a fetch can succeed while the merge has not reached the base.
- A command per step that the core runs to see whether it is met - a worker's text would run on the captain's machine unread.
- A story named by its key - an earlier slice's push of the same story would show a later slice's step as met.

## Consequences

- Good: the whole tail of a delivery, from merge to a cleaned-up task, runs without the captain saying anything.
- Bad: up to ten minutes pass between a merge and EDI's notice when the captain says nothing and the task's pipeline and worker are quiet, and each status report of a task with an open request costs two forge calls, one for the request and one for its text.
- Bad: a merge commit that never reaches the base, such as one rewritten on the forge, blocks the project until the captain clears it.

## When to revisit

When the forges offer a cheap local notification of a new or merged request.

## How we got here

- 15/10/2026: the specification settled observing merges every ten minutes besides the captain's word.
- 16/10/2026: slice S5 followed merges, refreshed clones and released clean-ups.
- 21/10/2026: a request marked ready and merged before its done was never recorded, so EDI started recording requests as soon as they exist and following merged ones it finds (EDI-23).
- 09/11/2026: a request began reading as ready for review only out of draft ([fleet-snapshot](fleet-snapshot.md)), so a recorded open request is viewed again on each run change and status report, not only every ten minutes (EDI-238).
- 12/11/2026: a followed merge moves the task to MERGED and names the branch's commits after the merged head as not landed (EDI-85).
- 18/11/2026: a view saves the checks the forge shows on the request's head, so a request whose run ended before it saw them reads as ready and failed checks hold it ([fleet-snapshot](fleet-snapshot.md), EDI-265).
- 24/11/2026: a request targeting another branch than the base is saved with that branch, and its merge is no landing of the task (EDI-244).
- 24/11/2026: a merge with commits after its head raises the follow-up decision, and a refused clean-up is tried again every round instead of once (EDI-70).
- 01/12/2026: the pipeline rewrote a request's description after the done with an attribution line, so each view of an open request reads its text again ([publish-guard](publish-guard.md), EDI-331).
- 02/12/2026: a followed merge moves the other delivered and ready tasks with an open request on the moved base to CHANGING and steers each worker once (EDI-67).
- 02/12/2026: the single-merge callers, `edi merged` and the hook paths through `followTheRequestOf`, choose the other tasks from the stored state straight after their own merge, so a request the forge already shows merged but EDI has not recorded may get the one steer before its own merge is observed (EDI-67).
- 02/12/2026: the ten-minute watch records a whole round of merges first and so avoids that steer, while a forge call per open request on every `edi merged` and hook call was not taken because of its cost (EDI-67).
- 02/12/2026: the captain chose that a task already CHANGING when a further merge lands also gets one steer for it, without a stage change, so it never reports done behind a base it was not told about (EDI-67).
- 03/12/2026: a merge was recorded without the step its delivery note named for the test server being read out, so the recording lists each step and keeps it until the captain says he did it (EDI-267).
- 03/12/2026: requests opened before the fixed format carried bulleted or free-text steps that a strict reading would drop at their merge, so a note that fails the format lists one step pointing at the note and the request instead (EDI-267).
- 03/12/2026: a heading that merely contained "after the merge" could be taken for the steps section, so only the two titles the briefs have used are (EDI-267).
- 07/12/2026: a view saves the request's mergeability too, and the delivery round reads the checks of each published validation right after it views the open requests ([validation-checks](validation-checks.md), EDI-148).
- 14/12/2026: the turn report went from the chat, so the steps after a merge stay on the captain's list in the captain report and on the console (EDI-385).
- 15/12/2026: a numbered list under a step became steps of its own and an indented bullet was glued onto its step, so an indented list is the step's checklist, a fenced block under a step is its code, and each listed step carries its kind and its checklist beside the notes of the good-to-know section (EDI-395).
- 17/12/2026: the captain ticked a delivery's steps one at a time, so `edi tick steps:<task>` closes every open step of the delivery with one message, and whichever tick closes its last open step ticks its merged request ([captains-list](captains-list.md), EDI-396).
- 21/12/2026: a branch that took the base in while its request was open left one merge commit after the merged head, and the commits that merge brought in counted as not landed, so a copy with nothing the base lacks raised the follow-up decision twice in one afternoon; the commits are now named by what the base lacks, and a copy holding nothing it lacks is cleaned up without a decision (EDI-426).
- 21/12/2026: a ticket split into several tasks showed one box per delivery, so `edi tick ticket:<key>` closes every open step of the ticket's merged slices with one message and ticks the merged request of every slice the box holds, and a step is checked against the open steps of the other slices of its ticket, or on an evergreen key of the other tasks on that key ([captains-list](captains-list.md), EDI-397).
- 22/12/2026: `edi merged` gives the ticket of a delivery in a ticket of several slices its total of open steps and its call after the delivery's own steps, so one tick can close them all (EDI-399).
- 29/12/2026: a merged request left the list only once its last step was ticked, so it leaves when its merge is recorded and no step's tick ticks a request any more; the steps keep their ticks (EDI-458).
- 29/12/2026: no-mistakes was removed, so no pipeline run's change records a request any more; the Publish stage records the request it opens (EDI-350).
- 29/12/2026: the primary could tick a step only on the captain's word, also one a command answers, so `edi step checked` ticks it on the command, its answer and a verdict that it passed, the outcome of `edi merged` says so, and the core still runs no step itself ([captains-list](captains-list.md), EDI-458).
- 30/12/2026: a step the captain put back in a ticket round that had ended was open on his list but unseen by the ships of the running round, which could list it again, so a step is checked against the open steps of every round of its ticket ([captains-list](captains-list.md), EDI-458).
- 30/12/2026: what a command answers waited on the captain's list until the primary took it off, so a `Check` goes to the primary with a wake at the merge and reaches the captain only when the primary could not check it (EDI-458).
- 01/01/2027: a later slice's listing takes over the open stops of its ticket's walk-through at the merge, so an act is still asked once although a note repeats the stops it keeps ([captains-list](captains-list.md), EDI-458).
- 02/01/2027: nothing checked a step against the world after it was written, so a step may name one fact of a closed list, which the core reads at the done, at the merge and in every delivery round ([captains-list](captains-list.md), EDI-458).
- 02/01/2027: a fact on a `Look` at EDI itself would have ticked it the moment the build that shows it was installed, so a `Look` names no fact and only his own tick closes one, as the captain chose in D232 (EDI-458).
- 02/01/2027: an ask for the captain's word is an entry of its own that he answers on the page, so the outcome of a merge names it apart and no box's tick closes it ([captains-list](captains-list.md), EDI-458).
- 02/01/2027: an ask he put back takes a new "Do it", so a put-back no longer leaves every step to his own tick, and what it ends for good is the reading of the step's fact ([captains-list](captains-list.md), EDI-458).
