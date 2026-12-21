# The primary changes no project itself, and the captain's `do-it-yourself` word on one open task lets it change that task's projects until the task or the session ends

**Kind:** Design

## Context

The anchor says the primary never changes a project itself, and every project change is a worker's, made in its own isolated copy.
The captain kept asking the primary to do a task itself: work on the machine, a change to EDI's core or an improvement to EDI itself, and each time the request ran into that rule or into the primary's own hesitation.
The guard sent only the primary's `Bash`, `Monitor`, `Read` and `AskUserQuestion` calls to the core, and no rule judged a file the primary wrote, so the rule lived in the anchor alone ([pre-tool-guard](pre-tool-guard.md)).
The captain's word is already a typed message of the current exchange, cited by number and recorded for one act ([captains-word](captains-word.md)).

## Decision

The primary's settings send `Write`, `Edit`, `MultiEdit` and `NotebookEdit` to the guard too, beside `Bash`, `Monitor`, `Read` and `AskUserQuestion` (`claude/primary/settings.json`).
`GuardToolCall.checkForPrimary` refuses under `guard.primary-project-change` a primary call that writes a file inside a registered project's clone or captain's checkout, on the written path or its real path (`ChangedProjects`, `ProjectChanges`).
A file-writing tool writes its `file_path`, and a shell command writes what `WrittenPaths` reads from it, the files the settings guard reads for a worker: redirections, `tee`, `touch`, `truncate`, the destinations of `cp`, `mv`, `install`, `ln` and `rsync`, `sed -i` and `perl -i`, `dd of=`, `git checkout` and `git restore` of a path and a `tar` extraction, each read from the call's working directory with `$PWD` read as it.
The check runs after every other rule the primary's call meets, so an allowance on another word never lets a project change through.
`CaptainWordAct.DO_IT_YOURSELF` is a captain-word act recorded with `edi captain said --task <task> --for do-it-yourself --message <n> [--line <k>]`, or without `--task` for work on no task, from a message the captain typed in the exchange, or given by a dialog option the captain chose that opens with `do-it-yourself` and names that task alone; no decision option authorises it, a general word never stands for it, and it is never on a plan (`Authorisation`, `CaptainWordAct.isSaidOnNoTask`).
The guard lets the change through when a task still queued or in flight names every project the call changes and holds a `do-it-yourself` word of the calling session (`CaptainsWordEvidence.taskThePrimaryDoesItself`), and records each allowance as a firing allowed after a check, on that task; each refusal is a refused firing ([rule-firings](rule-firings.md)).
The permission ends by itself: a task done or dropped is no longer queued or in flight, and a new session holds no word of the last one.
A word on no task lifts no refusal, since the primary's machine and the captain's own files are no project and the guard refuses the primary nothing there; a project change needs its task, which also gives the commits their work key.
A word for `do-it-yourself` authorises no other act: `CaptainsAuthority.onTask` counts only general words on a task and `CaptainsAuthority.onTheHome` only general words on the home, so merging, pushing to a base, discarding unlanded work, touching a secret, deleting an unlanded branch and stopping running workers keep needing their own word, and the guard's hard rules refuse as before.
The primary's commits under the permission keep every rule a worker's do, the work key, a keyed branch, no trailer, no SNAPSHOT and drafts only, as the anchor states, and the guard refuses the primary a forced push, a push to a base, a merge and a skipped hook as it always did.
The anchor names the exception on the line that states the rule and lists the act in its captain's-word section (`claude/primary/CLAUDE.md`).

## Why

A refusal in the guard turns the anchor's rule into one the core keeps, so the exception can be granted mechanically and recorded, rather than argued with a hesitant primary or a rule it might break unseen.
Binding the word to an open task and its projects makes "one word, one task" something the guard can check: it cannot tell which task an edit is for, but it can tell which project it lands in and whether a task on that project carries the word.
Ending the permission with the task's stage and the session's exchange needs no clean-up and no expiry of its own.

## Alternatives rejected

- The anchor's exception alone, with no guard rule - the primary could change any project without a word, and an allowance could not be recorded as a firing.
- A word on no task lifting the rule for every project until the session ends - one word would cover every change of the session, which is no longer one task.
- Any general word on a task, or a decision option, standing for the act - the explicit word is the only trigger, and an approval to promote or drop a task would let the primary change its project.
- Consuming the word on its first allowance - one task takes many edits, and the task's end already ends it.
- Also refusing the primary's writes in a worker's isolated copy or the captain's own files - the request covers project clones; the rule for workers' copies is I-07 and the captain's files are no project.

## Consequences

- Good: "do it yourself" is a recorded, cited permission for one task, and `edi rules` shows each change the primary made under it and each it was refused.
- Good: the next task goes to a worker again without the primary having to remember, since the guard refuses it once the task ends.
- Bad: while the core is down, the primary's file-writing tools are refused as its shell and `Read` are, so it brings the core back before it writes a file.
- Bad: a project change through a path the guard does not read is not refused: a variable other than `$PWD`, a `cd` before the write, a program that writes by itself such as `git commit`, `git apply` or `python3 -c`, or a script file; the anchor states the rule for those.
- Bad: EDI's own repository is guarded only where it is a registered project's clone or captain's checkout; the checkout `edi.checkout` names carries no project name the guard could match to a task, so a change there alone is not refused.
- Bad: a task on two projects lets the primary change either while it carries the word, since the guard judges projects, not the task an edit is for.
- Bad: a project's clone runs none of the `commit-msg` and `pre-push` hooks an isolated copy runs through `core.hooksPath` ([pre-tool-guard](pre-tool-guard.md)), so the work key, the bar on trailers, the SNAPSHOT check and the publish check on the primary's own commits rest on the anchor until the clone carries them too.

## When to revisit

When the guard learns which task a primary call is for, or the captain wants the primary kept from his own files or workers' copies as well.

## How we got here

- 21/12/2026: the captain's explicit word lets the primary do one task itself, and the guard refuses the primary every other project change (EDI-433).
