# The chat carries only the primary's reply, and the sitrep page is where the captain reads what waits on him

**Kind:** Design

## Context

The primary's stop hook showed a boxed turn report under every reply of a turn that raised something for the captain or recorded items, and the captain's first typed message after a quiet or away stretch arrived with a return brief the primary had to show verbatim before answering.
The console's sitrep page already shows every open decision, review, board and step after a merge, and the captain decides from it ([console](console.md)).
While the chat is quiet or away, every decision, failure, blocker and ready draft already reaches the captain as a notification ([presence](presence.md)).
On 9 December 2026 the box held 58 open entries and was 18.9 KB, too large for Claude Code to show, so only a preview and a file path reached the chat.
Presence turns quiet by itself after a stretch without a typed message, so nearly every message of the captain's carried a return brief, eight times in two days a dozen lines of the same open entries and "+47 more".
That day the captain said of the box: "I don't want that anymore. Get rid of that stop output. The sitrep board is doing more than fine now and made that text obsolote."
Of the return brief he said: "I am \"away\" quite often. And I'm not changing that. But those messages are big and bulky and I don't read them anyway."

## Decision

The Stop hook prints nothing at the end of a turn, in any presence, whatever the turn recorded or raised; it still holds the stop for an answer that has not reached its worker and while work is in flight without a live wake stream ([wakes-and-turn-end](wakes-and-turn-end.md)).
The captain's typed message after quiet or away returns the presence to present and carries no brief and no instruction to show one (`ChangePresence.captainTypedAt`).
The primary says in its own words, in the reply, what the turn changed for the captain and what it needs from him (I-21), and says a failure or blocker in the reply of the turn that meets it; nothing makes it list every open entry.
Every open decision stays before the captain until it is answered on the sitrep page and in `edi sitrep` (I-19).
`edi report`, `POST /api/report`, `TurnReport`, `TurnReportPresenter`, `TurnReports`, `Reply`, `DecisionShowing`, `ReturnBrief`, `ReturnBriefQuery` and `ReturnBriefText` are removed, with everything only they read: the reminder, round and changing-again lines of the decision zone, a worker question's escalation, `ReachesTheCaptain`, and the turn's event mark and report moments on `primary_session`.
Migration `V50` drops `unbriefed_absence` and those `primary_session` columns.
`edi turn` and `turn_item` stay, only for the done and next sections `edi sitrep` draws from the items its session's turn recorded ([captain-report](captain-report.md)).
`GET /api/report` renders the sitrep and records the captain's last look when it is shown in a turn the captain typed (`PrimaryHooks.sitrepShown`).

## Why

The captain reads what waits on him on the sitrep page, so a box under each reply and a brief at each return repeated it in a form he no longer read.
A removed behaviour is removed whole, with no setting to bring it back, so nothing keeps the code that drew it alive.
The sitrep's done and next sections still read the recorded items, so `edi turn` stays for them alone.

## Alternatives rejected

- A setting to switch the box or the brief off - the captain wants them gone, and a setting keeps their code and their tests.
- Keeping the return brief for away only - the captain is away often and does not read it.
- Removing `edi turn` and `turn_item` as well - `edi sitrep` still draws the recorded items in its done and next, and its layout is pinned by its golden files.
- Making the reply name every open entry - the sitrep page holds them, and the captain asked for less text in the chat, not the same list in other words.

## Consequences

- Good: the chat holds the conversation alone, and the sitrep page and `edi sitrep` are the one place the captain reads what waits on him.
- Good: a turn ends without a rendered report, so no stop waits on one and no reply is checked against one.
- Bad: a decision the primary raises reaches a present captain only through its reply and the sitrep page, so a reply that leaves it out leaves him to find it there.
- Bad: done and next items recorded with `edi turn` show only in a sitrep drawn later in the same turn, since the next prompt starts a turn with none.

## When to revisit

When the captain misses a decision or a failure he would have read in the chat, or when the sitrep's done and next sections are no longer worth recording items for.

## How we got here

- 17/10/2026: slice S8 built the return brief, shown at the captain's first typed message after quiet or away.
- 28/10/2026: the turn report became the chat's attention list, and the overview stayed with the sitrep (EDI-133).
- 13/11/2026: the Stop hook began rendering the turn report from the items the primary recorded with `edi turn` (EDI-269).
- 16/11/2026: the hook began showing the turn report once as its own message, leaving it out when the reply named every item (EDI-292).
- 09/12/2026: the captain had the box and the brief removed, since the sitrep page made them obsolete; this record replaced the turn report's own record and the return brief's part of [presence](presence.md), and overtook a smaller box (EDI-91) and a new stop hook rule (EDI-92) (EDI-385).
