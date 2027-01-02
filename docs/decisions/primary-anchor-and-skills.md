# The primary's anchor holds only what must always be in mind, a skill of its own name holds each procedure, and its settings hold the hooks and the status line

**Kind:** Design

## Context

The old harness's always-loaded anchor grew to its 40 KB ceiling and buried the hard rules.
The anchor and its personal addendum must stay at most 10,000 bytes (I-35), while procedures are needed only when their trigger comes.
Claude Code makes a slash command only from a skill's own name, and passes the words after the name to the skill as its argument.
The captain adds the allow rules for `edi` in person, because a session editing its own permissions is self-modification.
The captain asked for a status bar that stays visible in the primary's session; Claude Code runs a `statusLine` command with the session's JSON on standard input and shows its output when it exits 0.

## Decision

`claude/primary/CLAUDE.md` holds the identity, the character ([personality](personality.md)), the voice, the hard rules I-01 to I-40 as an index, a number and a few words each as the invariant catalogue words them, marked where the core refuses a breach, how the captain's word is recorded ([captains-word](captains-word.md)), how a turn ends in each presence, how memory is kept, the commands the captain types, which load the skill of their name, and a trigger for every other skill; the address word is not in it, the session-start digest names it ([primary-startup-context](primary-startup-context.md)).
Every command the anchor or a skill's trigger tells the captain to type is a user-invocable skill under `claude/skills/` whose name is the command: `sitrep`, `quiet`, `present`, `afk`, `demo`, `stow`, `personality` and `update`.
The procedures nobody types are skills with the `edi-` prefix: `edi-ship`, `edi-backlog-item`, `edi-scout`, `edi-board`, `edi-presence`, `edi-upkeep`, `edi-recover`, `edi-decision-log`, `edi-personality`, `edi-voice` and `edi-reply`; each names only commands that exist.
`introspect` and `gardening` are the procedures named for the word the captain says rather than a command, so they carry no prefix; the introspect script `introspect.mjs` prints, from the store, opened read-only, one compact timeline and the usual soft failures, and writes backlog draft skeletons for `edi-backlog-item`, so the skill holds only the judgement.
Its store reading, timeline and soft-failure detectors live in `evidence.mjs` beside it, which `gardening.mjs` builds on for the weekly round ([weekly-gardening](weekly-gardening.md)).
`AnchorIndexTest` holds every rule number the anchor names to its one nested class in the invariant catalogue and the two wordings to each other, keeps the anchor under 7,100 bytes, and finds no skill that shares six words in a row with an anchor rule's wording, or the whole wording of a shorter rule; a skill cites the rule's number instead.
`ClaudeLayerTest` holds every command the anchor or a trigger names to a skill of that name, and every skill to a directory `ops/install.sh` links.
`claude/primary/settings.json` holds the seven hooks ([worker-sessions](worker-sessions.md)), the status line, the `outputStyle` that loads the anchor ([primary-startup-context](primary-startup-context.md)) and the coding assistant's attribution switched off ([publish-guard](publish-guard.md)), and no permission rule.
`edi statusline` posts the statusLine JSON to `/api/statusline` and prints the core's line, or why the core is not answering, always exiting 0; `StatusLineText` writes model and effort, context, session tokens, the two usage limits with their resets, the current directory's branch from one `git status --porcelain=v2 --branch`, and the cache hit ratio, refreshed every 60 seconds, with "Wait: none" after them while no `edi wait` is live in an open primary session, or while no session holds the primary role and a task is in flight ([wakes-and-turn-end](wakes-and-turn-end.md)).
`claude/worker/settings.json` runs the same command in every worker, whose line never carries the wait.
The core keeps in memory what the lines bring (`StatusLineReadings`): the two usage limits with their resets and the time of the reading from the primary's line, and the context used from each worker's, for the console's Fleet view ([console](console.md)).
A line without limits leaves the last usage reading standing, and a worker's line without a context, as before its first answer, forgets that worker's.
A standby session gets its line drawn and its usage is not kept; the core knows it by the payload's `session_id`, since Claude Code documents no session variable for a status line command.

## Why

A small anchor stays read and obeyed, procedures load only when their trigger comes, and nothing personal or self-granting is tracked.
A command that is a skill's name runs its procedure directly, and a test catches a command the anchor names that no skill answers.
The status line is presentation like every other report, so it lives with the presenters and their tests, and a status line grants nothing, so it may sit beside the hooks.
Claude Code's own percentage of the context is the figure its compaction goes by, and only the status line carries it and the usage limits.
The usage comes from the primary alone, since a worker may run on another Claude login ([claude-logins](claude-logins.md)) and an idle standby session repeats the limits of its own last answer.

## Alternatives rejected

- Allow rules in the tracked settings - a session would grant itself what the captain is meant to grant.
- Custom commands under `.claude/commands/`, or one `presence` skill typed as `/presence quiet` - a second mechanism for the same job, or a longer command typed several times a day.
- The captain's own status line script, or the status line in user settings - it needs `jq` and cannot be tested with the presenters, and every session would run it.
- Storing the readings - a migration and a write per session and minute for figures that the next line replaces within a minute.
- Counting a worker's context from its transcript - the size of the model's window would have to be known and kept per model.

## Consequences

- Good: AT-35 holds with room for a personal addendum, every command the anchor names works when typed, and the bar comes with the primary's settings.
- Bad: a procedure comes from a skill, so its trigger must be right, and a captain's own skill of the same name shadows EDI's.
- Bad: every status line refresh, the primary's and each worker's, costs one call to the core and one git process.
- Bad: a restarted core knows no usage and no context until the next lines come, within a minute, and a worker shows EDI's status line instead of the one in the captain's own settings.

## When to revisit

When the anchor nears its budget, Claude Code gives skills command aliases or changes how settings merge, or the statusLine fields change.

## How we got here

- 17/10/2026: slice S8 wrote the anchor and eleven skills, with settings holding only the hooks.
- 19/10/2026: the status line joined the primary's settings at the captain's request.
- 22/10/2026: six commands the anchor named answered "Unknown command", because no skill carried their names, so every typed command became a skill of its name (EDI-32).
- 23/10/2026: the anchor gained a Character section, and the `personality` and `edi-personality` skills joined it (EDI-31).
- 27/10/2026: EDI-95 marked a missing `edi wait` on the status line while work is in flight.
- 29/10/2026: the `edi-backlog-item` skill joined the `edi-` skills, the first with a script beside it, to put EDI's own work on the upstream backlog in one step (EDI-142).
- 03/11/2026: the captain asked for introspection after an unseen worker question to be a scripted routine, so the `introspect` skill joined, and two anchor lines lost a few words to keep the anchor within its budget (EDI-155).
- 03/11/2026: a request that takes more than one merge request goes through a scout's board first, and the `edi-ship` and `edi-scout` skills say so, since board-first features reached a sliced plan in a working day (EDI-75).
- 13/11/2026: the `gardening` skill joined for the weekly round, with the `edi-upkeep` check as its first part, and the anchor's upkeep line names both (EDI-165).
- 13/11/2026: the anchor reaches the session as the output style the primary's settings name instead of a command-line option, which Claude Code dropped when it relaunched the primary in the background; the anchor itself is unchanged (EDI-268).
- 25/11/2026: the anchor became an index, with its hard rules as numbers and a few words each, worded as the invariant catalogue words them, so I-04, I-06, I-28 and I-32 no longer drift, and with six skills citing rule numbers instead of restating them (EDI-83).
- 01/12/2026: the primary's settings switch the assistant's attribution off, as every agent EDI starts does (EDI-331).
- 23/12/2026: workers run the status line too, and the core keeps the latest usage and each worker's context in memory for the Fleet view (EDI-61).
- 23/12/2026: the `edi-reply` skill joined, and ten anchor lines lost a few words to keep the anchor within its budget (EDI-266).
- 29/12/2026: the catalogue gained I-40, which the anchor lists with its pin, AT-49; that took the anchor from 6,986 to 7,056 bytes, over the 7,000 of its index budget, and the only cuts that kept every line's meaning freed 24 of the 56 bytes needed, so the budget rose to 7,100 bytes, which holds it with 44 bytes to spare, and the next rule the anchor gains raises the question again, while the 10,000 of I-35 stays (EDI-496).
- 02/01/2027: the anchor asks for the wake stream from the session's first turn on, and the status line marks a missing one with nothing in flight too ([wakes-and-turn-end](wakes-and-turn-end.md), EDI-547).
