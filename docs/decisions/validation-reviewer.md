# A supervised, read-only reviewer judges each validation against the intent and the project's review rules

**Kind:** Design

## Context

The plan in `docs/research/EDI-105-validation-pipeline.md` builds EDI's own validation pipeline in slices, and its second slice adds the Review stage to the validation record ([validations](validations.md)).
A reviewer run as a `claude -p` process ends on a usage limit and fails its run, runs beside a fleet already stopped on the limit, and reaches EDI only through readings of another tool's state.
The captain chose the reviewer to be a supervised EDI session through `WorkerRuntime`, with read-only tools (Q4 A), one review at a time per machine (Q8 A), and a fresh session that never shares the worker's context.

## Decision

`StartValidation` starts every validation with a running Review stage beside Verify, and a validation settles only once both have finished (`Validation.settledOnceEveryStageFinished`), through `FinishedStages`.
`PinnedWorktrees` creates the worktree at the head for whichever stage needs it first and discards it only once the validation has settled, so Verify and the reviewer share it.
A reviewer is a `Reviewer` record in `validation_reviewer` (`V43__a_reviewer_judges_each_validation.sql`), one row per validation, kind, round and attempt (`V63__a_review_cut_off_is_started_again.sql`), never a `Worker`: it takes no worker slot, has no inbox and is never resumed as a worker.
`ReviewerLaunches` launches one reviewer at a time on the machine, for the review next in turn in `ReviewQueue`, and none while another reviewer reviews or while any serving worker stands on a usage limit (`Worker.limitPark`).
The queue puts the review of the task with the highest priority first, and among equals the one that has waited longest, counted from its validation's start or from the moment its last reviewer was cut off.
A task's priority is the label `priority-1-urgent` to `priority-5-someday` (`TaskPriority`) of the open issue whose title opens with the task's work key, in the repository of its project ([forge-adapters](forge-adapters.md)); a task without such an issue or label counts as `priority-3-normal`.
`TaskPriorities` reads the labels before each launch, only when more than one task waits, so a raised priority counts at the next round, and `edi validation status` orders by the last ones read; a repository that does not answer, or a task whose project cannot be read, leaves its tasks at normal and holds no other review back, so the longest waiting goes first.
`edi validation status` says of a review that waits that it waits, since when, and behind which validations, the one under review first (`ReviewWait`), or that it is next in turn or waits for a worker's usage limit to reset; the validation itself reads as waiting once nothing else of it runs.
It writes the brief, `ReviewBrief`, to the validation's directory: what its review scope reads and the paths it changes, the findings the worker answered on earlier rounds ([validation-fix-loop](validation-fix-loop.md)), the validation's `PipelineIntent`, the sections of the project's review rules that apply to the changed paths and to the files of the answered findings, how to judge and how to report.
When the item numbers its acceptance criteria, the brief also shows the account of the delivery note beside them, each line marked as the worker's words, and tells the reviewer to check each line against the change at the head, whatever its scope reads, and to report with the action `fix` a criterion whose evidence does not show it ([delivery](delivery.md)).
A criterion reported as not met is no finding, since the captain is asked about it with the delivery, unless the change shows its reason to be wrong, and neither is a line not written yet, since the done is refused without it; an item without numbered criteria, or whose issue cannot be read at the launch, leaves the section out and holds no review back.
The review rules live in the project's `.edi/review.md`, read at the head from the project's clone: each `##` section is headed by comma-separated path globs in backticks, or `Everywhere`, and holds the rules for those paths (`ReviewRules`).
EDI's own file holds its documentation rules under `Everywhere` and its path rules each in a section of its path.
The reviewer records the last commit that touched the rules file at the head, and every finding it raises carries that commit (`Finding.rulesCommit`), so the ruleset each finding was judged against is known.
The launch is a `LaunchKind.REVIEW` through `WorkerRuntime`, named `<task>-review`, in the pinned worktree, on the dispatch rules' `pipeline` route ([pipeline-agent](pipeline-agent.md)), with a fresh session id, the token `WorkerTokens` issues into `EdiHome.reviewerState`, `EDI_ROLE=reviewer` and no worker identity.
`ClaudeCommandLine` gives it `--tools Bash,Read,Glob`, without `Grep`, whose content search the guard does not see, and `ClaudeLayer` gives it `claude/reviewer/settings.json`, with attribution off and only the `SessionStart`, `UserPromptSubmit`, `PreToolUse`, `Stop` and `StopFailure` hooks, and `claude/reviewer/system-prompt.md`.
The guard checks a reviewer's tool calls as a worker's, the secret reads and the shell rules, and refuses under `guard.reviewer-reads-only` every file write, and every shell command that is not one of the reading programs of one allowlist (`ReadingPrograms`).
The reading programs are git with only its reading subcommands, the listing forms of `branch`, `tag`, `stash`, `worktree`, `notes` and `config`, and `remote` alone, with `-v`, `show` or `get-url`, never with an output file or a pager in any abbreviation of the option (`GitReads`), `cat`, `head`, `tail`, `ls`, `find` without an action that writes or runs, `grep`, `rg`, `wc`, `cut`, `tr`, `diff`, `jq`, `stat`, `echo`, `printf`, `cd`, `pwd`, `test` and `[` with only the unary file and string tests, the string and integer comparisons and `!`, `edi review report`, and `sh -c` or `bash -c` with no other option, whose commands are checked in turn.
Every reading program with an option that writes, runs a program or evaluates text takes only reading options: `rg`, `sort`, `uniq`, `file`, `sed` and `awk` take only the options listed as reading ones (`ReadingOptions`), by their full name, so a preprocessor, a hostname program, a searched archive's decompressor, an output file, a compression program, a script or program file, an in-place edit, a compiled magic file or a loaded library is refused, and so is an abbreviation of any option, and `test` and `[` refuse `-v`, `-R`, `-o`, `-a` and every other operator, whose arguments the shell may evaluate.
`uniq` takes at most one file, `sed` runs no script with a command that writes or runs (`SedProgram`), and `awk` runs no program whose text holds a `>` or a `|` after a `print` or `printf`, a `system`, a `getline` after a `|`, or an `@` (`AwkProgram`).
Every other program is refused, and so is a program given by a path, such as `./run.sh`, a shell given a script file, a variable assignment, such as a `GIT_*` or `PAGER` one before git or `printf -v`, and a redirection that writes a file.
A reviewer's commands run only literal words, so every option the guard judges is the option that runs: a word that holds a command or process substitution, a parameter or arithmetic expansion, an ANSI-C quote such as `$'\x2d'`, whose escapes the shell decodes, or an unquoted glob or brace is refused, while text in single or double quotes stays literal.
A reviewer's script, and the command string of its `sh -c` or `bash -c`, keep to a plain grammar judged on their raw text (`PlainScripts`), narrow enough that the parser and the shell read it alike, without claiming they agree on every script.
A script that continues a line with a backslash and a newline is refused, and so is an arithmetic command, a `((` outside single or double quotes, a comment, a `#` outside quotes that starts a word, whose quotes the shell never reads, and any `$` or backtick outside single quotes, so no substitution, expansion or ANSI-C quote opens text whose quoting the guard does not follow, while `$` in single quotes or in the report's body stays literal.
A script holds at most one here-document, the reviewer's report: on `edi review report`, under a delimiter of letters, digits and underscores wholly in single or double quotes, so its body expands nothing, with its terminator, the delimiter exactly, as the script's last line, and no line of its body equal to the delimiter once its blanks are stripped.
Every other here-document is refused, such as one under `<<-`, under an unquoted delimiter or fed to a reading program.
`ClaudeCommandLine` launches the reviewer with git's `safe.bareRepository=explicit` (`GIT_CONFIG_COUNT`, `GIT_CONFIG_KEY_0` and `GIT_CONFIG_VALUE_0`, set after the inherited ones are unset), so a directory the change lays out as a bare repository, whose configuration could name a program, is never one git enters from `git -C` or `cd`.
A reviewer's token reaches only `/api/hooks/` and `/api/reviews/`, refused otherwise under `access.reviewer-reach`, and stops working once its review is over.
The reviewer reports once with `edi review report --findings -`: `ReviewReport` refuses under `delivery.review-report` a report that is not `{"findings": [...]}` of findings with a severity, a description and an action, naming the field it refused, and `ReportReview` records the findings, the reviewer's tokens from its transcript and the end of its session, and closes its window.
The Review stage fails when any finding calls for an action, `fix` or `ask-captain`, and passes otherwise.
A reviewer that stops before it has reported is turned back by its `Stop` hook with the command to report, at most three times, counted on its record (`Reviewer.refusedStops`); at the fourth stop without a report `EndReview` ends it, fails its Review stage as not run, closes its window and discards the pinned worktree once the validation settles, so the next reviewer can start.
A reviewer whose `StopFailure` is not a usage limit ends the same way at once; one on a usage limit is left to supervision to park and resume.
`SupervisionRound` supervises the reviewers in every round (`SuperviseReviewers`): a reviewer whose transcript ends on a usage limit is parked on it, and at the reset the round types one line that resumes it, so its validation stays running; a reviewer whose session is gone fails its Review stage as not run; a reviewer whose validation was superseded is closed.
A reviewer that began before this core started (`CoreStart`) is cut off and its review goes back in the queue, unless it stands on a usage limit in a live session, which the round parks and resumes as before.
A reviewer that wrote nothing to its transcript for longer than `supervision.reviewerSilentAfter`, PT20M by default and a minute at least, is cut off too; the silence counts from its last write, the start of its turn or the reset of its limit, whichever is latest, so a slow reviewer that still writes is never ended.
`EndReview.cutOff` closes the session, keeps the attempt with its `CutOff`, the cause and the reason, and records `ReviewCutOff`; a report that landed first wins, and the next attempt reads the same pinned head with a brief and a session of its own.
A first silence starts the review again and wakes the primary; a second one of the same validation fails its stage as not run with the reason, tells the worker that it may run `edi validate` again at the same head (`CutOffMessage`), and wakes the primary; a cut-off by a restart wakes nobody and never counts towards the second silence.
The findings reach the worker as one inbox message (`FindingsMessage`), numbered for its answers, each `ask-captain` finding with a key to raise it as a decision, never one the worker may dismiss, and `PipelineReadings` takes the pipeline's tokens and its review from the reviewers of the task's validations of record.

The end-to-end session of an opted-in project is a `Reviewer` too, of another kind and under another guard ([validation-end-to-end](validation-end-to-end.md)).

## Why

A supervised session pauses on a usage limit and resumes at the reset like a worker, so a limit no longer fails a validation.
One review at a time, and none while the fleet stands on the limit, keeps EDI's own pipeline from adding sessions to a machine already out of quota.
A record of its own keeps the reviewer out of the worker's capacity, inbox and recovery, and out of the worker's session: the independence that catches mistakes is the reviewer's.
Three layers keep the reviewer read-only, because each alone can be got round: the tool set Claude Code offers it, the guard on every tool call and the reach of its token.
Rules read at the head and stamped with their commit make every finding traceable to the exact rules it was judged against, and a project's rules travel with its code.
A reviewer cannot be trusted across a restart: a report it sends while no core answers fails, and its `Stop` hook cannot hold it back then, so its session stands idle with nothing to wake it, and the stage reads as running.
Over the 202 reviews recorded on one machine the longest silence of a review was under 3 minutes and the longest review under 10, and one command of a reviewer runs 10 minutes at most, so PT20M is out of reach of a review at work, and a review started again costs about a minute.

## Alternatives rejected

- Running the reviewer as a worker incarnation of the task - it would take a worker slot, receive the worker's inbox and could be resumed into the worker's session.
- A `claude -p` reviewer - a usage limit ends the process and fails the run, failure mode 2 of the plan.
- Relying on `--tools` alone for read-only - Bash stays available, and Bash writes files.
- Keeping the review rules in the registry - they belong to the project's code and change with it, and the registry is the captain's machine configuration.
- A typed nudge and a 30-minute idle wait for a reviewer that stops without a report - the queue stays blocked meanwhile.
- Failing the review at the first stop without a report - one early stop would fail a review that only needed telling.
- Keeping `Grep` and sending it to the guard - that is the EDI-113 gap for workers too and belongs to that item.
- Keeping `Grep` unguarded - a content search of a secret would pass the guard.
- Guarding `git -C` and `cd` by path - the guard cannot see which directory is a repository.
- A denylist of programs extended each review round - the soft kind of rule, and each round found new gaps.
- Accepting the gap - not for a session that reads untrusted changes.
- Judging each expanded word as its program would see it - the guard cannot know a variable's value, a command's output or the files a glob matches.
- Setting aside awk's string and regex literals before judging its program - a literal awk reads otherwise, such as a regex read as a division, hid a pipe into `sh`.
- Taking a running reviewer over after a restart - nothing tells a session that waits on a lost report from one still at work, and typing into it may interrupt a review that goes on.
- Ending a reviewer by the length of its review - a slow review of a large change would be ended while it works.
- A priority of EDI's own, set by a command - the label on the issue already holds it, and a second place would drift from it.

## Consequences

- Good: a usage limit pauses a validation's review instead of failing it, and the fleet's quota is never spent on a review while workers wait for it.
- Good: every finding names the commit of the rules it was judged against.
- Bad: a validation now stays running until its reviewer reports, and spends a review session per head.
- Bad: a reading tool the allowlist lacks is refused until it is added to `ReadingPrograms`.
- Bad: the workers' guard shares the parser's here-document gaps, which this change closes for the reviewer only and leaves to the workers' guard: a command substitution inside a parameter or arithmetic expansion of an unquoted here-document body, a delimiter the parser reads otherwise than the shell, such as one with an escaped blank, a quoted blank or an ANSI-C quote, a line continuation that joins a body line into the delimiter, a terminator the parser matches once its blanks are stripped where the shell matches only the exact line, and an arithmetic command `((...))` the parser reads as a subshell, whose `<<` it takes for a here-document.
- Good: no validation is listed as running with no reviewer at work for longer than the set time, whatever ended the reviewer.
- Bad: a restart of the core spends the tokens of the review it cuts off a second time.
- Bad: a steady flow of urgent tasks holds a normal one back for as long as it lasts.
- Bad: the order costs one call to the forge each round while reviews of more than one task wait.

## When to revisit

When a project needs a reviewer of its own route or tools, or when one review at a time holds validations back.

## How we got here

- 02/12/2026: the reviewer landed as the second slice of the plan in `docs/research/EDI-105-validation-pipeline.md`, with the review rules seeded on EDI from `.no-mistakes.yaml` (EDI-145).
- 02/12/2026: the tracked `.edi/review.md` collided with the ignored `.edi` symlink to EDI's home beside the source, so on the captain's answer to D158 the path stays the same for every project and the ignore line names `/.edi-home` (EDI-145).
- 02/12/2026: on the review of this slice the captain chose a `Stop` hook that turns back a reviewer's stop without a report at most three times, and a reviewer without `Grep` (EDI-145).
- 02/12/2026: on the review of this slice the captain chose that the reviewer's shell runs only the reading programs of one allowlist, after a denylist let through programs the change itself ships (EDI-145).
- 02/12/2026: the review found options produced by expansions and awk pipes hidden in literals, so a reviewer's commands run only literal words and awk is judged on its raw text (EDI-145).
- 02/12/2026: the review found options hidden in ANSI-C quotes and sed commands after a label ended by a blank, so a word with an ANSI-C quote is refused and a sed label ends at a blank (EDI-145).
- 02/12/2026: the review found a command substitution run from an unquoted here-document body, so a reviewer's here-document whose body holds a `$` or a backtick must have a quoted delimiter (EDI-145).
- 02/12/2026: the review found here-documents the parser ends elsewhere than the shell, through a line continuation or a delimiter that is not a plain word, so a reviewer's scripts keep to a plain grammar (EDI-145).
- 02/12/2026: the review found terminators matched after stripping blanks and arithmetic commands read as here-documents, so a reviewer's script holds at most one here-document, its report under a quoted delimiter ending the script, and no arithmetic command (EDI-145).
- 02/12/2026: the review found a quote inside a comment that hid an arithmetic command from the plain grammar, so a reviewer's script holds no comment (EDI-145).
- 02/12/2026: the review found a quote inside a comment of a command substitution that hid an arithmetic command, so a reviewer's script holds no `$` or backtick outside single quotes (EDI-145).
- 02/12/2026: the review found `rg --hostname-bin` and `test -v` running code, so `rg` takes only listed reading options and `test` and `[` only reading operators (EDI-145).
- 02/12/2026: a review round after a fix reads only its scope and every dismissal, and a finding it raises again names the dismissal ([validation-fix-loop](validation-fix-loop.md), EDI-146).
- 29/12/2026: every project moved to EDI and no-mistakes was removed, with its configuration once `.edi/review.md` held its rules, so the reviewer judges every validation of record and a shadow one is only read (EDI-350).
- 30/12/2026: a reviewer carries its kind, the one that reads or the end-to-end session, and `ReviewerLaunches` queues both, the reader of a validation first ([validation-end-to-end](validation-end-to-end.md), EDI-380).
- 01/01/2027: a restart of the core left a validation listed as running with its reviewer idle, so a review cut off by a restart or by silence is started again, a second silence fails it, and the queue follows the priority of the task's issue, a task without one counting as normal (D230 C, EDI-540).
- 02/01/2027: a delivery note accounts for every numbered criterion of its item, and only a reader can tell whether a named test shows one, so the brief shows the account and has each line checked against the change (EDI-500).
