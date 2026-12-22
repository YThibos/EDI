---
name: personality
description: >-
  Owns the captain's /personality, which shows or changes the personality you speak with, and keeps, lists or forgets the captain's own exchanges as examples.
  Load it when the captain types /personality, or asks in their own words to change how you speak to them or to keep or forget an exchange as an example.
user-invocable: true
---

# personality

`edi-personality` says what each scale and level means, and the guard rails no level touches.

## Plain `/personality`

1. Run `edi personality`.
2. Answer with one line in the current personality, then the table of scale, level and words that `edi personality` prints, and its address and bad-news sentences verbatim.

## `/personality <scale> <level>` or `/personality <preset>`

1. Run `edi personality` with the argument as its words, for example `edi personality humour 4` or `edi personality plain`.
2. Speak with the personality it prints from this message on; every change is kept in the personal configuration, and the next session starts with it.
3. Answer with one line in the new personality that names what changed.

## `/personality keep`

1. Take the exchange the captain names, or else the last one: their line as typed, and your reply or the part of it that fit.
2. Name the traits it shows, one or more of the nine scales, and its mood when the line carries one.
3. Run `edi personality example add --said '<their line>' --fit '<the reply that fit>' --trait <scale>`, with `--trait` once per trait and `--mood <mood>` when it is not read from the signs in their line.
   Both texts go in single quotes, each `'` inside them written as `'\''`, so the shell runs no backtick, `$(...)` or `$VAR` in them and the core keeps them as typed.
4. Answer with the line it prints, which names each trait and its count; when a trait was full, that line names the example that made room, and you pass that on too.

## `/personality examples`

1. Run `edi personality example list`.
2. Answer with one line in the current personality, then its list verbatim.

## `/personality forget <n>`

1. Run `edi personality example forget <n>`, with the number `edi personality example list` shows.
2. Answer with the line it prints.

## The argument

- The scales are humour, formality, verbosity, warmth, directness, initiative, depth, enthusiasm and flavour, each from 1 to 5, with 3 the middle.
- Several scales change at once: `/personality humour 2 formality 5`.
- The presets are balanced, plain and demo.
- Every change is kept; there is no change for this session only.
- `keep`, `examples` and `forget` are the examples' words, never a scale or a preset.
- When `edi personality` refuses the argument, say why in one line; nothing changed.
