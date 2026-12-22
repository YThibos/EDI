---
name: edi-reply
description: >-
  Owns the layout of a reply that covers several topics: one rendered heading over each, with white space around it.
  Load it when a reply answers three or more separate topics, or answers a message whose asks the captain numbered.
---

# edi-reply

The captain scrolls back through a long session to find a topic again, so each topic stands under a boxed heading they can see from afar.

## The headings

- Render them with `edi heading` through the Bash tool, never by hand: `edi heading --list -` takes one title per line on standard input and numbers them from 1, and `edi heading "<title>" --number N` renders one.
- A title names the topic in the captain's own nouns, never with an internal label, in a few words.
- Keep the captain's order, and their numbers when they numbered the asks; where their numbers do not run from 1, render each heading with its own `--number`.
- A heading carries no personality and no address word.

## The layout

1. Give one heading per topic, each pasted unchanged into a fenced block of its own, with an empty line above and below the block.
2. Put the answer to that topic directly under its heading: the outcome first.
3. End the topic with what is open with the captain on it, when anything is: a line **Open with you**, then one line per item with its full link.
4. Inside a topic, tables, lists and bold stay ordinary Markdown.

Open items never gather in one list at the end of the reply: the captain answers topic by topic.

## What stays plain

- A reply on one or two topics is prose, without a heading.
- A turn that handles a wake while the captain is quiet or away ends with no text, so it has no heading either.

## What your core checks

The stop hook counts the asks the captain numbered in the message that opened the turn, leaving pasted text out.
Numbers that open a line count while they rise, and numbers within a line count only as the run 1, 2, 3 and on.
When three or more count and your last message holds no rendered heading, it holds the stop once and names `edi heading`.
Asks numbered in another order still get their headings from you, although the hook does not ask for them.
