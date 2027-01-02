# Wakes are rows written with their event, the primary hears them through one wake stream, and its stop waits for a live stream

**Kind:** Design

## Context

Wakes must survive a crash between printing and handling, and routine events never wake the primary.
A turn must not end while work is in flight and nothing would tell the primary what needs it.
A wake also comes with nothing in flight: a message from another instance, the captain's "Do it" after a merge, an answer given on the page or on a board, and a hold whose date arrived.
In quiet and away a routine wake turn ends with no chat text at all, and wakes are batched ([presence](presence.md)).
Claude Code opens a turn with `UserPromptSubmit`, except the reply after a shell command the captain ran in the chat, and keeps calling the Stop hook while it blocks.
Its Monitor tool runs a command in the background and turns each line the command prints into a notification for the session, until the command ends or the monitor's timeout kills it.
In the week of 26 October 2026, 502 of the primary's 2,484 tool calls went on restarting a one-shot `edi wait` after every wake and reading its output file.
On 2 November 2026 a second `edi wait`, started with `&` and its output sent to `/dev/null`, took a worker's question, printed it nowhere, and the question waited an hour.

## Decision

`EventLog.record` asks `WakeRule.wakeFor` about every event, in one exhaustive switch per event type, and inserts a `wake` row in the same transaction for the events of the specification's wake list and the health rules; nothing the primary itself caused wakes it.
`WakeSignal` hears `WakeQueued` after commit and wakes every parked wait.
The primary hears its wakes through one wake stream: `edi wait --follow`, started alone with the Monitor tool, which prints each wake the moment it is raised and keeps running; where Monitor is unavailable, `edi wait` alone in the background is a stream that ends after one delivery.
Every call of either names its stream, a fresh id, and its process; `WakeStreams` records the stream in `wake_stream` with the process's start tick, and a stream is live while it has not ended and its process runs.
`POST /api/wait` answers only the session holding the primary role, and `WakeStreams.admit` refuses a stream of that session while another of its streams is live, naming the live one's command and process; a stream whose process is gone, or that belongs to a session no longer primary, is retired instead, so a crash never locks the primary out.
A stream that has ended, cleanly or by retirement, is refused if it calls again.
`edi wait` refuses to start when its standard output is `/dev/null` or closed, which `StandardOutput` reads from `/proc/self/fd/1`, before it calls the core.
A standard output open only for reading, as `/proc/self/fdinfo/1` gives its access mode, counts as closed, because the JVM reuses a closed descriptor 1 for its own read-only `lib/modules`.
The guard refuses `edi wait` chained, piped, redirected or sent to the background in the same Bash or Monitor call, and `edi wait --follow` in any tool but Monitor ([pre-tool-guard](pre-tool-guard.md)).
A call offers the stream every wake not yet acknowledged and not yet delivered to this session, or parks for up to 25 seconds and answers 204; it answers the wakes' numbers in the `EDI-Wakes` header, and the stream's next call names the numbers it printed.
A wake counts delivered once its stream says it printed it.
A stream makes one call at a time, so an offer its next call does not name as printed was never printed and goes back then; every offer to a retired stream goes back too, and an offer whose long poll expired is withdrawn.
A wake is acknowledged when the primary records an event on its task after its delivery, when a later wake for its task is printed, or when the session it was delivered to ends cleanly through its `SessionEnd` hook; starting another wait never acknowledges anything.
A wake of the exchange between the captain's instances names no task, and is acknowledged when its message is confirmed or its outage ends, besides a clean end of the session it was delivered to ([instance-exchange](instance-exchange.md)).
A wake delivered to a session that crashed stays unacknowledged, so the next primary session is offered it again; the same session is never offered a wake it printed.
A wait registers with `WakeSignal` before it looks for wakes, so a wake committed in between is delivered by that first look or by the fresh look the wake starts; the looks of one call run one at a time and stop once it is answered, and a stream that has ended is offered nothing.
`edi wait` keeps its stream across a restart of the core: it asks again every two seconds for up to a minute, naming what it printed, and the restarted core finds the stream in the store.
Whenever the stream ends, by a refusal, a minute without the core or the session leaving the primary role, it says why on its standard output, so the Monitor's notification carries the reason; a stream that cannot print exits at once.
While the captain keeps the chat quiet, `WaitForWakes` delivers at once the wakes the primary settles without the captain, a worker's `needs-decision`, `blocked` or `done`, pipeline gates included, the checks a merge leaves the primary and the captain's "Do it" to an ask for his word, and the wake of a message from another instance that wants a reply, since an instance waits on it (`WakeKind.isDeliveredAtOnceInQuiet`), and holds every other wake until the oldest of them has waited `presence.quietBatch`, then delivers all that wait in one batch; `WakeDigestText` tells the primary to end each such turn without text.
A prompt starts a turn, with no stop held yet, unless it is not the captain's and carries the running turn's `prompt_id`, which Claude Code gives a wake it takes into a running turn, and then it joins that turn and leaves its held stops as they are; a prompt without a `prompt_id` starts a turn ([speaking-finished-replies](speaking-finished-replies.md)).
Every `WakeKind` says of which kind the turn it starts is (`WakeKind.turnKind`), in one exhaustive switch beside the one that words it, so a new wake chooses its kind when it is added.
`TurnEnd.of` holds the primary's stop, at the turn's first stop only, for a reply to three asks or more numbered in rising order that lacks its headings ([reply-layout](reply-layout.md)).
It holds the stop, next, while an answered decision leaves the question its task's worker asked no later than the decision was raised without a steer that resolves its key, and the hook names `edi steer <task> --resolves <key>` for each (`UndeliveredAnswersQuery`).
It holds the stop, last, when the core knows no live wake stream of the session, naming the Monitor tool and `edi wait --follow`: at every stop while a task is in flight, and once for each missing stream while none is, with or without an exchange.
`primary_session.wait_asked_for_at` keeps when an idle session's stop was held for its missing stream, and the session is asked again only once a stream it started since has ended, or once it ended and was resumed.
It holds the stop for nothing else, and the hook adds nothing to a turn it lets end ([chat-and-sitrep](chat-and-sitrep.md)).
A turn's stop is held at most three times, and a standby session's stop is never held.
`PrimaryWait` reads the role holder's live stream at the moment it is asked: following, waiting for one wake, missing, or missing because no session holds the role.
`GET /api/primary/wait` answers it to any caller, `edi health` prints it below the core's own line without changing its exit code, and the status line adds "Wait: none" in dark red while no stream is live in an open primary session, or while no session holds the primary role and a task is in flight, with the number of tasks in flight when there are any; the console's Fleet view says from the same `PrimaryWaitQuery` that no stream is live, in red while a task is in flight ([console](console.md)).

## Why

A wake can never exist without its event, and a wake printed into a stream nobody reads cannot happen: the stream that would print it is refused before it starts.
Counting a wake delivered only once its stream printed it, and acknowledged only once the primary acted on its task, a newer wake for that task reached it or its session ended cleanly, keeps a crash between printing and acting from losing it.
A session that ends cleanly had every wake it printed in front of it, so its end settles them, and a wake that only informs is not replayed to every later session.
One stream per session turns the wake loop's three tool calls per wake into one notification per wake and a restart when the monitor's timeout ends it.
Liveness read from the stream's own process, rather than from what a turn's last stop saw, holds between turns and is the same answer for the stop hook, `edi health`, the status line and the Fleet view.
An idle session is held once and not at every stop, since a primary that cannot start the stream would otherwise pay a turn for each reply, while the status line and `edi health` keep saying that no stream is live.
The turn-end rules read only the store, the presence, the process table and the reply Claude Code hands the hook, so they hold whatever the primary remembers, and an unanswerable block cannot burn the captain's usage.

## Alternatives rejected

- Choosing wakes when `edi wait` reads the event log - payloads would be read back into typed events on every poll.
- Acknowledging a wake as it is printed - a primary that crashed before handling it would lose it.
- Acknowledging every wake a session was given when it next waits - a stray second wait acknowledged a question nobody saw.
- Acknowledging a wake once its task reaches a final state - a health wake or a wake of a task that stays open would still pile up.
- Looking for wakes before registering the wait - a wake committed in between would sit until the next wake or the 25-second expiry.
- A server-sent stream held open by the core - a write into the socket says nothing about the stream having printed it, and a core restart would end it.
- Reading the session's background jobs from the Stop hook's `background_tasks` - they say a command runs, not that it prints anywhere, and say nothing between turns.
- Checking for a live wait with `pgrep -f` - the pattern matches the checking shell itself.
- Holding an idle session's stop only where an exchange is set up, or only while something open could wake it - the first misses the captain's "Do it" in a home without an exchange, and the second is a list every new wake must be added to.
- Keeping in the core's memory that an idle session was asked - a restart of the core would ask it again for the same missing stream.
- Failing `edi health` when the wait is missing - scripts read its exit code as the core's health alone.

## Consequences

- Good: a new event type must decide whether it wakes the primary, and a burst of events in quiet becomes one turn.
- Good: a second stream, a wait sent to `/dev/null`, a wait chained onto another command and a stream started outside the Monitor tool are refused, each naming the one correct way to start the stream.
- Good: a dead stream reads as missing at once, in the stop hook, `edi health`, the status line and the Fleet view, and the next stream replaces it and is offered what it never printed.
- Good: in quiet a worker's question, a pipeline gate or a done reaches the primary at once, so no worker waits on the batch.
- Good: an answer that never reached its waiting worker, from whatever path recorded it, holds the turn that would leave the worker idle.
- Good: a session with nothing in flight hears a wake from its first turn on.
- Bad: the Monitor tool ends a stream at its timeout, so the primary starts it again then; the notification of its end is what tells it.
- Bad: at the Monitor tool's longest timeout of 30 minutes, an idle session spends 48 short turns in a full day on starting its stream again.
- Bad: a wake a session printed and let pass is settled when that session ends cleanly, so the next session is not told of it again; only a crashed session's wakes reach the next one.
- Bad: a closed standard output is read from `/proc/self/fd/1` and `/proc/self/fdinfo/1`, so off Linux `edi wait` cannot tell and starts.

## When to revisit

When Claude Code's Monitor tool changes how it delivers lines or drops its timeout, or a wake proves too urgent for the batch.

## How we got here

- 16/10/2026: slice S4 built durable wakes, `edi wait` and the turn-end rules.
- 17/10/2026: slice S8 batched wakes in quiet and let a quiet turn end without a report.
- 27/10/2026: EDI-95 let `edi health` and the status line say whether the wait is live, from what the turn's last stop saw.
- 28/10/2026: the turn began carrying the previous turn's report, and the Stop hook began naming the turn report (EDI-133).
- 28/10/2026: EDI-120 recorded that a wait registers before it looks for wakes, after a test assumed the wake always reached a parked wait.
- 02/11/2026: EDI-158 gave the primary one wake stream, `edi wait --follow` under the Monitor tool, counted a wake delivered once printed and acknowledged once acted on, refused a second stream and a wait that prints nowhere, and read the wait's liveness from the stream's process; it carries EDI-152's hard rules.
- 02/11/2026: the captain chose that a session ending cleanly acknowledges the wakes delivered to it, after a review showed wakes nobody acts on piling up for every later session; an offer a stream's next call does not confirm now goes back at once (EDI-158).
- 03/11/2026: the captain chose that a standard output open only for reading counts as closed, after a test showed the JVM reusing a closed descriptor 1 and `edi wait --follow >&-` starting (EDI-158).
- 03/11/2026: in the first week 150 worker wakes waited 1,187 minutes between raise and delivery, 28 of them 20 to 31 minutes on the quiet batch, so in quiet and away the wakes the primary settles alone are delivered at once (EDI-55).
- 13/11/2026: the Stop hook began handing over the turn report it renders itself instead of refusing the stop and naming `edi report --turn -` (EDI-269).
- 13/11/2026: the stop began holding a turn while an answered decision leaves the question it was raised for unresolved, a question the worker asked no later than the decision was raised, the hard rule behind the answer that now reaches the worker by itself (EDI-241).
- 16/11/2026: the stop stopped being held for the turn report, which the hook now shows as its own message once and leaves out when the reply names every item, and only an event that reaches the captain, not any event, makes a turn report-worthy (EDI-292).
- 14/12/2026: the Stop hook stopped showing the turn report, so a turn no longer keeps an event mark or report moments, and the stop is held only for an undelivered answer and a missing wake stream (EDI-385).
- 23/12/2026: the console's Fleet view shows whether the wait is live (EDI-61).
- 23/12/2026: the stop began being held once, before the other reasons, for a reply to three asks or more numbered in rising order without its headings (EDI-266).
- 29/12/2026: a wake may name no task, for a message from another instance and an exchange that cannot be reached (EDI-480).
- 30/12/2026: a prompt the captain did not type that carries the running turn's `prompt_id` joins the turn instead of starting one, and a prompt the captain typed starts it afresh, because Claude Code calls the prompt hook for a wake it takes into a running turn (EDI-505).
- 30/12/2026: the listing of a merged delivery's steps wakes the primary when it holds a `Check`, also in quiet, since the primary settles it without the captain (EDI-458).
- 31/12/2026: a message from another instance that wants a reply wakes the primary at once in quiet and away, as `exchange-reply-wanted`, while one that wants no reply keeps the batch, so two working instances never wait on the captain's absence (EDI-528).
- 01/01/2027: a review cut off by its reviewer's silence wakes the primary, as `review-cut-off` when it starts again and as `review-cut-off-twice` when its validation failed ([validation-reviewer](validation-reviewer.md), EDI-540).
- 02/01/2027: a check whose fact already holds at the merge is no work for the primary, so the wake names the checks the facts left open rather than every check listed (EDI-458).
- 02/01/2027: the captain's "Do it" on the sitrep page wakes the primary as `word-given`, also in quiet, since he waits for the act he allowed ([captains-list](captains-list.md), EDI-458).
- 02/01/2027: a message from another instance waited 45 minutes in a session with nothing in flight and no stream, so an idle session's stop is held once for each missing stream; the captain's choice dropped the exception for a home without an exchange, since a "Do it" and an answer on the page wake the primary there too (EDI-547).
- 02/01/2027: every kind of wake names the kind of turn it starts, which decides whether the reply is read aloud ([speaking-finished-replies](speaking-finished-replies.md), EDI-511).
