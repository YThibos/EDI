# The primary's finished reply to a turn the captain typed is spoken after the Stop hook is answered, while the captain is present

**Kind:** Design

## Context

EDI speaks its replies aloud through the `Speech` port and its program ([speech](speech.md)), in the words `SpokenReply` makes of a reply ([spoken-text](spoken-text.md)).
The primary's Stop hook already hands the core the finished reply as `last_assistant_message`, and the core already knows whether the stop ends the turn, which session holds the primary role, whether the captain typed the turn, and his presence ([wakes-and-turn-end](wakes-and-turn-end.md), [primary-role](primary-role.md), [presence](presence.md)).
Speech must never delay the text reply, nor speak a reply the primary is about to write again, nor talk to a captain who is in a meeting, away or presenting.

## Decision

The gate:

- `SpeakFinishedReplies` judges a stop that ends the turn (`TurnEnd.ENDS`) of the session that holds the primary role (`TurnStop.endsAReplyOfThePrimary`), and `SpeechSettings.hearingOf` gives its verdict, a `Hearing`: handed to speech only when speech is on, the turn is one the spoken turns include, and the presence lets speech be heard (present, and no demo holding); otherwise the first reason that fails, speech off, a turn not typed, the captain quiet or away, or a demo holding, and a reply with no words left is judged `REPLY_WITHOUT_WORDS`.
- `speech.speaks` in `config/personal.yaml` names the turns spoken: `typed-turns`, the default, only the turns the captain typed (`PrimarySession.isInATurnTheCaptainTyped`), or `every-turn`, wake turns too (`SpokenTurns`).
- A turn is known by its prompt id: the prompt hook and the Stop hook hand the core Claude Code's `prompt_id`, `PrimaryTurn` records the id of the prompt that started it and whether the captain typed in it, and a prompt the captain did not type that carries the running turn's id joins that turn and leaves it as it is, so a wake taken into a typed turn leaves it typed with its held stops and its held answer; a prompt the captain typed always starts the turn afresh under its id, with no stop held and no answer kept, so the reply to it is the one spoken, and a prompt with any other id starts a turn (`PrimarySession.promptSubmitted`, stored as `primary_session.turn_prompt_id` and `turn_typed`).
- A stop that carries another id than the running turn's is the stop of a turn no prompt announced, such as the reply after a shell command the captain ran in the chat, and moves the session to a fresh turn that was not typed (`PrimarySession.movedToTheTurnOf`); a hook that carries no prompt id names no turn, so every prompt of it starts one.
- A turn that ends without a stop, on a usage limit, a failure or an interruption, leaves nothing to join, so the next prompt, which carries another id, starts a turn of its own that is typed only when the captain typed it.
- The reply spoken is the turn's answer, `TurnStop.answer`: when a stop is held for a wait or for answers to carry (`STARTS_THE_WAIT`, `LISTENS_WHILE_IDLE`, `CARRIES_THE_ANSWERS`), the primary's next stop only closes the turn, so the turn keeps the first such held stop's reply as its answer (`PrimaryTurn.stopHeld`, stored as `primary_session.turn_answer`) and speaks it when the turn ends; a stop held to lay out headings (`LAYS_OUT_THE_REPLY`, `TurnEnd.rewritesTheReply`) is written again, so its reply is never kept and the reply written again is the one spoken or kept.
- So a held stop, a standby session, a session the core does not know, a wake turn that no typed message joined, quiet, away and a demo speak nothing; workers and reviewers answer their own hooks and never reach the gate, and a reply with no words left is spoken as nothing.

After the answer:

- `PrimaryHooks.stopping` returns the `TurnStop`, the turn's end with the session's standing, whether the captain typed the turn and the turn's answer, decided in the same transaction as the end.
- `SpeakFinishedReplies` keeps in memory, in `ReplyHearings`, the verdict and the moment of the last reply to a typed turn and of the last other reply, never their text, and `edi speech show` names both, so a reply that stayed silent says why: speech was off, the turn was not typed, the captain was quiet or away, a demo was holding, or the reply had no words; a reply handed to speech says only that, since the program says nothing back and its own state line tells whether it was running.
- `HookController` answers the Stop hook as before and hands `SpeakFinishedReplies.turnStopped` to `AfterTheAnswer`, a handler interceptor on `/api/hooks/**`, which flushes the answer in `afterCompletion` and only then runs the work on one virtual thread of its own, in the order it was handed.
- `SpeakFinishedReplies` reads the speech settings, the presence and the clock there, makes the `SpokenReply` cut at the settings' longest spoken length, and hands it with the settings' `Delivery` to `Speech.speak`, whose program stops the reply playing before it begins a new one ([speech](speech.md)).
- Only a message the captain types or a new spoken reply stops the reply playing: the first hook of the primary after the message is known to be typed ([settling-a-message](settling-a-message.md)) hands `SpeakFinishedReplies.messageSettledAsTypedAt` to `AfterTheAnswer` the same way, which runs every piece of work handed on one hook and leaves a reading that began after the message, and a wake's message and a reply that is not spoken, such as a wake turn's or one in quiet, away or a demo, stop nothing, so news from a worker never cuts the answer the captain asked for.
- This narrows the item's criterion that a new message or a new reply stops the one playing, by the captain's choice (D22).

## Why

The captain chose A.1 on the research board of EDI-418 and confirmed it on 23 December 2026: only the replies to what he typed are spoken, and every finished reply stays one configured value away.
Deciding on the stop the core already receives needs no new hook and sees what a separate hook cannot: whether the stop is held, who holds the role, who typed the turn, and the presence.
Handing the work over after the answer is flushed keeps the time the Stop hook takes to answer as it was, and keeps any failure of speech, including an unreadable switch, away from the text reply.
One thread in order keeps a stop handed after a reply from overtaking it.

## Alternatives rejected

- Wake turns spoken too by default (A.2) - talk the captain did not ask for; it stays possible as `speech.speaks: every-turn`.
- A second, asynchronous command hook on Stop (A.3) - it cannot see a held stop, so it would speak replies the primary then writes again.
- Speaking lines as the reply streams (A.4) - it speaks text a held stop redoes, and tool calls mid-reply cut the audio.
- Speaking the last reply of a turn held for a wait or for answers - it is the line that closes the turn, such as the start of the wake stream, and the answer to what the captain typed would never be heard.
- Speaking the reply of a held stop at once - the turn has not ended, and a later stop could still be held to write it again.
- Every new message and every new reply of the primary stopping the reading - news from a worker would cut the answer the captain asked for.
- Starting speech on a thread from inside the controller - the speech could begin before the answer left the core.
- Speaking in a demo - the captain is presenting to others.

## Consequences

- Good: the text reply is never later than before, and a failure of speech only shows in the speech state.
- Good: each silent case is an acceptance test with a fake `Speech` (`SpeakFinishedRepliesTest`, `HookControllerTest`), and each order of a typed prompt, a wake and a stop is one over the hook controller (`TypedTurnHooksTest`).
- Good: a wake that arrives in the middle of a typed turn leaves its reply spoken, on a working day when many arrive.
- Bad: the verdicts are kept in memory, so a restart of the core forgets why the last reply was silent.
- Bad: speech begins only when the whole turn ends, never while the reply is still being written.
- Bad: a reply to a turn the captain typed keeps playing through a later wake turn's silent end, until the captain types or a spoken reply replaces it.

## When to revisit

When the captain wants wake turns, news from workers or a quiet meeting heard differently, or when the Stop hook carries the reply in another form.

## How we got here

- 23/12/2026: the captain chose A.1 on the research board of EDI-418: only the primary's replies to what he typed, while he is present.
- 28/12/2026: the core speaks a finished reply after it has answered the Stop hook, through the `Speech` port (EDI-465).
- 29/12/2026: a turn held for a wait or for answers keeps its first held reply as its answer and speaks that when it ends, instead of the closing line (EDI-465).
- 29/12/2026: the captain chose that only a message the captain types or a new spoken reply stops the reading, and news from a worker never does (D22, EDI-465).
- 29/12/2026: the reply is cut at the captain's longest spoken length and spoken in the delivery the speech settings hold at the turn's end (EDI-466).
- 30/12/2026: a turn is known by its prompt id, so a reply to a typed message stays typed when a wake arrives in it, a message the captain types starts the turn afresh under the same id, and `edi speech show` names why the last replies were not read aloud (EDI-505).
- 31/12/2026: the reading stops at the first hook of the primary after a message is known to be typed, since its entry is written after its own hook, and `AfterTheAnswer` runs every piece of work handed on one hook (EDI-538).
- 02/01/2027: the stop of a session with nothing in flight is held once for its missing wake stream, and the reply of that stop is kept and spoken as the turn's answer like that of any other wait ([wakes-and-turn-end](wakes-and-turn-end.md), EDI-547).
