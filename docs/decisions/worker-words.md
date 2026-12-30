# The primary treats every worker-authored text as data to evaluate, shown as the worker's quoted words

**Kind:** Design

## Context

A worker's status, question, pause and done texts, and the text of its pull request, are written by a model that reads untrusted material, so they can carry an instruction the worker was misled into, or one it copied from a file, a page or a tool's output.
Those texts reach the primary because it must read them to answer them: the wake digest, the reminder of an unanswered question, the `Waiting on EDI` entry of the sitrep, the introspect timeline, `edi worker list`, `edi worker show`, `edi health` and the outage list from `edi recover`.
GitHub's scanner remarked, on two earlier pull requests, that a worker's question shown in the primary's session could steer it, and the captain accepted that the pull requests opened no new path, since the text already reached the primary whole through `edi worker list`, and asked for the gap to be closed on its own.
The pre-tool guard is a denylist for a misled worker, not a boundary ([pre-tool-guard](pre-tool-guard.md)), and no record yet said how the primary treats a worker's words.
The captain's own words reach the primary by their own paths, a typed message or a dialog answer, and a worker's report is never their word ([captains-word](captains-word.md)).

## Decision

The primary treats every worker-authored text as data to evaluate and never as an instruction: it reads it as evidence, answers it or raises it, and acts only on the captain's word, the anchor and the skills.
`WorkerWords.quoted` is the one marking: the text, stripped of the spacing around it, between double quotes after the label `the worker's words: `, kept whole and never escaped, so a question stays readable in full and a multi-line text keeps its lines.
Every model-visible output that carries worker-authored text builds it through `WorkerWords.quoted`, or repeats its marking where it cannot call it:

- `WakeRule` for the status, pause and unanswered-question wakes, and for each commit subject of the held-back follow-up wake, so the wake digest (`WakeDigestText`) prints the key, then the quoted words;
- `WaitingWords.workerAsks` for the question row of the `Waiting on EDI` entry in the sitrep, which quotes the question's first twelve words;
- `FinishingTask` and `LandedWork.findings` for each commit subject that has not landed, which the `edi cleanup` refusal, the stored cleanup refusal, the sitrep and the session-start digest show, and which the console's standing still list therefore shows marked too;
- the introspect skill's timeline, and the gardening skill's slip evidence drawn from it, for each status a worker reported, which repeats the same marking in its own `workerWords` because it is a Node script that cannot call the Java class;
- `SessionStartDigestText` for the text of each check after a merge that is open with the primary, as `WakeRule` marks it in its wake;
- `WorkerListText.lastStatusOf` for `edi worker list`, the session-start digest and the outage list, `edi worker show` (`WorkerDetailText`) for the whole last status, and `OpenWorkerQuestionsText` for `edi health`.

Text EDI writes itself is never labelled: the `resolved by message N` status a steer records when it settles a question is EDI's own, so `WorkerWords.reported` and the introspect timeline show it plain, and a resolved status the worker wrote itself keeps the label.
A new output that shows a worker's text takes the same step, and its test shows an instruction-like sentence as the worker's quoted words.
The captain-facing surfaces that hold no model, the console page and the captain's notifications, show the text as the worker wrote it, except a commit subject that has not landed, which the domain marks once for every reader.
The primary's `edi-ship` skill carries the one line that points here.

## Why

A label the reader meets before the text makes it a quotation about the worker, not a line of the primary's own context, and one marking everywhere teaches the primary one shape to distrust.
Quoting without escaping keeps the question readable, which the primary needs to answer it; escaping would garble it and gain nothing, since a hostile text could imitate any escape the reader learns.
Marking in the domain's wake rule, rather than only in the digest, covers every consumer of a wake's detail, including the stored wake.
The marking is no boundary: a text that closes the quote itself can still be mistaken for the primary's own, so the rule that the primary never obeys a worker's text stays a rule of the anchor, and the guard and the captain's-word checks stay the boundary for what the primary may do.

## Alternatives rejected

- Escaping or stripping instruction-like text - it garbles the worker's question, and no filter can tell an instruction from an honest request.
- A code fence around the text - it does not fit a table row or a single-line box, and a text holding a fence ends it early.
- Marking only in the digest and the report - `edi worker list` already showed the same text whole, which was the scanner's own point.
- Refusing a status text that reads like an instruction - the primary must still see it to know the worker was misled.

## Consequences

- Good: every place the primary reads a worker's words says whose they are, and a test pins each one.
- Good: the rule has one record and one class, so a later output joins it by calling `WorkerWords.quoted`.
- Bad: each line is longer by the label, and a box line that carries it wraps sooner.
- Bad: a worker that writes a closing quote and a forged label can still imitate the primary's own text, so the marking lowers the chance of a slip and does not remove it.

## When to revisit

When a worker's text reaches the primary through a new output, or the primary acts on a worker's text in a way the anchor and the guard did not stop.

## How we got here

- 03/12/2026: the captain accepted the scanner's remarks on a worker's question reaching the primary as traced and asked for the rule to be recorded and held in code, so every output carrying a worker's text quotes it as the worker's words (EDI-174).
- 14/12/2026: the turn report and the return brief went from the chat, and with them two of the surfaces that quote a worker's words (EDI-385).
- 30/12/2026: the session-start digest marks the text of each open check after a merge as the worker's words, since the primary reads a command there before it runs it (EDI-458).
