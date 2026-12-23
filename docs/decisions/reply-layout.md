# A reply on several topics stands under headings the core renders, and the stop hook asks once for the ones that are missing

**Kind:** Design

## Context

The captain sends several asks in one message and scrolls back through a long session to find a topic again.
On 12 November 2026 he asked for clear, big headings in ASCII style with plenty of white space between topics, liked the boxed headings the primary then drew by hand, and asked for them to be built in instead of remembered.
Drawn by hand, the width, the capitals and the spacing varied from reply to reply, and a line in his memory did not keep the primary from leaving them out the next day.
The terminal renders Markdown, so a box survives only inside a fenced block.
Claude Code hands the Stop hook the turn's last message as `last_assistant_message`.

## Decision

`edi heading "<title>"` prints one boxed heading and `edi heading --list -` one per line of its standard input, numbered from 1 with an empty line between the boxes; `--number` gives a single heading the captain's own number.
The core renders them from `POST /api/headings` (`HeadingController`, `TopicHeadingsPresenter`): double-line characters, the title in capitals, and 62 columns inside the frame (`HeadingFrame`), the size of the headings the captain liked.
A title too long for its row wraps under its own first word, a word longer than a row is split, and a character that could be wider than one column is replaced as in the captain report ([captain-report](captain-report.md)), so the frame always closes.
The `edi-reply` skill owns the layout: one heading per topic in the captain's order and with his numbers, each in a fenced block of its own, its answer directly under it and the items open with him at the bottom of the topic they belong to, each with its full link, for three topics or more or for asks he numbered.
`TurnEnd.of` holds the primary's stop with `LAYS_OUT_THE_REPLY` when the captain typed the message that opened the turn, that message numbers three asks or more in rising order, and the turn's last message holds no heading as `HeadingFrame` draws it ([wakes-and-turn-end](wakes-and-turn-end.md)).
`NumberedAsks` reads the numbers followed by a full stop or a closing bracket, and leaves pasted text out.
Numbers that open a line, indented or not, count when each is higher than the last one counted, whatever they start from, so "2. / 3. / 5." is three asks.
Numbers anywhere, within a line included, count only as the run 1, 2, 3 and on, so a number in prose does not hold a reply by mistake.
The higher of the two counts is the number of asks.
Only the turn's first stop is judged on its headings, before the other reasons to hold it, so the stop is held for them once and needs nothing stored.
Each hold fires `hook.reply-without-headings` ([rule-firings](rule-firings.md)).

## Why

A heading the core renders is the same every time, and a hook that reads the reply keeps the layout when the primary forgets the skill.
Numbered asks are the one sign of several topics that code can read without guessing, so the hook judges those and leaves the other cases to the skill.
Asks numbered out of order are rare, while a reply held by mistake costs the captain a turn, so the count errs towards letting a reply through.
Judging the first stop alone keeps a primary that disagrees from being held in a loop, and a later stop of the same turn often ends on a message about the wake stream, not on the reply.
The captain answers topic by topic, so an open item stands where he reads about it.

## Alternatives rejected

- A closing "OPEN WITH YOU" heading over every open item, with an option of `edi heading` to render it - the backlog item asked for it, and the captain later wanted each item at the bottom of its own topic.
- The line in the captain's memory alone - the primary left the headings out again the day after it was written.
- A hook that recognises any box - a hand-drawn box would pass, and its width and spacing are what varied.
- Counting topics the captain did not number - nothing but a model could tell, and a wrong hold makes the primary repeat a reply.
- Counting the distinct numbers that open a line, in any order - one ask numbered 5 with sub-items 1 and 2 would count as three and hold a reply by mistake.
- Sizing the heading to the pane - a heading is found by its shape, so it looks the same in every reply.
- Reading the whole turn from the transcript - Claude Code may write the last message there only after the hook ran, and the hook already carries it.

## Consequences

- Good: every heading has the same width, capitals and spacing, and a reply to three asks whose numbers open a line and rise cannot leave them out in silence.
- Bad: a reply to asks numbered out of order can leave its headings out without being held, so there only the skill asks for them.
- Bad: a reply given before the turn's last tool call is not seen, so a turn that ends on a short closing message is held once although its headings were shown.
- Bad: a pane narrower than 66 columns breaks the frame.

## When to revisit

When `hook.reply-without-headings` fires on replies that had their headings, or the captain numbers his asks in another form.

## How we got here

- 12/11/2026: the captain asked for big headings between topics, liked the boxed ones, and had them put on the backlog instead of kept as a remembered rule (EDI-266).
- 16/11/2026: the captain moved the open items from the end of the reply to their topics: "put the OPEN WITH YOU items close to the topic they belong, at the bottom of it" (EDI-266).
- 23/12/2026: `edi heading`, the `edi-reply` skill and the stop hook's check were built; the turn report the backlog item had closing the reply was gone since [chat-and-sitrep](chat-and-sitrep.md) (EDI-266).
