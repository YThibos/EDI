# Workers run as a separate operating-system user, and the guard stays as a net behind that boundary

**Kind:** Architecture

## Context

Workers run as the same operating-system user as the person they work for.
The pre-tool guard, which refuses commands, is therefore the only wall between a worker and the core's home token, the keys file, the Claude logins and that person's own tmux server ([pre-tool-guard](pre-tool-guard.md)).
A guard that reads command strings is a denylist, and it cannot contain an agent running as the same user: a worker that reads the home token can still obtain the primary launch key from the core ([api-access](api-access.md)).
The research compared a separate worker user with Docker Sandboxes.
Docker documents its sandboxes on Ubuntu 24.04 with KVM or on Windows 11, not on WSL2, and the agent can still use every credential the sandbox proxies.
Claude Code's own sandbox, run as the same user, gives no permission boundary against that user's files.
A plain second user runs on a WSL2 machine with nothing installed, and costs nothing at runtime.

## Decision

Workers lose their reach through a separate worker user, built as seven slices.
The boundary is the operating system's own permission check: files and sockets the person owns, set to be unreadable to others, are out of a worker's reach without any command being read.
The EDI home is open to its owner alone ([machine-and-person-specifics](machine-and-person-specifics.md)), so once workers launch as the worker user everything in it is closed to them by permission: the core's home token, the store, the memory and the machine profile.
The tracker's keys file, the person's Claude logins and the person's own tmux server usually lie outside the EDI home, and they are closed only as far as their own permissions, or those of the directories above them, exclude other users; EDI neither sets nor checks those.
A worker keeps no forge access, and `edi` serves the issue and pull request reads it needs.
The core pushes for it: `edi push` has the core fetch the task's branch into the project's clone, run the publish check there and push the commit it checked under the bound account (`PushBranch`, [publish-guard](publish-guard.md)).
`edi forge issue <n>`, `edi forge request <n>` and `edi forge failed-log` are the reads, of the worker's own project alone, and the last of the worker's own request alone (`ReadTheForge`, [forge-adapters](forge-adapters.md)).
A worker's launch withholds every forge token, askpass program, SSH agent and SSH command the core inherited, and points `gh` and `glab` at a directory that holds no login (`ForgeLogins`, `ClaudeCommandLine`).
Its copy carries none of the settings git logs in through, such as an askpass program, an SSH command, a cookie file, a client certificate, or any setting whose name or value holds a web address with a login in it (`WorkersClones`), and resets the machine's credential helper, and its `origin` is the project's repository in `objects/`, which the core brings up to date, so `git fetch` needs no login ([isolated-copies](isolated-copies.md)).
A worker gets nothing for a project's own tracker tooling, and tooling that needs the keys runs through the core or not at all.
A worker runs on the worker user's own Claude configuration directory, signed in once by the person the workers work for ([claude-logins](claude-logins.md)).

The machine profile names the worker user under `workers.user` (`MachineProfile.workerAccount`, `WorkerAccount`), and the worker group is `edi-work` on every machine.
Naming the user only prepares and reports the account until workers launch as it; it changes nothing about the launch.
The isolated copies and the task directories already lie outside the EDI home, in the workers' root, each copy owned by the user its worker launches as ([isolated-copies](isolated-copies.md)).
Until workers launch as the worker user that is the person's own user, so this layout protects no secret yet: the home token, the keys file and the Claude logins stay within a worker's reach.
A machine whose profile names none keeps launching workers as the person's own user, and `edi health` says so (`WorkerUserReport`, `GET /api/workers/user`).
A machine whose profile names one gets a report of the user, the group with the person in it, and the workers' service, installed and running or not (`OperatingSystemAccounts`, which reads the account files and looks for the unit file and the service's runtime directory without starting a program), and the report says where the isolated copies are and who owns them, and that workers still launch as the person's user while it is the install that is built.

`ops/install.sh` creates, in one root step the person confirms, the group `edi-work`, the user `edi-worker` in that group with a home of its own, the person's membership of the group, the directory `/var/lib/edi-work` for the isolated copies and the task directories, owned by the person and shared with the group, and the workers' service unit `ops/edi-workers.service` in `/etc/systemd/system`, enabled and started.
The unit runs a tmux server as the worker user on `/run/edi-workers/tmux.sock`, in a runtime directory the group may write.
It starts `/usr/bin/tmux`, because the worker user cannot reach a tmux that lives in the person's own directories, so the service needs tmux installed system-wide, version 3.2 or later for `-D`.
The install asks the tmux the unit names for its version, and where systemd is not running or that tmux is missing or older, it says so and leaves the service out.
The unit also confines every process the service starts, and those processes cannot lift the confinement from within:

- `InaccessiblePaths=` closes `/run/WSL`, which holds the sockets every start of a Windows program goes through, and `/usr/lib/wsl/drivers`, the Windows driver folder WSL shares.
  It closes `/run/dbus` too, because over the system bus any user may ask systemd-logind for a lingering service manager, which would start that user's own units outside the service and its confinement.
- `TemporaryFileSystem=/mnt:ro` lays an empty directory over `/mnt`, so no Windows drive is there whatever its letter, nor `/mnt/wsl`, which the machine's distributions share, nor `/mnt/wslg`, which holds the desktop's sockets and a second view of the whole Linux disk, homes included.
- `BindReadOnlyPaths=` puts back the one file a worker needs from there, `/mnt/wsl/resolv.conf`, to which WSL links `/etc/resolv.conf`.
- `ProtectHome=tmpfs` empties `/home`, `/root` and `/run/user`, and `BindPaths=` puts back the worker user's own home, which holds its Claude configuration directory.
- `PrivateTmp=yes` gives the service a `/tmp` and a `/var/tmp` of its own, and `NoNewPrivileges=yes` keeps `sudo` and every other set-user-ID program from raising a worker's rights.

A path that exists only on WSL carries a leading `-`, so the service also starts on a machine without it; WSL makes `/run/WSL` before it starts systemd, so on WSL the path is always there to hide.
The core runs outside the service and keeps its interop, so its notifications and its calendar reads are untouched ([windows-side](windows-side.md)).
AT-07f holds the unit to these settings on every machine, and AT-07g tries them with the person's own systemd, not with the installed service, and most of it only on WSL.
systemd makes `/run/edi-workers` when the service starts and removes it when it stops, so its existence says whether the service runs, also to a core that does not hold the group yet and cannot look inside.
The install names every root step, with its commands, before it runs any, plans only the steps a check of the machine shows missing, and so runs nothing the second time.
It runs the confirmed steps in one `sudo` step, never prompts without a terminal, and takes `EDI_CONFIRM_ROOT_STEPS=yes` as the person's confirmation where there is none.
A declined or failed root step leaves the installed build as it is and the profile unchanged, so workers keep launching as before.
The install records the commit it built only after the root step, so an install interrupted at the prompt leaves the build unrecorded and the next `helloedi` or `edi update` repeats it.
The install keeps no record of a declined step, so each update names the steps and asks again.
What it says afterwards follows the steps it planned: a step that was not run is named as still to be done, and a new login is asked for only by the run that put the person in the group.
It does not edit the machine profile, which is the person's file; it prints the entry to add, the user and the directory.
Before it replaces the installed executables it asks the core it built whether it can start on this home, and leaves the installed build when it cannot ([isolated-copies](isolated-copies.md)).

What the boundary leaves within a worker's reach:

- Every worker runs as the one worker user, so every worker can read every worker's token and every worker's copy.
- A worker can read and send away the Claude login it runs on; the separate user keeps the person's own login out of reach as far as that login's own permissions exclude other users, and no option keeps a worker's own login from the worker.
- The workers' service closes the Windows side only to what it starts, and until workers launch in it their reach into Windows is the person's own.
- A Windows drive mounted outside `/mnt`, through the `root` setting of `/etc/wsl.conf`, stays readable to a worker.
- The confinement holds the processes the service starts, not the worker user: whatever another service starts as that user runs without it, such as a login through an SSH server that accepts a key a worker put in its own home.
- A worker still reaches the network, every world-readable file on the machine and everything the group `edi-work` may read.
- A keys file, a Claude login or any other file of the person outside the EDI home stays readable to a worker when its permissions let other users read it.
- The person is in the group, so anything the person puts in a group-writable directory of the group is open to workers.
- A worker keeps whatever access the core gives its own token.
- Until workers launch as the worker user, a worker that sets out to can still read the person's own forge logins from their files, an SSH key without a passphrase among them, which `ssh` also uses unasked for a push to the forge's SSH address, and what the person's own git configuration names, since its launch takes them out of its environment and not out of its reach.
- Until then a tracker token the person's shell exports still reaches a worker's environment.

The pre-tool guard stays in place as a net.
It still refuses the commands it refuses today, so a mistake that the permission check would catch is refused earlier and with a reason a worker can read, and a machine without a worker user keeps the guard as its only wall, as before.
The guard is no longer the boundary, and no record or brief may claim more for it than a denylist gives.

## Why

The operating system enforces a user's permissions on every file and socket whatever program asks, while a guard reads only the command strings it knows how to read, so a script file, a shell builtin or a clean environment can walk around it.
The group lets the person and the core share isolated copies with the worker user without opening the person's home.
Installing the account and the service first, and reporting them, lets each later slice be tested on a machine that has them and skipped with a reason on one that has not.
Without the confinement, WSL's interop would give a worker under the separate user the person's Windows account, since WSL starts every Windows program as the person signed in to Windows, whichever Linux user asks.
A worker could run PowerShell, and with it read and change that person's Windows files, browser profiles and mail, and every network share they reach.
It could also run `wsl.exe --user root`, which opens a root shell in the same Linux machine without a password, and so undo the separate user altogether.
Hiding the drives alone does not stop this: a Windows program copied to a Linux directory still started with `/mnt` hidden, and failed only once `/run/WSL` was hidden too ([docs/verification/windows.md](../verification/windows.md)).
One confirmed root step names its commands before it runs them, so the person sees exactly what is done as root and a re-run changes nothing.

## Alternatives rejected

- Docker Sandboxes - documented for Ubuntu 24.04 with KVM or Windows 11 and not for WSL2, and the agent can still use every credential the sandbox proxies.
- Claude Code's own sandbox as the same user - no permission boundary against that user's files.
- Keeping the guard as the boundary - a denylist over commands that three rounds of hardening each left gaps in.
- Creating the user without a confirmation, or asking for root once per step - the person would not see what runs as root, or would be asked repeatedly.
- A worker group named in the machine profile - the install and the service unit fix `edi-work`, so another name would be one nothing sets up.
- Starting whichever tmux the service's `PATH` finds - a tmux on the person's own `PATH` alone would leave a service that is installed, never runs and has the install ask for the same root step at every update.
- `InaccessiblePaths=` for `/mnt/c` and `/mnt/wsl` - it leaves a second drive and `/mnt/wslg` open, and without `/mnt/wsl/resolv.conf` a worker resolves no host name, while systemd binds nothing back below an inaccessible path.
- `ProtectHome=yes` - it hides the worker user's own home along with the person's.
- Switching interop off in `/etc/wsl.conf` - it takes the core's notifications and calendar too.
- Remembering a declined step - it would add state to keep and a way to take the refusal back, for one question per update.
- Editing the machine profile from the install - the profile is the person's file, and parsing and rewriting it from a shell script risks changing it wrongly.
- Reading the machine profile from the install to decide whether to create the user - the install would parse YAML in shell, and a machine that wants the user would have to edit the profile before the install can make it.

## Consequences

- Good: a machine can be prepared for the worker user before any launch changes, and `edi health` shows what is still missing.
- Good: the install repeats nothing, so `edi update` costs a person nothing on a machine that is set up.
- Good: a worker that brings its own Windows program, or names an interop socket itself, still starts nothing on Windows from within the service.
- Bad: a worker in the service can use no tool, toolchain or file that lies in the person's home or under `/mnt`, and shares nothing with the core through `/tmp`.
- Bad: a worker in the service reaches no service on the system bus.
- Bad: the service holds the `resolv.conf` it started with, so if WSL replaces that file the service needs a restart to see the new one.
- Bad: a machine without a terminal cannot confirm, so its update skips the step until `EDI_CONFIRM_ROOT_STEPS=yes` is set or the install runs in a terminal.
- Bad: a person who declines the step is asked again at each update.
- Bad: the group membership applies at the person's next login, and a running core keeps its old groups, so a person who has just run the install logs in again and restarts the core before the core can reach the worker user's files.
- Bad: while the launch is unchanged the worker user protects nothing, and the report says so.
- Bad: a script of a project that calls `gh` or `glab` itself finds no login in a worker's shell, and a submodule or a large file kept on a private forge cannot be fetched from a copy.
- Bad: a worker sees of the forge only what the three reads show, so a question they do not answer goes to EDI.

## When to revisit

When workers launch as the worker user and one worker's reach into another's becomes a cost, or when a machine runs without systemd and the workers' service needs another supervisor.

## How we got here

- 23/11/2026: the captain chose, on the research board, that workers lose their reach through a separate worker user, built as slices S0 to S6, with the guard kept as a net (EDI-137).
- 23/12/2026: slice S1 installs the user, the group and the workers' service from `ops/install.sh`, names the user in the machine profile, and reports them in `edi health` (EDI-316).
- 29/12/2026: slice S2 moved the isolated copies and the task directories out of the EDI home into the workers' root, which the install makes at `/var/lib/edi-work`, and keeps the tracker's keys file from a worker's shell (EDI-317).
- 02/01/2027: slice S3 has the core push a worker's branch and read the forge for it, and launches every worker without a forge login (EDI-318).
- 02/01/2027: slice S5 confined the workers' service, so nothing it starts reaches a Windows program, a Windows file or the person's home, after an experiment on WSL2 showed that a second user starts PowerShell through interop and no longer does with `/run/WSL` hidden (EDI-320).
