# A reply is spoken as its prose, one short line for each kind of block only on screen, and ends after about 600 characters

**Kind:** Design

## Context

EDI speaks its finished replies aloud, and nothing said leaves the machine (EDI-418).
A reply is written for the screen: it carries boxed topic headings, fenced code and commands, diffs, tables, links, paths, emphasis and list marks, and now and then an emoticon or emoji.
Read as written, a block of code or an address is noise, and a long reply keeps the captain listening long after the outcome, which the reply rules put first.
The speech engine reads about 19 characters a second at speed 1.0, so 600 characters take about 30 seconds and somewhat more at the settled speed of 0.9.

## Decision

`SpokenReply.of` in the domain turns a reply's text into the words spoken, with these rules.

| In the reply | Spoken as |
|---|---|
| A fenced block of code, commands or configuration | "The code is on screen." |
| A fenced block that is a diff, by its language, a hunk header or a `diff --git` line | "The diff is on screen." |
| A Markdown table | "The table is on screen." |
| The same one of these three lines again straight after itself | nothing more |
| A boxed topic heading as `HeadingFrame` draws it, fenced or not | its title in sentence case, without its number |
| A link or an image | its text |
| A bare address | "the link on screen" |
| A path, from a root, with two separators or ending in a file name | "the path on screen" |
| Inline code | its words when they are one to three plain words or numbers, "the link on screen" or "the path on screen" when it is one, otherwise "the name on screen" |
| Emphasis, list, task, quote and heading marks, and rules | dropped, the words kept |
| Emoticons, emoji and other symbols | dropped |
| A fenced drawing: a block with no language or a plain-text one, and no diff, that holds no letter or digit, or more lines mostly of marks than lines mostly of letters and digits, box-drawing characters counting as marks and brackets, semicolons and commas counting as neither | dropped |

Each line that does not end on a mark of its own ends as a sentence.
When the words run past `LongestSpoken`, the captain's `speech.longestSpoken` from 100 to 10,000 characters and 600 when it is not set ([speech](speech.md)), they end at the last sentence end within it, or at the last whole word when no sentence ends there, and "The rest is on screen." follows.
A reply with no words left, such as an empty one or one of tool calls only, is spoken as nothing (`SpokenReply.isSilent`).

## Why

The captain chose D.1 on the research board of EDI-418: the prose carries the outcome, a short line tells the ear that something waits on screen without reading it, and the cut keeps a turn to about 40 seconds.

## Alternatives rejected

- Silence for a removed block (D.2) - the captain hears a gap and does not know the screen holds more.
- A short tone for a removed block, and only the first paragraph (D.3) - a tone means nothing without learning it, and a first paragraph can be one line or twenty.

## Consequences

- Good: the outcome of every reply is heard, and code, addresses and paths are never spelt out.
- Good: the rules are pure domain code, tested over invented replies of the shapes the primary writes.
- Bad: a word with one slash, such as a branch name, is read with its slash, and a hand-drawn box around a single line of words, or an unlabelled block of one short line mostly of marks such as a regular expression, is dropped as a drawing.

## When to revisit

When the primary writes a new kind of block, or the captain finds a reply heard too long, too short or with noise in it.

## How we got here

- 23/12/2026: the captain chose D.1 on the research board of EDI-418, and `SpokenReply` carried it into the domain (EDI-462).
- 29/12/2026: the cut became a speech setting, `speech.longestSpoken`, from 100 to 3000 characters with 600 the settled value (EDI-466).
- 29/12/2026: the longest spoken length runs up to 10,000 characters, so a long reply can be heard to its end (EDI-490).
