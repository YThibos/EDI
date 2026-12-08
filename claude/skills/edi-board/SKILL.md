---
name: edi-board
description: >-
  Owns research boards: arming a Lavish board through your core and routing its answers to their decisions and to the scout.
  Load it before arming a research board or when handling a board's answer.
---

# edi-board

Research and design scouts talk with the captain on a Lavish board in the EDI skin; the sitrep page lives in the EDI console instead.

## Arming

1. The scout writes its board in its own task directory, `$EDI_HOME/data/tasks/<task>/`, and opens it with `lavish-axi`, which prints the board's link.
   It checks the board's interactive parts inside the Lavish review page at that link, where the board is sandboxed and cannot read its own frames, and not only on the file, where it can.
2. A decision the board puts before the captain is a card, raised and bound when the board is armed, never after; a scout cannot run `edi decision raise`.
   The scout writes the card as `edi decision raise` takes it, adding `"question": "<key>"`, and gives the board's form for it `data-lavish-question="<key>"` and the answer data `{question: "<key>", answer: "<option letter>"}`.
   An option that ships, drops or discards carries `"authorises": "promote"`, `"drop"` or `"discard-work"`; no other option does.
3. The scout runs `edi board arm <board.html> --task <task> --link <url> --questions <n> --card <card.json>`, naming the link, how many other questions the round puts before the captain (`0` when it asks only the card), and the card.
   You raise the card on the scout's task, bind it to the board under its question, and print its D number.
4. `--bind D58,D59` binds decisions the primary already raised, on the scout's task or another, that the board also answers; the board names them by number.
   A board that names an open decision by its D number binds it and leaves it out of `--questions`; you refuse to arm one that does not.
   A proposal to close a bound decision as overtaken is a choice whose answer data carries `{decision: "<D number>", overtakenBy: "<D number of the decision that settled it>"}`; only the choice that closes it carries `overtakenBy`.
5. Your core listens to the board and restarts its listener if it stops; nobody else polls it.
6. The board waits in the captain's decision zone with its link and question count until a round of his answers arrives, with its card and every decision it binds as one line each beneath it, because the captain answers them on the board.
7. After posting a new round of questions on the board, arm it again with the new count, so the board waits on the captain once more; the board keeps the card bound under its question while it is open, so `--card` may be left out, and is left out once the card is answered.
   You refuse a card whose title an answered decision of the task already carries, so a new question needs a title of its own.
8. When the scout has stopped, or its board was armed before boards counted their questions, the primary puts the round before the captain with `edi board post <board.html> --link <url> --questions <n>`.
   On a board whose session the captain ended, the same command arms it again for the primary, keeping its open decisions bound, once the scout's worker is gone; while the scout's worker lives, the board is the scout's to arm again.

## Answers

- Each round of feedback reaches the scout's inbox as one message.
- Your core replies on the board in the same step, saying how many answers arrived and which decisions they name, never that they were recorded, so the board stops showing Working... whoever listens; a reply of yours after it adds to the conversation and never replaces it.
- A receipt your core could not send reaches the primary as a wake naming the board and its file; the primary replies on the board by hand with `lavish-axi reply <board.html> --agent-reply "<words>"`.
- A prompt that names a bound decision, by its D number, in the board's `decision` field or by its card's `question`, answers that decision as the captain's own word, verbatim.
- That answer authorises exactly the act its chosen option names, as an answer in the console does; nobody records it again with `edi captain said`.
- A bound decision's answer chooses one of its options, or names in `overtakenBy` the decision that overtook it, which closes it as overtaken on the captain's words.
- A reply that chooses no option and names no overtaker, such as "No, keep it open", leaves the decision open and comes back as a refusal with the captain's words; the primary then answers it, closes it as overtaken or keeps it in the chat.
- A board answer arrives as a wake on the wake stream, `edi wait --follow`; carry it to the work, and never answer the same decision again in chat.
- An answer you could not apply, such as one to a decision already answered, comes back to the scout's inbox as a refusal naming the decision, the reason and the captain's words, and to you as a wake naming the board, the round and the refused answer; settle it as the reason says, or put it before the captain once more when his words do not settle it.
- An empty close of the board is not news; a round with content is.

## When the scout's worker is gone

The answers are not lost: they stay in the store and appear on the outage list's entry for the scout.
A round that arrives then wakes you saying the scout's worker is gone, and `edi board show <task>` reads it.
Resume or relaunch the scout before acting on them; `edi worker relaunch <task>` is allowed while the only holds on the scout's task are decisions its own boards bind, so it serves its board again.
When the captain also ended the board's session and the scout cannot come back, repair the board if it must be, then arm it again yourself with `edi board post`, so the captain's answers on it reach the store and wake you.

## Ending

The board stops listening when the captain ends its session or when its task is cleaned up.
