# A project that opts in gets an end-to-end session in Verify, under a worker's guard with everything that publishes refused

**Kind:** Design

## Context

The Verify stage runs a project's checks ([validations](validations.md)), and the reviewer reads the change without running it ([validation-reviewer](validation-reviewer.md)), so neither starts the project and uses it as its user would.
The captain chose to have a session do that for projects that opt in (Q3 A), in an item of its own where the choice of what the session may run is made (D174 C).
A session that runs a change's own code starts programs, writes files and opens ports, which the reviewer's allowlist of reading programs refuses, while a worker's guard lets a worker commit, push its branch and call the forge and `edi`.

## Decision

`endToEnd: true` on a project's registry entry (`ProjectEntry.endToEnd`) opts it in; `StartValidation` marks the validation's Verify stage with it (`ValidationStage.endToEnd`), so a change of the entry never alters a validation under way.
Once every command of such a Verify stage passed, the stage stays running and awaits its session (`ValidationStage.awaitsItsEndToEndSession`); when a command failed, Verify fails at once and no session is launched.
The session is a `Reviewer` of the kind `ReviewerKind.END_TO_END`, beside the reviewer that reads, `READER`: `validation_reviewer` keeps one row per validation, kind, round and attempt, and `ReviewerLaunches`, `SuperviseReviewers`, `ReportReview` and `EndReview` serve both.
Both kinds share one queue, one session at a time on the machine and none while a worker stands on the usage limit: the queue's order is the reviewers' ([validation-reviewer](validation-reviewer.md)), and a session waits in it only once the review of its own validation has finished, so a reader never reads a worktree the session wrote in.
It runs in the worktree pinned at the head, on the pipeline route, with attribution off, the `claude/end-to-end` settings layer and system prompt, and a brief of its own, `end-to-end.md` in the validation's directory (`EndToEndBrief`), which gives it the change, the intent, the Verify findings the worker answered and the rules of its throwaway environment.
It reports once with `edi review report --findings -`; its findings are Verify's, the worker answers them with `edi validation answer Verify`, and one raised again after its dismissal goes to the captain ([validation-fix-loop](validation-fix-loop.md)).
A session that ends, stops on an error or keeps stopping without a report fails Verify as not run.
A session cut off by a restart of the core or by its silence is started again as a reader is, in a worktree pinned afresh at the same head, since the one before may have written in the old one (`PinnedWorktrees.discardSoItIsPinnedAfresh`).

The guard judges it as a worker, so secrets, tmux, hooks, its own identity and `.claude` settings are refused as they are to a worker ([pre-tool-guard](pre-tool-guard.md)), and `EndToEndCommands` refuses on top of that, under `guard.end-to-end-publishes-nothing`:

- every `git` command that `GitReads` does not call a read, and every `git-` program;
- the forge clients `gh`, `glab`, their `-axi` wrappers and `hub`, for reading too;
- every `edi` command but `edi review report`;
- a program whose name the shell or its input fills in, such as `$TOOL`, `/usr/bin/gi[t]`, `{git,push}`, `xargs nohup` or `xargs -I% % push`, since the guard cannot tell what it runs (`ShellWord.isLiteral`, `CommandsFromInput`), and a wrapper such as `timeout {5,git} push` or `env -S "$RUN"` whose words before its command the shell fills in (`CommandWrappers.leaveTheirCommandToTheShell`): an option, its value, the path of a script given to a shell, and an assignment of `env` whose value the shell splits, unquoted or as a list such as `"$@"`;
- a change to a variable of `NothingToPublishWith`, and a program started without the session's variables, such as `env -i`, in every form `VariableChanges` reads for a worker's identity too;
- a file tool's write outside the pinned worktree and the validation's directory;
- every tool but the shell, the file tools and their background tasks: `ClaudeCommandLine` offers no other built-in tool, and the settings send each connector's call (`mcp__.*`) to the guard, which refuses it.

Its token reaches only its hooks and its report, as a reader's does ([api-access](api-access.md)).
It is launched with nothing to publish with (`NothingToPublishWith`): `GIT_ALLOW_PROTOCOL=file` keeps git, in whatever program calls it, from any remote over the network, and `gh` and `glab` are pointed at an empty configuration with every forge token variable blank.

## Why

A project is run with whatever its own documentation names, so an allowlist of programs would refuse most projects, and a list per project in the registry would have to follow each project's code.
What the session must never do is short and the same for every project, so the guard names that.
The guard judges only the command it sees, and a script or a build tool may push by itself, so the environment takes the network remotes and the logins away from those too.
Running after the commands spends no session on a head that does not build, and one queue with the readers keeps EDI's own sessions off a machine out of quota.
One `Reviewer` record for both kinds keeps the parking, the resume, the refused stops and the token in one place.

## Alternatives rejected

- The reviewer's allowlist with the project's run commands added in the registry - each new way to start or try a project would be a registry change, and an allowed build tool runs any code anyway.
- A container or a user of its own for the session - it is stronger, and it belongs with the separate worker user ([worker-user](worker-user.md)), since a project's databases, caches and ports would all have to reach into it.
- Only the worker's guard - it lets a worker commit, push its branch and call the forge and `edi`.
- Modelling the session as one more command of Verify - a command has an exit code and a log, not findings, a usage limit or a resume.
- Launching the session although a command failed - its findings would describe a head the worker must change first.

## Consequences

- Good: a change to an opted-in project is used as its user would before its request reads ready.
- Good: a new project opts in with one line, whatever it is built with.
- Bad: a script or a build tool that publishes by itself passes the guard, and only the environment stands in its way; a program that carries its own login, or reads one from a file, is not stopped by it, and neither is a script that sets those variables again, a variable or a command's output that holds an option of `find`, an option after git's subcommand, the text of a command string or the name of a variable to change, or a program that starts others in an environment of its own, such as `sudo`.
- Bad: the pinned worktree shares its refs with the project's clone, and the environment keeps git only from the network, so a script or a release tool the session starts can still commit, tag, or push to a repository on this machine; the guard refuses that only in the command it sees.
- Bad: the shell's own writes, such as a redirection, are held to no place, as a worker's are not; only the file tools are, and the brief tells the session where to write.
- Bad: the session runs as the user of the core, so what it runs can read and write what that user can.
- Bad: a process the session starts and does not stop outlives it.
- Bad: a build that fetches a dependency with git over the network fails in the session.
- Bad: the project of EDI itself cannot be tried through its own `edi` command there, since the guard refuses it.

## When to revisit

When workers run as a user of their own ([worker-user](worker-user.md)), when a session leaves processes behind often enough to matter, or when a session is found to have published anything.

## How we got here

- 07/12/2026: the end-to-end session moved out of the cut-over into an item of its own (D174 C, EDI-149).
- 30/12/2026: the captain chose a worker's tools and guard plus the refusals over an allowlist per project (D222 A), and the session landed behind `endToEnd` (EDI-380).
- 30/12/2026: the validation tool whose test step ran the project was removed, so the context names only the captain's choice (EDI-350).
- 01/01/2027: a session cut off by a restart or by silence is started again in a fresh worktree, and the queue follows the tasks' priorities (EDI-540).
