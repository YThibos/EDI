---
name: update
description: >-
  Owns updating you: pulling the EDI repository, installing the build CI made for it or building and testing it natively, restarting the core and re-reading the anchor.
  Load it when the captain types /update or asks to update EDI.
user-invocable: true
---

# update

## Steps

1. Run `edi update` in the background: a download takes a few minutes, and a local native build and its tests take many more, so one call may outlive a foreground command.
2. It works in `~/EDI`, or in the clone `EDI_CHECKOUT` names, and refuses one with local changes.
3. It pulls with `--ff-only`, then runs `ops/install.sh`, which installs the build CI made and tested for the commit when every check of it is green and GitHub's record ties the downloaded file to this repository's CI run on that commit, and says so in one line.
4. When there is no such build, or it cannot be downloaded, verified or started on the machine, the install says why in one line and builds here as before: it installs the pinned tools the machine lacks with `mise install`, says in one line which, and runs `./mvnw -Pnative,hand-out verify` with the toolchain the clone's `mise.toml` pins, the `hand-out` profile writing the licence lists the install gathers with the build.
   Either way it installs `edi`, `edi-core`, `edi-speech` with its libraries, `helloedi` and the skill links, and records the commit.
   Report to the captain why CI's build was not installed when it says so, any root steps the install names as not run, and never confirm them yourself with `EDI_CONFIRM_ROOT_STEPS`.
5. `gh` downloads the build as the account it is signed in to, never through `GITHUB_TOKEN` or `GH_TOKEN`; when it is not signed in, tell the captain that `gh auth login` signs it in.
6. A pinned tool that cannot be installed, a failed build or a failed test leaves the installed build and the running core unchanged; report the failure with its output, naming the tool when it was the install.
7. It then restarts the core, after naming each validation whose review the restart cuts off, which the new core starts again: it waits until the old core has let go of the home, starts the new one and waits for it to answer; running workers keep running, and the store makes the restart a non-event.
8. When it says no core runs the new build, run `edi up --core-only` once the old core has exited, as the command says, and report the outcome.
9. Read `claude/primary/CLAUDE.md` of the clone again, as the command says: the rules may have changed.
10. A new primary session loads the new anchor, skills and memory; offer the captain `edi up` when the anchor changed.

## Limits

- You never edit Claude Code's settings for yourself: the captain adds their own allow rules, such as `Bash(edi *)`.
- Machine tools are the captain's own `/laptop-update`, not yours.
- An update leaves nobody a directory to trust by hand: every launch records Claude Code's trust in the task's own copy and task directory.
  A worker that already waits at a trust question gets it with `edi worker stop <task>`, then `edi worker relaunch <task>`.
- Report the new version in one line, with what changed for the captain in outcomes.
