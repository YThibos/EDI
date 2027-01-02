# Workers are interactive Claude Code sessions on EDI's own tmux server, observed through hooks

**Kind:** Architecture

## Context

Workers run long builds that outlive any single call, and the captain wants to watch a worker and step into it.
The old harness judged workers by scraping panes and by shell liveness, which reported workers "alive" after a machine restart had killed them, and it shared the captain's default tmux server, so a lost server took their own sessions too.
Claude Code merges `--settings` with a worktree's `.claude/settings.local.json`, lets a `disableAllHooks` there switch off the hooks given with `--settings` unless that file states the key itself, shows a trust dialog in a folder it has never seen, and sets `CLAUDE_CODE_SESSION_ID` and `CLAUDE_PID` in every hook and Bash command of a session ([docs/verification/claude-code.md](../verification/claude-code.md)).

## Decision

`TmuxClaudeRuntime`, the `WorkerRuntime` adapter, launches each worker as an interactive Claude Code session in window `<task-id>` of session `workers` on EDI's own server (`tmux -L edi`), in the task's isolated copy ([isolated-copies](isolated-copies.md)).
It refuses a copy whose `.claude/settings.local.json` defines hooks, or whose `settings.local.json` or `settings.json` sets `env` or a `disableAllHooks` other than `false` (`LocalHooks`), sets `hasTrustDialogAccepted` in the global configuration of the launch's Claude login, in one atomic move (`ClaudeWorkspaceTrust`, [claude-logins](claude-logins.md)), for a worker's copy and the task directory its `--add-dir` names, or for a reviewer or an end-to-end session the project's clone, whose entry covers its worktree, and its validation's directory, and writes `claude/worker/settings.json`, attribution off and `disableAllHooks` stated `false`, into the worker's state directory, every hook and the status line calling `edi` by the absolute path the core finds on its own `PATH` or reads from `edi.workers.edi`, so no `PATH` set during the session points a hook elsewhere; the primary's settings state it too, so no settings file of the working directory switches either session's hooks off.
`ClaudeCommandLine` starts `claude` with an EDI-chosen `--session-id`, `--model`, `--effort` unless the model ignores it, `--name <task-id>`, `--settings`, the permission flag from `workers.permissionMode`, `--disallowedTools` from the machine profile, `--append-system-prompt` with `claude/worker/system-prompt.md`, and one first line naming the brief file, never the brief itself ([worker-brief](worker-brief.md)).
The command runs through `env -u` for every inherited `CLAUDE*` variable except `CLAUDE_CONFIG_DIR` and every `GIT_CONFIG_*` variable, so a core started inside a Claude Code session never hands that session to a worker, and no command-scope git setting overrides the copy's hooks.
It also withholds every forge token, askpass program, SSH agent and SSH command, and points `gh` and `glab` at a directory without a login ([worker-user](worker-user.md)).
Every launch states its worker's configuration directory: `CLAUDE_CONFIG_DIR` in the window's environment for a login with a named directory, and `env -u CLAUDE_CONFIG_DIR` for the login in Claude Code's own, so neither the core's environment nor the tmux server's decides a worker's login.
`MiseTrust` asks `mise trust --show` (`edi.workers.mise`, `mise` by default) in the project's clone, which the captain trusts once with `mise trust` there, and counts the clone as trusted only when mise succeeds, lists at least one configuration in the clone's own directory or below it, and marks every such configuration `trusted`; configurations of the clone's parent directories do not count, whatever their trust, because a copy elsewhere does not inherit them.
A trusted clone's worker then runs through `mise exec --` in the copy with `MISE_EXEC_AUTO_INSTALL=false`, so the worker and every command it runs use the toolchain the copy's `mise.toml` pins, whatever toolchain the core inherited, and a pinned tool that is missing is reported by mise instead of downloaded at launch.
An untrusted clone's worker, or one whose mise is missing or fails, starts without `mise exec`, on the core's inherited toolchain.
The window's environment carries `EDI_HOME`, `EDI_ROLE`, `EDI_TASK_ID`, `EDI_WORKER` and `EDI_TOKEN_FILE`, the path of the worker's token ([api-access](api-access.md)), and `CLAUDE_CONFIG_DIR` for a login with a named directory.
The primary and every worker answer all seven hooks through `edi hook <event>`, and `edi` sends `CLAUDE_CODE_SESSION_ID`, `CLAUDE_PID` and `CLAUDE_PROJECT_DIR` as the `EDI-Session`, `EDI-Claude-Pid` and `EDI-Claude-Project-Dir` headers; `HookController` routes a worker's hooks to `WorkerHooks` and the primary's, the home token with the launch key, to `PrimaryHooks`, and answers the home token alone only at the tool guard ([api-access](api-access.md)).
EDI learns a worker's state from its hooks, `edi status`, its validations and git, and reads a pane for it in one case only, a launch that has sent no hook, whose trust question no hook can tell ([supervision](supervision.md)); the one narrow pane probe also serves typing and `edi worker peek` ([steering](steering.md)), and `WorkerRuntime.mirror` captures the pane with its colours (`capture-pane -p -e`) for the console's Live tab and Fleet view, which only show it and never classify it.
`edi worker show` prints what the store holds of a task's latest worker, its state, its last status in full, its open question with the steer that answers it, its steers with their receipt and acknowledgement, and its latest validation of record, so the primary reads a question whole without reading the pane (`WorkerDetailQuery`).
A reviewer is launched through the same runtime as a `LaunchKind.REVIEW`, named `<task>-review`, with `--tools Bash,Read,Glob` before its other flags, the `claude/reviewer` settings layer and system prompt, and its own state directory, never a worker's ([validation-reviewer](validation-reviewer.md)).
An end-to-end session is a `LaunchKind.END_TO_END`, named `<task>-end-to-end`, with `--tools` naming the shell, the file tools and their background tasks, and the `claude/end-to-end` settings layer and system prompt ([validation-end-to-end](validation-end-to-end.md)).

## Why

Hooks give structured state without pane scraping, a private tmux server isolates the fleet from the captain's own sessions, and the interactive pane keeps the captain able to step in.
The brief travels as a file named in one line, so its size never reaches an argument list, and the appended system prompt makes the brief and the inbox first-party instructions without trusting anything else.
Each copy gets a trust entry of its own before its launch, because Claude Code checks trust on a repository's own directory and a copy is a repository of its own ([isolated-copies](isolated-copies.md)); a reviewer or an end-to-end session, which works in a git worktree of the project's clone, is covered by the clone's entry.
The task directory needs an entry too, because Claude Code asks about a directory named with `--add-dir` that it does not trust before any hook fires, and the worker then waits.
Each entry carries the directory's real path, because Claude Code resolves links before it looks for one.
Claude Code's Bash commands start from the environment Claude Code started with, and mise's shell hook never runs in them, so a worker launched with the core's own `JAVA_HOME` and `PATH` built with the machine's default JDK instead of the copy's pin; `mise exec` sets the copy's toolchain before Claude Code starts.
mise 2026.10.20 documents two rules: `mise exec` trusts its active configuration automatically unless paranoid mode is on, and trusting a configuration in a repository's main checkout also trusts the same path in its git worktrees.
A copy is a repository of its own, so it inherits no trust, and `mise exec` in it would trust it by itself; EDI therefore asks mise about the clone, and launches through `mise exec` only when the person trusted the clone.
A trusted `mise.toml` can run commands when `mise exec` starts, before Claude Code and outside EDI's guard, so the captain chose that nothing of an untrusted project's `mise.toml` runs without the captain's say while its worker still starts, as `LocalHooks` refuses local hooks for the same reason.

## Alternatives rejected

- Headless sessions streaming JSON - structured, but the captain could no longer attach; it stays a possible later `WorkerRuntime` adapter.
- The whole brief as the first prompt - a long argument at every launch.
- One trust entry for the directory that holds the copies - Claude Code does not read it for a repository below it.
- One trust entry for `workers.directory` - it would cover every task's directory in any session of that login, and each copy would still need its own.
- A configuration directory per worker - each worker would need a login of its own; one directory per Claude login, named by the project's registry entry, is the decision ([claude-logins](claude-logins.md)).
- Trusting each copy's `mise.toml` for mise's shell hook - the hook never runs in Claude Code's Bash commands, so the inherited toolchain would still win.
- A brief telling the worker to build through `mise exec` - every command would have to remember it, and a build tool started by another tool would not.
- Trusting every copy through `MISE_TRUSTED_CONFIG_PATHS`, or letting `mise exec` trust it - any project's `mise.toml` would run commands outside EDI's guard.
- Paranoid mode for an untrusted clone - its worker would not start until the captain trusts the clone.
- Refusing a copy whose `mise.toml` can run commands at start - EDI would have to parse every project's `mise.toml`.

## Consequences

- Good: liveness comes from hooks, the recorded server identity and the process table, so a restart cannot fake a live worker ([supervision](supervision.md)).
- Bad: EDI depends on Claude Code's hook contract and writes to its configuration file, which running sessions also rewrite; the verification document records the version each fact was checked on.
- Bad: a worker starts on its copy's toolchain only when mise is on the `PATH`, as EDI's own install already needs ([core-lifecycle](core-lifecycle.md)), and the captain has trusted the project's clone; otherwise it builds with the core's inherited toolchain.

## When to revisit

When Claude Code changes a hook, a flag or its trust check, or unattended headless workers are wanted.

## How we got here

- 15/10/2026: the specification chose interactive workers in tmux, observed through hooks.
- 16/10/2026: slice S3 built the launcher and four worker hooks; slice S4 answered all seven hooks for the primary and the workers.
- 27/10/2026: native builds in workers failed on the machine's default JDK, which the core handed every worker, so workers start through `mise exec` in their copy (EDI-100).
- 28/10/2026: the captain chose to start a worker through `mise exec` only when mise trusts the project's clone (EDI-100).
- 28/10/2026: the worker's and the primary's settings state `disableAllHooks: false`, after a verification showed a settings file in the working directory could switch their hooks off (EDI-125).
- 30/10/2026: a worker's hooks call `edi` by its absolute path, and the launch refuses a copy whose settings set `env` or `disableAllHooks`, after a review found an `env` entry could redirect the bare `edi` the hooks called (EDI-138).
- 03/11/2026: the primary read workers' panes 47 times in a week to see a question `edi worker list` cut to one line, so `edi worker show` prints it whole from the store (EDI-162).
- 06/11/2026: the runtime captures a worker's pane with its colours for the console's read-only Live tab (EDI-60).
- 10/11/2026: a worker took its configuration directory from the tmux server's environment, so every launch states the directory of its project's Claude login and writes the trust entry there (EDI-253).
- 13/11/2026: `edi` forwards `CLAUDE_PROJECT_DIR` as the `EDI-Claude-Project-Dir` header, so the primary's session-start check judges the anchor by the directory Claude Code started the session in rather than by the hook's `cwd` (EDI-268).
- 18/11/2026: a made-up primary session from a validation's test reached the primary's hooks with the home token alone, so `HookController` routes only the home token with the primary's launch key to `PrimaryHooks` and answers the home token alone only at the tool guard (EDI-278).
- 02/12/2026: a `Launch` names its task rather than a worker, so the runtime launches a validation's reviewer too, with only the reading tools (EDI-145).
- 23/12/2026: a worker's settings run `edi statusline`, by the same absolute path as its hooks, and the Fleet view shows the last lines of each pane (EDI-61).
- 29/12/2026: a copy is a repository of its own, so its trust is recorded per copy, and mise is asked about the clone (EDI-317).
- 30/12/2026: the runtime launches a validation's end-to-end session, with only the tools its guard judges (EDI-380).
- 30/12/2026: no-mistakes was removed, so EDI learns a worker's state from its validations instead of the pipeline, and `edi worker show` names the task's latest validation of record (EDI-350).
- 02/01/2027: a worker's launch carries no forge login (EDI-318).
- 02/01/2027: the first workers launched under `workers.directory` waited at Claude Code's question about their task directory, so a launch records the trust in the copy and in the task directory, by their real paths (EDI-503).
