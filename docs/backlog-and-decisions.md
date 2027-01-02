# The backlog, decisions and reports

The core keeps the backlog: tasks, the holds the captain puts on them, and the decisions waiting on the captain.
A task is a ship, which changes a project, a scout, which researches or designs, or a captain task, which only the captain can do and which needs no project.

## The backlog

```sh
edi project list                                    # the registry in $EDI_HOME/config/projects.yaml
edi task add --kind ship --project EDI --title "Fit the lamp" --key EDI-14   # EDI keys its work by its issue numbers
edi backlog --ready                                 # the queue, or only what nothing holds or blocks
edi task show fit-the-lamp                          # a task id, or the D number of its decision
edi task title fit-the-lamp "Fit the brass lamp"    # a new title, before the task is first dispatched
edi task questions fit-the-lamp --none               # its item was read before the build and leaves nothing open
edi task questions fit-the-lamp --asked D58,D59     # or it left these questions open, each answered by the captain
edi hold fit-the-lamp --kind deferral --reason "after the reports" --until 2026-11-01
edi hold order-the-lens --kind outside --on "the harbour board" --reason "the permit for the new lens"   # waits on someone outside, named on the board
edi release fit-the-lamp                            # every hold but its open decisions, which only their answers release
edi task add --kind ship --project EDI --title "Paint the lamp" --key EDI-15 --blocked-by fit-the-lamp   # waits until that work lands
edi task add --kind ship --project EDI --title "Oil the hinge" --key EDI-16 --size XS   # XS, S, M or L, or the Size row of a backlog item in --body
```

A task's size lets the dispatch rules route it, such as EDI's small implementation and bugfix items on Sonnet at high ([Configuration](configuration.md#the-dispatch-rules)).

A plan is a titled set of slices, each a task with its own key, its number in the plan and one wait: "after N merged", the default on the slice before, "after N landed", or "none" ([plans](decisions/plans.md)).
The primary enters it as JSON on standard input, and EDI shows each slice's stage, its wait and whether it is eligible to start.
Once a plan is entered, EDI dispatches each slice itself as soon as its wait is met, while the plan, its project and the captain's presence have room, and tells the primary of each.
It does so only under the captain's go: `decision` names a decision raised on a task keyed by the plan's umbrella key that the captain answered with an option that authorises promote, such as D44, or `message` cites the number of a message the captain typed in the primary session.
A slice from an item waits until `edi task questions` records its reading, as any ship from an item does ([research-first](decisions/research-first.md)).

```sh
edi plan add --from - < plan.json   # {key, title, project, report, decision, message, capacity, effort, slices: [{number, title, category, key, body, wait}]}
edi plan show EDI-52                # the plan's slices, their stages and waits, and which are eligible
```

EDI's own queued and held work is also one GitHub issue per item on its repository, each carrying its full spec, with a pickup script and protocol for a session that has only the repository ([docs/pickup.md](pickup.md), [backlog-in-the-repository](decisions/backlog-in-the-repository.md)).

Every ship and scout gets its work key at intake ([trackers-and-time-booking](decisions/trackers-and-time-booking.md)); [Trackers and time](trackers-and-time.md) explains where the key comes from.

## Sparks

An idea that is not thought through yet is caught as a spark, not put on the backlog, and the weekly round sorts it with the captain ([sparks](decisions/sparks.md)).
A message the captain types in the primary that opens with `Spark:` or `spark:` is caught the same way, as the captain's spark.

```sh
edi spark "A tide clock on the harbour wall"     # the time, the author, the session and the task acted on last
edi spark "Paint it blue" --project EDI          # or name the task or project it is about
edi spark list                                   # the open sparks, oldest first; --json for the whole record
edi spark backlog 3 EDI-190                      # it became that backlog item
edi spark fold 4 EDI-120                         # an existing item already covers it
edi spark drop 5 --reason "One lighthouse is enough."
```

## Decisions

```sh
edi decision raise fit-the-lamp --card - < card.json   # prints the decision's D number
edi decision answer D58 --option A --text "D58, A"     # the captain's words, verbatim
edi decision answer D58 --overtaken-by D61 --message 7 # closed as overtaken by D61's answer, on the captain's words, with no option
edi decision keep D58 --despite D61                    # D61's answer names D58, which still waits on the captain
edi decision list --open
```

A decision holds its task until the captain answers it ([captain-decisions](decisions/captain-decisions.md)), and its D number is assigned once and never reused.
A task waits on as many decisions as it has questions, each under its own number, beside any deferral, approval or outage entry that also holds it.
Raising the same card again, by its D number or with the same title, updates its open decision under that number; a card with a new title is a new decision, and once the captain answered, the new card is a new decision with a new number, and the answered one stays as he left it ([captain-decisions](decisions/captain-decisions.md)).
An answer releases only its own decision, so a task waiting on two decisions is answered by D number.
A card is `{"title", "context", "options": [{"key", "text", "authorises"}], "recommend": {"key", "why"}, "urgent"}`.
An option's optional `"authorises"` is `"promote"`, `"drop"` or `"discard-work"`: choosing that option is the captain's word for that act on the task, and no other answer is.
An answer whose card or chosen option names another open decision by its D number wakes the primary to have that decision closed as overtaken on the captain's words or kept, and the wake comes back at every start of the primary's session until one of the two happens or the decision is answered ([captain-decisions](decisions/captain-decisions.md)).
A task's ticket decision is never closed as overtaken: its wake offers `edi task key`, `edi task drop` on the captain's drop word or `edi decision keep` instead, and `--overtaken-by` on it is refused.
A decision closed as overtaken leaves every report at once, with a board it was bound to that holds nothing else open, and `edi decision list` shows it as "Closed as overtaken by D61" with the captain's words.
A running ship's decision waits in the console and reaches the captain in a round with the others raised within five minutes of the round's first; the optional `"urgent": true` is for a decision that blocks the captain's current work, which reaches him at once ([decision-rounds](decisions/decision-rounds.md)).

## Reports

One fleet snapshot sorts the open work into what waits on the captain, what is at work, what waits on others, what stands still, research done and what is charted next, and `edi sitrep` prints it as the boxed captain report ([captain-report](decisions/captain-report.md)).
The chat carries no report: the primary's reply says what the turn changed for the captain and what it needs, and the sitrep page is where the captain reads every open entry ([chat-and-sitrep](decisions/chat-and-sitrep.md)).
What waits on the captain is every open decision, whatever holds or blocks its task, every research board with questions or bound decisions he has not answered, and every request ready for his review; the report and the sitrep page both show them under "Needs your decision" ([fleet-snapshot](decisions/fleet-snapshot.md)).
A task that is dropped or finished no longer blocks any other task ([task-intake](decisions/task-intake.md)).

```sh
edi sitrep        # the boxed overview, read-only
```

Inside tmux the report fits the pane it runs in ([captain-report](decisions/captain-report.md)).
Every captain-facing card and report is linted for internal labels ([captain-facing-voice](decisions/captain-facing-voice.md)).
Every time a report, a decision list or a presence line shows is in the machine's own time zone, such as "Answered 2026-10-22 11:14 CEST", while the store, the event log and every API keep UTC instants ([time-zones](decisions/time-zones.md)).

## The captain's word

Acts only the captain may authorise, such as promoting a scout, dropping a task, discarding unlanded work or touching a secret, need the captain's own words from the current session ([captains-word](decisions/captains-word.md)).
The primary's hooks store every message the captain types and every dialog answer, numbered, so a word is cited by its number and never retyped.
A dialog option the captain chooses is their word by itself for the one act it opens with and the one task it names, such as `drop fit-the-lamp`.

```sh
edi captain messages                                                           # this session's stored messages, numbered
edi captain said --task fit-the-lamp --message 4                               # the captain's message 4, on a task
edi captain said --message 6 --line 2                                          # one line of a message, on what concerns no single task
edi decision answer D58 --option A --message 7                                 # a decision answered with a stored message or dialog answer
edi task promote survey-the-lamps --title "Fit the lamps"                      # a scout's ship, queued on the captain's word
edi task drop fit-the-lamp --discard-work                                      # on the captain's word; unlanded work only with --discard-work
edi task take fit-the-lamp --category implementation                           # the primary does it itself, on a do-it-yourself word
edi task finish fit-the-lamp                                                   # hands over a task the primary took, as a worker's done
edi task key fit-the-lamp SVC-40 --message 8                                   # a key after intake, answering an open ticket decision with message 8
edi worktree discard fit-the-lamp                                              # the copy and branch, on the captain's word; the task stays
```

A promoted scout queues a new ship ([captains-word](decisions/captains-word.md)).
