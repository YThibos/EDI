# One core runs per home, started by edi up, stopped by edi down, and replaced by edi update once the old one lets go

**Kind:** Design

## Context

`edi up` builds nothing: it starts the installed native core when it is not running and then the primary session in the captain's own tmux; exactly one core runs per home.
A worker keeps running in its own tmux window while the core is down, and a restart is a non-event (I-23).
The native build needs the GraalVM the checkout pins, while a shell outside the checkout carries the machine's own Java.
A stopping core stops answering at once but keeps its lock while in-flight requests and scheduled rounds finish, and the primary always holds an `edi wait` open for up to 25 seconds.
A process inherits the working directory of whatever started it, so a core restarted from a shell inside a project's checkout on a mounted filesystem stood in that checkout for hours, where it pinned the mount and would have kept the checkout from being moved; Java itself has no way to change a process's working directory.

## Decision

The core works in its home from the moment it starts, wherever it was started from: `EdiCoreApplication.main` registers `MoveIntoTheHome`, which, once the environment is prepared and before any bean, reads `edi.home`, makes it absolute and keeps that value for the rest of the start, creates the home for its owner alone when it is missing, and moves the process into it through a `chdir` downcall of the Foreign Function and Memory API (JEP 454, `OwnWorkingDirectory`); a core that cannot move refuses to start.
Only `main` moves, and not while Spring's ahead-of-time processing runs it to build the native image, so neither a test's Spring context nor the build moves its JVM or creates a home.
The native image of the core is built with `-H:+ForeignAPISupport`, unlocked as the experimental Native Image option it still is, `--enable-native-access=ALL-UNNAMED`, and the `chdir` downcall registered in a `reachability-metadata.json` of its own, beside the one Spring's ahead-of-time processing writes for the core and would otherwise replace.
Every child the core starts is given its working directory explicitly.
`edi health` reads the core's working directory from `/proc/<pid>/cwd`, for the process `state/core.pid` records, and names it when it is not the home, so a core started before it moved itself is seen; the core stays healthy, and it moves home when it restarts.
`CoreInstanceLock` takes an exclusive lock on `state/core.pid` and writes the core's process id before the store or the token is touched, so a second core on the same home fails to start, naming the file.
`edi up` starts `edi-core` detached with `setsid -f`, its output appended to `state/logs/core.log`, waits up to a minute for its health, asks for the primary's launch ([primary-startup-context](primary-startup-context.md)) and opens a tmux session of that name in the EDI home running `claude` named after the tmux session with `--name`, with no prompt submitted, so it waits for the captain to type, and sets `set-titles` on and `set-titles-string` to `#S` for that session only before any client attaches, so the terminal's title is the session name from the first attach (`PrimaryWindow`, [opening-turn](opening-turn.md)); `--core-only` stops after the core, and `--no-board` starts the session without opening the console's sitrep page ([console](console.md)).
tmux sends the title only when it changes, so a title that never arrived or that something replaced is not sent again; the primary's `session-start` and `user-prompt-submit` hooks therefore send it again, as an OSC 2 sequence wrapped in tmux's passthrough, written to the primary pane's terminal so tmux hands it on to the outer terminal (`TmuxPane.carrySessionNameAsTerminalTitle`, called from `HookCommand`).
The step sets `allow-passthrough` on for that pane only, sends nothing when the session does not run inside tmux or the hook is a worker's, and never fails the hook; WezTerm drops the first OSC 0 title of every ConPTY pane, so the step uses OSC 2, which that drop does not touch; it covers a session resumed with `edi up --resume` and one joined with `switch-client`, because it runs wherever the primary's hooks run.
`edi down` asks the core to stop: `StopTheCore` refuses while workers run, or with `--force-stop-workers` needs the captain's word on the home and stops each recorded worker ([captains-word](captains-word.md)); a stopping core takes no new work but lets a running round finish.
A core counts as stopped once it has let go of `state/core.pid`: `CorePidFile.isHeld` tries the same lock, and `LocalCore.awaitItsStop` waits for it for at most 90 seconds, naming the process and file when it runs out.
`edi update` refuses a checkout that is not a clean clone, pulls fast-forward only, and runs `ops/install.sh`, which installs the build CI made and tested for the commit when there is one it can verify and start ([ci-build-hand-out](ci-build-hand-out.md)); otherwise it says why, refuses when mise is missing and installs the pinned tools the machine lacks with `mise install` in the checkout, saying in one line which, and stops with mise's own output and the tool's name when that fails, then builds with `./mvnw -Pnative,hand-out verify` through `mise exec` in the checkout; either way it installs `edi`, `edi-core`, the speech program `edi-speech` with its libraries in `EDI_BIN/lib` ([speech](speech.md)) and the `helloedi` launcher in `EDI_BIN` and the skills' links into the EDI home, offers the worker user's root step ([worker-user](worker-user.md)), and last records the commit it built in `state/installed-build`.
The core reads that record to tell which merged changes the installed build lacks ([captains-list](captains-list.md)).
On success it asks the running core to restart (`StopTheCore.restart`), which launches no reviewer from then on and names each validation in its review or its end-to-end run, and the command prints that before it waits: the restart cuts that review off and the new core starts it again, and one that waits for a usage limit to reset goes on after the restart ([validation-reviewer](validation-reviewer.md)).
It stops the running core without stopping a worker, waits for it to let go of the home, starts the new core, and names the commit and the anchor to re-read; on failure the running core stays as it was and the build is not recorded, so the next `helloedi` updates again.
`helloedi`, from `ops/helloedi`, is the captain's way in: it checks that tmux, the checkout and `edi` are there, fetches the checkout, runs `edi update` from inside it when the recorded build does not yet contain `origin/main`, and ends in `edi up`; a failed fetch or update is reported and the installed EDI starts, and Ctrl-C stops it.
It updates EDI only, never the machine's own tools.
The core keeps `state/visor` in the EDI home, one word and a newline, naming the visor the captain's terminal shows behind the primary's session: `question` when anything waits on the captain, counted exactly as the sitrep counts it (`WaitingOnTheCaptain.count`), otherwise `working` when a worker that still serves is busy or has its validation of record under way, otherwise `idle` (`Visor.showing`).
A worker still serves while it lives and has neither stopped, failed its launch nor handed its work over (`WorkerHealth.stillServes`), so a dead worker never keeps the word at `working`, whatever its run last recorded.
A worker's validation of record is its task's run of record ([task-lifecycle](task-lifecycle.md)), and it is under way from its start until it passes, fails or is superseded, a wait for its worker's or the captain's answer included (`RunOfRecord.isUnderWay`).
`ShowTheVisor` decides the word when the core has started, after each recorded event and every ten seconds, because a worker that turns busy on a prompt records no event, and writes `idle` when the core stops, after which nothing writes it again.
`VisorFile` replaces the file atomically, through a temporary file in the same folder, and only when the word changes, so a reader never sees an empty or half-written file and the terminal's update handler reads the word without a configuration reload.
`ShowTheVisor` also keeps the state it shows in memory and publishes `VisorChanged` when it changes, so the console's bridge view shows the state the terminal shows ([console](console.md)); the speaking state and an expression are for the terminal alone and are never published.

While EDI speaks the word is `speaking`, over the question too, since a speech is short and the question is back as soon as it ends (`SpeakingOnTheVisor`).
EDI speaks while the last known state of the speech program is `SPEAKING`, which begins when the program takes a text, so the word comes before the first sound by the time the first sentence takes to prepare, and never by more than the machine's `staleAfter`, when the text is dropped ([speech](speech.md)).
Every change of that state shows the visor again, and however the speech ends, spoken out, stopped, dropped or failed, the word names the state that holds then, a question raised meanwhile included.
The word is `speaking` only when the machine profile names a picture for it and that picture is there; otherwise it stays what it would be without a speech, and so does the picture of the terminal.

For a while the word names an expression in place of the state, each tied to something that really happened (`Expression`, and `AnswerToTheMood` for the mood of a message):

| What happened | Expression |
|---|---|
| A typed message arrived | `reading`, for two seconds |
| The message reads as let down or sad, or a failure that needs the captain is recorded | `serious` |
| The message reads as affectionate or pleased | `smile` |
| The message reads as teasing or joking | `smirk` |
| A merge is recorded | `pleased` |
| A worker reported anything else | `glance` |

A failure that needs the captain is a worker that reports itself failed or blocked, a launch that failed or stands at the trust question, and a delivery or a local change that could not be applied; a worker that died is the primary's to see to.
Of the expressions that are due the first in the table is shown, and each has its full time, ten seconds unless the machine profile says otherwise, so one that is overtaken goes on afterwards (`DueExpressions`).
So `serious` is shown before all but `reading`, which interrupts it for its two seconds, since it says that a message arrived just now.
A new message drops whatever answered the one before it, a `serious` too, while a `serious` for a recorded failure stays due.
A `glance` is named once for its news: more news while it is due does not make it longer, and once overtaken it does not come back.
A question ends every expression and none is shown while it waits, and the speaking state does the same while it is shown (`Visor.givesWayToAnExpression`).
A speech that starts without a picture for speaking ends the expression too, after which the word names the state that holds.
An expression is due only when the machine profile names a picture for it and that picture is there; otherwise the word never names it and the terminal keeps the picture of the state ([machine-and-person-specifics](machine-and-person-specifics.md)).
`ShowTheMessageRead` looks for the message's entry in the transcript up to five times in about three seconds after its hook was answered, since only the entry says that a person typed it ([settling-a-message](settling-a-message.md)); only the expression goes on from there, never the text or the mood ([personality](personality.md)).
`ops/edi-core.service` is an optional systemd user unit that restarts the core on failure, and `ops/edi-workers.service`, beside it, is the workers' systemd system unit, which `ops/install.sh` installs with the worker user ([worker-user](worker-user.md)).

## Why

The command owns what the core cannot do for itself, starting the core and opening the captain's terminal, while every decision about workers stays in the core.
The lock is the very thing a new core checks, so waiting on it removes the race between stop and start instead of narrowing it.
The toolchain belongs to the checkout, so the script that builds the checkout chooses it, wherever it is run from, and installs what it pins and the machine lacks: every toolchain update Renovate lands would otherwise stop each machine's update until someone installed the tool by hand, and a machine's own tool update never reads the checkout's `mise.toml`.
A worker ends its turn while its validation runs, often for the longest part of a task, and the captain approved on 22 December 2026 that the visor stays `working` until the validation finishes.
A terminal that reads one word from a file shows the fleet's state within a second and needs no configuration reload, which a configuration swap took 8 to 25 seconds to show in a live test.
The speaking state and the expressions go through the same file, so the terminal needs nothing new but a picture for each word, and a machine without those pictures behaves as if there were none.
WezTerm keeps the place in an animated picture by the picture's content, so one that is named again goes on where it stopped; its update handler starts it at the first frame by setting `glyph_cache_image_cache_size` to 1 in the window's overrides as it names the picture, and then setting the overrides without it, as a trial with placeholder pictures showed.
EDI stands alone, so its launcher ships and installs with it, and the installed build, not the checkout's `HEAD`, says whether EDI is current: a `git pull` without an install leaves the checkout ahead of what runs.

## Alternatives rejected

- The core opening the primary's tmux session - the core drives only EDI's own server.
- The port alone as the one-core guard - a second core on another port would overwrite the token and port files.
- Waiting until the core stops answering, or until its recorded pid exits - the lock is still held, or the pid may be another program's after a reboot.
- Building inside the running core, or installing a JVM build only - the core would replace itself, or a broken native image would reach the machine.
- Letting `mise exec` install a missing tool while it builds - a download would start unannounced inside the build; the install step names what it installs first and stops before the build when it fails.
- Refusing and telling the captain to run `mise install` - every Renovate toolchain update stopped `edi update` and `helloedi` on every machine until someone did.
- A shell function the captain's shell set-up sources - EDI would depend on a repository outside it, and a function works in one shell only.
- Counting only a worker whose validation is running (`RunOfRecord.isRunning`) - a validation that waits on its worker's or the captain's answer is still under way, and the word would fall to `idle` while it waits.
- A seventh port for the visor file - the file is written by a concrete adapter beside the fleet ledger's, since a fast test can write a temporary home and no second implementation exists.
- Writing `speaking` whether or not the machine names a picture for it - what a terminal shows for a word it does not know is up to its own configuration, and the core could not promise that it keeps the picture of today.
- A pulse that follows the loudness of the voice - the terminal is not built for fast animation, and a loop in the picture needs nothing of the core but the word.
- Comparing the checkout's `HEAD` with `origin/main` - a pulled but uninstalled checkout reads as current while an older build runs.
- Updating whenever the installed build is not exactly `origin/main` - a build from a branch ahead of it would be rebuilt at every start.
- Updating the machine's tools in the launcher - they belong to the machine's own set-up, not to EDI.
- Only the commands starting the core in its home - a core started by hand or by the systemd unit would still stand where it was started.
- Re-executing the core in its home - a second start-up, and a new process id for the systemd unit and the commands that wait for it.
- A JNI library for `chdir` - C code and a native library to build and ship for one call the Foreign Function and Memory API makes from Java.
- Holding an update back until the review under way has reported - a review takes minutes, one may wait hours on a usage limit, and the next would start meanwhile, while a review started again costs about a minute.

## Consequences

- Good: one command takes EDI from a merged change to a running core, and a core that does not stop is named with the way back.
- Good: the core never pins a mount or a checkout as its working directory, and no child it starts inherits one.
- Bad: the native image needs an experimental Native Image option for one downcall, and Java's own `user.dir` can still name where the core was started, which is why the home is made absolute before the move.
- Bad: an update downloads each pinned tool the machine lacks, the GraalVM among them, without asking, and fails before the build when it cannot.
- Bad: a core started without systemd is not restarted after a crash, a restart takes as long as the old core's shutdown, and the native build takes minutes.

## When to revisit

When releases are published as built executables, or something other than the command starts and stops the core.

## How we got here

- 17/10/2026: slice S8 built `edi up`, `edi down` and `edi update`.
- 19/10/2026: a native build failed from a shell outside the checkout, so the install builds through `mise exec`.
- 22/10/2026: `edi update` started the new core while the old one still held the home, leaving none running, so a stop is awaited on the lock (EDI-36).
- 23/10/2026: the primary opens with the captain's opening prompt already submitted (EDI-43).
- 27/10/2026: at the captain's request the primary opens with no prompt submitted and waits for the captain to type (EDI-101).
- 27/10/2026: EDI ships its own `helloedi`, which updates EDI when the installed build does not yet contain `origin/main` (EDI-102).
- 28/10/2026: at the captain's request the primary's tmux session titles the terminal with its name, so the terminal can tell an EDI session from any other (EDI-108).
- 13/11/2026: a core restarted from a shell inside a project's checkout kept standing there, so the core moves into its home at start and `edi health` names a core that works elsewhere (EDI-271).
- 18/11/2026: `edi up` gained `--no-board`, which starts the primary without opening the console's sitrep page (EDI-287).
- 24/11/2026: the update refused after GraalVM Community 25.5.5.0.3 moved to the `github` backend and left every machine on the old build, so the install now installs the pinned tools the machine lacks (EDI-323).
- 02/12/2026: the primary's session is created detached, titled, then attached, so its title options are in force before any client attaches, whatever the server's own configuration (EDI-310).
- 16/12/2026: at the captain's request the primary's Claude Code session is named after its tmux session with `--name`, so it shows under that name in Claude Code's session overview and resume list (EDI-408).
- 21/12/2026: the core keeps the visor the terminal shows in `state/visor`: question, working or idle (EDI-439).
- 22/12/2026: `edi up`, with `--core-only` too, says after the core is up when the validation service runs with proxy settings other than the machine's, after three workers could not validate their change (EDI-448).
- 22/12/2026: the primary's hooks send the session name as the terminal's title again at every session start and turn, so a title lost or replaced after the attach comes back by itself (EDI-423).
- 22/12/2026: the visor stays `working` while a worker that still serves has its validation of record under way, after it went idle while a pipeline made a fix (EDI-443).
- 23/12/2026: `ops/install.sh` also installs `ops/edi-workers.service`, the system unit of the workers' tmux server, with the worker user (EDI-316).
- 23/12/2026: the install records the commit it built last, after the worker user's root step, so an install interrupted at that step is repeated by the next `helloedi` instead of leaving the old core running unnoticed (EDI-316).
- 28/12/2026: the install also installs the speech program and its libraries, each library replaced whole so a running speech program keeps the one it loaded (EDI-464).
- 29/12/2026: with no-mistakes removed, the validation service and its proxy settings went, so `edi up` prints no notice about them (EDI-350).
- 30/12/2026: with the pipeline runs gone, the visor's word follows the validation of record alone, read in its ten-second round with the rest of the fleet, so the rejected faster reading of every pipeline and the rule for two kinds of project went with them, and leaving out a validation at a gate is rejected with counting only a running one (EDI-350).
- 30/12/2026: the install takes the build CI made and tested for the commit, and builds here only without one ([ci-build-hand-out](ci-build-hand-out.md), EDI-494).
- 31/12/2026: the core reads `state/installed-build` to count the merged changes the installed build lacks, so an update is one line on the captain's page and in the digest (EDI-458).
- 01/01/2027: an update says which validations it cuts off in their review before it restarts the core, and the new core starts them again (EDI-540).
- 02/01/2027: the visor's changes are published inside the core, for the console's bridge view (EDI-446).
- 02/01/2027: the visor names an expression for a while after a typed message, a failure that needs the captain, a merge or a worker's news, and then the state again (EDI-562).
- 02/01/2027: the visor names `speaking` while EDI reads a reply aloud, and the state that holds as soon as the speech ends (EDI-527).
