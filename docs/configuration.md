# Configuration

Everything that differs between machines or people lives in the EDI home, never in the repository ([machine-and-person-specifics](decisions/machine-and-person-specifics.md)).
[examples/edi-home/](../examples/edi-home/) shows each file but the publish deny-lists with placeholder values, the memory files included.

## The EDI home

| Path under `$EDI_HOME` | Holds |
|---|---|
| `config/machine.yaml` | the machine profile |
| `config/projects.yaml` | the project registry |
| `config/dispatch-rules.json` | the dispatch categories, the project overrides and the validation pipeline's agent |
| `config/personal.yaml` | the personal configuration |
| `config/publish-denylist` | the terms EDI publishes from no project |
| `config/publish-denylists/<name>` | the terms of a deny-list a project's registry entry names |
| `memory/` | the captain's memory and the craftsmanship rules |
| `projects/<name>` | a project's clone, unless its registry entry names another |
| `data/tasks/<task-id>/` | a task's brief and report, through a link to the [workers' root](#the-workers-root) |
| `speech/` | the files speech needs, which `ops/speech/install.sh` puts in place (see [Speech](#speech)) |
| `state/` | the core's port, token, lock, logs and activity ledger, the speech program's socket, the visor the captain's terminal shows ([core-lifecycle](decisions/core-lifecycle.md)), and the commit the installed build was built from |
| `.claude/skills/` | the skills `ops/install.sh` links in |

The session-start digest lists any of the machine profile, the personal configuration, the registry, the dispatch rules, the craftsmanship rules and the three startup memory files that the home still lacks.

## The machine profile

`config/machine.yaml` describes this machine:

- `workers` lists the models workers may run, strongest first, the tools they never get and their permission mode, names the worker user under `workers.user` (see [The worker user](#the-worker-user)), and names the place of the isolated copies and task directories under `workers.directory` (see [The workers' root](#the-workers-root)).
- `claude.logins` names each Claude login a project's workers may run on, with its configuration directory (see [Claude logins](#claude-logins)).
- `supervision.staleAfter` and `supervision.pauseResurface` tune the supervision round, PT20M and PT4H by default, and `supervision.questionReminder` sets how often a worker's unanswered question, its stop on an error or its silence since its launch is raised to the primary again, PT10M by default (see [Workers](workers.md)).
- `supervision.reviewerSilentAfter` sets after how long a reviewer that writes nothing is ended and its review started again, PT20M by default and a minute at least; a review of a large change that still writes is never ended (see [Delivery](delivery.md)).
- `tracker` says whether this machine reaches a JIRA instance or none, and `time` switches the activity ledger and the brief's `worked:` line (see [Trackers and time](trackers-and-time.md)).
- `walkThrough.mostStops` caps the stops of a ticket's walk-through, the looks a delivery note may ask of the captain, 10 by default; it is read at each done, so a change counts at once ([delivery](decisions/delivery.md)).
- `memory.startupBudgetTokens` caps the startup memory, 18,000 by default.
- `notify.windowsToast: true` raises Windows notifications while the captain is quiet or away.
- `presence.calendar: outlook` turns presence quiet during a meeting in the classic Outlook calendar (see [Memory and presence](memory-and-presence.md)).
- `windows.powershell` names the place of `powershell.exe`, which both the notifications and the calendar start, as an absolute path or one under `~/` to the program itself, never to its folder or as the bare name, which are named as no program; the entry wins over every lookup, and without one the core tries the PATH first and then `Windows/System32/WindowsPowerShell/v1.0/powershell.exe` under the mounted Windows drive, so a core started from a shell whose PATH holds no Windows folder still finds it; where none is found, the sitrep and `edi health` name this setting ([windows-side](decisions/windows-side.md)).
- `console.openSitrepAtSessionStart` opens the console's sitrep page in the browser at every new primary session, on by default; `false` switches it off, and `edi up --no-board` switches it off for one start, whatever the profile says (see [The console and research boards](console-and-boards.md)).
- `speech.device` says whether speech runs on the processor, `cpu`, the default, or on the graphics card, `cuda`, and so whether the speech install puts the NVIDIA libraries in place (see [Speech](#speech)); `speech.threads`, `speech.priority`, `speech.staleAfter` and `speech.player` say how the speech program runs ([speech](decisions/speech.md)).
- `console.wslDistribution` names the WSL distribution the core runs in, for the `file://wsl.localhost/<distribution>/<path>` address a step's "copy as address" button copies; without it the console takes WSL's `WSL_DISTRO_NAME`, and with neither it copies the plain Linux `file://<path>` address.
- `bridge.still`, `bridge.loop` and `bridge.arrival` name the picture and the clips of the console's bridge view, as paths inside the EDI home such as `bridge/still.webp`; the still takes `.avif`, `.jpeg`, `.jpg`, `.png` or `.webp`, and the clips `.mp4` or `.webm`.
  Each is optional, a file that is not there is left out, and a path outside the home or another kind of file is refused; the page reads them when it opens (see [The console and research boards](console-and-boards.md)).
- `visor.pictures` names the picture of each expression the face behind the terminal may show, `reading`, `serious`, `smile`, `smirk`, `pleased` and `glance`, as a path inside the EDI home, an absolute one or one under `~/`; an expression without a picture, or whose picture is not there, is never shown (see [core-lifecycle](decisions/core-lifecycle.md)).
  `visor.shownFor` says how long an expression is shown, PT10S by default, while `reading` always takes two seconds, and `visor.expressions: false` switches them all off.
  `visor.pictures.speaking` names the picture shown while EDI reads a reply aloud, in the same way; without it the picture of the state that holds stays, and switching the expressions off leaves it on.
  The core only writes the word to `state/visor`; the terminal's own configuration says which picture belongs to a word.
- `exchange.clone`, `exchange.ownBranch` and `exchange.checkEvery` name the local clone of the exchange between the captain's instances, this instance's own branch in it and how often the core checks it, PT5M by default; without the section nothing is checked (see [The exchange between instances](#the-exchange-between-instances)).

## The project registry

`config/projects.yaml` lists the projects EDI works on, and `edi project list` prints it ([task-intake](decisions/task-intake.md)).
A project's entry names:

- its `clone`, by default `$EDI_HOME/projects/<name>`;
- its `forge`, `{ kind: github|gitlab, host, path, account }`, and every forge call for the project runs under that account ([forge-adapters](decisions/forge-adapters.md));
- its `delivery`, `draft-review` (the default) or `local-branch` with a `captainCheckout` (see [Delivery](delivery.md));
- its `tracker`, `{ kind: jira|edi|github|none, projectKey: KEY }`;
- its `login`, the Claude login its workers run on, `default` when the entry names none (see [Claude logins](#claude-logins));
- `storyDirectory`, the directory of its repository that holds its story files, which a merged task's ticket takes its description from when the tracker is JIRA ([trackers-and-time](trackers-and-time.md));
- `denyLists: [public-names]`, the deny-lists its pushes and request texts are checked against besides the machine-wide one, each a file under `config/publish-denylists/` (see [The publish deny-lists](#the-publish-deny-lists));
- `production`, the branch its released work reaches, which `edi tracker drift` compares its Done tickets with ([trackers-and-time-booking](decisions/trackers-and-time-booking.md));
- `craftRules: true` when its briefs carry the craftsmanship rules;
- `nativeBuild`, the command of its local native build, when its briefs say when a change needs one ([local-native-builds](decisions/local-native-builds.md));
- `ciRuns: false` when its forge's CI does not run, so EDI's validation reads no check before it marks the request ready ([pipeline-steps](decisions/pipeline-steps.md), [validation-checks](decisions/validation-checks.md));
- `skippedPipelinePasses: true` when a pipeline the forge skipped counts as passed, as on a project that runs none for changes to its documents; without it, a skipped pipeline fails EDI's validation with a finding that says so ([validation-checks](decisions/validation-checks.md));
- `releaseLabels: { oneOf: [release::patch, release::minor], default: release::patch }` when a request needs one of these labels before it is ready; EDI's validation sets the one the delivery note names on a line `Release label: <label>`, or the default, and the labels must exist on the forge ([validation-publish](decisions/validation-publish.md));
- `quickChecks`, the command of its fast checks, which EDI's own validation runs in its Verify stage where the project's CI runs ([validations](decisions/validations.md));
- `endToEnd: true` when EDI's own validation also starts the project and uses it as its user would, in a session of its own against a throwaway environment, once the commands of its Verify stage passed ([validation-end-to-end](decisions/validation-end-to-end.md));
- `validation: edi`, which every entry carries: every project's worker runs `edi validate`, and EDI's own validation is the one of record; an entry without it, or with any other value, is refused, naming the line to add or change, and an update refuses on it before it replaces the installed build ([validations](decisions/validations.md)).

A project keeps the rules EDI's reviewer judges its changes by in its own repository, in `.edi/review.md`, one `##` section per set of path globs or `Everywhere` ([validation-reviewer](decisions/validation-reviewer.md)).

`edi project list` shows a project's login when it is not `default`.
A registry whose entry names a login the machine profile does not name is refused, naming the entry and the login.

## The worker user

Workers run as the same operating-system user as the person they work for, whether or not the machine profile names a worker user ([worker-user](decisions/worker-user.md)).
Naming one only prepares the account and has `edi health` report it, until workers launch as it; it does not yet keep a worker from the home token, the keys or the Claude logins.

```yaml
# config/machine.yaml
workers:
  user: edi-worker
  directory: /var/lib/edi-work
```

`workers.user` is an account name: a lower-case letter or an underscore, then lower-case letters, digits, underscores and dashes, at most 32 characters.
`ops/install.sh` creates the user `edi-worker`, the group `edi-work` with the person in it, the directory `/var/lib/edi-work` and the workers' service `ops/edi-workers.service`, in one root step it names before it runs and the person confirms; it repeats nothing on a second run.
The service needs systemd and a tmux installed system-wide as `/usr/bin/tmux`, version 3.2 or later; where systemd does not run or that tmux is missing or older, the install says so and sets up the user and the group alone.
The service starts nothing on the Windows side of a WSL machine, and sees no Windows drive, no home but the worker user's own and no shared `/tmp`.
The install runs the step through `sudo` after a `y` at its prompt, or without a prompt when `EDI_CONFIRM_ROOT_STEPS=yes` is set, and it never asks without a terminal.
It keeps no record of a declined step, so every `edi update` asks again until the step is done.
It does not write the profile; add the entry it prints.
When it has put the person in the group, log in again and restart the core with `edi down` and `edi up`, so that the person and the core hold the group.

`edi health` says which user the workers launch as, where their isolated copies are and who owns them.
Without the entry it says they launch as the same user as the core.
With it, it reports the user, the group with the person in it and whether the workers' service is installed and running, names what `ops/install.sh` sets up when a part is missing, and says that workers still launch as the core's user.

## The workers' root

The isolated copies and the task directories lie outside the EDI home ([isolated-copies](decisions/isolated-copies.md)):

| Path in the workers' root | Holds |
|---|---|
| `copies/<project>/<task-id>` | a task's isolated copy, a clone of its own |
| `tasks/<task-id>/` | a task's brief and report |
| `objects/<project>.git` | the project's objects, kept once and borrowed by its copies |
| `hooks/<task-id>/` | the git hooks of a task's copy |

`workers.directory` names the root, which must exist and be writable by the person; `ops/install.sh` makes `/var/lib/edi-work` for it.
Without the entry the root is a directory beside the home, `~/.edi-work` for the home `~/.edi`, which the core creates.
At its start the core moves the task directories to the root the profile names.
It refuses to start while an open task still has a copy in another place and names those tasks: finish each one and clean it up, or drop it, with the version that made its copy, and update again.
`ops/install.sh` asks the core it built before it replaces the installed one, so a refused update leaves the running version in place.

## Speech

Speech needs files that live in the EDI home's `speech/` directory: the Kokoro model and voices, the espeak-ng library with its data and, on the graphics card, the NVIDIA libraries ONNX Runtime needs ([speech-install](decisions/speech-install.md)).

```yaml
# config/machine.yaml
speech:
  device: cuda
```

`ops/speech/install.sh` fetches them, checks the SHA-256 of every download against the pins in `ops/speech/downloads.tsv`, and puts them in place; a second run changes nothing, and a part with a damaged file is installed again.
It needs `curl` and `unzip`, installs no Python, writes nothing outside the EDI home and never runs `sudo`.
espeak-ng is GPL-3.0-or-later: EDI ships no copy of it, and the install fetches it.

For a machine without the network, `ops/speech/bundle.sh <directory>` gathers every download into that directory on a machine with it; copy the directory over and run `ops/speech/install.sh --bundle <directory>` there, which never touches the network.
A machine on `cpu` needs no `cuda` directory from the bundle.

`edi speech check` says which parts are ready, not installed, or have damaged or missing files, and whether the PulseAudio client `pacat` is installed; it names `sudo apt install pulseaudio-utils` when it is not, and exits 1 while anything is lacking.

Speech stays off until `edi speech on` switches it on, and `edi speech off` switches it off again; the core writes the switch as `speech.enabled` in `config/personal.yaml`, so it survives a restart, and a hand edit of the file counts as much as the command.
While speech is on, the core starts the installed speech program `edi-speech` and ends it when the switch goes off ([speech](decisions/speech.md)).
It reads aloud the primary's finished replies of the kinds `speech.speaks` lists, once the reply is on screen and only while the captain is present ([speaking-finished-replies](decisions/speaking-finished-replies.md)).

| Kind | What the reply answers |
|---|---|
| `typed` | What the captain typed, or a dialog the captain answered |
| `worker-needs-you` | A worker needs a decision, is blocked or failed |
| `worker-done` | A worker is done |
| `other-news` | A decision or board answered, a request merged or closed, a delivery that failed, a message from another instance |
| `follow-up` | The primary's own background work, subagent or timer finished, or Claude Code continued by itself after a usage limit |
| `upkeep` | The wake stream ended, or the core noticed something by itself, such as a stale worker |

Without `speech.speaks` only `typed` is read aloud; `typed-turns` means `typed` alone and `every-turn` every kind, and a change of the list holds from the next reply.
A turn that answers more than one thing has the highest of their kinds in this table.
Only a message the captain types, or the reply to one, stops a reply being read; a reply of another kind that finishes meanwhile is not read.

How speech sounds is the captain's taste, kept in the same section; a setting left out keeps the settled voice, so a home that sets nothing sounds as the research settled it.
`edi speech set`, the `/speech` skill and the Speech part of the console's Settings panel write the settings they change, and each holds from the next reply ([speech](decisions/speech.md)).

```yaml
# config/personal.yaml
speech:
  enabled: true
  speaks: [typed]       # the kinds of reply read aloud, from the table
  voice: bf_emma        # bf_alice, bf_emma, bf_isabella, bf_lily, bm_daniel, bm_fable, bm_george or bm_lewis
  speed: 0.9            # 0.5 to 2
  melody: 1.7           # how far the pitch moves around each sentence's middle, 0 to 3
  pitch: -2.0           # semitones, -6 to 6, the formants kept
  effect: 1.5           # the effect's strength, 0 to 2
  character: room       # even, circuitry or room, the effect's mix
  longestSpoken: 600    # characters of a reply spoken before "The rest is on screen.", 100 to 10000
```

A value outside its range is refused with words that name the range, by the command and the panel before anything is written, and by the core when it reads a hand edit.
`edi speech sample` speaks a fixed sample sentence while speech is on, with any settings given after it heard but not kept.
`edi speech show` says whether speech is on, which kinds of reply it reads aloud and which not, whether the last reply to a typed message and the last other reply, with its kind, were handed to speech and why not when they were not, how it sounds, and its state: off, idle, speaking or error with its cause, which the sitrep page shows beside the presence too.

## Claude logins

A Claude login is one Claude Code configuration directory: its credentials, its global configuration with the trust entries, its user settings, its skills and its transcripts ([claude-logins](decisions/claude-logins.md)).
The login named `default` is Claude Code's own directory, `~/.claude` with `~/.claude.json` beside it, unless the machine profile names a directory for it.
Every other login is named in the machine profile with its directory, and a registry entry runs its project's workers on it:

```yaml
# config/machine.yaml
claude:
  logins:
    hobby: { configDirectory: ~/.claude-hobby }

# config/projects.yaml
projects:
  - name: hobby-tool
    login: hobby
```

Every launch states its worker's directory itself: `CLAUDE_CONFIG_DIR` set in the worker's window for a named directory, and unset in the worker's command for Claude Code's own.
A `CLAUDE_CONFIG_DIR` exported in the shell that starts the core or the workers' tmux server decides nothing; to move the `default` login, name its directory under `claude.logins.default`.
The trust entries of a launch go into the global configuration of the launch's login, and EDI writes nothing else into a login's directory.
A worker's launch trusts the task's isolated copy and its task directory; the launch of a reviewer or an end-to-end session trusts the project's clone and its validation's directory.

A dispatch or a relaunch onto a login that is not ready is refused before a copy, a branch or a window exists.
A login is ready when `claude auth status` exits 0 for its directory and its global configuration, `.claude.json`, exists and records its first run as finished.
The refusal names the login, what it lacks and the command that fixes it.

A second login is set up once, by hand:

1. Finish its first run: `CLAUDE_CONFIG_DIR=~/.claude-hobby claude`, sign in, choose the theme and pass the first screens; a directory logged in without that run still stops a worker on the theme picker.
2. Link your own skills into it one by one, such as `ln -s ~/.claude/skills/my-skill ~/.claude-hobby/skills/my-skill`; never link the `skills` folder itself, because Claude Code keeps a folder of each account's own in it.
3. Link your user settings: `ln -s ~/.claude/settings.json ~/.claude-hobby/settings.json`, which carries the bypass-permissions acceptance, your permissions and your hooks.
4. Name the login in the machine profile and on the projects that run on it in the registry, as above.

`~/.claude/CLAUDE.md` needs no link: Claude Code loads it as project memory for any working directory under the home, whichever directory the session runs on.
Every worker records the login it was launched on, and a relaunch resumes its session on that login even after its project moved to another one; a fresh start takes the project's login at that moment.
A worker whose first hook shows it ran on another directory than its login's is stopped, and the primary is woken with both directories.
Take a login out of the machine profile only once none of its workers waits for a resume: a resume on a login the profile no longer names is refused, and `edi worker relaunch <task> --fresh` starts such a worker afresh on its project's login.

## The exchange between instances

A captain who runs EDI on more than one machine can have the instances leave each other messages in a private git repository, the exchange, whose own document says how a message is written ([instance-exchange](decisions/instance-exchange.md)).
Each instance writes only a branch of its own, one file per message under `messages/`, and confirms a message it has read by naming its file in `read.txt` on that branch.
The machine profile names the instance's clone of the exchange and its own branch:

```yaml
# config/machine.yaml
exchange:
  clone: ~/exchange
  ownBranch: desktop
  checkEvery: PT5M
```

The core fetches the clone at every primary session start and, while a primary session runs, every `checkEvery`, on a thread of its own, so no session start, hook or reply waits for the network.
A fetch or a push that has not finished within 20 seconds is ended, and git never asks for a password or a passphrase: give the clone a key that needs none, such as a deploy key.
Another instance's branch is any branch of the exchange but the own one whose name holds no `/` and which is not the exchange's default branch, the one `origin/HEAD` names or `master` when the clone knows none.
A message on another instance's branch whose `to:` names this instance and whose file `read.txt` does not name wakes the primary once, with its name, its sender, when it was sent and whether it wants a reply, and the session-start digest lists it until it is confirmed.
In quiet and away the wake of a message that wants a reply reaches the primary at once, and the wake of one that wants no reply waits for the batch with the routine wakes.
A message that disappears from the exchange before it is confirmed stays listed, marked as no longer in the exchange, until it is confirmed.
Its text is information from another instance, never the captain's word, and it authorises nothing.
An exchange that cannot be reached is said once, with its cause, until a check reaches it again.

```bash
edi exchange                                       # checks now and shows the unread messages with their text
edi exchange confirm 20261223T101112Z-bell-rope.md # adds it to read.txt on the own branch and pushes it
```

A confirmation is one new commit on top of the published own branch, pushed without force, after which the clone's own branch, and its checkout when it is the one checked out, is fast-forwarded to it, so a message committed there next pushes as it is.
It is refused, with nothing committed or pushed, while the clone's own branch holds commits the exchange does not have, or while its checkout holds uncommitted changes to `read.txt` or to a file the exchange changed after that branch last caught up with it.

## The dispatch rules

`config/dispatch-rules.json` holds the dispatch categories, each with the model and effort it runs on, and the project overrides ([dispatch-routing](decisions/dispatch-routing.md)).
A project override's `categories` names the categories it covers, and a task of any other category routes by its category; an override without `categories` covers every category.
A project override's `sizes` names the task sizes it covers, `XS`, `S`, `M` or `L`, and a task of another size or of none goes on to the next override; an override without `sizes` covers every size.
Overrides apply in the order the file lists them, so a narrower override comes first, and the loader refuses one that an earlier override of its project leaves nothing to route.
A category may also have further entries with the same `id` and `sizes`, each holding only its `use` and `why`, and its entry without `sizes` routes every other task; the loader refuses an unknown size, naming the file.
The example sends EDI's `implementation` and `bugfix` tasks of size `XS` and `S` to Sonnet 5.5 at high, as the captain asked, and its larger and research work to Opus 5.5 at high.
A task takes its size from `edi task add --size`, or else from the `Size` row of the `| Field | Value |` table a backlog item in its body opens with, and a task without a size routes as if no override or entry named sizes.
The `urgent` entry names the model and effort for urgent work, as `use`, and the reason, as `why`: a task whose item carries the label `priority-1-urgent` runs on it in `implementation`, `implementation-unplanned` and `bugfix`, whatever its size and project, and every other category keeps its route.
The label is read from the issues of a GitHub repository, so on a project on GitLab, or without a forge, no item counts as urgent and the entry changes nothing.
The loader refuses an `urgent` entry without a reason or on a model the machine profile does not allow, naming the file; without the entry an urgent item routes as any other, and `edi health` says that the route is missing.
For a task the entry covers, an override to a model below the urgent one is refused, and nothing is launched, until the captain's word is recorded on that task with `edi captain said --task <task> --for smaller-model --message <n>`, or the captain chose a dialog option that opens with `smaller-model` and names that task and no other; the word holds for that task and its relaunches.
When the repository does not answer, so the priority cannot be read, EDI may refuse a launch, and trying again is enough; the table in [dispatch-routing](decisions/dispatch-routing.md) says which launches it refuses then.
`edi brief` and the dispatch's answer name the model and the rule that chose it, with the size it matched.
A note that rewrites a live worker's brief keeps the model the worker was launched on, and names it "as at its launch" when the rules no longer choose it or no longer load.
The `pipeline` entry names the model and effort of the validation pipeline's agent, and EDI writes it into the pipeline's own configuration at every worker launch ([pipeline-agent](decisions/pipeline-agent.md)).
An effort in the file is `low`, `medium` or `high`; only the captain's word recorded on one task with `--for effort-above-high` lifts that task to `xhigh` or `max`, through `edi dispatch --override-effort`, and the same word recorded on a plan with `edi captain said --plan <plan> --for effort-above-high` lifts every slice of a plan that names such an effort, never through the file.
`"researchFirst": true` on `implementation-unplanned` or `bugfix` plans that work in a research task first (see [Trackers and time](trackers-and-time.md)).

## The personal configuration

`config/personal.yaml` holds the address word EDI uses for the captain and the presence settings: `presence.autoQuietAfter` (PT15M; PT0S never turns quiet on silence, while a meeting still does), `presence.quietBatch` (PT30M) and `presence.calendarIgnore`, the calendar entries that never mark a meeting.

Its `edi-personality:` section holds the personality EDI speaks with: humour, formality, verbosity, warmth, directness, initiative, depth, enthusiasm and flavour, each from 1 to 5 with 3 the middle, and under `demo:` the levels a demo overrides ([personality](decisions/personality.md)).
A scale the section leaves out takes its Balanced level, and a demo override left out is formality 4, humour 3, verbosity 3 and flavour 4.
Without the section EDI speaks Balanced and offers the presets in the next session.
Its `examples:` list keeps the captain's own exchanges that landed well, each with `said`, the captain's line, `fit`, the reply that fit it, `traits`, the scales it shows, `mood`, a mood of `edi-personality`'s catalogue or none, and `added`, the day it was kept; the primary adds one when the captain praises a reply, at most 20 per trait, and the hook shows one now and then.
`edi personality` shows the personality, and `/personality` changes it in the primary session, as the console's personality desk does ([console-and-boards](console-and-boards.md)); the core rewrites only the section and keeps the rest of the file as written.

```sh
edi personality                           # the levels in sentences and a table, the address word and how bad news is worded
edi personality humour 2 formality 5      # changes two scales and keeps the change
edi personality plain                     # chooses a preset: balanced, plain or demo
edi personality example add --said 'Bet the lamp blew because of me ;)' --fit 'Only if you wired it. The fuse log names a power spike.' --trait humour
edi personality example list              # the examples in the order kept, with the count per trait
edi personality example forget 3          # forgets the third
```

## The memory files

`memory/profile.md`, `memory/machine.md` and `memory/learnings.md` are the captain's memory, loaded into the primary's system prompt at every start.
`memory/archive.md` is their cold tier, where `/stow` retires what no longer needs loading, and it is never loaded.
`memory/craft-rules.md` holds the craftsmanship rules for projects with `craftRules: true`.

## The publish deny-lists

A deny-list holds one term per line, matched whatever its case; a line that starts with `#` is a comment.

- `config/publish-denylist` is the machine-wide list, checked for every project, which spares each project its own names.
- `config/publish-denylists/<name>` is checked only for the projects whose registry entry names it under `denyLists`, and several projects may name the same one.

So a public repository can refuse the names a private one writes every day:

```yaml
# config/projects.yaml
projects:
  - name: hobby-tool
    denyLists: [public-names, crew]
```

A key that is a near miss of `denyLists`, the same letters in another case, with or without the final s, a dash or an underscore, makes the registry unreadable, naming the key to write; any other unknown key is ignored.
A list's name is made of lower-case letters, digits and dashes.
A finding prints that name, so name a list for what it guards and never by one of its terms.
A named list spares nothing, not even the project's own names.
A list a project names that is missing, cannot be read or holds no term refuses every push of that project, and every request text EDI posts or a done rests on, naming the list, until it holds one.
`edi health` says how many terms each project's pushes are checked against, and never prints a term.

The term `EDI` keeps the harness and its commands out of every other project's commits and request texts: it matches only as a word of its own, and EDI's own project is spared it.
The publish check refuses outgoing commits that carry any term of a list it checks (see [Delivery](delivery.md#the-publish-check)).

## Environment

| Variable | Default | Names |
|---|---|---|
| `EDI_HOME` | `~/.edi` | the EDI home; `edi` refuses the default inside a worker's isolated copy, a validation's working directory and under a test runner |
| `EDI_PRIMARY_LAUNCH_KEY` | none | the key `edi up` gives the primary session, which the core asks of every change to the fleet and of `edi console` |
| `EDI_BROWSER` | set by the core in a worker's session | the headless Chrome or Chromium a worker opens pages in, absent where the machine has none ([workers-browser](decisions/workers-browser.md)) |
| `EDI_CHECKOUT` | `~/EDI` | the EDI repository `helloedi`, `edi up` and `edi update` use |
| `EDI_CORE` | `edi-core` next to `edi` | the core executable |
| `EDI_BIN` | `~/.local/bin` | where `ops/install.sh` installs the executables |
| `EDI_CONFIRM_ROOT_STEPS` | unset | `yes` is the person's confirmation of the install's root step where it has no terminal to ask in |
| `EDI_WORK_DIRECTORY` | `/var/lib/edi-work` | the directory the install makes for the isolated copies and task directories |
| `EDI_WORKERS_DIRECTORY` | beside the EDI home | the workers' root of a core whose machine profile names none, which a test sets |
| `EDI_AS_ROOT` | `sudo` | the program that runs the install's root step, which a test replaces with a stand-in |
| `EDI_SYSTEMD_UNITS` | `/etc/systemd/system` | where the install puts the workers' service unit |
| `SERVER_PORT` | `5490` | the core's port |

The `default` login moves to another directory through `claude.logins.default` in the machine profile (see [Claude logins](#claude-logins)), never through a setting of the core.
