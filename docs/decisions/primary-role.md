# The session the captain typed in last is the primary, and any other EDI session stands by

**Kind:** Design

## Context

A session in which the captain types a prompt claims the primary role, and any other primary becomes standby and read-only (I-02).
Every primary holds the home token, so two primary sessions need another name ([api-access](api-access.md)).
Not every prompt is the captain's: a finished background job submits a `<task-notification>` prompt, a subagent reports in an `<agent-message>`, and EDI's own injected lines carry the operational marker ([captains-word](captains-word.md)).
A primary that crashed sends no `SessionEnd`, and a pid can be reused.
Claude Code opens one session in as many processes as it is asked to, each with the same session id, so several copies of a session share one row, which names one process.
The JDK computes a process's start instant from `/proc/stat` `btime`, which the kernel derives from the wall clock, and reads it once per JVM, while WSL2 steps that clock as it resyncs with the host; a restarted core has read the same live process as four seconds older than its predecessor recorded.
The kernel counts a process's start in clock ticks since boot (`/proc/<pid>/stat`, the 22nd field), which no wall-clock step moves.

## Decision

`primary_session` keeps every session that runs EDI's primary hooks, with its Claude process's pid and start tick, when it claimed the role and its current turn.
`PrimaryRole` gives the role to the session that claimed it last, among sessions that have not ended and whose Claude process still runs, or whose process is unknown.
Only a session `edi up` opened, which carries the primary launch key, starts, types or ends a primary session; a session started elsewhere, a hand-run `claude --resume` among them, is refused before anything is stored, so it never takes the role ([api-access](api-access.md)).
`edi up --resume <session id>` reopens an earlier session in the primary's tmux session with the launch key and the same settings, whose `edi-primary` output style carries the anchor, adding `--resume` to the `claude` command, so a session opened before the launch key existed comes back as the primary; no session is adopted as launched without it.
When a running process already holds that session, `edi up --resume` opens nothing and says so, with the process and the way to reach it: the tmux command that joins the session holding it (`TmuxSessions`), or the terminal it was opened in when no tmux session the caller sees holds it (`OpenCopy`).
`GET /api/primary/sessions/<session id>/process` names that process to it, and nothing when none runs (`PrimarySessions.processHolding`).
A session claims the role at its start when no live session holds it, and at every prompt the captain types, which `Prompt.isTypedByTheCaptain` tells from a background job's notice, a subagent's report, another session's message, Claude Code's continuation after a usage limit, text marked by `OperationalText` and a prompt a scheduled task submitted, which only the session's transcript tells ([captains-word](captains-word.md)); a claim lands after the holder's (`PrimaryRole.claimMomentAt`), and every session keeps its own claim; a prompt found to be typed after its hook claims as of its arrival (`PrimaryRole.claimMomentOfTheMessageTypedAt`, [settling-a-message](settling-a-message.md)).
`ApiTokenFilter` turns the home token and the launch key with an `EDI-Session` header into `Caller.Standby` when another session holds the role, and `Caller.requirePrimary` refuses a standby caller with one sentence saying how to become primary again.
The row names the process of the last prompt the captain typed, or may have typed while its source is still awaited, or the one the session started in since; `PrimaryHooks.promptSubmitted` records it in the same transaction as the prompt.
Any other prompt, as a background job's notice in an idle copy, changes the process only once the recorded one is gone, and a prompt that names no process then leaves it unknown.
A `SessionEnd` ends the session only when no other copy is known to run: one that names another process than the recorded one, or no process at all, records nothing while the recorded process still runs.
The end of a session clears its process.
A message the captain types in it after that opens it again with the role, also when the message settles later (`PrimarySession.openedAgainByTheMessageTypedAt`); any other prompt leaves it ended and only names the copy it came from, so `edi up --resume` knows that copy is open.
So typing in an open session always makes it the primary, and both refusals of a session that is not it, `Caller.requirePrimary` and `WaitForWakes.requireThePrimary`, name that way back.
The end of a session releases the role, and a crashed holder loses it as soon as its process is gone; the role then falls back by itself to the live session that claimed it before, and every wake delivered to it says so first in one line, naming the session that took the role, when it last claimed it, and when it ended or that it lost its process (`RoleReturn`, `PrimarySessions.roleReturnTo`), until the captain types in it and so claims the role afresh; the line rides on a wake and never starts a delivery of its own, so a wait does not return again and again for it.
`ProcessTable.identify` records the start tick and `ProcessTable.isRunning` reads it again; `SessionProcess.isTheOneStartedAt` treats a running process as the recorded one only when the ticks are equal, or when the start was never read.
A tmux server's identity keeps its own comparison, since tmux stores its own start time.

## Why

Two sessions can never both change the fleet, and the role moves only on the captain's own typing, never on a notice that arrived while they were elsewhere.
The start tick is the kernel's own count, so a process keeps its identity across clock steps and core restarts, and a reused pid would need the kernel to wrap its whole pid space within one tick.

## Alternatives rejected

- A lock file held by the primary - the old harness's fleet lock, which outlived crashed sessions and needed takeover rules.
- Claiming on every prompt - a background job's notice would hand the role to an idle session.
- A claim that clears every other session's claim - when the taker ended, no session held the role, and the one that lost it stayed standby with its wait refused until the captain typed in it.
- One token per primary session - a second secret per session, while the role, not the secret, is what two primaries contend for.
- Comparing `ProcessHandle` start instants within a tolerance - two seconds failed on a four-second step, and any wider window still fails on a larger one while widening it for a reused pid.
- Re-identifying the process at each typed prompt instead of comparing start ticks - the role would still be lost from the restart until the captain types again; a typed prompt records its process for another reason, to follow the copy in use.
- Opening an ended session again at any prompt - a background job's notice would bring its claim back and move the role.
- A row for each copy of a session - the role, the turn and the wakes belong to the session id, and the captain's next prompt names the copy in use anyway.

## Consequences

- Good: a session restarted after a crash takes the role at once, because its predecessor's process is gone.
- Good: closing one copy of a session never costs the other its role, whichever was opened first, once the captain types in the one left.
- Bad: EDI knows one copy at a time, so when the recorded copy ends while an older one is still open, the session reads as ended, and `edi up --resume` opens it, until a prompt reaches the older one.
- Bad: an end that names no process is not recorded while the process that sent it still runs, so the wakes printed in that session stay unacknowledged and go to the next one; the role is released once the process is gone.
- Bad: a session whose process EDI could not identify is assumed live until it ends or another claims, and the start tick is read from `/proc`, which is Linux only, as `ProcessTable.workingIn` already is ([recovery](recovery.md)).

## When to revisit

When the core runs outside Linux, or Claude Code stops naming its session and process to hooks.

## How we got here

- 16/10/2026: slice S4 gave the role to the session the captain typed in last.
- 17/10/2026: slice S8 tied the captain's word to the same typed prompts ([captains-word](captains-word.md)).
- 22/10/2026: a WSL2 clock resync made a live primary read as gone after a core restart, so a process's start is compared within two seconds.
- 23/10/2026: a four-second clock step dropped the live primary again after a core restart, so a process is known by its start tick (EDI-38).
- 18/11/2026: a made-up session from a validation's test took the role and ended, leaving the captain's session standby with its wait refused, so only a session `edi up` opened takes the role and the role falls back by itself when its taker leaves (EDI-278).
- 19/11/2026: on the captain's answer to D138, a primary session opened before the launch key existed is not adopted; the captain reopens it with `edi up` or resumes it with `edi up --resume` (EDI-278).
- 30/12/2026: a subagent's report, another session's message and Claude Code's continuation after a usage limit no longer claim the role, since only a prompt the captain types does (EDI-510).
- 30/12/2026: a prompt a scheduled task submits, or whose source the core cannot tell, no longer claims the role (EDI-526).
- 31/12/2026: a typed prompt is known only after its hook, so its claim counts from its arrival and never takes the role from a session typed in later (EDI-538).
- 02/01/2027: the end of an older copy of a session was recorded on the row of the copy still open, which then stayed refused whatever the captain typed, so an end counts only when no other copy is known to run, a typed message opens an ended session again, and `edi up --resume` opens no second copy (EDI-531).
