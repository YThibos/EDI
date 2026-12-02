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

## `docs/decisions/**`

A record holds one architecture or design decision as it stands now, in a file named by its topic slug, with no number and no hand-maintained index.
Flag a record that holds a preference, an answer or an operating rule rather than a decision, a changed decision without a dated How we got here line, or a new record for a decision an existing record already covers.

## `**/*.java`

Code carries no explanatory comments; only licence headers, suppression justifications and TODO or FIXME lines that carry an EDI key are allowed.
