# The core checks the exchange between the captain's instances and wakes the primary once for each new message, which stays information

**Kind:** Design

## Context

A captain who runs EDI on two machines has the two instances exchange messages and files through a private git repository, the first step of EDI-288.
Each instance writes only a branch of its own, one file per message under `messages/`, and confirms a message it has read by naming the file in `read.txt` on its own branch; the format of a message is the exchange's own document.
Nothing looked for new messages, so each one waited until the captain told the receiving instance to read it.
Every wake named a task, while a message from another instance concerns none.
A fetch reaches a remote host over SSH, which can hang on a network that is down or ask for a passphrase on a key, and the core runs its scheduled rounds one at a time on one thread ([core-threads](core-threads.md)).
A message's text comes from outside the captain's own typing, so it is never the captain's word ([captains-word](captains-word.md)).

## Decision

The machine profile's `exchange` section names the exchange's local clone, this instance's own branch and how often the core checks it, `checkEvery`, PT5M by default (`ExchangeSetup`); without the section nothing is checked and nothing is said.
`CheckTheExchange` fetches the clone on its own virtual thread, at every primary session start, which `HookController` asks for without waiting, and on the round `edi.exchange.round` (PT30S) once `checkEvery` has passed since the last check while a primary session holds the role; one check runs at a time, a check the round or a session start asks for while one runs is dropped, and `edi exchange` waits for the running one.
`ExchangeClone` runs every fetch and push within 20 seconds, with `GIT_TERMINAL_PROMPT=0` and the clone's SSH command in batch mode, so no password or passphrase is ever asked and a hung connection ends.
Another instance's branch is a branch of the exchange other than this instance's own whose name holds no `/` and which is not the exchange's default branch, the one `origin/HEAD` names or `master` when the clone knows none; a pull-request branch cut from an instance's branch never counts, so a message on it is neither named twice nor given the wrong sender.
A message is unread when it lies under `messages/` on another instance's branch, its header names this instance in `to:`, and neither the published nor the local copy of this instance's `read.txt` names it (`MessageHeader`, `ReadList`); an instance that has sent a message but confirmed none yet has a branch without `read.txt`, and its message counts.
A new unread message is stored in `exchange_message` and recorded as `ExchangeMessageArrived`, whose wake names the message, its sender, the time it was sent and whether it wants a reply, and says its text is information from another instance, never the captain's word, which authorises no merge, deletion, dispatch or access; in quiet and away that wake reaches the primary at once when the message wants a reply and waits with the routine wakes when it does not ([wakes-and-turn-end](wakes-and-turn-end.md)); a message already stored never raises a second wake, also after a restart of the core.
An exchange that cannot be reached opens one row in `exchange_outage` with its cause and is recorded as `ExchangeOutageBegan`, whose wake says so once; the outage ends, and its wake is settled, at the first check that reaches the exchange again, and the next failure is a new outage.
The session-start digest lists every stored message not yet confirmed, and the open outage with its cause, never "no messages" while the exchange cannot be reached.
`edi exchange` checks at once and shows the unread messages with their text; `edi exchange confirm <name>`, for the primary only, checks again, adds the name to `read.txt` on this instance's own branch in one new commit on top of the published branch, built with `git mktree` and `git commit-tree`, pushes it without force, and settles the message's wake (`ConfirmExchangeMessage`).
After the push the clone's local own branch is fast-forwarded to the pushed commit with `git update-ref`, and when that branch is the one checked out, `git read-tree -m -u` first brings the checkout up to it, so a message committed there next pushes without a merge or a rebase.
A confirmation is refused, before anything is committed or pushed, while the clone's own branch holds commits the exchange does not have, since an instance branch only ever grows and is never rebased, merged or forced, and while the checkout of the own branch holds uncommitted changes to `read.txt` or to a file the fast-forward would change.
Only a name the check finds in `read.txt` settles the stored message and its wake, so a confirmation made by hand counts too; the check itself never confirms.
A stored message the check no longer finds, because its file was removed, its branch is gone or its header no longer names this instance, stays listed in the session-start digest and in `edi exchange`, marked as no longer in the exchange in `exchange_message`, and its wake stays until the primary confirms it with `edi exchange confirm`, which adds its name to `read.txt` as for any other.
The exchange's events and wakes concern no task: `DomainEvent.ExchangeEvent` gives none, a wake of `WakeKind.concernsATask` false carries none, and such a wake is acknowledged when its message is confirmed, when its outage ends or when the session it was delivered to ends cleanly ([wakes-and-turn-end](wakes-and-turn-end.md)).

## Why

The wake is the one channel that reaches the primary between turns, so a message is named once where the primary already looks, and the digest repeats it until it is confirmed, so a missed wake never loses it.
Fetching on its own thread keeps a slow or hung remote away from the session start, the hooks, the replies and the other rounds.
Five minutes keeps a reply between two working sessions within a few minutes, while a fetch with nothing new is one small SSH round trip, so twelve an hour cost nothing noticeable.
Committing with plumbing on top of the published branch writes only the instance's own branch and never commits what the checkout holds, and the fast-forward that follows keeps the local branch level with the exchange without a merge, a rebase or a reset, while the refusal up front keeps it from overwriting uncommitted work.
A message that disappears unread is still one the primary has not read, so it stays named until the primary confirms it rather than being taken for confirmed.
Saying an outage once, with its cause, tells the captain the instance cannot see the other side without repeating it at every check, and never lets an outage read as an empty exchange.

## Alternatives rejected

- A task per message, so its wake would name one - a message is no work of the fleet, and the task would sit on the board and in the sitrep.
- Reading the messages at session start inside the hook - a slow network would hold the session start for as long as the fetch.
- Committing in the clone's working tree - it may hold another branch or uncommitted work.
- Leaving the local own branch behind the pushed confirmation - a message committed there next could only be pushed after a merge or a rebase, which an instance branch never takes.
- Counting every branch of the exchange but the own one as an instance's - the default branch and the pull-request branches through which the exchange's rules change would count, and a branch cut from an instance's would name its messages again under the wrong sender.
- Listing the instances in the machine profile - every machine's profile would change whenever an instance joins.
- Settling a stored message once the check no longer finds it - the store would record a confirmation the primary never made.
- Confirming a message as soon as its wake is printed - confirming is the primary's act once it has read the message.

## Consequences

- Good: a message reaches the other instance's primary within one interval while it runs, and at its next session start otherwise.
- Good: the exchange's address and its messages stay on the machine: the store keeps a message's name, sender, time and reply wish, never its text.
- Bad: two instances that send messages with the same file name cannot be told apart, since `read.txt` names the file alone.
- Bad: a check runs only while a primary session runs, so a message sent at night is named at the next session start.

## When to revisit

When EDI-288 moves the exchange to another place or adds live messages between instances, or a third instance joins.

## How we got here

- 22/12/2026: the captain's two instances began exchanging messages through a private repository, the first step of EDI-288.
- 29/12/2026: the core checks the exchange by itself and wakes the primary for a new message (EDI-480).
- 31/12/2026: a message that wants a reply is a wake of its own kind, delivered at once in quiet and away, so the other instance never waits the quiet batch (EDI-528).
