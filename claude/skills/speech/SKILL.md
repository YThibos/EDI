---
name: speech
description: >-
  Owns the captain's /speech, which shows speech, switches it on or off, changes how it sounds, or speaks a sample sentence.
  Load it when the captain types /speech, or asks in their own words to switch speech, change its voice, speed, melody, pitch, effect or length, or hear it.
user-invocable: true
---

# speech

Speech reads the primary's finished replies aloud, of the kinds the captain chose; the console's Settings panel holds the same settings in its Speech part.

## Plain `/speech`

1. Run `edi speech show`.
2. Answer with one line in the current personality, then these lines of it verbatim: the switch with the state, the kinds read aloud and not, and the delivery.

## `/speech on` or `/speech off`

1. Run `edi speech on` or `edi speech off`.
2. Answer with one line that names the new switch, from the line it prints.

## `/speech <setting> <value> ...`

1. Run `edi speech set` with the argument as its words, for example `edi speech set speed 1.0 pitch -1`.
2. Answer with one line that names what changed; it holds from the next reply and is kept in the personal configuration.

## `/speech sample`

1. Run `edi speech sample`, with any settings after `sample` passed on, for example `edi speech sample speed 1.1`, which are heard but not kept.
2. Answer with one line: the sample sentence is spoken, or the line it prints when speech is off.

## The argument

- The settings are `voice`, one of the British voices `edi speech show` can name, such as `bf_emma`; `speed`, 0.5 to 2; `melody`, 0 to 3; `pitch`, in semitones from -6 to 6; `effect`, its strength from 0 to 2; `character`, `even`, `circuitry` or `room`; and `longestSpoken`, 100 to 10000 characters of a reply.
- The settled voice is `bf_emma`, speed 0.9, melody 1.7, pitch -2, effect 1.5 in the `room` character, 600 characters; name those values to go back to it.
- Several settings change at once: `/speech voice bf_lily speed 1.0`.
- When `edi speech` refuses the argument, say why in one line, with the range it names; nothing changed.
