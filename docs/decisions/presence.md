# The core holds the captain's presence, turns quiet on silence or a meeting but never away, and notifies the captain while the chat is quiet

**Kind:** Design

## Context

During meetings the primary's chat kept printing, and important messages scrolled out of sight; the captain forgot to switch modes by hand.
The captain also presents the agentic flow in meetings, and must be able to pull EDI out of quiet for a demo easily.
Away changes what EDI may do on its own, so silence must never be taken as permission.
A decision the primary raises wakes nobody ([wakes-and-turn-end](wakes-and-turn-end.md)), so notifications cannot hang on wakes.

## Decision

One `presence` row holds the mode (present, quiet or away), since when, its cause (captain, silence or meeting), away's mandate and worker cap, and a demo's end (`Presence`).
`ChangePresence` sets it for `edi presence present|quiet|away --mandate|demo [off]`, the `quiet`, `present`, `afk` and `demo` skills and the console's buttons, and returns it to present at the captain's typed prompt; a prompt found to be typed after its hook moves the presence as of its arrival (`FollowThePresence.messageSettledAsTypedAt`, [settling-a-message](settling-a-message.md)).
Away's mandate must be the captain's own words, the `/afk` words typed in the exchange ([captains-word](captains-word.md)) or the words of the console's Away form, and its worker cap is the number of workers running at that moment; `AwayLimit` holds dispatches at the cap.
`FollowThePresence` runs every supervision round: it ends a demo whose time is up, and turns present to quiet for a meeting in progress that began after the captain last typed, or after `presence.autoQuietAfter` (15 minutes) without a typed prompt, a rule `PT0S` switches off while meetings still turn it quiet (`PresenceSettings.quietsOnSilence`); nothing but the captain's words sets away.
`MeetingCalendar` counts an entry as a meeting when it is timed, under four hours, shown busy, accepted, organised or the captain's own, and not matching `presence.calendarIgnore`; the calendar comes from the Windows side ([windows-side](windows-side.md)).
A demo holds present until `/demo off`, the end of the meeting in progress, or three hours.
In quiet and away, routine wake turns end without chat text and are batched every `presence.quietBatch` (30 minutes), except a worker's question, block or done, which the primary settles alone, and a message from another instance that wants a reply, which the other instance waits on; the primary gets those wakes at once ([wakes-and-turn-end](wakes-and-turn-end.md)); `NotifyTheCaptain`, a follower of the event log ([events-and-followers](events-and-followers.md)), raises one notification for each event since quiet began that concerns the captain, such as a decision, a draft for review, a failed or blocked status, a death or a failed delivery (`CaptainNotices`).
The captain's typed prompt ends quiet or away and carries nothing more: what happened meanwhile is on the sitrep page and in the notifications ([chat-and-sitrep](chat-and-sitrep.md)).
The console shows the presence with Present, Demo, Quiet and Away buttons; Away asks in a small form for the captain's words, which become its mandate, as the signed-in console session is the captain's own, while in the chat away still needs the `/afk` words the captain typed; the console may set every mode the core knows, so a mode it does not know is refused alike from the console and the primary; and the sitrep's captain report heads itself with the presence when it is not plainly present ([captain-report](captain-report.md)).

## Why

Important items arrive at the bottom of the chat where the captain is reading, the console always shows the current state, and silence never authorises work.
The rules are domain transitions tested with a controllable clock, and one row read by every surface keeps them in agreement.
The event log holds every captain-relevant fact once, with its time, so each notifies exactly once even across a restart.

## Alternatives rejected

- Manual modes only - the spam happened because modes were forgotten.
- Automatic away - would let silence authorise work.
- Quiet for every meeting entry in progress - would turn quiet again while the captain types during a meeting.
- Notifying from wakes or from the primary's turns - decisions the primary raises create no wake, and a quiet primary says nothing.

## Consequences

- Good: AT-46 holds, meetings no longer bury decisions in scrollback, and a burst of events in quiet becomes one turn.
- Bad: presence lags a meeting's start by up to a round, and a status the primary would have settled also notifies when the worker calls it failed or blocked.

## When to revisit

When the thresholds prove wrong in daily use, the notifications prove too many, or another calendar source is needed.

## How we got here

- 15/10/2026: the captain asked for automatic away or quiet after a while without an answer, and for an easy demo mode; the specification kept away and quiet from the old harness and made quiet, never away, automatic.
- 17/10/2026: slice S8 built presence in the core, notifications from an event follower, the return brief and the console's buttons.
- 22/10/2026: the presence commands became skills of their own names ([primary-anchor-and-skills](primary-anchor-and-skills.md)).
- 28/10/2026: the turn report stopped showing the presence, which stays in the sitrep (EDI-133).
- 03/11/2026: the captain could not switch quiet on silence off, so `presence.autoQuietAfter: PT0S` keeps presence present however long the captain is silent, while a meeting still turns it quiet (EDI-56).
- 03/11/2026: the quiet batch held the pipeline gates and worker questions the primary settles alone for up to 30 minutes, so those wakes reach it at once in quiet and away, and only what speaks to the captain keeps the batch (EDI-55).
- 03/11/2026: the captain wanted quiet and away on the page too, so the console gained Quiet and Away, Away with a form for its mandate; the return brief still comes at the next typed prompt (EDI-64).
- 04/11/2026: the console's own list of modes went, as it had come to list every mode the core knows; a mode the core does not know is now a bad request from the console too, not a refusal (EDI-64).
- 02/12/2026: the return brief lists the finishing tasks after the running work and gives a changing task its reason, as the other surfaces do (EDI-65).
- 14/12/2026: the captain is away often and does not read the return brief, so it went, with `unbriefed_absence`; the notifications and the sitrep page carry what happened meanwhile (EDI-385).
- 31/12/2026: a message from another instance that wants a reply reaches the primary at once in quiet and away, since two instances at work wait on each other and not on the captain (EDI-528).
- 31/12/2026: a typed prompt is known only after its hook, so it moves the presence as of its arrival and the round's rule is applied at once, and a reply is not spoken into a meeting that began since (EDI-538).
