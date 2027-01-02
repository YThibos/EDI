# The primary's finished reply is spoken after the Stop hook is answered when its turn is of a kind the captain chose, while the captain is present

**Kind:** Design

## Context

EDI speaks its replies aloud through the `Speech` port and its program ([speech](speech.md)), in the words `SpokenReply` makes of a reply ([spoken-text](spoken-text.md)).
The primary's Stop hook already hands the core the finished reply as `last_assistant_message`, and the core already knows whether the stop ends the turn, which session holds the primary role, what the turn's reply answers, and the captain's presence ([wakes-and-turn-end](wakes-and-turn-end.md), [primary-role](primary-role.md), [presence](presence.md)).
Speech must never delay the text reply, nor speak a reply the primary is about to write again, nor talk to a captain who is in a meeting, away or presenting.

## Decision

The gate:

- `SpeakFinishedReplies` judges a stop that ends the turn (`TurnEnd.ENDS`) of the session that holds the primary role (`TurnStop.endsAReplyOfThePrimary`), and `SpeechSettings.hearingOf` gives its verdict, a `Hearing`: handed to speech only when speech is on, the turn's kind is one the captain chose, and the presence lets speech be heard (present, and no demo holding); otherwise the first reason that fails, speech off, a kind not chosen, the captain quiet or away, or a demo holding, then a reply with no words left (`REPLY_WITHOUT_WORDS`), and last a reply of another kind than typed while a reply is being read (`ANOTHER_REPLY_BEING_READ`).
- A turn is of one of six kinds, `TurnKind`, in this order: `typed`, `worker-needs-you`, `worker-done`, `other-news`, `follow-up` and `upkeep`.
- The kind comes from the origin of the turn's prompt (`PromptOrigin.turnKind`): what the captain typed is typed; the primary's own background work, a subagent's report, a timer and Claude Code's continuation after a usage limit are follow-ups; the end of the wake stream and a prompt whose source the core cannot tell are upkeep.
- A wake's turn has the kind of the most pressing wake its digest names: `Prompt.wakesNamed` reads the numbers at the start of the digest's lines, in rising order so that a list inside a worker's words, numbered below the wake, names no wake, the store maps them to their `WakeKind`, and `WakeKind.turnKind` maps every one of those to one kind in one exhaustive switch; a digest that names no known wake is upkeep.
- A turn's kind only rises: a prompt that joins the turn raises it when it is more pressing and otherwise leaves it, and a prompt that raises it drops the answer a held stop kept, since that answered something less pressing (`PrimaryTurn.joinedBy`, stored as `primary_session.turn_kind`).
- A dialog the captain answers makes the turn it was asked in typed (`PrimarySession.dialogAnswered`), with no kind of its own.
- `speech.speaks` in `config/personal.yaml` lists the kinds read aloud (`SpokenKinds`); without the key only the typed kind is, `typed-turns` is read as the typed kind alone and `every-turn` as every kind, and a name that is no kind and an empty list are refused.
- Whether a reply must carry its headings and whether a sitrep shown counts as the captain's look follow the typed kind alone, whatever is chosen, and the headings are asked only for a message that arrived in the turn, so a dialog answered in a wake's turn asks for none (`PrimarySession.isInTheTurnThatTook`).
- A turn is known by its prompt id: the prompt hook and the Stop hook hand the core Claude Code's `prompt_id`, `PrimaryTurn` records the id of the prompt that started it, and a prompt the captain did not type that carries the running turn's id joins that turn, so a wake taken into a typed turn leaves it typed with its held stops and its held answer; a prompt the captain typed always starts the turn afresh under its id, with no stop held and no answer kept, so the reply to it is the one spoken, and a prompt with any other id starts a turn (`PrimarySession.promptSubmitted`, stored as `primary_session.turn_prompt_id`).
- A stop that carries another id than the running turn's is the stop of a turn no prompt announced, such as the reply after a shell command the captain ran in the chat, and moves the session to a fresh turn of the upkeep kind (`PrimarySession.movedToTheTurnOf`); a hook that carries no prompt id names no turn, so every prompt of it starts one.
- A turn that ends without a stop, on a usage limit, a failure or an interruption, leaves nothing to join, so the next prompt, which carries another id, starts a turn of its own that is typed only when the captain typed it.
- The reply spoken is the turn's answer, `TurnStop.answer`: when a stop is held for a wait or for answers to carry (`STARTS_THE_WAIT`, `LISTENS_WHILE_IDLE`, `CARRIES_THE_ANSWERS`), the primary's next stop only closes the turn, so the turn keeps the first such held stop's reply as its answer (`PrimaryTurn.stopHeld`, stored as `primary_session.turn_answer`) and speaks it when the turn ends; a stop held to lay out headings (`LAYS_OUT_THE_REPLY`, `TurnEnd.rewritesTheReply`) is written again, so its reply is never kept and the reply written again is the one spoken or kept.
- So a held stop, a standby session, a session the core does not know, a turn of a kind not chosen, quiet, away and a demo speak nothing; workers and reviewers answer their own hooks and never reach the gate, and a reply with no words left is spoken as nothing.

After the answer:

- `PrimaryHooks.stopping` returns the `TurnStop`, the turn's end with the session's standing, the turn's kind and the turn's answer, decided in the same transaction as the end.
- `SpeakFinishedReplies` keeps in memory, in `ReplyHearings`, the kind, the verdict and the moment of the last reply to a typed turn and of the last other reply, never their text, and `edi speech show` lists the kinds read aloud and not and names both replies, so a reply that stayed silent says why: speech was off, its kind was switched off, the captain was quiet or away, a demo was holding, the reply had no words, or another reply was being read; a reply handed to speech says only that, since the program says nothing back and its own state line tells whether it was running.
- `HookController` answers the Stop hook as before and hands `SpeakFinishedReplies.turnStopped` to `AfterTheAnswer`, a handler interceptor on `/api/hooks/**`, which flushes the answer in `afterCompletion` and only then runs the work on one virtual thread of its own, in the order it was handed.
- `SpeakFinishedReplies` reads the speech settings, the presence and the clock there, makes the `SpokenReply` cut at the settings' longest spoken length, and hands it with the settings' `Delivery` to `Speech.speak`, whose program stops the reply playing before it begins a new one ([speech](speech.md)).
- So a reply of another kind than typed is first held against `Speech.isReading`, and is not read while another is, or while one waits for the program to load; it is not kept for later either.
- Only a message the captain types or a new spoken reply stops the reply playing: the first hook of the primary after the message is known to be typed ([settling-a-message](settling-a-message.md)) hands `SpeakFinishedReplies.messageSettledAsTypedAt` to `AfterTheAnswer` the same way, which runs every piece of work handed on one hook and leaves a reading that began after the message, and a wake's message and a reply that is not spoken, such as one of a kind not chosen or one in quiet, away or a demo, stop nothing, so news from a worker never cuts the answer the captain asked for.
- This narrows the item's criterion that a new message or a new reply stops the one playing, by the captain's choice (D22).

## Why

The captain chose A.1 on the research board of EDI-418 and confirmed it on 23 December 2026: only the replies to what he typed are spoken, and every finished reply stays one configured value away.
The research of EDI-505 then counted 828 turns of the primary over two weeks and found the six kinds: upkeep alone was more than a third of them, so a choice between typed turns and every turn could not give the captain a worker's question without all of the upkeep.
A reply answers the most pressing thing its turn took in, so the kind rises and never falls.
An exhaustive switch makes each new wake choose its kind when it is added.
Deciding on the stop the core already receives needs no new hook and sees what a separate hook cannot: whether the stop is held, who holds the role, what the turn answers, and the presence.
Handing the work over after the answer is flushed keeps the time the Stop hook takes to answer as it was, and keeps any failure of speech, including an unreadable switch, away from the text reply.
One thread in order keeps a stop handed after a reply from overtaking it.

## Alternatives rejected

- Wake turns spoken too by default (A.2) - talk the captain did not ask for; each kind stays one word away in `speech.speaks`.
- Three kinds, what the captain typed, news and upkeep, or one switch per kind of wake - the first ties a worker's question to every merge, and the second is a list of some fifty switches nobody keeps.
- A switch of its own for the reply after a dialog - the captain answered it, so he waits for that reply as for one he typed.
- Keeping a wake's kind with its turn by reading the digest's sentences - their wording changes, while the numbers are the core's own.
- A second, asynchronous command hook on Stop (A.3) - it cannot see a held stop, so it would speak replies the primary then writes again.
- Speaking lines as the reply streams (A.4) - it speaks text a held stop redoes, and tool calls mid-reply cut the audio.
- Speaking the last reply of a turn held for a wait or for answers - it is the line that closes the turn, such as the start of the wake stream, and the answer to what the captain typed would never be heard.
- Speaking the reply of a held stop at once - the turn has not ended, and a later stop could still be held to write it again.
- Every new message and every new reply of the primary stopping the reading - news from a worker would cut the answer the captain asked for.
- Starting speech on a thread from inside the controller - the speech could begin before the answer left the core.
- Speaking in a demo - the captain is presenting to others.

## Consequences

- Good: the text reply is never later than before, and a failure of speech only shows in the speech state.
- Good: each silent case is an acceptance test with a fake `Speech` (`SpeakFinishedRepliesTest`, `HookControllerTest`), each order of a typed prompt, a wake and a stop is one over the hook controller (`TypedTurnHooksTest`), each rule of the kinds is one there too (`TurnKindHooksTest`), and what the captain hears is told in scenarios (`replies-read-aloud.feature`).
- Good: a wake that arrives in the middle of a typed turn leaves its reply spoken, on a working day when many arrive.
- Bad: the verdicts are kept in memory, so a restart of the core forgets why the last reply was silent.
- Bad: a reply of another kind that finishes while one is being read is never heard, and only `edi speech show` says so.
- Bad: a digest that Claude Code cuts short before its numbers counts as upkeep.
- Bad: a line in a worker's words that opens with a number above the wake's own is taken for a wake and hides the lower numbers after it, so the turn can get a less pressing kind; wake numbers only grow, so this is rare on a home in use.
- Bad: speech begins only when the whole turn ends, never while the reply is still being written.
- Bad: a reply to a turn the captain typed keeps playing through a later wake turn's silent end, until the captain types or a spoken reply replaces it.

## When to revisit

When the captain wants a reply to wait its turn behind the one being read, another kind, or a quiet meeting heard differently, or when the Stop hook carries the reply in another form.

## How we got here

- 23/12/2026: the captain chose A.1 on the research board of EDI-418: only the primary's replies to what he typed, while he is present.
- 28/12/2026: the core speaks a finished reply after it has answered the Stop hook, through the `Speech` port (EDI-465).
- 29/12/2026: a turn held for a wait or for answers keeps its first held reply as its answer and speaks that when it ends, instead of the closing line (EDI-465).
- 29/12/2026: the captain chose that only a message the captain types or a new spoken reply stops the reading, and news from a worker never does (D22, EDI-465).
- 29/12/2026: the reply is cut at the captain's longest spoken length and spoken in the delivery the speech settings hold at the turn's end (EDI-466).
- 30/12/2026: a turn is known by its prompt id, so a reply to a typed message stays typed when a wake arrives in it, a message the captain types starts the turn afresh under the same id, and `edi speech show` names why the last replies were not read aloud (EDI-505).
- 30/12/2026: on the research board of EDI-505 the captain chose six kinds of reply, a dialog he answers making the turn his, and the reason for a silent reply in `edi speech show` alone.
- 31/12/2026: the reading stops at the first hook of the primary after a message is known to be typed, since its entry is written after its own hook, and `AfterTheAnswer` runs every piece of work handed on one hook (EDI-538).
- 02/01/2027: the stop of a session with nothing in flight is held once for its missing wake stream, and the reply of that stop is kept and spoken as the turn's answer like that of any other wait ([wakes-and-turn-end](wakes-and-turn-end.md), EDI-547).
- 02/01/2027: a turn carries its kind in the store, `speech.speaks` lists the kinds read aloud, and news never cuts the reply being read (EDI-511).
