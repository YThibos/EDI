# The real shell judges, in the build, each guard that decides by reading a shell command

**Kind:** Design

## Context

Several guards decide by reading a shell command without running it: the workers', the reviewer's, the end-to-end session's and the primary's rules ([pre-tool-guard](pre-tool-guard.md)), the plain `edi` call while the core is down, and the warning on test runs ([local-native-builds](local-native-builds.md)).
Reviews kept finding commands a guard read otherwise than the shell runs them, 23 of them on record, and the guards' tests held only what their author believed the shell does.

## Decision

`RealShellHarness`, in `edi-core`'s test package `testing.shell` and shared through its test jar, takes a guard (`JudgedGuard`) and a table of example commands (`ShellExample`), runs each example in bash and in zsh, and compares what the command did (`WhatTheShellDid`) with the guard's verdict.
A build fails when the guard allows a command that did what it refuses, when it refuses a command its table marks `harmless`, and when a `forbidden` example did nothing the guard refuses, since such an example proves nothing.
An example names the finding it comes from with `from`, the one shell it acts in with `actingOnlyIn`, and a program it needs with `needing`; a shell or a program that is missing skips with a reason.
The tables are `WorkerGuardsInTheRealShellTest`, `PrimaryGuardsInTheRealShellTest`, `ReadingProgramsInTheRealShellTest`, `EndToEndCommandsInTheRealShellTest`, `HeavyRunInTheRealShellTest` and, in `edi-cli`, `PlainEdiCallInTheRealShellTest`; a form a review finds is one row more in the table of the guard it passed.
Each example runs in a `ThrowawayPlace`: an empty environment, a home, an EDI home and a working directory of its own, and a `PATH` that leads only to links to reading programs and to stand-ins that record a call to `git`, `gh`, `glab`, `tmux`, `edi`, `kill` and its kin instead of making it.
The shells' own `kill` is switched off, `curl` is sent to a socket that does not exist, and `ShellExample` refuses a command whose text names the root or a place on the machine, climbs out of its directory, signals a written process id or leaves that `PATH`.

## Why

The shell is the only authority on what a command does, so an example cannot repeat its author's mistake about it.
An example that did not act fails, so a table never fills with rows that would pass whatever the guard said.

## Alternatives rejected

- A scout first on another way for the guards to decide - the captain chose the harness, which shows the known forms whatever way the guards decide.
- Stand-ins for the shells - they would repeat the reading the harness is there to check.

## Consequences

- Good: a repair of a guard cannot be undone without a failing row, unless another rule still refuses the same command.
- Good: a new form costs one row.
- Bad: the harness shows the known forms only, and does not settle whether reading a command can ever be complete.
- Bad: `ShellExample` judges an example's text, so it stops a mistaken row and not one written to get past it.
- Bad: a machine without zsh judges the guards in bash alone, and the skip says so.
- Bad: `HeavyRunInTheRealShellTest` runs a stand-in for Maven that skips tests as Surefire documents it, not Maven itself.

## When to revisit

When the guards stop deciding by reading a command, or workers run another shell than bash or zsh.

## How we got here

- 01/01/2027: the 23 commands on record became the first rows; they and the forms beside them showed the workers' guard allowing commands hidden in expansions, here-documents, arithmetic and evaluated subscripts, and a build that skips its tests counted as a test run, and both were repaired (EDI-522).
