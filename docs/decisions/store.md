# One SQLite store, written only by the core, keeps current state in tables and history in the event log

**Kind:** Architecture

## Context

The old harness kept its state in Markdown and status files guarded by lock files, and concurrent writes from hooks were a recurring source of trouble.
EDI needs transactions, a decision-number sequence and an append-only event log, with no database server to run.
State must never be rebuilt by replaying events: the system is consistent by design.
SQLite serialises writers, and a transaction that reads before it writes must upgrade to the write lock, which SQLite refuses at once with `SQLITE_BUSY` when another writer committed in between.
The core runs as a native image, where Spring's `@Transactional` proxies are generated ahead of time, and the use cases must be testable without a Spring context.

## Decision

The store is one SQLite file per home, `$EDI_HOME/data/edi.db`, in WAL mode with foreign keys on and a busy timeout of 5,000 ms, migrated by Flyway (`StoreConfiguration`, `StoreFile`).
The core is the only writer; the command never opens the database.
Tables hold the current state and the `event` table holds the history: each event row carries its time, actor, type and a JSON payload written by `EventLog`, in the same transaction as the change ([events-and-followers](events-and-followers.md)).
A current row keeps only what is true now, such as the reasons a task waits now or a decision's current card, and the event log keeps what came before, such as an earlier answer verbatim in its `DecisionAnswered` event.
Columns are strict SQLite types; times are ISO-8601 instants in UTC and days ISO dates, both stored as text; kinds and states are stored as the words the command uses.
Each slice adds the tables it writes in its own migration once it knows their columns, and each table has one store class that reads and writes it, such as `TaskStore`, `WorkerStore` or `DeliveryStore`.
Derived facts are not stored twice: a worker's health and a worktree's path are computed, never kept.
Every connection opens with SQLite's transaction mode `IMMEDIATE`, so each transaction takes the write lock when it begins; every use case runs inside one `TransactionTemplate` call, queries included, and there are no `@Transactional` annotations.
The core's transaction manager, `OneTransactionAtATime`, lets one transaction at a time into the store, in the order they asked, so a transaction waiting for its turn parks in Java instead of in SQLite's busy handler.
`TestHome` builds the same use cases over a temporary store with `OneTransactionAtATime`, so tests exercise the real transactions and rollbacks.

## Why

One file, transactional, and no server: decision numbers become a sequence, and hook writes are serialised by the database instead of lock files.
A query reads committed truth from plain tables, the history needed for timelines and answers is kept without being needed to compute the present, and a crash cannot leave a change without its event.
Immediate transactions mean a command never fails because another committed while it was reading, and a refused command leaves nothing behind, not even a consumed number.
SQLite's busy handler waits in native code, which pins a virtual thread to its carrier; with as many transactions waiting there as the machine has processors, the transaction holding the write lock could not run again to commit, and every waiter failed with `SQLITE_BUSY` after the busy timeout.

## Alternatives rejected

- Markdown files with locks - the old harness's failure class.
- A database server - a second process to install, secure and keep alive for one user.
- Event sourcing, or a history table per entity - replay EDI never needs, and the event log already holds every change in order.
- The full schema in one baseline - speculative columns later slices would change anyway.
- Deferred transactions with retries, or `@Transactional` - retry code in every command, or proxies generated at build time and use cases that need Spring to be tested.

## Consequences

- Good: a restarted core knows every task, worker, token, wake and delivery, each question is one indexed read, and a crash cannot leave a half-written change.
- Bad: one writer at a time, and a read waits for a running write; each lasts milliseconds.
- Bad: a question about history reads JSON payloads rather than typed columns, and SQLite cannot drop a constraint in place, so changing a table means rebuilding it, as `V3__supervision.sql` rebuilt `worker`.
- Bad: the read-only `data/backlog.md` export and the nightly `VACUUM INTO` backups the specification plans are not built yet.

## When to revisit

When EDI needs concurrent writers from more than one process, long-running readers over a very large store, or a history the event payloads cannot answer cheaply.

## How we got here

- 15/10/2026: the specification chose SQLite with Flyway; slice S0 proved the driver and Flyway in the native image, and slice S1 created the first eight tables and made every transaction immediate.
- 16/10/2026 to 19/10/2026: slices S3 to S10 added workers and inboxes, supervision state, deliveries, tracker and follower state, console sessions and boards, presence and memory, and migration and adoption, one migration each.
- 21/10/2026: `V9__waiting_on_the_captain.sql` added board links and dropped dependencies on closed tasks.
- 10/11/2026: transactions take their turn in `OneTransactionAtATime` before they reach SQLite, after waiters pinned in the busy handler starved the transaction holding the write lock and refused web requests with a server error.
- 12/11/2026: `V26__the_stage_is_stored.sql` rebuilt `task` with `stage` in place of `state` and derived each task's stage once from the stored facts ([task-lifecycle](task-lifecycle.md), EDI-85).
- 24/11/2026: `V38__the_reasons_a_task_waits_are_a_set.sql` replaced `captain_hold` with `task_hold`, one row per reason a task waits ([task-lifecycle](task-lifecycle.md), EDI-87).
- 25/11/2026: `V40__a_request_keeps_its_delivered_head.sql` added `delivery.delivered_head`, the request's head at the accepted done, moved every delivered or ready task with a waiting message or a withdrawn done to CHANGING, and took it from the open request of every other task delivered or ready ([task-lifecycle](task-lifecycle.md), EDI-86).
- 02/12/2026: `V42__validations_are_recorded.sql` added `validation`, `validation_stage`, `validation_evidence` and `validation_finding`, the evidence kept one row per command so a stage resumes from its record ([validations](validations.md), EDI-144).
- 02/12/2026: `V43__a_reviewer_judges_each_validation.sql` rebuilt `validation_stage` to allow `Review`, added `validation_finding.rules_commit` and `validation_reviewer` ([validation-reviewer](validation-reviewer.md), EDI-145).
- 02/12/2026: `V44__the_captains_word_is_on_a_plan.sql` added `captain_word.plan_key`, the plan a word for one act is on ([captains-word](captains-word.md), EDI-71).
- 03/12/2026: `V46__the_captains_last_look_is_recorded.sql` added `captains_look`, one row holding the captain's last look and where it came from, a report in a typed turn or the console page ([captain-report](captain-report.md), EDI-90).
- 07/12/2026: `V49__edi_reads_a_published_requests_checks.sql` added `delivery.mergeability` and rebuilt `validation_stage` to allow `Checks` ([validation-checks](validation-checks.md), EDI-148).
- 07/12/2026: `V53__a_worker_stopped_on_an_error.sql` added `worker.error_stopped_at` and `worker.error_stop`, so a worker's error stop is structured state ([supervision](supervision.md), EDI-370).
- 15/12/2026: `V51__the_core_books_work_dispatched_after_it_began.sql` added `work_booking_cut_over`, one row holding the last event logged before the core booked worked time ([trackers-and-time-booking](trackers-and-time-booking.md), EDI-161).
- 22/12/2026: `V54__a_task_waits_on_someone_outside.sql` rebuilt `task_hold` to allow the `outside` kind and added `task_hold.party`, the person or team such a hold waits on, required for that kind and refused for any other ([task-lifecycle](task-lifecycle.md), EDI-276).
- 29/12/2026: `V55__a_held_turn_keeps_its_answer.sql` added `primary_session.turn_answer`, the reply a turn held for a wait or for answers keeps as its answer, spoken when the turn ends ([speaking-finished-replies](speaking-finished-replies.md), EDI-465).
- 30/12/2026: `V59__an_end_to_end_session_joins_verify.sql` rebuilt `validation_reviewer` with the reviewer's kind in its key and added `validation_stage.end_to_end` ([validation-end-to-end](validation-end-to-end.md), EDI-380).
- 02/01/2027: `V64__an_idle_session_is_asked_once_to_listen.sql` added `primary_session.wait_asked_for_at`, when the stop of a session with nothing in flight was held for its missing wake stream ([wakes-and-turn-end](wakes-and-turn-end.md), EDI-547).
