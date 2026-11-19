# A decision holds its task, keeps its number and its answer, and is answered through one use case whatever the channel

**Kind:** Design

## Context

A decision always belongs to a held task, as in the old harness's single hold primitive.
Its D number is assigned once, never reused, continues the old harness's sequence (I-18), and is an alias of its task wherever a task id is accepted.
The captain's answer is recorded verbatim with its interpretation (I-20), and every open decision appears in every report until it is answered (I-19).
The captain answers in the chat, in the console and on research boards, and the console offers "Reconcile" to have reality re-checked rather than to answer.

## Decision

A task keeps every decision raised on it, and its latest decision is its decision (`DecisionStore.ofTask`, `DecisionStore.everyOneOfTask`); migration `V12__a_task_keeps_every_decision.sql` rebuilt the `decision` table without its unique task column, with foreign keys deferred so options, board bindings and board answers keep their decision.
`RaiseDecision` updates the task's open decision under its number with the new card, and otherwise gives the task a new decision with the next number from `decision_seq`, so a task holds at most one open decision and an answered decision keeps its card and its answer for good; `Decision.reraised` refuses an answered decision.
A decision named by its number resolves to exactly that decision (`DecisionStore.namedBy`, `TaskReference` reading `D58`) when it is answered, re-checked or raised again; raising by the number of an answered decision updates its task's open decision, or raises a new one when none is open.
Either way the decision holds its task until answered.
A card may be urgent; a running ship's decision whose card is not reaches the captain in a round of decisions rather than on its own ([decision-rounds](decision-rounds.md)).
`AnswerDecision` records the words exactly as given, the option only when the card offers it, the interpretation, the time and the channel; the answer releases the task, and a captain item, whose only purpose was the decision, is done.
When the task's worker waits on a question, its last status a `needs-decision` or `blocked` with a key, the same transaction stores the answer as a steer to it (`SteerWorker.carryTheAnswerOf`), and the worker is told of it once the answer is committed; the steer carries the decision's title, the chosen option, the captain's words and the interpretation.
The steer resolves that question only when the worker asked it no later than the decision was raised (`Decision.answers`); a question asked afterwards is not the one the decision was raised for, so the answer reaches the worker as a plain steer and the question stays open.
A worker that waits on no question, such as a scout whose board round already carries the captain's words, a worker that is still at work or one whose done was accepted, gets nothing, and the primary carries the answer where it is needed.
A turn of the primary cannot end while an answered decision leaves the question it was raised for without a steer that resolves its key ([wakes-and-turn-end](wakes-and-turn-end.md)).
`edi hold` takes `deferral` and `approval` only, because a decision hold without its card would be a decision without a number, and `edi release` never releases a decision.
The open decisions are the decisions without an answer, and every report surface draws its decision zone from those rows ([fleet-snapshot](fleet-snapshot.md)).
Every channel answers through `AnswerDecision`: the primary as `CHAT`, the captain's console session as `CONSOLE` and a bound board as `board`, both as `Actor.CAPTAIN` (`Caller.answeringChannel`); an answer from anyone but the primary wakes the primary with the verbatim text.
An option chosen in the console without typed words is recorded as the option's key and text, such as `A: The simple way`.
A decision another decision's answer settled is closed as overtaken by it on the captain's words: `edi decision answer D12 --overtaken-by D13` records his words verbatim with no option and the overtaking decision as `CaptainAnswer.overtakenBy`, kept in `decision.overtaken_by` from migration `V32__a_decision_overtaken_by_another.sql`, releases the task like any answer, and `edi decision list` shows "Closed as overtaken by D13"; a decision is never overtaken by itself (`Decision.answered`).
Every answer is read for the D numbers its card and its chosen option name (`Decision.othersItsAnswerNames`, `DecisionNumber.namedIn`), and each open decision named records `DecisionMaybeOvertaken` as the core, which wakes the primary naming both decisions and the two ways out (`OvertakenDecisions`).
The primary keeps such a decision open with `edi decision keep D12 --despite D13`, stored in `decision_kept_open` and recorded as `DecisionKeptOpen`; until the decision is answered, closed as overtaken or kept, every start of the session holding the primary role settles the wakes still queued and records one again for each answer that names it.
Answering, closing or keeping the decision, through `AnswerDecision`, `OvertakenDecisions.keepOpen` or a ticket decision's close in `TicketProposals`, settles the wakes queued about it, so none arrives after it stopped waiting.
Reconcile posts `/api/decisions/{D}/recheck`, which only the console session may call: `AskForARecheck` records `RecheckAsked` and wakes the primary, and the decision stays open.
An answer from the chat must have been typed by the captain in the current exchange ([captains-word](captains-word.md)), and a decision that proposes a ticket books it on the answer ([trackers-and-time-booking](trackers-and-time-booking.md)).

## Why

One primitive cannot drift into two states: no held task waits on a decision that does not exist, and no decision is open on a free task.
A refused raise rolls back its transaction, so a number is consumed only by a decision that exists ([store](store.md)).
One use case for every channel keeps the verbatim record, the option check, the ticket choice and the release identical however the captain answers.
An answer that reaches the waiting worker in the answer's own call cannot be forgotten, as one was on 4 November 2026, when a worker sat idle for over an hour and a half on an answer recorded but never sent.
On 13 November 2026 the option the captain chose on one decision took over another decision, which stayed open and counted as needing him in every report of the next day, because nothing linked the two; reading the D numbers where the card and the chosen option write them catches that link, a wake raised again at every session start cannot be lost as one turn's slip was, and only the captain's words close the overtaken decision.

## Alternatives rejected

- Decisions as their own entity, with holds set separately - two records that can disagree.
- A new number for every raise - a typo fixed on an open card would ask the captain a second question.
- Rewriting the task's decision under its number after an answer, as raising did until 22/10/2026 - the captain's answer vanished and one number stood for two questions.
- Refusing to raise on a task whose decision is answered - no follow-up question could be asked, and a refused ticket choice could not be asked again.
- Answering with an option key only - loses the captain's words.
- Linking each decision to the key of the worker question it was raised for - it needs a store migration, while a question the worker asked no later than the decision was raised is the one the decision settles.
- Resolving whichever question the worker has open when the answer comes - an unrelated question asked after the decision was raised, such as a pipeline gate, would be closed by an answer that does not answer it.
- A console-only answer use case, or Reconcile as a special answer - two places enforcing I-20, or a re-check that closes the decision.
- Closing a named decision by itself when an answer names it - a card may name a decision without settling it, and a decision closes only on the captain's words.
- Reading every option of the answered card for D numbers - an option the captain passed over settles nothing.
- Recording the overtaking in the interpretation alone - neither the list nor the worker's steer could name the decision that overtook it.
- Keeping a named decision open only on the captain's words - keeping it leaves it before him in every report, which asks nothing new of him.

## Consequences

- Good: AT-18 to AT-20 test the whole rule in milliseconds against a real store.
- Good: an answered decision is never reopened or rewritten, and a follow-up question shows under its own number.
- Good: the primary no longer carries each answer by hand with a separate steer naming the gate's key.
- Bad: a question the worker asked after the decision was raised stays open even when the answer settles it, so the primary resolves it with its own steer.
- Good: a decision an answer overtook leaves the digest, the return brief, the turn report, the sitrep and the console as soon as the captain says so, with a board that held nothing else open.
- Bad: a card that names an open decision only in passing wakes the primary at every session start until it keeps that decision.
- Bad: a refused ticket choice comes back under a new number, so the captain sees two numbers for one ticket question.

## When to revisit

When a task genuinely needs two open decisions at once.

## How we got here

- 15/10/2026: slice S1 tied each decision to its held task and made answers verbatim.
- 17/10/2026: slice S7 answered through the same use case from the console and boards, and added Reconcile.
- 22/10/2026: raising on a task whose decision was answered had silently replaced the answered card and reopened its number, so a task keeps every decision, a card raised after an answer gets a new number, and a decision named by number resolves to exactly that one (EDI-40).
- 09/11/2026: a card gained its urgent flag, and a running ship's decision without it waits for its round (EDI-96).
- 13/11/2026: an answer started to reach the task's worker waiting on a question as a steer in the answer's own call, resolving the worker's question only when it was asked no later than the decision was raised, after the primary carried about fifteen answers by hand on 9 November 2026 (EDI-241).
- 19/11/2026: an open decision another answer had overtaken counted as needing the captain for a day, so an answer naming an open decision wakes the primary at every session start until that decision is closed as overtaken on the captain's words or kept (EDI-273).
