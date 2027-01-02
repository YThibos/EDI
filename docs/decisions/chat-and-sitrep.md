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

The Stop hook prints nothing at the end of a turn, in any presence, whatever the turn raised; it still holds the stop for an answer that has not reached its worker, without a live wake stream at every stop while work is in flight and once while none is ([wakes-and-turn-end](wakes-and-turn-end.md)), and once for a reply to three asks or more numbered in rising order without its headings ([reply-layout](reply-layout.md)).
The captain's typed message after quiet or away carries no brief and no instruction to show one.
It returns the presence to present once it settles as typed, unless a meeting began or the captain chose otherwise since (`FollowThePresence.messageSettledAsTypedAt`, [settling-a-message](settling-a-message.md)).
The primary says in its own words, in the reply, what the turn changed for the captain and what it needs from him (I-21), and says a failure or blocker in the reply of the turn that meets it; nothing makes it list every open entry.
Every open decision stays before the captain until it is answered on the sitrep page and in `edi sitrep` (I-19).
`edi report`, `POST /api/report`, `TurnReport`, `TurnReportPresenter`, `TurnReports`, the turn report's own `Reply` in `web.report`, `DecisionShowing`, `ReturnBrief`, `ReturnBriefQuery` and `ReturnBriefText` are removed, with everything only they read: the reminder, round and changing-again lines of the decision zone, a worker question's escalation, `ReachesTheCaptain`, and the turn's event mark and report moments on `primary_session`.
`edi turn`, `POST /api/turn` and `turn_item` are removed with the sitrep's done and next sections, and with them the turn's rewording of a task's title, state and projects: `edi sitrep` shows what waits on the captain and what is being built, nothing about the last turn ([captain-report](captain-report.md)).
Migration `V50` drops `unbriefed_absence`, `turn_item` and those `primary_session` columns.
`GET /api/report` renders the sitrep and records the captain's last look when it is shown in a turn the captain typed (`PrimaryHooks.sitrepShown`).

## Why

The captain reads what waits on him on the sitrep page, so a box under each reply and a brief at each return repeated it in a form he no longer read.
A removed behaviour is removed whole, with no setting to bring it back, so nothing keeps the code that drew it alive.
With the box gone, nothing told the primary to record a turn's items, so the sitrep's done and next sections stood empty; on 15 December 2026 the captain answered D187: "Remove them. The command that records turn items, its table and the two sitrep sections go. The sitrep shows what waits on you and what is being built, nothing about the last turn."

## Alternatives rejected

- A setting to switch the box or the brief off - the captain wants them gone, and a setting keeps their code and their tests.
- Keeping the return brief for away only - the captain is away often and does not read it.
- Keeping `edi turn` and `turn_item` for the sitrep's done and next sections - nothing asks the primary to record items any more, and the captain removed both sections in D187.
- Putting back an anchor rule that tells the primary to record its turn's items for the sitrep - the captain wants nothing about the last turn in the sitrep.
- Making the reply name every open entry - the sitrep page holds them, and the captain asked for less text in the chat, not the same list in other words.

## Consequences

- Good: the chat holds the conversation alone, and the sitrep page and `edi sitrep` are the one place the captain reads what waits on him.
- Good: a turn ends without a rendered report, so no stop waits on one and no reply is checked against one; a reply is read only for its headings.
- Good: no command, endpoint or table records a turn's items, so nothing is kept alive for a section the captain does not read.
- Bad: a decision the primary raises reaches a present captain only through its reply and the sitrep page, so a reply that leaves it out leaves him to find it there.
- Bad: what a turn did lives only in its reply; the sitrep cannot show it again later.

## When to revisit

When the captain misses a decision or a failure he would have read in the chat, or asks again to see what the last turn did outside its reply.

## How we got here

- 17/10/2026: slice S8 built the return brief, shown at the captain's first typed message after quiet or away.
- 28/10/2026: the turn report became the chat's attention list, and the overview stayed with the sitrep (EDI-133).
- 13/11/2026: the Stop hook began rendering the turn report from the items the primary recorded with `edi turn` (EDI-269).
- 16/11/2026: the hook began showing the turn report once as its own message, leaving it out when the reply named every item (EDI-292).
- 09/12/2026: the captain had the box and the brief removed, since the sitrep page made them obsolete; this record replaced the turn report's own record and the return brief's part of [presence](presence.md), and overtook a smaller box (EDI-91) and a new stop hook rule (EDI-92) (EDI-385).
- 15/12/2026: the captain answered D187 and had `edi turn`, `POST /api/turn`, `turn_item` and the sitrep's done and next sections removed, since nothing asked for the items any more (EDI-385).
- 23/12/2026: the stop hook began holding a stop once for a reply that lacks its headings (EDI-266).
- 31/12/2026: a typed message began returning the presence to present when it settles and not at its own hook (EDI-538).
