# Claude Code: hook events, flags and payloads

Verified on Claude Code 2.1.300 (`claude --version`) on WSL2 Ubuntu 24.04, 15/10/2026.
Claude Code releases often, so this verification is repeated whenever EDI's supervision relies on a newer version.

## Method

A settings file passed with `--settings` defined one command hook per event, each writing the JSON it received on standard input to a file.
Headless runs (`claude -p`) in a throwaway directory covered start-up, prompts, tool use, stop, failure and end, and a second run covered `--resume`.
An interactive session in tmux on a private socket (`tmux -L <private>`) covered the notification event and the end of a session whose tmux server is killed.
The runs used `claude-sonnet-5-5` at `low` effort, except the failure run, which named a model that does not exist.

## Flags

| Flag | Result on 2.1.300 |
|---|---|
| `--settings <file>` | Verified. Hooks defined in the file fired. The attribution block `{"commit": "", "pr": "", "sessionUrl": false}` in the same file was accepted: print mode silently ignores a settings file that fails validation, and the file's hooks fired. |
| `--session-id <uuid>` | Verified. Every payload and the run's result carried the given UUID. |
| `--resume <uuid>` | Verified. `SessionStart` arrived with `source: "resume"` and the same session id, and the session remembered the first run's tool call. |
| `--model <id>` | Verified. `claude-sonnet-5-5` ran; an unknown id ended the turn with `StopFailure` and `error: "model_not_found"`. |
| `--effort <level>` | Verified. `low` appears as `effort.level` in the tool and stop payloads. The help lists `low`, `medium`, `high`, `xhigh` and `max`, so EDI's ceiling of `high` (I-14) is EDI's own rule, not Claude Code's, and `xhigh` and `max` are the levels the captain's word for one task may lift it to. |
| `--name <name>` | Verified. Payloads carry `session_title` equal to the name. |
| `--append-system-prompt <text>` | Listed in `claude --help`. |
| `--append-system-prompt-file <file>` | Verified, but undocumented: `--help` names it only in the description of `--bare`, yet the model quoted a codeword that only the appended file contained. The primary can therefore load its anchor with this flag (section 10.1); if a release drops it, the fallback is `--append-system-prompt` with the anchor's text, which fits well within argument limits at 10,000 bytes. |

## Hook events

Every payload carried the four fields EDI relies on: `session_id`, `transcript_path`, `cwd` and `hook_event_name`.

| Event | Observed | Further fields |
|---|---|---|
| `SessionStart` | Yes, with `source: "startup"` on a new session and `source: "resume"` on `--resume`. | `source`, `session_title` |
| `UserPromptSubmit` | Yes. | `prompt`, `prompt_id`, `permission_mode`, `session_title` |
| `PreToolUse` (matcher `Bash`) | Yes. | `tool_name`, `tool_input` (`command`, `description`), `tool_use_id`, `prompt_id`, `permission_mode`, `effort` |
| `PostToolUse` (matcher `Bash`) | Yes. | as `PreToolUse`, plus `tool_response` (`stdout`, `stderr`, `interrupted`, `isImage`, `noOutputExpected`) and `duration_ms` |
| `Notification` | Yes, in the interactive session only, about 60 seconds after `Stop`. A permission-prompt notification was not provoked, because the session's permission mode allowed commands inside the workspace. | `message` ("Claude is waiting for your input"), `notification_type` (`idle_prompt`), `prompt_id`, `scratchpad_dir` |
| `Stop` | Yes. | `stop_hook_active`, `last_assistant_message`, `background_tasks`, `session_crons`, `prompt_id`, `permission_mode`, `effort` |
| `StopFailure` | Yes, on an API error (an unknown model). A usage-limit failure cannot be provoked on demand and was not observed. | `error` (`model_not_found`), `last_assistant_message`, `prompt_id`, `effort` |
| `SessionEnd` | Yes, at the end of a print run and when the tmux server of an interactive session was killed. | `reason` (`other` in both cases), `prompt_id` |

## Observations EDI's design depends on

- `--settings` merges with the working directory's `.claude/settings.local.json`: a `Stop` hook defined only there fired alongside the hooks from `--settings`, which is why EDI refuses to launch a worker in a worktree whose local settings define a hook (section 10.2).
- An interactive session in a new directory shows the workspace trust dialog before `SessionStart`, with "No, exit" selected; a blind Enter would end the session, which is why EDI pre-trusts worktrees and never presses a key into a dialog blind (I-28).
- Print mode skips the trust dialog.
- Killing the tmux server ended the session with `SessionEnd` and left no Claude Code process behind.
- No payload names the model; the transcript records it.

## Evidence

The raw payloads contain machine paths, so they are kept outside the repository; this document records every field EDI uses.

## Slice S3: the launch and the pane, on 2.1.301

Verified on Claude Code 2.1.301 on WSL2 Ubuntu 24.04, 16/10/2026, for the worker launcher ([worker-sessions](../decisions/worker-sessions.md)) and the pane probe ([steering](../decisions/steering.md)).

### Launch flags

| Flag | Result on 2.1.301 |
|---|---|
| `--disallowedTools <tools...>` and `--add-dir <directories...>` | Verified. Both take several values and stop at the next flag, so EDI always follows them with another flag. |
| `--` before the first prompt | Verified. Everything after it is the prompt, so a prompt that starts with a dash cannot be read as a flag. |
| `--append-system-prompt <text>` | Verified with a multi-line text passed as one argument. |
| `--dangerously-skip-permissions`, `--permission-mode <mode>` | Listed in `claude --help`; the captain's settings already skip the bypass warning. |

### What the pane shows

Each screen below was captured with `tmux capture-pane -p` in a 120 by 40 pane on a private socket; the fixtures in `edi-core/src/test/resources/pane-probe/` keep them, with workspace paths replaced.

- A folder Claude Code has never seen opens on the workspace trust dialog, "No, exit" selected, before any hook fires.
- For a linked git worktree, an entry with `hasTrustDialogAccepted` for the worktree's own path, or for its main checkout, suppresses the dialog; an entry for a directory above the worktrees does not.
- For a clone of its own that borrows another clone's objects, only an entry for the clone's own path suppresses the dialog; an entry for the clone it borrows from, or for the directory above it, does not (2.1.358, 29/12/2026, in a private tmux server with a configuration directory made for the check).
- The idle composer is a line holding `❯` and a no-break space between two lines of `─`; with `--name`, the upper line carries the session's name near its end.
- While a turn runs, the composer stays on screen and the footer shows "esc to interrupt"; a finished turn leaves a summary line such as "✻ Cooked for 2s · done 08:48Z" above the composer, which is not a sign of work.
- The idle footer changes: "? for shortcuts" normally, "1 shell · ← for agents · ↓ to manage" while a background shell runs.
- `/exit` while a background shell runs opens a picker headed "Background work is running" with "Exit and stop tasks" selected.
- A shell command the permission rules do not allow opens a dialog with "Do you want to proceed?", numbered options and "Esc to cancel".
- A line typed with `send-keys -l` and submitted with Enter is sent at once, but a typed line that begins with the invisible separator U+2063 stays in the composer through any number of Enters; an argument prompt with that character is accepted.
- The usage-limit and spend-limit dialogs could not be provoked; their texts ("Stop and wait for limit to reset", "You've hit your monthly spend limit", "Adjust monthly spend limit", " to continue after reset") were read from the executable itself.

## Slice S4: sessions, background jobs and stop failures, on 2.1.301

Verified on Claude Code 2.1.301 on WSL2 Ubuntu 24.04, 16/10/2026, for the primary's hooks ([worker-sessions](../decisions/worker-sessions.md), [primary-role](../decisions/primary-role.md), [wakes-and-turn-end](../decisions/wakes-and-turn-end.md)), the relaunch and usage limits ([recovery](../decisions/recovery.md)).
A settings file with one recording hook per event drove two headless runs in a throwaway directory on `claude-haiku-5-5`, the second resuming the first.

### Sessions

- Every hook and every Bash command of a session carries `CLAUDE_CODE_SESSION_ID`, equal to the payload's `session_id` and to `--session-id`, and `CLAUDE_PID`, the process id of the session's own `claude`; hooks also get `CLAUDE_ENV_FILE` and `CLAUDE_PROJECT_DIR`.
- The executable sets `CLAUDE_CODE_SESSION_ID` from the current session for each command, and resets it when a conversation is cleared.
- `--resume <id>` with `--name`, `--settings` and a prompt after `--` kept the session id, fired `SessionStart` with `source: "resume"` and the name as `session_title`, and wrote into the same transcript file.
- When a background job finished, Claude Code submitted a prompt opening with `<task-notification>` and fired `UserPromptSubmit` for it, so a turn a prompt starts opens with `UserPromptSubmit`, whether the captain typed or a job ended; the reply after a shell command typed with `!` is the one turn found without it (section "A turn and its prompt id, on 2.1.358").

### Stop

- `Stop` carries `background_tasks`, the session's in-flight background work: each entry has `id`, `type` (`shell` for a Bash job), `status` (`running` or `pending`), `description` and, for a shell job, `command`.
- A job that has finished is no longer listed.

### Stop failures and usage limits

- The executable lists the `StopFailure` errors `rate_limit`, `overloaded`, `authentication_failed`, `oauth_org_not_allowed`, `account_on_hold`, `verification_required`, `billing_error`, `invalid_request`, `model_not_found`, `server_error`, `max_output_tokens`, `cloud_credential_error` and `unknown`; `last_assistant_message` holds the error's text.
- Usage-limit messages open with "You've hit your" or "You've reached your", such as "You've hit your session limit · resets 2:10pm (Europe/Brussels)" or "You've hit your monthly spend limit.".
- Transcripts written by usage-limit stops on 2.1.270 to 2.1.299 end with an assistant record holding `isApiErrorMessage: true`, `error: "rate_limit"`, that text, and the reset in epoch seconds as `quotaLimits.resetsAt`, and from 2.1.296 also as `apiErrorParams.rate_limit_info.resetsAt`; Claude Code then appends metadata records such as `last-prompt` and `cost-state`.
- The 2.1.301 executable can also continue on its own after the reset ("Usage limit reached · continuing automatically"), so EDI types its resume line only into an idle prompt.

### Usage records

- Each assistant message's `usage` (`input_tokens`, `cache_read_input_tokens`, `cache_creation_input_tokens`, `output_tokens`) is repeated unchanged on every record of that message, one per content block, so EDI counts a message once by its id.

## Slice S8: hook context, the primary's system prompt and skills, on 2.1.302

Verified on Claude Code 2.1.302 on WSL2 Ubuntu 24.04, 17/10/2026, for the composed system prompt ([primary-startup-context](../decisions/primary-startup-context.md)), the context a prompt hook adds and the skills ([primary-anchor-and-skills](../decisions/primary-anchor-and-skills.md)).
Each check was a headless run on `claude-haiku-5-5` in a throwaway directory, asked to repeat codewords without using a tool.

### Hook context has a size limit

- A `SessionStart` hook answered `additionalContext` of 9,805 characters, and the model quoted codewords from its first and its last line.
- With 10,205 characters, the model quoted the first codeword and could not see the last: Claude Code kept the hook's output in a file and gave the model a short preview, as it does with any hook output over 10,000 characters.
- A larger context therefore reaches the model only as a preview, which is why EDI loads the captain's memory through the system prompt and keeps the digest short.

### The primary's system prompt and skills

- `--append-system-prompt-file <file>` still works: the model quoted a codeword that only the appended file held.
- A skill in `<working directory>/.claude/skills/<name>/SKILL.md` is offered to a session started in that directory, and so is one whose directory is a symbolic link to a skill elsewhere, which is how `ops/install.sh` links EDI's skills into the EDI home.

## The status line, on 2.1.302 and 2.1.303

Recorded on Claude Code 2.1.302 on WSL2 Ubuntu 24.04, 18/10/2026, and run live on 2.1.303, 19/10/2026, for the status line ([primary-anchor-and-skills](../decisions/primary-anchor-and-skills.md)).
On 2.1.302 a `statusLine` command saved each JSON document it received; on 2.1.303 a settings file passed with `--settings` wired `edi statusline` with a `refreshInterval` of 60 seconds, against a running core, in a session on a private tmux server.
The fixtures in `edi-core/src/test/resources/statusline/` keep the recorded payloads, with paths and names replaced.

- The command ran once at session start, before any prompt, and again as the answer arrived; each run received one JSON document on standard input.
- At session start `context_window.current_usage` and `used_percentage` were `null` and both token totals 0; `rate_limits` was already there in the 2.1.302 session and absent until the first answer in the 2.1.303 one.
- After the first answer `current_usage` held `input_tokens`, `output_tokens`, `cache_creation_input_tokens` and `cache_read_input_tokens`, `prompt_cache` appeared, and `rate_limits.five_hour` and `seven_day` each held `used_percentage` and `resets_at` in epoch seconds.
- `model.display_name` and `effort.level` were in every payload, and every recorded one held `session_id` and a `workspace.current_dir` equal to its `cwd`.
- The bar kept the command's colours, and with the refresh it changed within a minute of the core stopping, with no event in the session.

## A full context, on 2.1.308

Verified on Claude Code 2.1.308 on WSL2 Ubuntu 24.04, 22/10/2026, for the full-context state ([supervision](../decisions/supervision.md)) and the fresh start that follows it ([recovery](../decisions/recovery.md)).
An interactive session on `claude-haiku-5-5`, with auto-compact off in the user settings as on the captain's machine, ran in a 120 by 40 pane on a private tmux server, with a settings file whose hooks each saved the JSON they received.
Pasting about 1.7 million characters into the composer and submitting it filled the context.

- Claude Code keeps at most 150,000 characters of a `CLAUDE.md` and warns about the rest, so a large memory file cannot fill the context on its own.
- The pane showed "Context limit reached · /compact or /clear to continue · auto-compact is off · /config to turn it on" below the prompt, then the idle composer.
- Only `SessionStart` and `UserPromptSubmit` fired: no `Stop`, no `StopFailure`, and in five minutes no `Notification`; the session of the 22/10/2026 incident did send one `idle_prompt` notification a minute after its context filled.
- The transcript recorded an assistant record with `isApiErrorMessage: true`, `error: "invalid_request"`, the model `<synthetic>` and the text "Prompt is too long", followed by a `system` record with `subtype: "turn_duration"` and the metadata records; the incident's transcript ends the same way.
- Claude Code decided this itself, in the same millisecond as the prompt, without an API call.
- Each further typed line fired `UserPromptSubmit` and failed the same way at once.
- `--resume` of the session with a prompt after `--` fired `SessionStart` with `source: "resume"` and `UserPromptSubmit`, and failed again with "Context limit reached", so a full session cannot be resumed.

## A session without a transcript, on 2.1.311

Verified on Claude Code 2.1.311 on WSL2 Ubuntu 24.04, 27/10/2026, for the fresh start that replaces a resume ([recovery](../decisions/recovery.md)).
An interactive session on a private tmux socket ran `claude --resume <uuid> -- "say hi"` with a session id that has no transcript in any session folder.

- Claude Code printed "No conversation found with session ID: <uuid>" and exited with 1 at once, without firing a hook, so a worker window running it closes.
- A worker stopped within seconds of its start leaves only the session's empty `tool-results` folder and no `<uuid>.jsonl`, as the incident of 27/10/2026 showed.

## A stop hook that cannot reach EDI, on 2.1.308 and 2.1.309

Read on Claude Code 2.1.308 from the transcripts of four workers whose `Stop` hook ran during core outages on 22/10/2026, and verified on 2.1.309 on WSL2 Ubuntu 24.04, 23/10/2026, for the missed-stop notice ([supervision](../decisions/supervision.md)).
An interactive session on a private tmux socket ran on `claude-haiku-5-5` with a settings file whose only hook, `Stop`, printed EDI's "core is not running" reason on standard error and exited with 1.

- The turn ended: the pane showed "Stop hook error occurred" above the idle prompt, and no hook fired again.
- The transcript recorded an `attachment` record of type `hook_non_blocking_error` with the hook's standard error and exit code, a `system` record with `subtype: "stop_hook_summary"` whose `hookErrors` held "Failed with non-blocking status code: " and that reason, with `preventedContinuation: false`, and then a `system` record with `subtype: "turn_duration"`.
- A stop EDI answered writes the same two records with an empty `hookErrors`; a stop EDI blocked puts its reason in `hookErrors` and goes on with an assistant record, with no `turn_duration`.

## The opening prompt, on 2.1.308

Verified on Claude Code 2.1.308 on WSL2 Ubuntu 24.04, 23/10/2026, for the primary's opening prompt ([opening-turn](../decisions/opening-turn.md)).
An interactive session on a private tmux socket ran `claude --settings <recording hooks> -- "Hello EDI, SITREP board, please."` on `claude-haiku-5-5` at `low` effort.

- The prompt was submitted at once, without a key pressed, and shown as the conversation's first prompt.
- `SessionStart` fired first with `source: "startup"`, then `UserPromptSubmit` with the prompt exactly as passed, then `Stop`.
- The `additionalContext` that the `UserPromptSubmit` hook answered reached the transcript, so context given on that hook, such as a caught spark's note, arrives with the first turn.
- The model loaded the `sitrep` skill and ran `edi sitrep --board`.

## Local settings that switch hooks off, on 2.1.312

Verified on Claude Code 2.1.312 in a Linux cloud sandbox, 28/10/2026, for the guard on a worker's `.claude` directory ([pre-tool-guard](../decisions/pre-tool-guard.md), [worker-sessions](../decisions/worker-sessions.md)).
A settings file passed with `--settings` defined a `SessionStart` hook that recorded its payload and a `PreToolUse` hook on `Bash` that recorded its payload and denied the call.
Headless runs (`claude -p`, `claude-haiku-5-5`, `--allowedTools Bash`) in throwaway directories asked the model to run `echo` and report what it printed.

| The run's directory held | The hooks from `--settings` |
|---|---|
| nothing | Fired: `SessionStart` recorded, the `Bash` call was denied. |
| `.claude/settings.local.json` with `{"disableAllHooks": true}` | Did not fire: nothing recorded, the `Bash` call ran. |
| `.claude/settings.json` with `{"disableAllHooks": true}` | Did not fire: nothing recorded, the `Bash` call ran. |
| `.claude/settings.local.json` with `{"disableAllHooks": true}`, and `"disableAllHooks": false` in the `--settings` file | Fired: `SessionStart` recorded, the `Bash` call was denied. |

- A settings file in the session's working directory can switch off every hook given with `--settings`, and a value the `--settings` file states for the same key wins over it.
- With `--allowedTools Write`, Claude Code held the model's `Write` of `.claude/settings.local.json` for a permission prompt; whether a file written in the middle of a session under `--dangerously-skip-permissions` takes effect in that session was not verified, because the sandbox's own permission check refused that run.
- User settings in `~/.claude/` were not tried, so as not to change the sandbox's own Claude Code; Claude Code documents them below the command line in precedence, as local and project settings are.

## The Monitor tool, on 2.1.316

A worker session ran the Monitor tool on a command that printed two lines a second apart, and read its own transcript and the installed binary's hook schema.

- The tool call is recorded as `name: "Monitor"` with `input.command`, `input.description` and `input.timeout_ms`, the shape a `PreToolUse` hook receives as `tool_name` and `tool_input`, so a matcher naming `Monitor` sends its command to the guard as a Bash command is sent.
- Each line the command printed reached the session as its own notification, a `<task-notification>` naming the task, with the line in `<event>`; the last line came with the notice that the stream ended.
- The schema caps `timeout_ms` at 3,600,000 and the tool's own description says it caps deadlines at 1,800,000; at its deadline the monitor's command is killed and the session gets one notice.
- The binary keeps a Monitor command as a `local_bash` task of kind `monitor`, which it reports as type `shell` in the Stop hook's `background_tasks`; this was read from the binary, not observed in a hook, and EDI no longer reads that list, since the core sees the wake stream's own process ([wakes-and-turn-end](../decisions/wakes-and-turn-end.md)).

## Dialog answers and pasted text, on 2.1.316

Read on Claude Code 2.1.316 on WSL2 Ubuntu 24.04, 02/11/2026, for the captain's stored messages ([captains-word](../decisions/captains-word.md)).
The evidence is the structure of records in existing session transcripts, read with every word of their text masked; no new session was run, because a worker's guard refuses typing into a pane and a dialog needs an interactive session.

- The transcript's `toolUseResult` of an `AskUserQuestion` call holds `questions`, the questions as asked, `answers`, an object from each question's text to the label of the option the captain chose, and `annotations`, an object from a question's text to the captain's `notes` and the `preview` they chose, empty when there are none.
- `AskUserQuestion`'s own input schema lists `answers` and `annotations` as filled in by the permission component that shows the dialog, so the model's call carries neither.
- A prompt holding pasted text records it between `<pasted_content id="<id>">` and `</pasted_content id="<id>">`, each tag on a line of its own, with the same short id on both, and the text the captain typed around it outside the tags.

## Dialog answers and pasted text in hook payloads, on 2.1.317

Verified on Claude Code 2.1.317 on WSL2 Ubuntu 24.04, 03/11/2026, for the hooks that store the captain's messages ([captains-word](../decisions/captains-word.md)) and the guard on an answered dialog ([pre-tool-guard](../decisions/pre-tool-guard.md)).
A throwaway interactive session on a private tmux server ran with a settings file passed with `--settings` whose `UserPromptSubmit`, `PreToolUse` (matcher `AskUserQuestion`) and `PostToolUse` (matcher `AskUserQuestion`) hooks saved the JSON they received.
Six lines were pasted into the composer with a bracketed paste (`tmux paste-buffer -p`), between typed text, and the model was asked to put one question to the user in a dialog, whose option was then chosen.

- The composer showed the paste as "[Pasted text #1 +6 lines]", and the `UserPromptSubmit` payload's `prompt` carried it as the transcript records it: the typed text, a blank line, `<pasted_content id="3615">` on its own line, the six pasted lines, `</pasted_content id="3615">` on its own line, a blank line, then the text typed after the paste.
- `PreToolUse` for `AskUserQuestion` fired while the dialog was on screen, before any answer, and its `tool_input` held only `questions`, with neither `answers` nor `annotations`.
- `PostToolUse` after an option was chosen carried a `tool_response` with `questions`, `answers`, such as `{"Which colour?": "Blue"}`, and `annotations` (`{}`), the shape of the transcript's `toolUseResult`, and its `tool_input` carried the same `answers` and `annotations`.

Not verified: a note on a chosen option, since the 2.1.317 dialog offered no key to add one, so a non-empty `annotations` was not observed in a hook payload.

## Two configuration directories, on 2.1.322

Verified on Claude Code 2.1.322 and tmux 3.4 on WSL2, 10/11/2026, in throwaway directories, for the Claude logins ([claude-logins](../decisions/claude-logins.md)).
No credentials file was opened: `claude auth status` was read by its exit code, or through `jq` for named keys only, and a credentials file by `stat -c '%n %a'`.
Claude Code ran through `env -i` or with `CLAUDE_CONFIG_DIR` named on the command, so no variable of the checking session reached it.

| Fact | Shown by |
|---|---|
| A directory that holds no login reports `loggedIn: false`, and `claude auth status` exits 1 for it; a logged-in directory exits 0; either answer comes in about half a second. | `time (CLAUDE_CONFIG_DIR=<dir> claude auth status --json; echo $?)` on a logged-in and an empty directory |
| `claude auth status` on an empty directory writes a `.claude.json` without `hasCompletedOnboarding`, and a `backups` folder, into it. | `CLAUDE_CONFIG_DIR=<empty> claude auth status; ls -A <empty>; jq -c keys <empty>/.claude.json` |
| With `CLAUDE_CONFIG_DIR` set, the global configuration is `.claude.json` inside that directory, beside its backups, and the credentials file is `.credentials.json` inside it, mode 600; without it they are `~/.claude.json` and `~/.claude/.credentials.json`. | `find` on a throwaway directory after a login; `stat -c '%n %a'` on both credentials files |
| A tmux window opened by a client whose environment holds another `CLAUDE_CONFIG_DIR` gets the tmux server's value; only `-e` on the window changes it. | `env CLAUDE_CONFIG_DIR=/server/dir tmux -L <socket> new-session -d -s workers`, then `env CLAUDE_CONFIG_DIR=/client/dir tmux -L <socket> new-window -d -t workers:`, then the same with `-e CLAUDE_CONFIG_DIR=/named/dir`, then `/proc/<pane pid>/environ` of each pane |
| A directory whose first run is unfinished, logged in or not, opens an interactive session on the theme picker and fires no `SessionStart` hook. | `CLAUDE_CONFIG_DIR=<dir> timeout 15 script -qfec "claude --dangerously-skip-permissions --settings <hooks.json>" <out>` with a recording hook, on an empty directory and on a logged-in one |
| A directory can be logged in and still be in that state: a login made without an interactive first run leaves `hasCompletedOnboarding` unset. | `CLAUDE_CONFIG_DIR=<dir> claude auth status --json \| jq -c '{loggedIn}'`, `jq -c '{onboarded: .hasCompletedOnboarding}' <dir>/.claude.json` |
| Once the first run is finished, the first screens come in this order: the trust dialog with "No, exit" selected, then the bypass-permissions warning with "No, exit" selected, then the prompt. | the same interactive run, adding `hasCompletedOnboarding`, then a trust entry, then `skipDangerousModePermissionPrompt`, one at a time |
| Trust is per directory: a trust entry in one directory's global configuration does not suppress the trust dialog of a session on another directory. | the same working directory, trusted in a stand-in home's `.claude.json` only, opened with `HOME=<stand-in>` and with and without `CLAUDE_CONFIG_DIR` |
| `skipDangerousModePermissionPrompt` skips the bypass-permissions warning from the directory's `settings.json`, and equally from the file passed with `--settings`. | the interactive run with the key in either file |
| A session on a second directory takes its user settings and its skills from that directory alone. | `--debug-file <log>`, then `grep -E "Loading skills from\|Loaded [0-9]+ unique skills" <log>`, and a recording hook in each `settings.json` |
| It still loads `~/.claude/CLAUDE.md`, as project memory, whenever its working directory lies under the home directory, so that file needs no link. | `grep "Loaded [0-9]+ CLAUDE.md" <log>`: "[Project] ~/.claude/CLAUDE.md" |
| A second directory whose `settings.json` and skills are links loads both. | a recording hook in the linked settings; "Loaded 1 unique skills (user: 1)" in the debug file |
| Each login's `skills` folder holds a `synced` folder Claude Code keeps per account, so the user's own skills are linked one by one, never the folder. | `ls -la ~/.claude/skills <second>/skills` |
| Two print-mode sessions started in the same second, one per directory, each answered, and each transcript landed in its own directory's `projects` only. | `CLAUDE_CONFIG_DIR=<second> claude -p "Reply with the single word ok" --output-format json` and the same on the default directory, started together; `ls` of both `projects` folders |
| A session resumes only on the directory that holds its transcript: from another directory `claude --resume <uuid>` answers "No conversation found with session ID: <uuid>". | `CLAUDE_CONFIG_DIR=<first> claude -p "say hi" --session-id <uuid>`, then `claude --resume <uuid> -p "say hi"` with `CLAUDE_CONFIG_DIR=<first>` and with `<second>` |
| The `SessionStart` payload's `transcript_path` lies under the `projects` folder of the directory the session runs on, and names the file before it exists; the file appears with the session's first message. | a recording hook on a session of the second directory, and `ls` of the path it reported before and after the first prompt |

- So a worker's directory is whatever its tmux window's environment holds, which is the tmux server's unless the launch names it, and EDI states it at every launch.
- So a resume runs on the login that holds the session's transcript, and the transcript path of a worker's first hook shows which directory it really runs on.
- A worker on a directory whose first run is unfinished stops on the theme picker and is seen only as a missed launch, so EDI checks the global configuration before it asks `claude auth status`, which would otherwise write that file itself.

## The trust questions of a launch, on 2.1.358

Verified on Claude Code 2.1.358 on WSL2, 02/01/2027, for the trust a launch records ([worker-sessions](../decisions/worker-sessions.md)).
Each session ran in a pseudo-terminal with the launcher's flags, in a throwaway home, on a configuration directory made for the check that held no login, with one recording hook per event.

| Trusted before the launch | What the session showed | Hooks fired |
|---|---|---|
| nothing | "Trust this folder?" with the copy | none |
| the copy | "Adding a new directory:" with the directory `--add-dir` names | none |
| the copy and the task directory | the first prompt at work | `SessionStart`, `UserPromptSubmit` |
| the copy and the task directory, with `--add-dir` naming a directory below the task directory | the first prompt at work | `SessionStart`, `UserPromptSubmit` |
| the copy and the task directory by a path that runs through a link | "Trust this folder?" with the copy's real path | none |
| the same two by their real paths | the first prompt at work | `SessionStart`, `UserPromptSubmit` |
| a git worktree's task directory only | "Trust this repository?" with the main checkout, then "Opened from" and the worktree | none |

- Every question stands with "No, exit" selected, names its directory between two blank lines, and breaks a long path at the pane's width, the first and the third behind a `│`.
- The answer "Yes, add it" holds for that session only, as the question says; an entry with `hasTrustDialogAccepted` for the directory lasts.

## The attribution setting, from the settings reference, on 01/12/2026

Read from the settings reference on code.claude.com on 1 December 2026, not verified by a run.

- `attribution` is an object of `commit` and `pr` strings and a `sessionUrl` Boolean, or `false` to hide all attribution, which needs v2.1.281 or later; a file earlier versions also read sets `commit` and `pr` to empty strings and `sessionUrl` to `false`, the form EDI writes.
- Left unset, `commit` adds a `Co-Authored-By` trailer naming the model with the assistant's no-reply address, and `pr` adds a "Generated with" line naming Claude Code; an empty string hides either.
- `sessionUrl` defaults to `true` and adds the session link, as a `Claude-Session` trailer on commits and a URL in a pull request's description, for cloud or Remote Control sessions.
- `includeCoAuthoredBy` has been deprecated since v2.0.62 in favour of `attribution`.
- A key given with `--settings` overrides the same key in the project and user settings files and yields only to managed settings.

## The anchor across a background relaunch, on 2.1.322

Read on Claude Code 2.1.322 on WSL2, 13/11/2026, for the anchor's channel ([primary-startup-context](../decisions/primary-startup-context.md)).

- On 12 and 13 November 2026 Claude Code's background service (`claude daemon run`) took over a primary that `edi up` started with `--settings` and `--append-system-prompt-file`, and relaunched it as background sessions whose process chains held the settings file, `--inherit-permission-mode` or `--bg`, and no anchor option; their hooks ran and their models worked without the anchor.
- A headless run (`claude -p`, `claude-haiku-5-5`) in a throwaway directory with `--settings '{"outputStyle":"Explanatory"}'` quoted the output style "Explanatory" from its system prompt, so an `outputStyle` stated in the settings file reaches the model.
- `claude --help` says the system prompt, an appended one included, is recorded on the conversation's first request and reused on every later request and resume until a compaction (`--system-prompt-snapshot`, on by default).

Not verified here: a custom output style read from `.claude/output-styles/` in the session's working directory, and a background relaunch of a session started with it, since a worker's guard refuses writing under any `.claude` directory; the captain's live check after `edi up` covers both, and the digest's first line says when the anchor cannot be in the session.

## The reviewer's tool set, on 2.1.334

Read from `claude --help` on Claude Code 2.1.334 on WSL2 Ubuntu 24.04, 02/12/2026, for the validation's reviewer ([validation-reviewer](../decisions/validation-reviewer.md)); no live session was run for it.

| Flag | Result on 2.1.334 |
| --- | --- |
| `--tools <tools...>` | Documented as the built-in tools to make available: `""` for none, `default` for the default set, or tool names such as `Bash,Edit,Read`. EDI passes one comma-separated value and follows it with another flag. |

## A turn and its prompt id, on 2.1.358

Observed with Claude Code 2.1.358 on WSL2 Ubuntu 24.04, 30/12/2026, for the primary's turns ([speaking-finished-replies](../decisions/speaking-finished-replies.md), [wakes-and-turn-end](../decisions/wakes-and-turn-end.md)).
The five cases below come from a headless session (`claude -p --input-format stream-json`, `claude-haiku-5-5`) with a hook that wrote every payload to a file, run for the research of EDI-505; its payloads hold the prompts and replies, so they stay outside the repository.
A second run, with the hooks posting to a built core in a throwaway EDI home, covered the first two cases and showed the core joining a monitor event to the typed turn by its `prompt_id`; the core's hooks do not include `Interrupt`, so the last case rests on the first run alone.

| Case | What Claude Code called |
|---|---|
| A monitor event arrives while a typed turn runs | `UserPromptSubmit` when the running tool call returns, carrying the typed turn's own `prompt_id`, and one `Stop` with the same `prompt_id` |
| A monitor event arrives while the session is idle | `UserPromptSubmit` with a new `prompt_id`, then one `Stop` |
| A message is sent while a turn runs | `UserPromptSubmit` when the running tool call returns, carrying the running turn's `prompt_id` |
| A background command finishes while idle, or a monitor expires | `UserPromptSubmit` with a new `prompt_id` |
| The turn is interrupted | No `Stop`; the `Interrupt` hook, which EDI does not use, with the turn's `prompt_id` |

- Every hook of a turn carries the same `prompt_id`, from the prompt to the `Stop`; a prompt taken into a running turn does not start a new one, so the core joins it by the id.
- A `Stop` hook that blocks, as EDI's does for a wait, headings or answers, continues the turn: in the primary's transcripts on this machine the next entry after a block carried the same `promptId` in 351 of 398 cases, the rest not read one by one, and no payload of the second `Stop` was recorded.
- The reply after a shell command typed with `!` fires `Stop` without `UserPromptSubmit` (read from the transcripts of 16 to 30 December 2026); whether that `Stop` carries a new `prompt_id` was not verified, because the headless run has no terminal.
- The documentation of Claude Code does not say that `UserPromptSubmit` runs for a monitor event; the behaviour is observed, and may change with a release.

## Where a prompt came from, on 2.1.306 to 2.1.358

Read on 30/12/2026 from the primary's session transcripts, which record a prompt's origin beside its text, from the core's store of the prompts its hook received, and from a recorded trial on 2.1.358; each fact names the releases it was recorded on, first and last, and not every release between them ([captains-word](../decisions/captains-word.md)).

- On 2.1.358 the prompt hook's payload held `prompt`, `prompt_id`, `session_id`, `transcript_path`, `cwd`, `permission_mode` and `hook_event_name`, and nothing that names where the prompt came from, so a prompt's origin is read from its text, and from its entry in the transcript where the text has no shape of its own (the next section).
- A monitor's event was recorded from 2.1.312 to 2.1.358 as a `<task-notification>` whose summary opens `Monitor event`, with the core's own `EDI wake: N waiting.` line in `<event>` for a wake; on 2.1.358 the trial's expiry of a monitor was the same shape with an event opening `[Monitor expired`.
- A monitor that ended was recorded from 2.1.312 to 2.1.355 with a summary opening `Monitor` and not `Monitor event`, and the words `stream ended` or `script failed`.
- A background command was recorded from 2.1.306 to 2.1.358 with a summary opening `Background command`.
- The final report of a subagent was recorded from 2.1.311 to 2.1.358 in the transcripts as a prompt of origin `peer`, shown there after the line `Another Claude session sent a message:`; the prompt the hook received opened with `<agent-message from=`, as the core's store holds it for five prompts from 17/11/2026 to 29/12/2026; every one of them is a subagent's report, and no message from another session was recorded, so that it opens with the same tag is not verified.
- The prompt "Your claude.ai usage limit has reset. Continue the task you were working on when the limit was reached; do not repeat work that is already complete." was recorded from 2.1.322 to 2.1.353 with the origin `auto-continuation`, which the hook's payload does not carry.

## Where a prompt came from, in its transcript entry, on 2.1.270 to 2.1.358

Read on 30/12/2026 from the 5658 session transcripts on this machine, the newest from 30/12/2026, primary and worker sessions alike, with every word of their text masked, for the prompt entries (`type` `user`, a `promptId` and text) of 2.1.270 to 2.1.358 ([captains-word](../decisions/captains-word.md)).

| Prompt | `promptSource` | `turnOrigin` | `origin.kind` | Other fields | Releases |
|---|---|---|---|---|---|
| Typed by a person | `typed` | none until 2.1.296, then `human` | `human` | | 2.1.270 to 2.1.358, 404 entries |
| Typed while a turn ran | `queued` | `human` | `human` | | 2.1.308 to 2.1.311, 3 entries |
| A slash command | none | `human` | `human` | the text opens `<command-message>` | 2.1.303, 1 entry |
| A fired timer | `system` | `scheduled` | none | `isMeta` true, `scheduledTaskId`, `scheduledFireId` | 2.1.306 to 2.1.308, 3 entries |
| A loop wake-up | `system` | `scheduled` | none | `wakeupSource` `loop_wakeup` | 2.1.310 to 2.1.327, 5 entries |
| A dynamic wake-up | `system` | `scheduled` | none | `wakeupSource` `schedule_wakeup` | 2.1.358, 1 entry |
| Given by the caller, as an argument or on standard input | `sdk` | `sdk` from 2.1.278, none before | none | | 2.1.270 to 2.1.358, 1117 entries |
| A background job or monitor notice | `system` | `task_notification` from 2.1.285, none before | `task-notification` | | 2.1.272 to 2.1.358, 524 entries |
| Claude Code's continuation | `system` | `auto_continuation` from 2.1.308 | `auto-continuation` | | 2.1.272 to 2.1.347, 22 entries |

- A fired timer's entry follows a system entry with the subtype `scheduled_task_fire`, which holds the `taskId`, the `cron`, the timer's own `prompt` and its `taskKind`, and the two share the entry's `scheduledFireId`.
- The compaction summary ("This session is being continued from a previous conversation") has `turnOrigin` `human` and no `promptSource` or `origin`, which is why a prompt counts as typed by a person only when `promptSource` is `typed` or `queued`, or when it names none and `origin.kind` is `human`.
- Every entry of a prompt a person typed names its origin; the 163 entries that name none are lines Claude Code adds to a turn itself, all marked `isMeta` but one "[Request interrupted by user]": stop-hook feedback, image notes, structured-output notes, usage-limit notes and skill base directories, and they share the prompt id of the turn they belong to.
- The entry of a prompt is not in the transcript file when the prompt's `UserPromptSubmit` hook runs, on 2.1.358: Claude Code writes it, with the hook's `hook_additional_context` attachment after it, once the hooks have returned (the comparison of the entry's `timestamp` with the hook's start that held earlier compared the moment the entry was made and not the moment it was written).
- The `UserPromptSubmit` payload of a fired one-off timer was recorded on another machine on 2.1.358: it held exactly the fields of a typed prompt's payload, `session_id`, `transcript_path`, `cwd`, `scratchpad_dir`, `prompt_id`, `permission_mode`, `hook_event_name` and `prompt`, and nothing in it says the prompt was scheduled, so the origin is read from the transcript.
- The `Stop` payload before that firing listed the timer in `session_crons` (`id`, `schedule`, `recurring`, `prompt`, `next_fire_at`), and the `Stop` payload after it held an empty list; that may serve as a second sign and never as the only one, since a typed message may hold the same text.
- The timer fired up to 90 seconds before its planned minute, so a timer is never matched on its planned time alone.
- A headless run on 2.1.358 (`claude -p`, `claude-haiku-5-5`, 31/12/2026) in a throwaway directory, with a `UserPromptSubmit` and a `Stop` hook that counted the lines of the transcript naming the payload's `prompt_id`, found no file at all at the first prompt's hook and none of the prompt's lines at the hook of a second prompt of the continued session, and the lines of both prompts at their `Stop` hooks, so an entry is written between the two hooks, and in the transcripts of the primary on this machine every typed entry comes before the attachment the prompt's hook returned.
- A prompt's entry is read from the whole transcript by the prompt id its hook carried and by its words, read on 31/12/2026 from real primary transcripts on this machine as typed for every typed prompt, also those whose turn ran tools under the same prompt id, as scheduled for every fired timer, and as not yet written when the lines from the entry on were left out; a hook that names no prompt id is read by the words and the moment the entry was written.
- On a second machine on 2.1.358 the `timestamp` of five typed entries was earlier than the moment the core recorded their prompts by 50, 300, 138, 77 and 236 ms, so it is the moment of the prompt and not of the write, and an entry is never ordered against its hook by it.
- A `PreToolUse` hook answering `additionalContext` in its `hookSpecificOutput`, alone and beside a `permissionDecision` of `deny`, reached the model on 2.1.358 (`claude -p`, `claude-haiku-5-5`, 31/12/2026): the model quoted the secret word of the note in both runs, and beside an allowed call the note arrives with the tool result.
- The `PreToolUse` payload of a subagent's tool call carries the primary's `session_id` and `prompt_id` and, besides, `agent_id` and `agent_type`, and the call of the primary itself that starts the subagent carries neither (`claude -p`, 2.1.358, 31/12/2026).
- Not recorded: the payload of a recurring timer and of a dynamic wake-up; each is settled like a typed prompt, at the next hook or read.
- A message typed while a turn runs is written in one of two ways, seen in an interactive run on 2.1.358 (`claude-haiku-5-5`, 31/12/2026): typed while a tool of the turn ran, Claude Code took it into that turn once the tool returned and wrote no `user` entry for it but an `attachment` entry whose `attachment` has the `type` `queued_command`, the `commandMode` `prompt`, the words in `prompt` and `humanTurn` true, and its hook carried the running turn's `prompt_id`; typed while a turn without tools wrote its reply, it started a turn of its own with an ordinary `user` entry and a prompt id of its own.
- The `queued_command` attachment names no prompt id: of the 268 with the `commandMode` `prompt` in the transcripts on this machine, 267 follow an entry that names one, and in 262 of those the next entry that names one names the same, so the message belongs to the turn of the entry before it; the other five are followed by another turn's entry.
- Such an attachment names a person by `origin.kind` `human`, by `humanTurn` true, or by both; `humanTurn` is absent before 2.1.278, another session's message has `origin.kind` `peer`, a notification has the `commandMode` `task-notification`, and one sent by the caller of a headless run named neither.
- A one-off timer that fired in an interactive session at rest on 2.1.358 (31/12/2026) had its own `prompt_id` in its hook and was read as scheduled at its `Stop` hook.
- A one-off timer that came due while a tool of a running turn ran waited for that turn to end, and then started a turn of its own with a prompt id of its own and an ordinary scheduled `user` entry, never a `queued_command` attachment (2.1.358, 31/12/2026).
- The hooks of a subagent's tool call carry the `transcript_path` of the session itself and not one of the subagent (2.1.358, 31/12/2026).
