# The primary changes no project itself, and the captain's `do-it-yourself` word lets it take one queued task and change that task's isolated copy alone until it finishes the task or the session ends

**Kind:** Design

## Context

The anchor says the primary never changes a project itself, and every project change is a worker's, made in its own isolated copy.
The captain kept asking the primary to do a task itself: work on the machine, a change to EDI's core or an improvement to EDI itself, and each time the request ran into that rule or into the primary's own hesitation.
The guard sent only the primary's `Bash`, `Monitor`, `Read` and `AskUserQuestion` calls to the core, and no rule judged a file the primary wrote, so the rule lived in the anchor alone ([pre-tool-guard](pre-tool-guard.md)).
The captain's word is already a typed message of the current exchange, cited by number and recorded for one act ([captains-word](captains-word.md)).
A worker's isolated copy is a task's own place: a keyed branch from the fresh origin base, with EDI's `commit-msg` and `pre-push` hooks through `core.hooksPath` ([pre-tool-guard](pre-tool-guard.md)), while a project's clone or the captain's checkout is shared by every task on the project and carries none of those hooks.

## Decision

The primary's settings send `Write`, `Edit`, `MultiEdit` and `NotebookEdit` to the guard too, beside `Bash`, `Monitor`, `Read` and `AskUserQuestion` (`claude/primary/settings.json`).
`GuardToolCall.checkForPrimary` refuses under `guard.primary-project-change` a primary call that writes a file inside a registered project's clone, its captain's checkout or an isolated copy under `copies/<project>/<task>` of the workers' root ([isolated-copies](isolated-copies.md)), on the written path or its real path (`PrimaryProjectChanges`, `ProjectChanges`, `ChangedPlace`).
A file-writing tool writes its `file_path`, and a shell command writes what `WrittenPaths` reads from it, the files the settings guard reads for a worker: redirections, `tee`, `touch`, `truncate`, the destinations of `cp`, `mv`, `install`, `ln` and `rsync`, `sed -i` and `perl -i`, `dd of=`, `git checkout` and `git restore` of a path and a `tar` extraction, each read from the call's working directory with `$PWD` read as it, and with `~`, `$HOME`, `$EDI_HOME` and their braced forms and a glob expanded as the secret guard expands them (`ShellWordPaths`).
The check runs after every other rule the primary's call meets, so an allowance on another word never lets a project change through.
`CaptainWordAct.DO_IT_YOURSELF` is a captain-word act recorded with `edi captain said --task <task> --for do-it-yourself --message <n> [--line <k>]`, or without `--task` for work on no task, from a message the captain typed in the exchange, or given by a dialog option the captain chose that opens with `do-it-yourself` and names that task alone; no decision option authorises it, a general word never stands for it, and it is never on a plan (`Authorisation`, `CaptainWordAct.mayBeSaidOnNoTask`).
`edi task take <task> --category <category>` takes a queued ship on that word of the calling session: the task must be free to work, wait for nothing unmet, be on one project, deliver other than as a draft for review and have no live worker, since only a worker runs `edi validate` and only a passed validation opens a draft, without which the primary could never finish it; the core then makes its isolated copy on its keyed branch from the fresh origin base, as a dispatch does, records its dispatch and a `primary_task` row, makes its task directory and moves it from queued to working (`TakeTaskItself`, `StageTrigger.TakenByThePrimary`).
The guard reads the registry for the primary's shell commands and file writes alone, never for a read or a dialog; the project-change check judges an isolated copy by its place under `copies/<project>/<task>` alone and reads a registry or machine profile it cannot parse as one with no project folders, so a slip in either never refuses the primary the file write that repairs it (`PrimaryProjectChanges`).
The guard lets a change through only when every place the call changes is the isolated copy of one task the primary took, that task is still under way, and the calling session holds a `do-it-yourself` word on it (`CaptainsWordEvidence.saidToDoItself`); it records each allowance as a firing allowed after a check, on that task, and each refusal as a refused firing ([rule-firings](rule-firings.md)).
A project's clone and the captain's checkout stay refused with the word, and so does another task's copy.
A deferred launch or a relaunch of a task the primary took is refused under `worker.one-worker-per-task`, since no worker serves it (`WorkerPlaces.requireNobodyServes`), and taking a task whose dispatch was deferred withdraws the deferral.
`edi dispatch` of a task the primary took is refused under the same rule while the calling session holds the captain's `do-it-yourself` word on it, naming `edi task finish`; once no such word is in the current primary session, the dispatch goes ahead, the worker carries on in the task's isolated copy on its branch and dispatch, and the primary's hold ends in the transaction that records the dispatch (`DispatchTask`, `PrimaryTaskStore.released`).
`edi task finish <task>` hands the task over once its claims hold as a worker's done must: everything committed in the copy, no SNAPSHOT version added, the delivery its mode asks for, such as the draft open on the branch, and `report.md` filed in the task directory with its `## After the merge` and `## Added beyond the item` sections, and with its `## Acceptance criteria` section when the item numbers them; it moves the task to delivered and starts the delivery machinery a worker's accepted done starts, so following the merge, landing and retiring the copy go as for any task (`FinishTaskItself`, `StageTrigger.FinishedByThePrimary`, `DoneClaims.claimsOn`, `DeliverAcceptedWork`).
Where the core would steer a worker because the task is changing again, its base moved, its request's head moved, its request was closed or the captain did not accept its delivery with acceptance criteria not met ([delivery](delivery.md)), a task the primary took and no live worker serves is moved to changing, or stays there when it already is, and wakes the primary instead with a `primary-task-changing` wake, as often as a worker would be steered, naming why and telling it, while the captain's `do-it-yourself` word on the task is in the session, to bring the isolated copy up to date and run `edi task finish` again, and otherwise to hand the task to a worker with `edi dispatch` (`SteerWorker`, `DomainEvent.PrimaryTaskChanging`, `WakeKind.PRIMARY_TASK_CHANGING`).
The permission ends by itself: a task finished, merged or dropped is no longer under way, and a new session holds no word of the last one; the next session needs a new word, not a new take, to go on with a task still under way.
A word on no task lifts no refusal, since the primary's machine and the captain's own files are no project and the guard refuses the primary nothing there; a project change needs its task, which also gives the commits their work key.
A word for `do-it-yourself` authorises no other act: `CaptainsAuthority.onTask` counts only general words on a task and `CaptainsAuthority.onTheHome` only general words on the home, so merging, pushing to a base, discarding unlanded work, touching a secret, deleting an unlanded branch and stopping running workers keep needing their own word, and the guard's hard rules refuse as before.
The primary's commits under the permission keep every rule a worker's do, and the copy's hooks hold the work key, the bar on trailers, the SNAPSHOT check and the publish check on them as on a worker's; the guard refuses the primary a forced push, a push to a base, a merge and a skipped hook as it always did.
While the core is unreachable, `edi hook pre-tool-use` lets the primary's file-writing tools through, as it did before the guard judged them, beside a plain `edi` call and an unanswered dialog, and records each as a `guard.core-unreachable` firing allowed (`HookCommand`, `FileWritingTool`).
The anchor names the exception on the line that states the rule and lists the act in its captain's-word section (`claude/primary/CLAUDE.md`).

## Why

A refusal in the guard turns the anchor's rule into one the core keeps, so the exception can be granted mechanically and recorded, rather than argued with a hesitant primary or a rule it might break unseen.
The guard cannot tell which task an edit is for, but it can tell which place it lands in; a task's own isolated copy makes the place the task, so "one word, one task" is what the guard checks, and a second task's copy needs a second word.
The copy gives the primary's work what a worker's has: a keyed branch from a fresh base, EDI's hooks on every commit and push, and the delivery record and merge-following that come with a delivered task.
Ending the permission with the task's stage and the session's exchange needs no clean-up and no expiry of its own.

## Alternatives rejected

- The anchor's exception alone, with no guard rule - the primary could change any project without a word, and an allowance could not be recorded as a firing.
- Letting the word open the task's projects, clone and captain's checkout - a task on two projects, or a second task on the same project, could be changed on one word, and the clone runs none of the copy's hooks.
- A word on no task lifting the rule for every project until the session ends - one word would cover every change of the session, which is no longer one task.
- Any general word on a task, or a decision option, standing for the act - the explicit word is the only trigger, and an approval to promote or drop a task would let the primary change its project.
- Consuming the word on its first allowance - one task takes many edits, and the task's end already ends it.
- Refusing the primary's file-writing tools while the core is down - the primary writes the files that bring a broken core back, and the core-down pass already lets its plain `edi` calls through for the same reason.
- Refusing the primary's writes outside registered projects too - the captain's files and the machine are no project, and the request covers project changes.

## Consequences

- Good: "do it yourself" is a recorded, cited permission for one task, and `edi rules` shows each change the primary made under it and each it was refused.
- Good: the primary's work is delivered as a worker's is, on its own branch and draft, with EDI's hooks on its commits and the task's lifecycle followed to the end.
- Good: the next task goes to a worker again without the primary having to remember, since the guard refuses it once the task ends.
- Good: a task the primary finished that changes again reaches the primary as a wake, as a worker would get a steer, so it never sits in changing unseen.
- Bad: while the registry or the machine profile cannot be read, a project's clone and the captain's checkout are not refused; isolated copies still are.
- Bad: while the core is down, the primary's file-writing tools are not judged, so a project change in that window goes unrefused and is recorded only as a core-down firing.
- Bad: a project change through a path the guard does not read is not refused: a variable other than `$PWD`, `$HOME` and `$EDI_HOME`, a `cd` before the write, a program that writes by itself such as `git commit`, `git apply` or `python3 -c`, or a script file; the anchor states the rule for those.
- Bad: EDI's own repository is guarded only where it is a registered project's clone or captain's checkout; the checkout `edi.checkout` names carries no project name the guard could match to a task, so a change there alone is not refused.
- Bad: a ship alone can be taken, and only on one project and delivered to a local branch, as a local patch or as a report, so a task on two projects or delivered as a draft for review goes to workers.

## When to revisit

When the guard learns which task a primary call is for, a task on two projects needs doing by the primary, or the captain wants the primary kept from his own files or workers' copies as well.

## How we got here

- 21/12/2026: the captain's explicit word lets the primary take one task and change its isolated copy alone, the guard refuses the primary every other project change, and `edi task finish` hands the task over (EDI-433).
- 21/12/2026: a task the primary took that changes again wakes the primary, a deferred dispatch never launches a worker into it, and a registry the guard cannot read no longer refuses every primary write (EDI-433).
- 21/12/2026: the primary takes no task on a project EDI validates, and a task it took goes to a worker by `edi dispatch` once the captain's word is no longer in the session (EDI-433).
- 29/12/2026: the copies moved to the workers' root, and the guard judges them by their place there (EDI-317).
- 29/12/2026: every project is validated by EDI, so the primary's refusal follows what needs `edi validate`, a draft for review, and it may still take a ship delivered to a local branch, as a local patch or as a report (EDI-350).
- 30/12/2026: no-mistakes was removed, so a pipeline run starting no longer steers a worker or wakes the primary (EDI-350).
- 02/01/2027: a task of the primary's own accounts for its item's numbered acceptance criteria too, and the captain's answer that does not accept them not met wakes the primary, also while the task is already changing (EDI-500).
