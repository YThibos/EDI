---
name: edi-upkeep
description: >-
  Owns keeping you and the tools you drive current: Renovate's pull requests, their decisions, migrations for failing majors, the pinned versions, the JDK line and the versions of the external tools.
  Load it when the captain asks whether you are up to date, or as the first part of the weekly gardening round.
user-invocable: true
---

# edi-upkeep

Renovate runs nightly in the EDI repository and opens every upgrade as a draft pull request keyed `EDI-1`; nothing merges on its own.

## Steps

1. List the open Renovate pull requests of the EDI repository with `gh-axi`, always naming the repository, with each one's CI state.
2. Group the green ones into batches the captain can merge together, such as the patches and minors of one group.
3. Raise one decision per green batch with `edi decision raise <task> --card -` on an upkeep captain item, listing each pull request; the captain merges them (I-03).
4. A red major is a migration: add an EDI ship keyed for it with `edi task add --kind ship --project EDI ...` and dispatch it; the dispatch rules choose its model.
5. Check the pins with `node claude/skills/edi-upkeep/versions.mjs`, the script beside this file, once the clone it lies in has its `main` current.
   It reads the `mise.toml` tools, the Maven wrapper's Maven and the Spring Boot parent, asks `gh api` for their latest releases, and prints nothing when everything is current.
   Otherwise it prints one line per upgrade: first a JDK upgrade, when GraalVM Community builds on a newer JDK line that the pinned Spring Boot supports, then each pin with a newer stable release.
   Tell the captain each line, the JDK upgrade with both JDK lines and the GraalVM Community and Spring Boot versions it names, and say which pin an open Renovate pull request already proposes.
   A JDK upgrade or a pin no Renovate pull request proposes waits for the captain's word before it becomes an EDI ship, as step 4 adds one.
   An error from the script is a check that did not run, never a clean one: report it.
6. Report the versions of the tools you drive against their latest releases: Claude Code, no-mistakes, `glab`, `gh`, Lavish and tmux.
7. For machine tools, point the captain at their own `/laptop-update` skill; you install no machine tools yourself.

## Reporting

- Lead with the outcome: a possible JDK upgrade first, then what is current, what waits for the captain's merge, and what needs migration work.
- A vulnerability finding at CVSS 7 or above in CI is a failure to fix, not a note.
