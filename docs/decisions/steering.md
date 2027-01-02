# A steer waits in the worker's inbox until a hook proves it arrived, and keys reach a pane only after the pane probe

**Kind:** Design

## Context

A message to a worker counts as delivered only when the worker's own session acknowledges it (I-27), and EDI never presses a key into a dialog (I-28).
Claude Code changes its screen often, and some of its dialogs, such as the usage-limit ones, cannot be provoked on demand.
In live tests Claude Code never submitted a typed line that began with the invisible separator U+2063, and submitted the same line without it at once.

## Decision

`edi steer <task> [--resolves KEY]` stores a message for the task's serving worker in `inbox_message` (`SteerWorker`), and moves a delivered or ready task to CHANGING, since the message may change the work ([task-lifecycle](task-lifecycle.md)).
The core's own carry-on message after a missed stop changes nothing in the work, so it leaves the stage as it is (`SteerWorker.carryOn`).
After the core moves a delivered or ready task to CHANGING without its worker, it steers that worker once to check its request and report done again (`SteerWorker.changedWithoutItsWorker`).
When the base moves because another request merged into it, a delivered, ready or changing task with an open request on that base gets one steer for that merge, which names that request and tells the worker to merge the base with a merge commit whose subject starts with the work key, never a rebase, and to re-run its pipeline before it reports done again (`SteerWorker.baseMovedUnder`, [task-lifecycle](task-lifecycle.md)).
A validation of record whose head is behind its target sends the same steer (`SteerWorker.baseMovedPast`), and `base_move_steer` keeps both to one steer per move of the target ([validation-fix-loop](validation-fix-loop.md)).
Delivery follows the worker's activity, which its hooks keep: busy from `UserPromptSubmit` to `Stop`, idle after `Stop` (`WorkerHooks`).
A busy worker gets nothing typed; its next `Stop` hook marks the message received and blocks the stop once with a notice to run `edi inbox`.
An idle worker gets the line `EDI_OP: message <n> waiting: run edi inbox` typed only when the pane probe shows the idle prompt, and the `UserPromptSubmit` hook carrying that line marks it received; a typed line carries the visible marker without U+2063 (`OperationalText.typed`).
`edi inbox` marks what it shows as received, and `edi inbox ack <n>` acknowledges a message once acted on; a worker's done waits until every message is acknowledged ([delivery](delivery.md)); a message no hook or read received after five minutes raises `SteerNotReceived` once (`NoticeOverdueSteers`).
`TmuxPaneProbe` is the only code that reads a pane: the last 30 lines, checked in a fixed order for the background-task exit picker, the trust questions, whose directory it reads too, the three limit dialogs, a permission dialog, busy, and the idle prompt, which is a lone `❯` between two rule lines; anything else, including a composer holding text, is `unknown`.
A key reaches a pane only through `WorkerRuntime.press(window, Keystroke)`, where a `Keystroke` is a `Line` of literal text, typed with `send-keys -l` and Enter after a positive idle probe, or `Escape`.
No health decision depends on the probe, except that a worker that has sent no hook and shows a trust question is read as a failed launch ([supervision](supervision.md)).

## Why

Delivery is proved by the worker's session, never assumed from a keystroke, and a dialog is never typed into.
Receipt rather than acknowledgement decides "steer not received", because a worker that read its message has it even before it finished acting.
Claude Code's screen knowledge sits in one class, with one fixture captured from a real pane per shape it has met, so an unknown screen is never taken for an idle one.

## Alternatives rejected

- Typing whenever the hooks say idle - a dialog opened after the last stop would take the keystrokes.
- Counting a delivery once the keys were sent - the old harness's failure class.
- Reading the footer's mode text, or synthetic fixtures - the footer changes with mode and background shells, and synthetic fixtures test the probe against its own assumptions.

## Consequences

- Good: AT-27 and AT-28 run in milliseconds and on a real private tmux server, and the native smoke test steers a real pane.
- Bad: a message to an idle worker whose pane shows a dialog waits until it stops again or the overdue notice is raised.
- Bad: the three limit dialogs were assembled from texts in the Claude Code executable, and a reader that excludes EDI's text by its marker must accept it with and without U+2063.

## When to revisit

When Claude Code changes a screen the probe reads, offers a way to push a message without a prompt, or a limit dialog is captured live.

## How we got here

- 16/10/2026: slice S3 built steering with proof of delivery and the pane probe from captured fixtures, and dropped U+2063 from typed lines after the live smoke.
- 21/10/2026: an acknowledged steer that resolves a worker's question started to settle that question's status ([fleet-snapshot](fleet-snapshot.md)).
- 26/10/2026: a done stopped running ahead of a steer that waits unacknowledged (EDI-52).
- 25/11/2026: a steer to a delivered or ready task moves it to CHANGING, so its request no longer reads as ready while the steer may change it (EDI-86).
- 25/11/2026: the core's carry-on message leaves the stage as it is, and a change the core makes to a handed-over task steers its worker once to report done again (EDI-86).
- 02/12/2026: a followed merge into the base steers every other delivered, ready or changing task with an open request on that base once to merge the base and re-run its pipeline (EDI-67).
- 02/12/2026: the base-moved steer names the work key the merge commit's subject starts with, BaseSync sends it too, and both send it once per move of the target (EDI-146).
- 02/01/2027: the probe knows Claude Code's three trust questions, about a folder, a repository and an added directory, and reads the directory each one names (EDI-503).
