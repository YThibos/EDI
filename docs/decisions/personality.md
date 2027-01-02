# EDI speaks with a personality of nine scales the captain sets, and formality alone governs the address word

**Kind:** Design

## Context

The voice had one adjustable part, the address word, and a rule to use it at least once in every message.
That rule set a floor and no ceiling or placement, so the primary opened every message with the address word, which the captain found too formal and repetitive.
The captain asked for TARS-style scales and ruled out honesty as one: "You need to be honest 100% all the time, just as I am with you."
A level is only felt when it has words of its own that set it apart from its neighbours.
The harness stays person-agnostic ([machine-and-person-specifics](machine-and-person-specifics.md)), the anchor stays within 10,000 bytes (I-35), the port inventory stays as it is ([ports-and-architecture-rules](ports-and-architecture-rules.md)), and every command the captain types is a skill of its name ([primary-anchor-and-skills](primary-anchor-and-skills.md)).

## Decision

EDI speaks with a personality of nine scales from 1 to 5, with 3 the sound middle of every scale: humour, formality, verbosity, warmth, directness, initiative, depth, enthusiasm and flavour.
Each scale owns one part of a message, and each of its levels has its words, one example and a line on what the example changes against level 3 (`Scale.description()`, `ScaleDescription`, `LevelDescription`), held once in the domain; every example tells the same invented news with the other scales at 3 and marks between ⟦ and ⟧ what differs from the example at 3, and `GET /api/personality` serves them as `PersonalityView.scales` for the console's personality page.
Humour is set one step lower than its name suggests: 2 is an average person's humour, 3 is fairly humorous, an emoticon comes now and then from 2 and a small piece of ASCII art every now and then from 4, never with bad news, and 5 is deliberately too much; a joke of the captain's is answered in kind at every level, and wit never sits inside a fact, a number or a decision.
The `edi-personality:` section of `config/personal.yaml` holds them, with a `demo:` override that applies on top while a demo holds ([presence](presence.md)); `PersonalConfiguration` reads it through `PersonalitySection` into `CaptainsPersonality`, matches scale names case-insensitively, and refuses a level outside 1-5, a scale it does not know or a scale written twice; the refusal of a level names the range and the hand edit that repairs it: write a level from 1 to 5, or remove the levels from the section, keeping its examples, to start from Balanced.
A scale the section leaves out takes its Balanced level, and a missing `demo:` override is formality 4, humour 3, verbosity 3 and flavour 4.
Without the section EDI speaks Balanced (3 on every scale) and offers the Balanced, Plain (humour 1, formality 3, verbosity 2, warmth 2, directness 4, initiative 2, depth 3, enthusiasm 1, flavour 1) and Demo (humour 3, formality 4, verbosity 3, warmth 3, directness 3, initiative 3, depth 3, enthusiasm 3, flavour 4) presets (`Preset`) in the session, each with one sample message.
Formality alone governs the address word (`Addressing`): the chance of using it in a message is `1 - (1 - 0.6 × (formality - 1)/4)^weight`, with the weights bad news 4, a decision needed 3, the session's first message 3, good news 1, a status report 0.7 and nothing to report 0.5 (`MessageContext`), told as never, rarely, sometimes, usually or almost always (`Likelihood`); it never reaches every statement, and formality 1 never uses it.
At formality 5 the word opens the message or a later sentence; at 2-4 it may also be a closing tag, preferred at 2 (`AddressPlacement`); EDI uses the address word only, never the captain's name.
Bad news runs on a fixed rail, not a setting: `Personality.forBadNews()` sets humour and enthusiasm to 1, flavour to at most 2, directness to at least 4 and verbosity to at least 2.
The session-start digest ([primary-startup-context](primary-startup-context.md)) states the personality as one sentence per scale with its level's words and example and no number, then the address line and one bad-news sentence that gives the words of the levels `Personality.forBadNews()` lands on, within 2,200 characters at every preset, 2,300 while none is chosen and the presets are offered, and 2,800 at the longest combination of levels, from these domain rules (`PersonalityText`), so the primary has its character from session start; `edi personality` prints the same sentences and a table of scale, level and words for `/personality`.
Bad news is a worker or check that failed and will not recover alone, a blocker that needs the captain, lost or discarded work, a security finding, a usage limit or a missed deadline, and never a status report; the plain register applies to the sentences that carry it only, and the replies after it keep the levels.
`/personality` is the `personality` skill, which runs `edi personality` with a preset or scales and levels (`PersonalityCommand`, `ChangePersonality`, `PersonalityController`); the core is the one writer of the section, rewrites only it and keeps the rest of the file as written, and every change is kept: there is no change for one session only.
The console's sitrep page offers the same change: the header's Settings latch opens the settings panel, whose first part is `PersonalityDesk` ([console](console.md)), the Balanced, Plain and Demo presets above nine sliders from 1 to 5, which reads `GET /api/personality` as a `PersonalityView` (the address word, whether a personality is chosen, whether a demo holds, the captain's own levels, the presets and the scales' words and examples), takes whether a demo holds from the sitrep's presence, which the page reads again after every presence change, and keeps the levels through `ChangePersonality`, the path `edi personality` takes; `PersonalityController` admits the captain's console session there as it admits the primary, and serves the same path as text to the command.
Beside the sliders a sample message (`sample-message.ts`) tells the EDI-25 board's invented good or bad news at the chosen levels, restating the bad-news rail and the address-word curve for the sample only, and names each level the rail moves.
The `edi-personality` skill beside `edi-voice` holds the words of each level, how the scales combine and which rule wins when they meet, the character's tone in its own words, the guard rails and the presets, the anchor's Voice section keeps the register, and `edi-voice` the translation of internal labels ([captain-facing-voice](captain-facing-voice.md)).
The anchor's Character section counts the scales and names the honesty no scale touches, `edi-personality` names the scales, and the anchor's voice rules defer to the personality.
A reminder of the speaking levels in words, the address word's use and the reach of bad news rides on each message the captain types as the chain's third note (`PersonalityReminder`, `MessageNotePlace.REMINDER`), so the levels stay in reach of the reply they shape however long the session runs; it holds within 900 characters for every personality, answers the demo's levels while a demo holds, and stays silent on a background job's notice, a subagent's report, another session's message, Claude Code's continuation after a usage limit and EDI's operational notes.
When the personal configuration cannot be read, the reminder names the refusal and tells the primary to tell the captain and speak at the middle of every scale until it is repaired, so the other notes of the chain, the spark among them, still reach the primary.
The chain's second note reads the captain's mood from the signs in the words they type (`Mood`, `MoodNote`, `MessageNotePlace.MOOD`): a winking, laughing, smiling, cheeky, heart, frowning, crying, thinking, flat, astonished or angry emoticon or face emoji, a shrug, `/joke`, `/j` or `/jk` for a joke and `/s` for sarcasm each carry a mood, and the note names it and how it is answered, a joke in kind at every humour level wherever it fits in the reply, while the outcome, consequence and decision keep their order and stay exact.
Only the captain's own words are read: pasted blocks, fenced and inline code, quoted lines, which open with `>` unless with an emoticon such as `>:(`, links, background notices, a subagent's report, another session's message, Claude Code's continuation after a usage limit and EDI's operational notes carry no mood, an emoticon counts only as a whole word, or without the bracket that closes a remark such as `(not sure :/)` when the word is no sign as it stands, a mark only as the first or the last word of a line as typed, inline code and links included, or in brackets, and a face emoji only in a word without a slash, so code such as `for (;;)`, paths such as `src/j` and a switch such as `rmdir /s /q` stay silent; a mark outranks an emoticon, otherwise the last sign sets the mood, and the mood holds for its own message only.
`edi-personality` holds the same catalogue, so the primary's own emoticons carry the same meanings, and no skill takes the name of a mark.
The captain's own exchanges that landed well are kept as examples in the section's `examples:` list, each with the captain's line, the reply that fit, the traits it shows, its mood and the day it was kept (`CaptainsExample`, `CaptainsExamples`, `PersonalityExamples`); the primary adds one without asking when the captain praises a reply, `/personality keep`, `examples` and `forget` reach them through `edi personality example add`, `list` and `forget` (`KeepExamples`, `ExampleQuery`, `CaptainsExampleController`), and every addition, replacement or removal answers the line the primary passes on, naming each trait and its count.
Each trait keeps at most 20 examples, the oldest of a full trait making room, a change of levels keeps them, and a section that holds only examples chooses no personality.
The chain's fourth note (`CaptainsExampleNote`, `MessageNotePlace.EXAMPLE`) shows one of them as a register to match, never a line to repeat: on a message with a mood an example of that mood, otherwise one on every eighth message the captain types, taking the traits and their examples in turn by the count of the typed messages of the session, so nothing more is stored and the choice is deterministic.
The chain belongs to the primary's hook alone: a worker's and a reviewer's prompt never reach it (`HookControllerTest`).
The captain report, boards, decision cards, worker statuses and everything others read carry no personality, which `ArchitectureRulesTest` holds and a canary acceptance test under I-38 pins over every brief, pipeline intent, steer, status, board and decision card; notifications stay plain, and the console greeting keeps the address word.
The mood reaches one thing outside the primary's own words, the face behind the terminal, and only as the expression that answers it: `AnswerToTheMood` turns the mood into an `Expression`, `ShowTheMessageRead` in `application.primary`, which the rule lets read the personality, hands that expression to the visor, and the visor knows neither the mood nor the message ([core-lifecycle](core-lifecycle.md)).
The register is inspired by EDI of the Mass Effect games, by BioWare, whom the README and `edi-personality` credit without quoting a line of the games.

## Why

The captain chooses how EDI sounds without a code change, and the address word appears where the context weighs instead of at the start of every message.
A digest read once at session start fades in a long session, and a reminder of about 240 tokens on each message the captain types costs 2.6k tokens in a median session and 14.9k in the longest, and keeps the voice in reach of every reply.
Keeping the rules for the address word and the bad-news rail in the domain makes them tested rules the digest states, rather than prose the model may drift from.
Five levels each with its words and an example on one shared news let the captain and the primary tell neighbouring levels apart, and a single source in the domain lets the core and the console show the same words and examples.
The repository keeps the meaning of each level and no captain's numbers, which live in the EDI home.
An exchange of the captain's own that landed well shows the register that works better than any description of a level, and keeping it in the personal configuration keeps every real exchange out of the repository.

## Alternatives rejected

- An address-frequency scale beside formality - the captain asked to collapse them, since where the word goes, how often and the context weight are tied.
- A curve that reaches every statement at the highest formality - it would bring back the repetition the captain named.
- More levels per scale, described at a few of them - a level between two descriptions cannot be told from its neighbours.
- A scenario of its own per scale, or five whole replies per level, as the examples - one shared news with one part per scale shows which part of a sentence changes.
- Lines of the game's dialogue as a style reference in the repository - they are someone else's published work and the repository is public.
- A `/personality ... for now` change that lasts one session - the captain chose to keep every change.
- Examples added only on the captain's word, 20 in all - the captain chose plenty per trait, added by the primary on praise and told every time.
- A random pick of the example to show, or a counter of its own - the count of the captain's typed messages the core already keeps gives a turn that tests can pin.
- Bad news as a setting - the captain chose a fixed rail.
- The personality in the sitrep document - `ArchitectureRulesTest` keeps the personality packages out of everything others read, the sitrep among them, and the desk needs the levels only while it is open.
- The sample message composed in the core - the sliders would wait on a request at every step, for a sample that carries no rule of its own.
- An output style of its own, or a `CLAUDE.md` in the EDI home - the captain ruled both out; the anchor and the skills are the primary's only instructions, and the `edi-primary` style only carries the anchor ([primary-startup-context](primary-startup-context.md)).
- A new port for the personal configuration - application services already read `PersonalConfiguration`, so the port inventory stays as it is.

## Consequences

- Good: the address word no longer opens every message, and the captain tunes humour, formality and the rest in one command.
- Good: honesty, the bad-news rail and the plain artefacts hold at every level.
- Bad: nine scales are a lot to tune; the presets and the samples in `edi-personality` carry a new captain until they choose.
- Bad: the personality is per machine, like the rest of the EDI home, so a captain with two machines sets it on each.
- Bad: the console's sample restates the bad-news rail and the address-word curve, so a change to either in `Personality` or `Addressing` is made in `sample-message.ts` too.

## When to revisit

When the captain asks to collapse scales, a new preset ships, or the anchor nears its budget.

## How we got here

- 23/10/2026: scout EDI-25 settled the scales, the address-word curve and the bad-news rail with the captain over three board rounds, and EDI-31 replaced the fixed voice with them.
- 27/10/2026: the console's sitrep page gained the personality desk, modelled on the EDI-25 board's mixing desk (EDI-98).
- 27/10/2026: the register moved from `edi-voice` into the anchor's Voice section (EDI-82).
- 16/11/2026: the anchor reaches the primary as the `edi-primary` output style, which carries only the anchor, so the ruling against an output style reads as one with instructions of its own, as the captain confirmed (EDI-268).
- 25/11/2026: the anchor became an index of rule numbers, so its Character section counts the nine scales and `edi-personality` names them (EDI-83).
- 16/12/2026: scout EDI-410 settled with the captain that the scales run from 1 to 5 with 3 the middle, each level with its words and one example held in the domain, humour one step lower with emoticons from 2 and ASCII art from 4, the address-word curve and the bad-news rail on the new range, and the register credited to its inspiration; its first slice made the change.
- 16/12/2026: the digest states the levels as sentences with their words and examples, `edi personality` adds a table of scale, level and words, and bad news has a definition and a reach (EDI-410, slice S3).
- 16/12/2026: EDI-410's fourth slice added the reminder on each message of the captain's as the chain's third note and pinned by a canary test that no worker, reviewer, brief, steer, status, board or card carries the personality.
- 21/12/2026: EDI-410's fifth slice added the captain's mood, read from the signs in their own typed words, as the chain's second note, with its catalogue in `edi-personality`.
- 21/12/2026: EDI-410's sixth slice kept the captain's own exchanges as examples in the personal configuration, at most 20 per trait, added on the captain's praise and always told, and shown now and then as the chain's fourth note.
- 29/12/2026: the personality desk became the first part of the console's one settings panel, opened by the Settings latch, unchanged in what it does (EDI-466).
- 30/12/2026: the reminder and the mood stay silent on a subagent's report, another session's message and Claude Code's continuation after a usage limit, which are not messages the captain typed (EDI-510).
- 30/12/2026: the reminder and the mood stay silent on a prompt a scheduled task submits, or whose source the core cannot tell (EDI-526).
- 02/01/2027: the mood of a typed message also chooses the expression of the face behind the terminal (EDI-562).
