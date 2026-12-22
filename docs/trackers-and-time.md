# Trackers and time

## Work keys

Every ship and scout gets its work key at intake: the next EDI-native key of its project, a ticket the captain chooses or has created through a decision on a JIRA project, or the key it was given once its tracker confirms it ([work-keys-and-branches](decisions/work-keys-and-branches.md), [trackers-and-time-booking](decisions/trackers-and-time-booking.md)).
The key names the task's branch and starts every commit subject.

```sh
edi task add --kind ship --project hobby-tool --title "Fit the lamp"           # the next EDI-native key, such as HOBBY-4
edi task add --kind ship --project example-service --title "Fit the lamp" \
    --issue-type Story --epic EXAMPLE-9 --labels lighting --priority Major     # a decision: an open ticket or the drafted one
edi decision answer D59 --option B --text "D59 B"                              # the captain's answer creates and fills the ticket
```

## Trackers

A project's registry entry names its tracker, `tracker: { kind: jira|edi|github|none, projectKey: KEY }`, and the tracker port has an adapter for each kind ([trackers-and-time-booking](decisions/trackers-and-time-booking.md)).
A `github` project keys its work by its GitHub issue numbers: EDI never allocates a key there, and a ship or scout is added with `--key <KEY>-<the issue's number>` once its issue is open ([work-keys-and-branches](decisions/work-keys-and-branches.md)).
The machine profile's `tracker` section says whether this machine reaches a JIRA instance (`kind: jira`, with its `baseUrl`, the keys file section holding the access token, the evergreen tickets, the workflow's statuses in their forward order, the `workingStatus`, `readyForReviewStatus` and `mergedStatus` a ticket moves to with its task, the `issueType`, the `epicLinkField`, and for the drift report the `reviewStatuses`, the `implementedStatuses` and the `doneStatus`) or none (`kind: none`).
EDI reads the access token at the moment of each call and never shows it ([trackers-and-time-booking](decisions/trackers-and-time-booking.md)).
The evergreen tickets are named by their role, such as `coordination` and `tooling`; the console's Week view shows each task's time against the ticket the core books it on, the `tooling` ticket for a project that is not on the machine's JIRA, and against none where the core books nothing, as a read-only summary, since the core alone books worked minutes ([trackers-and-time-booking](decisions/trackers-and-time-booking.md)).
A JIRA ticket's status follows its task's stage, along the shortest path the tracker offers ([trackers-and-time-booking](decisions/trackers-and-time-booking.md)):

| The task | The ticket |
|---|---|
| is dispatched for the first time | joins the active sprint and moves to `workingStatus`, back to it from a later status when a later slice starts |
| has its draft recorded | links the draft |
| enters READY, its request ready for review | moves on to `readyForReviewStatus` and joins the active sprint if it is in none |
| is merged into its base | moves on to `mergedStatus`, never further |

A ticket already at or past `readyForReviewStatus` or `mergedStatus` is not moved back by its task, and a move the tracker refuses, or a status the profile does not name, reaches the primary as a ticket refusal.
An evergreen ticket only gets worklogs: EDI never places it in a sprint, links a draft to it or moves it after a merge, and EDI knows a ticket as evergreen only while the machine profile lists it.
[examples/edi-home/config/machine.yaml](../examples/edi-home/config/machine.yaml) shows a profile with JIRA; a machine without JIRA or time booking sets `tracker.kind: none` and leaves `time` out.

## The story of a merged ticket

A project whose tracker is JIRA names `storyDirectory` in its registry entry, the directory of its repository that holds its story files.
Once a task's merge is recorded and the project's clone holds it, the core finds the story file named after the task's work key on the freshly fetched base branch and writes its text, as it is, to the ticket's description, so a merged ticket never shows a stale description.
The push writes the description only.
A story file is a Markdown file named after the work key, such as `SVC-40.md` or `SVC-40-harbour-lamps.md`, that holds a `key:` line naming the same key.
A project without `storyDirectory`, a task with no key and a task that books time on an evergreen ticket push nothing.
A ticket with no story file, with several, or whose file carries another key, or none, is skipped, and the line `edi merged` prints names why.
A push the tracker refuses or cannot take is recorded on the task and reaches the primary as a ticket refusal, and the task's clean-up goes on.
Each task is pushed once, and the text goes through the same vocabulary check as every other write to the project's tracker.

## Walking a ticket and finding drift

`edi tracker walk <KEY> "<state>"` moves a ticket to a state with one call, as the primary only.
JIRA offers no direct move between distant states, so the walk takes the shortest path through the transitions the tracker offers, learning each issue type's workflow as it goes and keeping what it learnt in the store ([trackers-and-time-booking](decisions/trackers-and-time-booking.md)).
A step the tracker refuses stops the walk, and the refusal names the steps taken; a tracker that cannot be reached or answers with a server error ends the walk with that error.

`edi tracker drift <project>` lists the tickets whose state disagrees with the repository: work merged while the ticket is before its merged state, a story or bug in Done before its work reached the project's `production` branch, a ticket in a review state with no open request, and a ticket in an implemented state with no commit on the base branch.
A check the profile or the project's registry entry gives no means to make is listed under "Not checked", never passed in silence.

```sh
edi tracker walk EXAMPLE-7 "Ready For Prd"          # the shortest path, step by step, stopping with the steps taken if one is refused
edi tracker drift example-service                    # tickets that disagree with the repository, and the checks it could not make
```

## Time

EDI writes the activity ledger, `$EDI_HOME/state/fleet-ledger.jsonl`, when the machine profile's `time.fleetLedger` is on ([trackers-and-time-booking](decisions/trackers-and-time-booking.md)).
EDI measures each task's active time from its timeline: the stretches a worker spent working, without the time it waited on a decision, a hold or the captain.
`edi task show` prints it as "Worked: active 2h19m of 3h11m" against the wall clock since the first dispatch ([trackers-and-time-booking](decisions/trackers-and-time-booking.md)).
On a machine whose profile names JIRA, the core books that time as worklogs itself, and the ledger carries no worked minutes: at the task's accepted done, the whole minutes worked up to it, and at its clean-up, only the minutes worked since, so a fix round after the done is booked once and a second clean-up books nothing.
A worklog starts at the first stretch of work it books, in the machine's time zone, and its comment is the task's title and nothing else.
A title that carries internal vocabulary is refused at intake and at a task's first dispatch, and `edi task title <task> "<title>"` rewords a task not yet dispatched.
A task on a project whose tracker is the machine's JIRA books on its own ticket, and any other task, such as one keyed `EDI-<n>`, books on the profile's `tooling` evergreen ticket; a machine without a tracker books nothing.
A worklog the tracker refuses reaches the primary as a ticket refusal, and its minutes are booked at the next booking moment.
The core books only tasks first dispatched after it began booking; a task already open then stays under the hand booking it had.
It asks workers for the time they worked, as a `worked:` line in their report, while `time.requireWorkedLine` says so ([worker-brief](decisions/worker-brief.md)).

## Research first

EDI can plan unplanned work in a research task before an implementation worker builds it, measuring that pilot against unplanned ships until the captain decides ([research-first](decisions/research-first.md)).
With `"researchFirst": true` on `implementation-unplanned` or `bugfix` in `config/dispatch-rules.json`, a ship's first dispatch adds and launches a research scout that writes the plan, and the ship waits for it.
Dispatching the ship again once the scout is done runs it as `implementation` with the plan in its brief.

```sh
edi dispatch fix-horn --category bugfix --cause-unknown                         # research first, when the dispatch rules switch it on
```
