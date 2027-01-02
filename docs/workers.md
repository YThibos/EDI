# Workers

A worker is a Claude Code session that does one task in its own isolated copy of the project.
EDI dispatches it, steers it, supervises it and recovers it; the worker reports back through the `edi` command and never addresses the captain.
Every project change is a worker's: the guard refuses the primary a write in a project's clone or an isolated copy, except in the copy of the one task the captain told it in so many words to do itself, recorded with `edi captain said --task <task> --for do-it-yourself`, taken with `edi task take` and handed over with `edi task finish` ([do-it-yourself](decisions/do-it-yourself.md)).

## Dispatch

`edi dispatch` routes a task by its dispatch category, makes its isolated copy on a keyed branch from the fresh origin base, writes its brief, and launches a Claude Code worker on EDI's own tmux server with its own token, its hooks and attribution off ([dispatch-routing](decisions/dispatch-routing.md), [work-keys-and-branches](decisions/work-keys-and-branches.md), [isolated-copies](decisions/isolated-copies.md), [worker-sessions](decisions/worker-sessions.md), [worker-brief](decisions/worker-brief.md)).
The first dispatch of a ship from an item is refused until `edi task questions` records what reading the item found open ([research-first](decisions/research-first.md), [the backlog](backlog-and-decisions.md#the-backlog)).
A dispatch reads the machine profile, the registry, the dispatch rules and the craftsmanship rules from the EDI home (see [Configuration](configuration.md)).
A dispatch beyond a project's `capacity` waits until one of the workers working on that project stops working, and a finished worker, an idle one or one waiting on a question does not count ([dispatch-routing](decisions/dispatch-routing.md)).
A dispatch whose brief would run past 120 lines is refused, naming its longest section, and `edi brief --category` refuses it the same way ([worker-brief](decisions/worker-brief.md)).

```sh
edi brief fit-the-lamp --category implementation --spec - < spec.md   # the brief a dispatch would write
edi dispatch fit-the-lamp --category implementation --spec - < spec.md # isolated copy, brief, worker
edi dispatch rename-lamp --category mechanical --spec - --files src/Lamp.java < change.md
edi worker list                                     # serving workers, their route and last status
edi worker show fit-the-lamp                        # the worker from the store: its state, last status in full, open question, steers and pipeline
edi worker peek fit-the-lamp                        # the worker pane's last lines and what EDI reads in them
edi steer fit-the-lamp --resolves lamp-choice < answer.md
edi forge issue 12                                  # a worker: an issue of its project, with its comments
edi forge request 34                                # a worker: a pull or merge request, with its checks and comments
edi forge failed-log                                # a worker: the failed steps' log of its own request
edi status working -- tests pass                    # a worker reporting, under the token EDI gave it
edi inbox                                           # a worker reading its messages
edi inbox ack 1
```

The worker's copy is `copies/<project>/<task-id>` in the workers' root ([configuration](configuration.md#the-workers-root)), its brief and report are in `$EDI_HOME/data/tasks/<task-id>/`, and its tmux window is `<task-id>` in session `workers` on `tmux -L edi`.

## Opening a page

A worker looks at a page in the headless browser the core names in its environment: `EDI_BROWSER` holds its path, and `chrome-devtools-axi` uses it as it is, in a session of the worker's own ([workers-browser](decisions/workers-browser.md)).
EDI takes `google-chrome`, `google-chrome-stable` or `chromium` from the `PATH`, then the newest Chrome that Puppeteer fetched into `~/.cache`, and then the newest that Playwright fetched there.
`edi health` says so when there is none or it does not start, with the browser's own complaint; on Ubuntu 24.04 the packages `libnspr4`, `libnss3` and `libasound2t64` hold the libraries a fetched Chrome usually misses.
When a person can see the change, a ship's brief asks the worker to keep screenshots of it in the task directory and to name them in the delivery note; no worker posts a picture, since it holds no login to the forge.

## Reporting and steering

Workers report with `edi status` and read `edi inbox`.
A worker holds no login to the forge: EDI pushes its branch, and `edi forge` reads issues, requests and failed checks for it ([worker-user](decisions/worker-user.md)).
`edi steer` delivers a message at the worker's next stop or its idle prompt and proves it arrived ([steering](decisions/steering.md)).
A worker's `done` is refused while a message waits unacknowledged in its inbox ([delivery](decisions/delivery.md)).
A worker's `needs-decision` or `blocked` is addressed to EDI, so the sitrep page shows its task as with EDI, the sitrep draws a `Waiting on EDI` entry for it in the decision zone, and once a steer that resolves its key is sent the question no longer shows ([fleet-snapshot](decisions/fleet-snapshot.md)).

## Guards

- A pre-tool guard refuses pattern kills, tmux without a socket, `tmux kill-server` on any socket, forced or base-branch pushes and merges, commits, pushes and merges that skip the git hooks, and keeps secrets from a shell and from `Read` ([pre-tool-guard](decisions/pre-tool-guard.md)).
- A mechanical task's done counts only once every file it changed is one its dispatch names and the project's `verify` command passes; otherwise an implementation worker takes over in the same copy ([mechanical-tasks](decisions/mechanical-tasks.md)).
- Each copy's `commit-msg` hook refuses agent trailers, subjects without the work key and subjects longer than 200 characters ([isolated-copies](decisions/isolated-copies.md)).
- EDI refuses any push from an isolated copy to a repository its project does not register ([forge-adapters](decisions/forge-adapters.md)).
- `edi` refuses to fall back to the default EDI home inside an isolated copy, a validation's working directory or under a test runner, and the core refuses the home token without the primary's launch key every change to the fleet, so a worker's tests and validations never reach the captain's fleet ([api-access](decisions/api-access.md)); the validation pipeline's agent runs under the same pre-tool guard ([pipeline-agent](decisions/pipeline-agent.md)).

## Supervision

A supervision round judges each worker from its hooks, its tmux server and the machine's boot ([supervision](decisions/supervision.md)).
It parks a worker that stopped on a usage limit and resumes it after the reset ([recovery](decisions/recovery.md)).
It reads each working worker's transcript for a full context, which Claude Code reports through no hook, and wakes the primary at once; a steer to such a worker waits in its inbox for the fresh session ([supervision](decisions/supervision.md)).
It reads each busy worker's transcript for a turn that ended while EDI could not take its stop hook, such as during a core outage, marks the worker idle, sends it a message to carry on so the steers that waited reach it, and wakes the primary; a turn that ended on an error instead leaves the worker stopped on an error and gets no message ([supervision](decisions/supervision.md)).
The machine profile's `supervision` section sets when an idle worker has waited too long, when a paused one resurfaces, and how often an unanswered question is raised again.
A worker's `needs-decision` or `blocked` comes back to the primary as a `question-unanswered` wake every `supervision.questionReminder` (ten minutes) until a steer that resolves its key is sent, except while the captain is away; `edi health` lists each open question with its age.
A worker whose turn ended on an error does nothing and cannot report, so every listing shows it as `stopped on an error since <time>`, and a `stopped-on-an-error` wake raises it at once and every `supervision.questionReminder` until it works, reports, or is stopped; `edi worker stop` then `edi worker relaunch` puts it right ([supervision](decisions/supervision.md)).
A launch records Claude Code's trust in the task's copy and its task directory, so its worker starts without a question; a worker that is asked to trust a directory all the same reads as `launch failed`, and an `asked-to-trust` wake names the directory within a minute ([supervision](decisions/supervision.md)).
A worker whose item becomes urgent while it runs on a model below the one for urgent work works on, and an `urgent-on-a-smaller-model` wake tells the primary once, within ten minutes, with both models; where the captain's override holds it on the smaller model, the wake is `urgent-on-an-override-to-a-smaller-model` instead, since a relaunch is refused there and a stop and a new `edi dispatch` with `--override-model` move it ([dispatch-routing](decisions/dispatch-routing.md)).
A dispatched worker that has reported no status and ended no turn ten minutes after its launch is raised the same way, as a `silent-since-launch` wake; a resumed or fresh incarnation carries on work already begun and is not raised so.

## Recovery

Two or more dead workers go on a numbered outage hold list that `edi recover` answers one number at a time, resuming the recorded session in the task's own copy ([recovery](decisions/recovery.md)).
A resume runs on the Claude login the worker was launched on (see [Claude logins](configuration.md#claude-logins)).
A worker whose context is full, or whose session left no transcript on that login, cannot be resumed, so `edi worker relaunch` and `edi recover <n> resume` start it afresh in its own copy on its project's login and say so; every fresh start writes `handover.md` beside the brief with the branch, the commits, the uncommitted changes, the pipeline, the plan and the last status ([recovery](decisions/recovery.md)).

```sh
edi worker relaunch fit-lamp                        # resume a dead or stopped worker's session in its own copy, or start a full context afresh
edi worker relaunch fit-lamp --fresh                # start a dead or stopped worker afresh with a handover, on the captain's word
edi worker stop fit-lamp                            # signal the worker's processes and what it left running in its copy
edi recover                                         # put dead workers on the numbered outage hold list and show it
edi recover 2 resume                                # answer one number, as the captain named it
edi recover 4 fresh --effort medium
edi recover 5 drop                                  # drop an outage entry's task, on the captain's word
```
