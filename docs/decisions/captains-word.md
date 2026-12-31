# The captain's word is a message the captain sent in the current exchange, stored as it arrives, and only it promotes, drops, discards, lifts a task or a plan above the effort ceiling or touches secrets

**Kind:** Design

## Context

A ship from a scout needs the captain's go recorded on the task (I-05), and destructive, irreversible and security-sensitive acts need the captain's word in the current exchange (I-06).
The core cannot judge what the captain meant, but it can prove where words came from.
An answer given in the console or on a bound research board is the captain's word for exactly the decision it answers.
Discarding unlanded work is the one irreversible act on a task's work (I-12).
In the week of 26 October 2026 the primary retyped the captain's words in 139 calls, 12 of them were refused because the retyped text differed from what the captain typed, and a choice the captain made in a Claude Code dialog could not count as their word, so they typed it again.

## Decision

The primary's `UserPromptSubmit` hook stores every prompt the captain types, verbatim, as a numbered `TypedMessage` of its session with the time it arrived (`PrimaryHooks.promptSubmitted`, `CaptainMessageStore`, table `captain_message`).
A prompt has one origin (`Prompt.origin`, `PromptOrigin`): the captain, a scheduled task, the wake stream, another monitor event, the primary's own background work, another agent or session, Claude Code's own continuation, the core's operational text, another source, or a source the core could not tell.
The hook's payload names none, so the text tells the shapes that have one, and the entry Claude Code wrote for the prompt in the session's transcript tells the rest: the core finds it by the payload's `transcript_path`, `prompt_id` and the prompt's own words, among the entries of that prompt id wherever they lie in the transcript, and a slash command is matched by the command its entry holds, and reads where it came from (`WorkerRuntime.sourceRecordedOf`, `RecordedSource`, `ClaudeTranscript.sourceRecorded`).
A prompt typed by a person, queued behind a running turn or typed as a slash command is recorded as typed by a person; a prompt a scheduled task submits, whether a one-off timer, a recurring one or a dynamic wake-up, is recorded as scheduled, whatever its text says.
Only a prompt of the captain is stored as typed, moves his presence, claims the primary role, draws a voice note, stops a reading and counts as evidence of his word (`Prompt.isTypedByTheCaptain`); a skill or slash command he types stays his.
A prompt a scheduled task submitted, or whose source the core could not tell, is stored in the session's numbering as a message that is not the captain's, so `edi captain messages` lists it as such and a citation of it, by number, line or words, is refused with the reason: it came from a scheduled task, or it arrived from a source the core could not tell and the captain gives their word again by typing it (`NotTypedMessage`, `CaptainMessages.cite`).
An entry that names no origin is a source the core could not tell, so no typed message is assumed.
A prompt that is in no entry yet is a prompt whose entry Claude Code has not written, since it writes the entry after the `UserPromptSubmit` hook returns, so every prompt is in no entry when its hook asks (`RecordedSource.NOT_YET_WRITTEN`).
Such a prompt is stored as a message that is not the captain's, awaiting its source, with the prompt id its hook carried (`captain_message.kind` `unplaced`, `checked_against_transcript` 0, `prompt_id`), and it moves no presence, claims no role and starts no typed turn.
The core settles it at the next hook of the session that carries the transcript path, the first tool call of the primary itself, never a subagent's, its stop or the next prompt, and at the first read of the messages (`MessagesAwaitingTheirSource`, `WorkerRuntime.sourceRecordedOfTheMessage`).
A settling is one guarded update of the message, so two hooks that find it awaiting at once settle it once and a late reader never writes over a message another has settled.
It reads the entries of the message's prompt id that say its words, and, when the hook named no prompt id, the entries that say its words and were written at or after the moment the prompt arrived, less a minute for the entry to be made before the hook.
A typed entry turns the message into a typed one and does then what the hook does for a typed prompt, as of the moment it arrived and unless the captain has since done something later: the presence moves unless the captain chose another after or the presence on record shows a meeting began after (a quiet that silence set is overridden, since the captain has just typed), the role is claimed unless another session took it after, and the turn the message started or joined begins afresh as one the captain typed.
The notes it draws (`MessageNotes.forTheSettledMessages`) and the stop of a reading are owed to it (`captain_message.notes_owed`) and claimed once, by the first hook of the primary that comes after the settling, so a settling read of the messages leaves them to that hook.
A timer's entry turns it into a scheduled one.
A transcript the core cannot read leaves it awaiting its source, to be read again.
A message whose entry is not written yet stays awaiting its source and is looked for again at every later hook and read of its session, for no prompt ends the wait for an entry that Claude Code writes some time after the hook.
A message whose entry names no origin, and none of its prompt id does, stays a message whose source the core could not tell and is not read again.
A prompt opening with `<task-notification>`, with `<agent-message from=` (the report of a subagent or a message from another session) or with EDI's operational mark is not his.
Claude Code's continuation after a usage limit resets is recognised by its sentence alone, the one opening "Your claude.ai usage limit has reset. Continue the task you were working on when the limit was reached", since nothing in the hook's payload marks it, and it counts as typed again if Claude Code changes that sentence, unless its transcript entry says otherwise.
A message the captain types while a timer is due is a prompt of its own, found by its own words among the entries of its prompt id, so it still counts as typed.
A word recorded before a message was known to be a timer's is taken back: when the core starts, and at the first prompt of a session after that, the core reads the transcript of each session that holds messages it has not yet checked (`captain_message.checked_against_transcript` is 0), only when it could read it, once for every message, for the prompts a scheduled task submitted; it moves each unchecked message with the same words to the messages that are not the captain's, and voids the words given on it, by the message the word was given on (`captain_word.message_number`) and, for a word recorded before that column, by its text, which authorise nothing further, a word on a plan of an ended session included (`DisownedMessages`, `captain_word.voided_at`); a failure of one session is logged without its text and never stops the core or the other sessions; the next message the captain types, in any session, carries one line telling the captain which messages were taken back, once (`DisownedMessagesNote`).
Its `PostToolUse` hook on `AskUserQuestion` stores each answered question as a numbered `DialogAnswer`: the question, the option the captain chose or the text they gave for "Other", and their notes (`PrimaryHooks.dialogAnswered`, `DialogAnswers` in the hook controller).
Numbers count from 1 in each session, over both kinds; `edi captain messages` lists them compactly (`CaptainMessagesText`).
A typed message that opens with `Spark:` or `spark:` is stored like any other and is also caught as the captain's spark ([sparks](sparks.md)).
A worker's hooks never reach the store, whatever session id they carry.
Claude Code marks pasted text as `<pasted_content id="...">` up to `</pasted_content id="...">`; a stored message keeps that text and its marks, and `TypedMessage.lines` marks every line from an opening tag up to the closing tag with the same id as pasted.
A closing tag inside a paste with another id, or none, is pasted text and ends nothing, and a paste that never closes runs to the end of the message.
A `Citation` names the captain's words: a whole message by its number (`--message <n>`), one line of it (`--line <k>`), or a text (`--text`) that equals a stored message or one of its lines, compared without case, runs of spacing or curly quotes (`Passage`).
The words recorded for a citation are always the stored text of the message or line it matches, never the spelling the primary gave.
`CaptainMessages.cite` refuses a message that holds pasted content as a whole, a pasted or blank line, a number the session never had, and a text no stored message holds; a text that a typed message and a dialog answer both hold is cited from the typed message.
The exchange a call belongs to is its own session, or for a call that names none the session holding the primary role (`CaptainsWordEvidence.currentExchange`); without a primary session there is no exchange and the act is refused.
`edi captain said --message <n> [--line <k>] [--for do-it-yourself] [--task <task> [--for <act>] | --plan <plan> --for <act>]` records an `Authorisation` in `captain_word` from a typed message of that exchange, with the one act it is for, or none for a general word; a dialog answer is never recorded this way.
`edi decision answer` from the chat records the cited words, from a typed message or a dialog answer, as the captain's verbatim answer.
A dialog answer is the captain's word by itself for one act, when its chosen option opens with the act's word as a whole word and, for an act on a task, names the task's id as a whole word and no other task the store knows, such as `drop fit-lamp` or `effort-above-high for fit-lamp at xhigh` (`DialogAnswer.authorises`).
An option that names two tasks, such as `drop fit-door, then promote fit-lamp`, authorises nothing, because a captain-word act must be unambiguous.
A plan dispatches its slices by itself only under a go that cites the captain's stored word: a decision raised on a task keyed by the plan's umbrella key that he answered with an option that authorises `promote`, or a message he typed in the session that entered the plan ([plans](plans.md)).
An act on a task (promoting a scout, dropping a task, discarding work) needs a general word on that task from the exchange, a dialog answer for that act on it, or any of its decisions the captain answered, through any channel, since the session opened (`CaptainsWordEvidence` weighs every decision of the task), by choosing an option that names exactly that act with `authorises` (`promote`, `drop` or `discard-work`, `CaptainsAuthority.onTask`).
Running one task above `high` effort needs a word recorded on that task for that act with `edi captain said --task <task> --for effort-above-high` in the exchange, or a dialog answer for it; a general word never lifts effort, a word for it authorises nothing else, and no decision option authorises it (`CaptainWordAct.EFFORT_ABOVE_HIGH`, `CaptainsAuthority.saidForActOnTask`, `CaptainsWordEvidence.requireSaidForActOnTask`, [dispatch-routing](dispatch-routing.md)).
The same word recorded on a plan with `edi captain said --plan <plan> --for effort-above-high`, from a message the captain typed in the exchange, lasts as long as the plan does, across primary sessions, as the plan's go does, and lets the plan's own lift run each of its slices at the effort the plan names, and no task outside it (`Authorisation.plan`, `CaptainsAuthority.saidForActOnPlan`, `CaptainsWordEvidence.requireSaidForActOnPlan`, `captain_word.plan_key`).
A word on a plan is for one act, never general, and never on a task as well, so it never reaches the home, a decision, a later plan or a captain's override on one of its slices, which still needs a word on that slice ([plans](plans.md)).
A relaunch keeps the effort its dispatch recorded and asks for no word again, as for a task.
An act that concerns no single task (touching a secret, deleting an unlanded branch, stopping running workers) needs a general word on the home, or a dialog answer for that act (`CaptainsAuthority.onTheHome`).
The primary does one task itself only on a word recorded for it with `edi captain said --task <task> --for do-it-yourself`, or without `--task` for work on no task, or a dialog answer for it; on that word it takes the task with `edi task take` and changes its isolated copy alone until `edi task finish`, and the word is never general, never on a plan and authorises no other act ([do-it-yourself](do-it-yourself.md), `CaptainWordAct.DO_IT_YOURSELF`).
The guard refuses the primary an `AskUserQuestion` call whose answers or notes are already filled in, so only the captain answers a dialog ([pre-tool-guard](pre-tool-guard.md)).
`PromoteScout` queues a new ship through `AddTask`, keeping the scout's projects, key, base and delivery, with the scout's notes, the captain's verbatim go and the report's path as the ship's notes.
`DropTask` refuses while a decision other than its open ticket decision waits on the task or its worker still works, closes that ticket decision with the captain's words ([trackers-and-time-booking](trackers-and-time-booking.md)), runs the landed-work test, retires landed work as cleanup does, refuses unlanded work unless `--discard-work` is given, and records `TaskDropped` with the captain's words and what was discarded.
`DiscardWork` (`edi worktree discard`) removes the task's copy and branch whatever they hold and keeps the task in flight, so a later dispatch starts a fresh copy.

## Why

Storing the words as they arrive separates "the captain said so" from a notification, a worker's report or a tool's output by where they came from, and lets the primary cite them instead of retyping them, so a word is never refused for a slip in the copy.
A dialog answer reaches the core from Claude Code's own record of the captain's choice, so it is as much the captain's as a typed prompt.
Requiring the option to open with the act and name the task keeps an option such as "do not drop fit-lamp" from authorising the drop, and keeps a choice about one task from reaching another.
Keeping pasted text marked keeps a worker's report or a document the captain pastes from passing as their word.
An exchange that ends with its session keeps yesterday's approval from authorising today's act, and a word on one task or one act authorises nothing else.

## Alternatives rejected

- SHA-256 digests of each typed passage, which kept a pasted secret out of the store - the primary had to retype the words exactly, which failed 12 times in a week, and no message could be cited or listed; the store holds no more than the session's transcript already does.
- Treating a whole message with pasted content as the captain's word - a pasted instruction would authorise an act.
- Any dialog answer as a general word on a task, or an option that merely mentions the act - "keep it, do not drop it" would drop the task.
- Recording a dialog answer again with `edi captain said` - a second step for a choice the captain already made, which is the retyping this removes.
- A call without a session header as the captain at their own terminal - a session that dropped its header would act with the captain's word.
- One authorisation for the whole session, or any answered decision authorising every act on its task - an approval to promote would also discard another task's work.
- Changing a scout into a ship in place - its research branch, brief and worker would carry into delivery.
- A `--force` on cleanup - would make the irreversible act look routine.
- A second channel for each act, such as a confirmation in the console or a one-time code typed back - a step on every promote, drop and discard, while a process running as the captain's own user could reach that channel as well; it is worth its cost once workers run as another user.

## Consequences

- Good: AT-05 and AT-06 hold mechanically, the primary cites a number instead of copying words, and a dialog the captain answers can authorise the act it names.
- Good: the primary learns from one refusal sentence what to cite or what option to offer.
- Good: the primary's own shell cannot feed a hook, since the guard refuses it any `edi hook` command ([pre-tool-guard](pre-tool-guard.md)), so it cannot store a typed message or a dialog answer of its own making.
- Bad: the store keeps whatever the captain types in the primary, a pasted secret included, as the session's transcript does; it lives in the EDI home with the rest of the store.
- Bad: a dialog option meant to authorise an act must open with the act's word and name the task, and a decision option must say so with `authorises`.
- Bad: from their own shell outside a primary session the captain gives their word in the console or the primary session.
- Bad: a process of the captain's own user that the guard does not see, such as a script a worker writes and then runs, can still type into the primary's pane on the captain's tmux server, and that text would count as typed.
- Bad: the continuation after a usage limit is recognised by Claude Code's sentence alone, so a release that rewords it makes it count as a message the captain typed until `Prompt` follows.
- Good: a timer, whatever its text says, never gives the primary the captain's word, moves no presence, stops no speech and has no reply read aloud.
- Bad: a prompt is typed only when its transcript entry can be found and read, so a release that renames `promptSource`, `turnOrigin` or `origin` makes every message the captain types refuse as a source the core could not tell until `ClaudeTranscript` follows; Claude Code writes the entry after the hook returns on 2.1.358, so the source is settled at the next hook or read and not at the hook ([claude-code](../verification/claude-code.md)).
- Bad: the notes a typed message drew at its own hook, the personality reminder, the example note, a caught spark and the line telling the captain which messages were taken back, arrive one hook late, in the `additionalContext` of the `PreToolUse` hook at which the message settles as typed, since the `UserPromptSubmit` hook cannot yet tell a typed prompt from a timer's (EDI-538).
- Bad: a turn that runs no tool settles its message at the stop, where only the spark is caught and no note can reach the model, and a message that settles at the next prompt draws its notes in the answer to that prompt.
- Bad: a tool call of a subagent carries the primary's session id and an `agent_id`, so it settles nothing and draws nothing, and the primary gets the notes at its own next hook ([claude-code](../verification/claude-code.md)).
- Bad: a message whose entry never appears, because Claude Code stores other words than the hook received or the turn is interrupted before it is written, stays awaiting for the life of its session, and the primary's every later prompt, stop and guarded tool call reads the whole transcript once for it, so the cost grows with the transcript and with the number of such messages; how often an entry stays missing is not known.
- Bad: a meeting that began after the message while presence was already quiet or away leaves no trace in the presence on record, so settling the message turns presence to present and a reply ended in that window may be spoken in the meeting, until the next supervision round turns it quiet again; the settling does not read the calendar, which may run a program, on the hook's path.
- A timer's or a wake-up's prompt draws none of the notes, as EDI-526 decided; no note is given for a message before it settles as typed.
- Bad: the hook's payload for a fired one-off timer holds exactly the fields of a typed prompt's, and that of a recurring timer and of a dynamic wake-up was not recorded, so the core reads the transcript only ([claude-code](../verification/claude-code.md)).
- Bad: a message the captain types into a turn a timer started shares that turn's prompt id, and is found by its own words, so it counts as typed only while the transcript holds those words in an entry of that id.
- Bad: a message the captain typed before this change with the very words of a timer is taken back with the timer's, and the captain types it again; a message recorded since is never taken back, because its own entry proved it typed.
- Bad: a session whose transcript is not in the default login's folder, or that Claude Code has removed, is logged as not found at each core start and its words stand; the take-back reaches the sessions the core can find, and a message taken back voids, by its text, every word recorded before `message_number` in its session, so an old word the captain gave on another message holding the same words or one line of them is lost with it.
- Bad: only a subagent's report has been seen opening with `<agent-message from=`, so a message from another session is recognised on the assumption that it opens the same way, and would count as a message the captain typed if it does not ([claude-code](../verification/claude-code.md)).
- Bad: the hooks rely on Claude Code's `AskUserQuestion` payload and its paste marks, which a release may change ([claude-code](../verification/claude-code.md)).

## When to revisit

When the console gains its own promote, drop or discard actions, the captain wants their shell to carry their word, workers run as another user, or Claude Code changes how it reports dialog answers or pasted text.

## How we got here

- 17/10/2026: slice S8 built the evidence from typed prompts, promotion, dropping and discarding.
- 22/10/2026: a task keeps every decision, so an earlier answer that authorised an act still counts after a later decision is raised, and a scout's board card answered on the board is the captain's go (EDI-40).
- 26/10/2026: the captain's word recorded on one task lifts that task alone above the effort ceiling, the way their standing rule allows (EDI-49).
- 26/10/2026: the lift now needs a word recorded on the task for that act, `--for effort-above-high`, so a word recorded to discard or drop a task never lifts its effort (EDI-49).
- 28/10/2026: a typed prompt stays the only evidence, and the guard keeps a worker's shell from typing into any tmux pane, after the security review found a worker could type into the primary through the captain's default server (EDI-123).
- 02/11/2026: the hooks store the captain's messages and dialog answers verbatim and numbered, in place of digests, so the primary cites them by number, and a dialog answer that opens with an act and names its task is the captain's word for that act (EDI-159).
- 03/11/2026: the guard refuses the primary's shell any `edi hook` command, so only Claude Code stores the captain's messages and dialog answers (EDI-159).
- 04/11/2026: the captain's drop word no longer waits on a task's open ticket decision but drops the task and answers that decision, after a stray task could not be dropped (EDI-179).
- 09/11/2026: the hook that stores the captain's messages also catches a typed message that opens with `Spark:` as the captain's spark (EDI-166).
- 24/11/2026: a plan dispatches its slices by itself only under a go that cites the captain's stored word, a decision on the plan's umbrella key he answered with an option that authorises `promote` or a message he typed, checked each supervision round ([plans](plans.md), EDI-89).
- 02/12/2026: one effort word on a plan lifts every slice of the plan to the plan's effort above the ceiling, lasts as long as the plan across primary sessions and keeps the lift on their relaunches, in place of one word per task (EDI-71).
- 21/12/2026: the captain's word for `do-it-yourself`, on one task or on none, lets the primary take that one task and change its isolated copy, and a home word for one act no longer counts as a general word on the home (EDI-433).
- 30/12/2026: a subagent's report and Claude Code's continuation after a usage limit, which the store had held as typed, and a message from another session, which it never held, are no longer recorded as the captain's message (EDI-510).
- 30/12/2026: a prompt a scheduled task submits, which the text cannot tell from a typed one, is read from the session's transcript entry, so a timer never counts as a message the captain typed, a prompt whose source the core cannot tell does not either, and the words recorded on a timer's message are void (EDI-526).
- 31/12/2026: a prompt whose transcript entry is not written when its hook asks, which is every prompt, is settled by its entry at the next hook or read and not left as a source the core could not tell, so a message the captain types lists as typed again and a timer still does not (EDI-538).
