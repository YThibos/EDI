# A plan is a titled set of slices, each a task with its own key and one wait on an earlier slice's stage

**Kind:** Design

## Context

Until now the only plan in EDI's domain was research first: one scout, one ship waiting for it ([research-first](research-first.md)).
The EDI-52 plan was twenty tasks titled by hand with their order in their notes, none carried a dependency, and its first three slices were dispatched together with the order held in the primary's head.
A registered project's plan of eleven slices kept its order in prose only.
`--blocked-by` waited for the blocker to be cleaned up, so it could not say "after it is merged".
Each slice needs its own key, because tasks that share a key share a branch ([work-keys-and-branches](work-keys-and-branches.md)).
The captain chose Q8 A in round 1 of the EDI-74 research: each slice names its wait, after N merged by default, after N landed, or nothing.

## Decision

`domain/plan/Plan` is a `PlanHeading` and its slices.
The heading holds the plan's title, its umbrella work key, which is the plan's name, the project its slices work on, the report it came from, its go (`PlanGo`), its capacity, the slices working at once, and, when the captain gives it, an effort word.
A `Slice` is a task with its number in the plan, its dispatch category and one `SliceWait`: `After` a slice number reaching an `AwaitedStage`, MERGED or LANDED, or `None`.
`PlanDraft` is the plan as it is entered: it orders the slices by number, gives a slice that names no wait "after N merged" on the slice before it, and refuses a number used twice, a key shared by two slices and a wait on a slice that is not earlier in the plan.
`domain/task/Wait` is any wait of one task on another, read against the stages of [task-lifecycle](task-lifecycle.md): it names the task waited for, the stage awaited and the stage that task is at, and it is met once that task reaches the stage awaited or closes, since a closed task blocks nobody ([task-intake](task-intake.md)).
`--blocked-by` is "after landed" on the named task (`Wait.afterLanded`), which is what it meant: its blocker was waited for until it was cleaned up, and every ship that is cleaned up has landed first.
`TaskStore.waitsOf` returns a task's waits, those on its blockers and the one its plan gives it, and `DispatchTask`, `LaunchWorker`, the backlog, `edi task show` and the fleet snapshot all read that one list, so a slice whose wait is not met is not dispatched by hand either.
`SliceStanding` is a slice with its task and the waits `TaskStore.waitsOf` returns for it, and `isEligible` says the slice may start: its task is queued, not held, and every wait is met.
`edi plan add --from -` takes the plan as JSON on standard input (I-36), with per slice its number, title, category, key, body and wait; `AddPlan` queues each slice as a ship through `AddTask`, so every intake rule of a task holds for a slice, and stores the plan and a `SlicePlanned` event on each slice in one transaction.
`AddPlan` refuses a second plan on the same umbrella key and a capacity above the project's own (`task.plan-intake`); a slice's category is checked against the dispatch rules when the slice is dispatched.
The slices of a plan, with every task keyed on the plan's key or on a slice's own key, are one ticket under the plan's key (`Tickets.gather`), holding the ships that joined its keys in its current round as on any ticket, so their steps after the merge gather into one box on the captain's list ([captains-list](captains-list.md)).
`edi plan show <key>` prints the heading and each slice with its task, key, stage and wait, and marks the eligible slices.
A plan with a slice started and a slice still to land shows as one row under At work on the sitrep page while a slice of it runs, or under Standing still while none does, and as one item in the captain report's AT WORK or STANDING STILL section, and its slices show nowhere else among the ongoing and queued work ([fleet-snapshot](fleet-snapshot.md)).
A slice that is not eligible names what holds it back, worded as the backlog words it: each of its holds, and each unmet wait of its task outside the plan, such as the scout a research-first dispatch queued for it.
The backlog, `edi task show` and the console name only the waits not yet met, so a task whose waits are all met is never shown as waiting.
`V29__plans_and_their_waits.sql` adds the `plan` and `plan_slice` tables; a slice's wait refers to an earlier slice of the same plan by a foreign key and a check.
Each supervision round, after the deferred dispatches, `DispatchEligibleSlices` dispatches the plan's slices itself, so nobody dispatches a slice by hand ([supervision](supervision.md)).
It takes every plan that still has a queued slice, oldest first, and its eligible slices in their order, and dispatches each through the same `DispatchTask` as a dispatch by hand, with the slice's category, while three things hold: the plan has a free place, its project has room for another worker, and the captain's presence allows one more (`RoomForAWorker`, [dispatch-routing](dispatch-routing.md)).
A plan's free places are its capacity less the slices that take a place: those WORKING or CHANGING, and those dispatched but still QUEUED and not eligible, such as a ship waiting on its own research; a slice frees its place once it is delivered and takes it again while it is changed.
A slice dispatched before that is eligible again, once its research has landed or after its launch failed, counts as any other eligible slice, so the round dispatches it again in its turn rather than counting it against its own place.
A slice dispatched before, such as a ship whose research went first, keeps the category of its dispatch.
Dispatch stays serialised in `DispatchTask`, so the round and the primary never choose a branch number at once ([work-keys-and-branches](work-keys-and-branches.md)).
A plan dispatches itself only when its go cites a stored word of the captain (`PlanGo`, `CaptainsGo`), checked in code each round: a decision written as its number, such as D44, raised on a task keyed by the plan's umbrella key and answered by the captain with an option that authorises promote, or a message the captain typed, cited with `"message": <n>` when the plan is entered and stored with its session (`V36__a_plan_cites_its_go.sql`).
A plan whose go cites neither dispatches nothing, and the primary is woken once with why; that go covers every slice, so the core asks no word of the captain per slice.
Each slice the round dispatches records `SliceDispatched` and wakes the primary once, telling it which worker took the slice up, or that its research goes first, so it dispatches nothing for it.
A slice whose item was not read for what it leaves open is refused like any ship from an item ([research-first](research-first.md)).
A slice the round cannot dispatch records `SliceNotDispatched` with the refusal and wakes the primary; the round tries again each time, gives the slice's place to the next eligible slice meanwhile, and wakes the primary again only when the reason changes or after the core restarts.
The effort ceiling stays high for every slice unless the plan names an effort above it and the captain's word is recorded on the plan with `edi captain said --plan <plan> --for effort-above-high`, a word that lasts as long as the plan does, across primary sessions, as its go does: then `DispatchTask` dispatches each slice, by hand or in the round, on the model its dispatch rules choose, at the plan's effort, as the captain's override with the reason "the effort word for the plan", and the dispatch keeps it for the slice's relaunches ([captains-word](captains-word.md)).
The word names an effort and no model, so the dispatch records that no model was named, and an urgent slice runs on the model for urgent work at the plan's effort, also when its item became urgent after its first dispatch ([dispatch-routing](dispatch-routing.md)).
Without that word a slice of such a plan whose route names an effort is refused, and the refusal names the command that records it; a slice whose route names no effort runs on that route, a task outside the plan is never lifted by the word, a plan that names no effort above high runs its slices on the route their dispatch rules choose, and a captain's override above high on a slice dispatched by hand still needs the word on that slice ([dispatch-routing](dispatch-routing.md)).

## Why

The order of a plan's work is stored once, beside the tasks it orders, so nobody keeps it in notes or in the primary's head.
A slice can wait for a merge rather than a cleanup, which lets the next slice start as soon as the work it builds on is in the base branch.
One list of waits, read the same way by dispatch, the backlog and the reports, means a wait cannot be honoured in one place and ignored in another.
Entering the whole plan in one call and one transaction leaves either every slice queued with its wait or nothing at all.
The captain chose Q9 A: the core dispatches the next slice once its wait is met and the plan has room, so a plan costs one go instead of a go per slice, and its order no longer depends on the primary remembering it.
Reading the item of a slice stays the primary's, since the go settles the plan and not what each item leaves open, and the readings can be done together when the plan is entered.

## Alternatives rejected

- A wait on any task, as `--blocked-by` - the plan's order is in slice numbers, and a slice waiting outside its plan would make the plan's order something no plan shows.
- Several waits per slice - the captain chose one wait per slice (Q8 A), and the plans so far needed no more.
- Storing a slice's wait as a blocker of its task - a wait on a merge is not a blocker, and closing the awaited task would erase the plan's recorded order.
- Waking the primary each round a slice's dispatch is refused - the same refusal would reach it every 30 seconds.
- Holding a slice's place while its dispatch is refused - one slice that cannot start would stall every later slice of its plan.
- Trusting the go as the line of text the plan was entered with - authority is checked in code against the captain's stored word, never taken from a line any session can write.
- A plan id of its own - the umbrella key already names the plan everywhere the captain reads it, such as "the EDI-52 plan".
- A wait on a dropped slice that is never met - the plan would stall with no command to change the wait, and a closed task blocks nobody elsewhere in EDI.

## Consequences

- Good: `edi plan show` answers what can start next without reading notes or the forge.
- Good: the primary's by-hand plan habits, queueing the next step before a merge and reading the forge for merge order, expire with this work.
- Good: a plan dispatches itself once the items of its slices are read, so after the captain's go the only prompts left are the questions those items leave open, and the primary hears of each slice as it starts.
- Bad: a slice from an item waits for the primary to read it, and for a round of at most five questions where it leaves something open.
- Bad: a slice whose dispatch is refused keeps being tried each round until its cause is put right or the slice is held.
- Bad: a plan entered with a go that cites no stored word of the captain never dispatches itself, and as a plan cannot yet be changed, its slices are dispatched by hand or the plan is entered again.
- Bad: a slice's wait and a task's blockers are stored in two tables and joined when they are read.
- Bad: a plan cannot yet be changed once entered; a wrong slice is dropped and entered again outside the plan.

## When to revisit

When a slice needs to wait for more than one earlier slice, or a plan needs to change its slices after it is entered.

## How we got here

- 26/10/2026: the EDI-74 scout found plans kept in notes and in the primary's head, and proposed plans as a first-class domain object; the captain chose Q8 A, Q9 A and Q10 A.
- 13/11/2026: plans, slices and their waits entered the domain and the store, with `edi plan add` and `edi plan show`, and `--blocked-by` became "after landed" (EDI-88).
- 24/11/2026: the supervision round began dispatching each eligible slice within the plan's and the project's capacity and the captain's presence, and waking the primary with each, only under a go that cites the captain's stored word, a rule settled while the captain was away and his to change; a slice dispatched but still queued keeps its place until it is eligible again (EDI-89).
- 24/11/2026: a slice that is not eligible names each of its task's holds, since a task waits on several at once (EDI-87).
- 02/12/2026: a plan's effort above the ceiling applies to every slice under one captain's word on the plan, which lasts as long as the plan, and the slice's relaunches keep it (EDI-71).
- 21/12/2026: the sitrep page and the captain report show a plan underway as one row with its counts, its strip of slices and its next slice, in place of one row per slice (EDI-93).
- 21/12/2026: a plan's slices gather into one ticket under the plan's key, built once in the domain and holding the ships that joined its keys in its current round, so their steps after the merge show as one box (EDI-397).
- 22/12/2026: a plan underway shows under At work only while a slice of it runs, and under Standing still otherwise (EDI-276).
- 02/01/2027: the lift records that it names no model, so a lifted slice whose item is urgent runs on the model for urgent work and is not taken for a captain's choice of model (EDI-546).
- 02/01/2027: a slice from an item is refused until its item is read for what it leaves open, like any ship, on the captain's answer of 2 January 2027 (EDI-501).
