# Captain report golden files

Each file is the exact output of the old harness's renderer, `bin/fm-captain-report.sh` at its commit `b8900c3b`, on the input of one case of its test suite, `tests/fm-captain-report.test.sh`, with invented project names.
`invariant.ReportGoldenCases` builds the same input in EDI's store, and AT-42 compares EDI's captain report with the file byte for byte.
The decision record [captain-report](../../../../../docs/decisions/captain-report.md) says which inputs had to be adapted and why.
Since everything waiting on the captain joined the decision zone ([fleet-snapshot](../../../../../docs/decisions/fleet-snapshot.md)), `parked-calls` and `wrapping` also show a blocked call's card in the decision zone and count it, where the old renderer showed it only under PARKED.
Since an answered decision stays on the captain's list until it is ticked ([captains-list](../../../../../docs/decisions/captains-list.md)), `cumulative-answered` and `retired-number` also list it under `DEALT WITH, WAITING FOR YOUR TICK`, a section the old renderer did not have.

Since the report stopped showing the last turn ([chat-and-sitrep](../../../../../docs/decisions/chat-and-sitrep.md)), no file has the old done and next sections, `busy` shows its tasks under their own titles without the turn's states, `wrapping` lost the turn's state of its ongoing task, and `project-groups` and `latin-text` draw their items as queued tasks under `BACKLOG`, where the old renderer drew them as the turn's done items.

Since the captain asked for more whitespace in the zone ([captain-report](../../../../../docs/decisions/captain-report.md)), every file with a full card also has a blank line after the title and a dotted rule between options, which the old renderer did not draw.

Since the board follows the flow of the work ([fleet-snapshot](../../../../../docs/decisions/fleet-snapshot.md)), every file names the ongoing section `AT WORK` and lists there only work a worker or a pipeline runs, so `busy`, `quiet-ongoing`, `unreadable-calendar`, `wrapping` and `plan-underway` give their running tasks a live worker; `PARKED` and `BACKLOG` are one `CHARTED NEXT` section, which counts every queued task and lists the newest five only while the snapshot is quiet; `plan-underway` lists its landed task under `STANDING STILL`, where `FINISHING` was.

| File | Old test case |
|---|---|
| `busy` | the busy report renders the chosen layout, at 80 columns |
| `cumulative-open`, `cumulative-answered` | open decisions are cumulative until answered |
| `quiet-backlog`, `quiet-ongoing`, `quiet-open-call` | the backlog shows only when nothing is open or ongoing |
| `parked-calls` | aged calls stay open and parked calls keep their numbers, with the dated call deferred without a card |
| `retired-number` | a retired number stays out of parked |
| `project-groups` | items group under project titles |
| `width-default`, `width-60`, `pane-90`, `pane-40`, `pane-318` | the width is fixed and narrows to a smaller pane |
| `latin-text` | accented letters and typographic punctuation are accepted |
| `large-backlog` | a fleet snapshot past the argument limit still renders |
| `two-megabyte-backlog` | the 2 MB backlog of AT-42, 512 queued tasks with 4 KB of notes each |
| `wrapping` | added for EDI: every kind of line wraps, at 72 columns |
| `unreadable-calendar` | added for EDI: the calendar line, in the first person, while the calendar cannot be read |
| `plan-underway` | added for EDI: a plan underway as one AT WORK item, its slices landed, working, changing and queued |
