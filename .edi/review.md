# Review rules

EDI's reviewer judges every validation of this project against the sections below whose heading matches a changed path.
A heading is a comma-separated list of path globs, each in backticks, or `Everywhere` for every change.
Text before the first section, such as this, applies nowhere.

## Everywhere

docs/decisions/ owns the why of every architecture and design decision, one current record per decision in a file named by its topic: a changed decision rewrites its record and adds a dated line to its How we got here, and the captain's answers, preferences and operating rules are never records.
docs/verification/ owns live evidence about the external tools EDI drives, each file stating the tool version it was verified on.
README.md owns what EDI is and how to build it.
Code carries no explanatory comments; a decision record names the classes it governs instead.
Tracked files never hold anything about a particular person, employer or machine.
Flag a change that trades quality for speed or cost, such as a shortcut, a "good enough for now" or a workaround kept for convenience.
Flag configuration that is dead or off by default and kept just in case.
Flag legacy, deprecated or "formerly" code or prose: before 1.0.0 nothing is kept for an older shape, and no prose says what a thing used to be; a decision record's How we got here is the one exception.
Flag a `-SNAPSHOT` dependency in work bound for a push; a reactor's own version is the one exception.
Flag a version pinned or capped by a rule, such as a ceiling, an exclusion or an upper bound that holds a dependency back.

## `docs/decisions/**`

A record holds one architecture or design decision as it stands now, in a file named by its topic slug, with no number and no hand-maintained index.
Flag a record that holds a preference, an answer or an operating rule rather than a decision, a changed decision without a dated How we got here line, or a new record for a decision an existing record already covers.

## `**/*.java`

Code carries no explanatory comments; only licence headers, suppression justifications and TODO or FIXME lines that carry an EDI key are allowed.

## `**/*.java`, `**/*.ts`, `**/*.mts`

Flag a method that is long or does more than one thing, or one that mixes levels of abstraction.
Flag a public method that does not read as a table of contents, a sequence of named steps with the detail in the methods below.
Flag a private helper placed above a caller, or out of the order in which the callers first use the helpers, so that the file does not read depth-first from top to bottom.
Flag a mapping that has business meaning and is left inline instead of extracted into a well-named method, even when it is one line.
