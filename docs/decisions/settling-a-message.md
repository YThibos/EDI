# A message whose source is read after its hook counts as if the core had known it when the message arrived

**Kind:** Design

## Context

Only a prompt the captain typed is his word, and only the entry Claude Code writes in the session's transcript tells a typed prompt from a timer's ([captains-word](captains-word.md)).
Claude Code writes that entry after the `UserPromptSubmit` hook has returned ([claude-code](../verification/claude-code.md)), so at the hook no prompt can be told to be typed.
A typed prompt moves the presence, claims the primary role, makes its turn a typed one, stops a reading and draws notes, and all of that has to happen later than the prompt, while other things have happened since.

## Decision

The core stores such a prompt as a message awaiting its source, with the prompt id its hook carried (`RecordedSource.NOT_YET_WRITTEN`, `captain_message.kind` `unplaced`, `checked_against_transcript` 0, `prompt_id`); until it settles it is not the captain's, moves nothing and draws nothing.
The terminal's visor looks for the same entry by itself, moments after the hook, to show that a typed message is read; it settles nothing and stores nothing ([core-lifecycle](core-lifecycle.md)).
Those few looks end after about three seconds and are for the visor alone, because an expression that waited for the next tool call or the stop would come too late to say that the message is read; a settling has no such hurry and keeps to the hooks and the reads.

### When a message settles

`MessagesAwaitingTheirSource` looks for the entry at every hook of the session that the table below names, and at every read of the captain's messages (`CaptainsWordEvidence`), through `WorkerRuntime.sourceRecordedOfTheMessage`.
Claude Code writes a prompt in one of two shapes, and `TranscriptPrompt` reads both: a `user` entry that names its prompt id, or, for a message typed while a turn runs and taken into it, a `queued_command` attachment that names no prompt id and belongs to the turn of the last entry before it that does ([claude-code](../verification/claude-code.md)).
The core reads those of the message's prompt id that say its words.
It never orders an entry against its hook by time, since an entry's timestamp is the moment of the prompt and not of the write; only when the hook named no prompt id does it read the entries that say the words and are at most a minute older than the message.

| What the transcript holds | What the message becomes |
|---|---|
| An entry or attachment that says a person typed it | Typed, and everything below follows |
| An entry of a scheduled task, alone or beside a typed one with the same words and prompt id | A scheduled task's message, for good |
| Entries that say its words and name no origin, or another one | A message whose source the core could not tell, for good |
| No entry that says its words | Still awaiting, and looked for again at the next hook or read |
| A transcript that cannot be read | Still awaiting, and read again at the next hook or read |

A settling is one guarded update of the message, so of two callers that find it awaiting at once only one settles it.

### The rule

A message that settles as typed counts as if the core had known it when the message arrived: what the captain or a later message did since then stands, and nothing else does.

### The presence

`FollowThePresence.messageSettledAsTypedAt` moves the presence to present since the message, and then applies the supervision round's own rule at once, so a meeting or a silence since the message counts as it would have in the rounds between.
It finds the meeting in the calendar entries `MeetingCalendar` already holds and starts no read.

| Presence on record when the message settles | Since the message | Presence afterwards |
|---|---|---|
| Present | nothing | Stays as it is |
| Present | a meeting began that still runs and that no round has seen yet, also one that outlasts a demo | Quiet for the meeting, since its start |
| Present | a meeting began and ended, as one that a demo covered | Stays as it is, since the rounds between left it so |
| Quiet or away from before the message, whoever set it | nothing, or a meeting that began before the message still runs | Present since the message |
| Quiet or away from before the message | a meeting began, whether it still runs or not | Quiet for the meeting, since its start |
| Quiet by silence, set after the message | nothing | Present since the message |
| Quiet by silence, set after the message | a meeting began | Quiet for the meeting, since its start |
| Quiet set after the message for a meeting that began before it | nothing | Present since the message |
| Quiet for a meeting that began after the message | anything | Stays as it is |
| Quiet or away the captain chose after the message | anything | Stays as it is |
| Present or a demo the captain chose after the message | anything | Stays, until the round's own rule turns it as it would without the message |
| Any but the captain's choice or a meeting after the message | `presence.autoQuietAfter` passed since the last typed message | Quiet by silence, since that moment |

When the personal configuration cannot be read, the presence moves to present since the message and the next round that can read it applies the rest.

### The primary role

`PrimaryRole.claimMomentOfTheMessageTypedAt` keeps the rule that the session the captain typed in last holds the role ([primary-role](primary-role.md)).

| Who holds the role when the message settles | Role afterwards |
|---|---|
| Nobody | The message's session |
| The message's session | It keeps the role and its latest claim |
| Another session the captain did not type in after the message, also one that started and claimed after it | The message's session |
| Another session the captain typed in after the message | The other session keeps it; the message's session records its claim at the moment of the message, so the role falls back to it when the other ends |

### The turn

| The session's turn when the message settles | Turn afterwards |
|---|---|
| The one the message started | Typed, with the stops held and the answer kept since, which are of the reply to the message |
| One that ran when the message arrived and that it joined | Afresh from the message as a typed turn, with no stop held and no answer kept |
| A later one | Left as it is |

A message that settles as a scheduled task's raises the turn it started or joined to a follow-up, and takes nothing else from it ([speaking-finished-replies](speaking-finished-replies.md)).

### The notes and the reading

The notes a typed message draws ([sparks](sparks.md)) and the stop of a reading ([speaking-finished-replies](speaking-finished-replies.md)) are owed once the message settles (`captain_message.notes_owed`) and claimed once, by the first hook of the primary itself that can give them.

| Hook of the session | Settles | Gives what is owed |
|---|---|---|
| A tool call of the primary that its `PreToolUse` matcher names | Yes | The notes, in its `additionalContext`, beside a denial too, and the stop of the reading |
| A tool call of a subagent, which carries an `agent_id` | Yes | Nothing, so the notes never reach the subagent |
| The next prompt, whoever it is from | Yes, before it records the prompt | The notes, in its `additionalContext`, and the stop of the reading |
| The stop, a failed stop or the end of the session | Yes, before it weighs the turn | The spark is caught (`MessageNote.actsOnTheMessage`) and the reading stops; the other notes are about a reply already written and are dropped |
| No hook, a read of the messages | Yes | Nothing |

When several messages are owed notes at one hook, each one's spark is caught and told, and the other notes come once, for the latest.
A reply handed to speech after the message arrived is not stopped by it (`ReplyHearings.handedAReplyToSpeechAfter`).
A message that settles as anything but typed draws nothing.

## Why

Every effect of a late message asks the same question, what counts when something else happened in between, and one rule answers it for all of them.
Each effect answered on its own let a settling undo what the captain chose since, take the role from the session he typed in later, or speak into a meeting that began since.
Applying the round's own rule keeps one definition of quiet, so the settling and the round never disagree.

## Alternatives rejected

- Waiting in the `UserPromptSubmit` hook for the entry - Claude Code writes it only once the hook has returned.
- Taking every prompt for typed until its entry says otherwise - a timer would move the presence and give the captain's word in between (EDI-526).
- Ordering entries and prompts by time - an entry's timestamp was 50 to 300 ms earlier than the moment the core recorded the prompt, and two prompts can be closer than that.
- Reading `user` entries only - a message typed while a turn runs would never settle, and its reply would stay unspoken.
- Listing in code which causes of quiet a settling may override - each combination with a meeting or a silence needed a case of its own.
- Reading the calendar at the settling - it may start a program that takes seconds in the primary's hook, while the entries held are minutes old at most.
- Watching the transcript after the hook's answer to settle a message - a second clock beside the hooks for a wait that the first tool call or the stop ends.

## Consequences

- Good: a message the captain types lists as typed at the first read or hook after its entry is written, and the reply to it is spoken.
- Bad: a reading goes on until the primary's first tool call or stop after the captain typed, and the presence and the role move only then or at a read of the messages.
- Bad: a turn that runs none of the tools the `PreToolUse` matcher names gets no notes, since its stop comes after the reply.
- Bad: a message whose entry never appears, because Claude Code stores other words than the hook received or the turn is interrupted before it is written, stays awaiting for the life of its session, and every later settling reads the whole transcript once for it; how often that happens is not known.
- Bad: a meeting added to the calendar since the last read is not seen, as in the rounds between two reads ([windows-side](windows-side.md)).
- Bad: a stop held in a joined turn between the message and a late settling is forgotten with the stops held before it, since a turn does not record when each stop was held; it takes a transcript that could not be read at that stop.

## When to revisit

When Claude Code names a prompt's origin in the hook's payload, or writes the entry before the hook runs.

## How we got here

- 31/12/2026: every message the captain typed listed as not typed, because its entry was looked for at its own hook only; it settles once the entry is written, and after five reviews found one more case each in what a late settling does to the presence, the cases were enumerated and one rule took the place of the exceptions; a run with a real session then showed that a message typed while a turn runs has no entry of its own, so its attachment is read too (EDI-538).
- 02/01/2027: the visor looks for the entry of a message by itself, without settling it (EDI-562).
- 02/01/2027: a message that settles as a scheduled task's raises the turn it started or joined to a follow-up, where it changed nothing in the turn before (EDI-511).
