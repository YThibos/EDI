# Each task works in a clone of its own outside the EDI home, and the core reads that clone only by fetching from it

**Kind:** Architecture

## Context

The old harness drew workers' copies from a shared pool of numbered slots, and relaunches more than once landed a worker in another task's copy.
Workers must never touch the captain's checkouts or the project clone's primary directory (I-07), and must branch from the freshly fetched origin base (I-13).
Every commit must refuse agent trailers and a subject without the task's key (I-09, I-10), and every push must pass the publish guard (I-38).
Workers are to run as a user of their own that can neither read the EDI home nor write the owner's clone ([worker-user](worker-user.md)).
A git worktree of the clone keeps its refs and objects in the clone, so whoever commits in one writes the owner's clone.
Git runs programs that a repository's own configuration names, such as `core.fsmonitor` on a `git status`, so a git command run in a copy runs, as the person who runs it, whatever the copy's worker wrote there.

## Decision

The workers' root holds everything a worker writes: `copies/<project>/<task-id>`, `tasks/<task-id>`, `objects/<project>.git` and `hooks/<task-id>` (`WorkersRoot`).
It lies where `workers.directory` in the machine profile says, else where the `edi.workers.directory` setting says, else beside the EDI home in a directory named after it with `-work` added.
`ops/install.sh` makes `/var/lib/edi-work` for it in its confirmed root step, owned by the person, in the group `edi-work` and setgid with mode 2770, so what is made in it keeps the group.
A place the profile names must exist and be writable; the default place is created by the core for its owner alone.

Each copy is owned by the user its worker launches as, which is the person's own user until workers launch as the worker user (EDI-319).
Until then this layout protects no secret: a worker still reaches whatever the person reaches.

`IsolatedCopies.prepare` reuses a task's copy when it is one it made, on the task's branch, or makes it after a fetch of the clone's `origin`, on a new branch from `origin/<base>`, the task's base or else the project's; the parent must resolve inside `copies/` before anything is made.
`WorkersClones` clones with `git clone --shared` from the project's bare repository in `objects/`, which borrows its objects by the same alternates file as `git clone --reference`, points the copy's `origin` at that same repository for a fetch and at the forge for a push, and carries over the clone's settings that concern more than one repository.
The project's repository in `objects/` is filled by a fetch from the owner's clone, is owned by the core's user, is read-only to the group and never prunes an object, since a copy could still borrow it.
Every fetch the core makes for a validation, a push or its own refresh of the clones also brings that repository up to date, so a worker's `git fetch` gives the origin as EDI last fetched it, without a login (`ProjectOrigins`).
`IsolatedCopies.requireIsolated` holds before every launch, on real paths: the copy lies inside `copies/`, is not the project's clone, is a repository of its own and borrows from that project's objects.
No pool is kept, and a copy is removed only by cleanup after the landed-work test or on the captain's word ([cleanup](cleanup.md), [captains-word](captains-word.md)).

The core never runs git with a copy as its working tree and never adds one to `safe.directory`.
`WorkersCopies.headOf` fetches the copy's head, branches, latest stash and its view of its own branch on the forge into the owner's clone under `refs/edi/copies/<task-id>/`, after checking that the copy's `.git` is a plain directory that points nowhere else, and every question about commits is then asked in the clone.
Before a copy is deleted every stash its stash log names is fetched to `refs/edi/copies/<task-id>/kept-stashes/`, where it stays, since no landed-work test reads stashes.
Uncommitted work is read by copying the files that are not ignored to a directory of its own under `edi-snapshots/` in the clone's git directory, comparing them there with that repository, and deleting it again (`CopySnapshot`); one a stopped core left behind goes when the copy is retired.
The branch a copy has checked out, and the branch it tracks, are read from its `HEAD` and `config` as plain text.
`ReadOutgoingWork` translates the revisions of a publish check on a copy into the commits the clone fetched ([publish-guard](publish-guard.md)).

`CopyHooks` writes a `commit-msg` and a `pre-push` hook from `edi-core`'s `git-hooks/` templates into `hooks/<task-id>` and points the copy's `core.hooksPath` there, at every launch.
The `commit-msg` hook is POSIX shell with the key filled in, refusing a subject without the key, a subject longer than 200 characters, any `Co-authored-by` line, a `Signed-off-by` naming a model, agent or tool, and a "Generated with" line.
The `pre-push` hook runs `edi publish-check` with git's push URL on the commits each pushed ref adds to both its remote branch and the base, `origin/<base>..<local head>` excluding the remote branch's head, and refuses the push when `edi` is missing or the check fails ([publish-guard](publish-guard.md)).
A task works on one project; the project's clone alone gets a credential helper bound to its forge account, and the copy's configuration resets any helper of the machine ([forge-adapters](forge-adapters.md)).

At its start the core moves the task directories to `tasks/` and leaves a link at `data/tasks` in the home, so every path written through the home still opens (`TaskDirectories`).
It moves them again when the machine profile names another place, and refuses to choose when both places hold some.
The core does not start while an open task still has a copy under the home's `worktrees/` or in a place the task directories have left, and names each of those tasks with its copy (`CopiesOutsideTheHome`, `OpenTasks`).
`edi-core check-start` answers the same question without starting or moving anything (`StartCheck`), and also refuses while the project registry names a validation other than `edi`, leaving a registry it cannot read to the core, which names it when it reads it ([validations](validations.md)); `ops/install.sh` asks it of the core it built before it replaces the installed one, so a refused update leaves the running version in place.

## Why

An address derived from the task cannot be reassigned, so the slot incidents cannot recur, and every path check uses what the filesystem reports, so a symbolic link cannot pass for an isolated copy.
A clone of its own is the only layout in which a second user can commit without write access to the owner's clone.
Borrowing from the owner's clone itself would need the worker user to read into the EDI home, so the objects are kept once per project where the group may read them.
A fetch reads objects and refs and starts no program the copy names, while `git status`, `git diff` and `git log` in a copy can each be made to run one; keeping git out of the copies removes that whole class instead of listing settings to switch off.
Refusing the start over copies in the old place keeps one layout in the code: the captain chose that an update waits until those tasks are finished (EDI-317).
The hooks lie outside the copy, nothing in the working tree carries them, and a shell hook keeps working when the core is down.

## Alternatives rejected

- A pool of pre-created copies - faster first start, at the cost of the reassignment failure class.
- Git worktrees of the clone in a shared directory - the worker user would need write access to the owner's clone.
- `git clone --reference` on the owner's clone - with the EDI home closed to the worker user, every git command in the copy fails on the missing objects.
- A full clone without borrowed objects - every copy would hold the project's whole history.
- `safe.directory` and a list of settings overridden on each command - the core would run in a repository a worker configures, and the list is only as good as the next git version leaves it.
- Moving open copies to the new place at the update - it would have to rebuild copies while their workers are away from them, for a one-time change that finishing the open tasks avoids.
- Checking path text only - a symbolic link would lead a worker outside the root.
- `GIT_CONFIG_*` variables, a hook that calls the core, or a hooks directory in the working tree - drops inherited configuration, blocks commits while the core is down, or shows as untracked files.

## Consequences

- Good: a task's copy is findable from its id alone, and AT-07a, AT-09 and AT-10 run real commits and refusals in real copies.
- Good: AT-07c plants `core.fsmonitor`, hooks, filters and other programs in a copy's configuration and proves that none runs while the core reads, checks, validates, lists and deletes the copy.
- Good: AT-07d proves from the permissions that the worker user can neither read the EDI home nor write the clone once the core has closed the home at its start, and on a machine without that user, such as CI, the system's own user `nobody` stands in for it.
- Bad: the first build in a new copy starts cold, and a task across several projects cannot be dispatched yet.
- Bad: an environment exporting `GIT_CONFIG_*` with `core.hooksPath` would override the hooks; EDI's own launches unset them ([worker-sessions](worker-sessions.md)).
- Bad: a worker that owns its copy can point `core.hooksPath` elsewhere, as it could before; the publish check of EDI's own push is what holds.
- Bad: the mechanical check's build and the Verify stage still run code a worker wrote as the core's user ([mechanical-tasks](mechanical-tasks.md), [validations](validations.md)).
- Bad: once workers launch as the worker user, the core fetches from a repository another user owns; git 2.56.1 serves such a fetch under its own test switch for a foreign owner, and no test has shown it with a real second user yet (EDI-319).
- Bad: the task directories moved out of the home keep the group and mode they had, so the worker user cannot reach the ones from before the move by the root's group (EDI-319).
- Bad: Claude Code's global configuration keeps the trust entries of every copy and task directory after they are gone.
- Bad: a worker's fetch shows the base as the core last fetched it, so after a merge EDI did not follow, its `edi validate` is what finds the branch behind, and costs it a second round.
- Bad: a submodule in a copy counts as a nested repository, so the landed-work test names it.
- Bad: a worker's status line names its branch without marking uncommitted changes, which only a git command in the copy could tell.
- Bad: Claude Code keeps its own project memory per repository, so what it noted in one copy is not read in the next; what must last belongs in EDI's memory or the project's files.

## When to revisit

When workers launch as the worker user, a task needs copies of several projects at once, making a copy becomes slow, the objects kept per project grow too large, or a project needs git hooks of its own beside EDI's.

## How we got here

- 15/10/2026: the specification replaced the slot pool with task-addressed worktrees.
- 16/10/2026: slice S3 built the copies, their checks and the hooks through worktree configuration.
- 27/10/2026: the `pre-push` hook judges only the commits new to both the remote branch and the base, so neither a merged base nor a tightened rule strands a push (EDI-78).
- 29/12/2026: a copy became a clone of its own in the workers' root outside the home, with the task directories beside it, and the core reads it by fetching and keeps its stashes in the project's clone when it goes; the captain chose to build the layout before workers launch as the worker user, and to have the core refuse to start over open copies in the old place (EDI-317).
- 29/12/2026: `edi-core check-start` also refuses a registry that names a validation other than `edi`, and with no-mistakes removed no copy leaves a gate repository behind (EDI-350).
- 02/01/2027: a copy fetches from the project's repository in `objects/` and holds no credential helper, since a worker holds no forge login (EDI-318).
