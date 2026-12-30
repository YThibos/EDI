# EDI-509: what causes the defects that reviews find, and what would have caught them

This report answers backlog item EDI-509 (issue 509).
It takes the 363 review findings that the research of EDI-489 read as a plain defect in what was built, sorts each by its cause, says what would have shown each one before a reviewer read the change, and names the few measures that would have caught the most.
It was written on 30 December 2026 from the findings that EDI-489 extracted from the record of the captain's two machines, read through read-only copies.
It builds nothing and authorises nothing: a measure becomes a backlog item only on the captain's answer on the research board.
The scripts, the sorted list and the copies live in the scout's task directory on the captain's machine and are not in this repository; the section "Queries" at the end names each of them.
Every figure covers the EDI project only.

## Summary

- The 363 defects lie on 113 of the 178 reviewed branches: 38 errors, 218 warnings and 107 notes.
- The review caught every one of them, because that is what this record holds, and on the machine that records rounds 115 of 302 were caught only in the second review round or a later one.
- They sort into fourteen causes, and the five largest hold 204 of them (56.2%): a text read otherwise than its real reader reads it (57), a change that reached one place and not the other place that holds the same rule (47), a change that broke something else (35), a failing step nobody planned for (35) and an outside program that behaves otherwise than assumed (30).
- Three in ten (110) are one change that should have reached more than one place: the other place was left, was written a second time, was broken, or sat on a base that had moved.
- The errors are concentrated: 22 of the 38 are a misread text or a wrong belief about an outside program, and 14 of them are a shell command that a guard read otherwise than the shell runs it.
- One branch, the one that built the reviewer's read-only guard, holds 20 defects and had one in each of its eleven review rounds.
- A quarter of the defects (95, 26.2%) are faults that the repair of an earlier finding brought in or left behind, and half of the findings about a place that was left came from such a repair (23 of 47).
- Three kinds of test would have shown 283 of the 363 (78.0%) before any review: a test that plays a sequence of events through the application (129), a unit test with one more example (107) and a trial against the real outside program (47).
- Only a reading finds 34 (9.4%), so the review stays, and a component test of the console (24), a test that holds two sides of one rule together (16) and a rule in the build (6) cover the rest.
- The tools for these tests exist already: 442 test classes, 11 stand-ins for the outside world and 33 test classes that start a real program; what was missing each time was the case, not the tool.
- So the measures are about finding the case: a fixed list of nine situations to ask of every feature that keeps state, a table of examples for every reader of text with the real shell as the judge of the shell guards, a repair that carries its failing test and names the other places, and an assumption about an outside program that is tried against that program or written down with its version.
- The Cucumber trial of EDI-502 covers the form of the first measure on one feature, and EDI-497, EDI-500 and EDI-501 feed it; no slice of EDI-489 covers the other three, and a scenario with stand-ins cannot show the 25 faults that need the real program.
- The sorting can be trusted for the order of the causes and the kinds of test, less for a single finding: two full readings agreed on 70.0% of the causes and 80.4% of the tests, a check by hand of 40 settled findings agreed on 90.0% and 97.5%, and a third blind reading of 60 agreed on 88.3% and 88.3%.
- No count the store can make without reading a finding picks out the defects, so for EDI-499 the counts worth sharing between the captain's instances are the review rounds and the findings per delivery, as one row per finding in one file per instance and week, and the cause only if the reviewer writes it down with the finding.

## 1. What was sorted

### 1.1 The set

- The research of EDI-489 read all 1,101 findings that reviews raised on 178 branches of EDI and gave each one kind; 363 are a defect in what was built, the largest kind ([docs/research/EDI-489-specification-driven-work.md](EDI-489-specification-driven-work.md), section 1.3).
- This report takes exactly those 363, by joining the extracted findings with the labels of that reading ([Q1](#q1)).
- 302 come from the laptop's record, from 15 October to 23 December 2026, and 61 from the desktop's list.
- They lie on 113 branches, and the review marked 38 as an error, 218 as a warning and 107 as a note.
- The review had 255 fixed without asking, asked the captain about 103, and left 5 as they were.
- On the laptop, where the record says what became of a finding, 261 of the 302 were chosen for repair and 41 were left ([Q2](#q2)).
- The laptop's defects grew with the work: 86 in October, 92 in November and 124 in December.

### 1.2 How the causes were found

- No list of causes was given beforehand.
- One reader read all 363 findings in full, in nine batches, and wrote for each a short note, a draft word for its cause and a draft word for the earliest check that would have shown it.
- That reading ended with 24 draft causes and 13 draft checks, which were folded into fourteen causes and seven checks and written down as a rubric: each cause with its definition, in a fixed order, the first that fits being taken ([Q3](#q3), and the rubric at the end of this report).
- A second reading then sorted all 363 again, blind: six fresh model sessions, each with one sixth of the findings, the rubric and nothing else, and no sight of the first reading ([Q4](#q4)).
- The two readings differed on 155 findings in the cause or the check; each of those was read once more against the rubric and settled, and the rubric was sharpened where the two had read it differently ([Q5](#q5)).
- A sample was then checked by hand and by a third blind reading; section 6 gives the figures.
- The cause says why the fault exists, not what it damages, and each finding carries exactly one.

### 1.3 What "would have caught it" means

- Every one of the 363 was caught by the review; that is what the record holds, and a defect no review noticed is not in it.
- The question asked of each finding is therefore which earlier check would have shown the fault, had somebody written the case.
- That is a judgement about the kind of check, not a claim that the worker would have thought of the case; section 5 is about how the case gets thought of.

## 2. The causes

### 2.1 The figures per cause

The columns are the number of findings, their share of the 363, the severity the review gave, the number of branches, how many were asked of the captain, and how many are faults that a repair brought in or left behind ([Q6](#q6)).

| Cause | Findings | Share | Error | Warning | Note | Branches | Asked | From a repair |
|---|---|---|---|---|---|---|---|---|
| A text is read otherwise than its real reader reads it | 57 | 15.7% | 15 | 25 | 17 | 24 | 5 | 25 |
| A change reached one place and not the other place that holds the same rule | 47 | 12.9% | 3 | 32 | 12 | 34 | 14 | 23 |
| The change broke something else that worked before | 35 | 9.6% | 3 | 25 | 7 | 27 | 19 | 10 |
| A step fails, refuses or is interrupted, and nothing planned for it | 35 | 9.6% | 1 | 24 | 10 | 29 | 6 | 4 |
| An outside program behaves otherwise than the code assumes | 30 | 8.3% | 7 | 20 | 3 | 23 | 7 | 8 |
| A situation in the life of a task that nobody foresaw | 28 | 7.7% | 3 | 20 | 5 | 22 | 17 | 5 |
| A message says something untrue or something the code does not know | 24 | 6.6% | 0 | 11 | 13 | 20 | 7 | 6 |
| Something kept from before is used when it no longer holds, or is done a second time | 23 | 6.3% | 2 | 14 | 7 | 18 | 6 | 4 |
| One rule is written twice, and the two never agreed | 23 | 6.3% | 0 | 17 | 6 | 21 | 5 | 3 |
| Two things happen at once, or in another order than assumed | 20 | 5.5% | 2 | 12 | 6 | 17 | 2 | 6 |
| An edge value | 13 | 3.6% | 0 | 3 | 10 | 11 | 1 | 1 |
| The build does what the record says, and the reviewer asks whether the record should change | 12 | 3.3% | 0 | 7 | 5 | 10 | 10 | 0 |
| Needless work on a path that runs often | 11 | 3.0% | 0 | 5 | 6 | 10 | 1 | 0 |
| The branch is behind its base | 5 | 1.4% | 2 | 3 | 0 | 5 | 3 | 0 |
| All | 363 | 100% | 38 | 218 | 107 | 113 | 103 | 95 |

### 2.2 What each cause looks like

- **A text is read otherwise than its real reader reads it (57).**
  A pattern or a parser of EDI's own accepts or misses forms other than the one it was written for.
  23 of the 57 are a shell command or a command line that a guard reads, 13 a person's sentence or a reply, 10 the Markdown of a note or an item, 8 a name, key, number, date or address, and 3 a configuration file ([Q7](#q7)).
  The shell commands carry 14 of this cause's 15 errors: a guard that decides by reading whether a command only reads, and that a quoting form, an expansion or an option the real program accepts gets past.
- **A change reached one place and not the other place that holds the same rule (47).**
  Another path, another caller, another message or a reader of a renamed field was left as it was.
  23 of the 47 are the second half of a repair: the repair closed the place the finding named and left its neighbour.
- **The change broke something else that worked before (35).**
  A new guard refuses a sentence EDI writes itself, a new carried answer reaches a worker twice, a session opened before an update loses its hooks.
  The review asked the captain about 19 of the 35, more than for any other cause, because the remedy changes behaviour.
- **A step fails, refuses or is interrupted, and nothing planned for it (35).**
  One failing item ends the round for every item after it, something is recorded before a later step can still fail, a raw error escapes, or an absent reading is taken for an answer.
- **An outside program behaves otherwise than the code assumes (30).**
  7 are about git, 5 about the coding agent's harness, 5 about tmux, 3 about a build tool, and the rest about mise, systemd, the shell and a forge ([Q7](#q7)).
  This cause has the highest share of errors after the misread shell commands: 7 of 30.
- **A situation in the life of a task that nobody foresaw (28).**
  A relaunched worker, a task with two open decisions, a task the primary session took itself, a delivery that is to stay local, a dropped task whose checks still run.
  This is the cause the readings agreed on least, because it is what remains when no other cause fits.
- **A message says something untrue or something the code does not know (24).**
  The code does the right thing and a refusal, a wake or an instruction says otherwise in a state that can be reached; none is an error.
- **Something kept from before is used when it no longer holds, or is done a second time (23).**
  A stored copy that is never read again, a queued message overtaken by events, a second run that repeats or destroys the first.
- **One rule is written twice, and the two never agreed (23).**
  A script and the code, the console's page and the text report, a sample and the words it samples, a check and the thing it checks.
- **Two things happen at once, or in another order than assumed (20).**
  A round that writes an old snapshot over a newer reading, two paths that both act on one event, a patience shorter than the work, checks in the wrong order.
- **An edge value (13).**
  One and many, the limit, a moment on another day, a path with a space, a narrow screen; 10 of the 13 are notes.
- **The build does what the record says (12).**
  The reviewer itself says that a decision record or the item states the behaviour and asks whether to keep it.
  These sit on the border of the set: by the kinds of EDI-489 most of them are a question about the specification, and a sentence in the item could have settled 10 of the 12.
- **Needless work on a path that runs often (11).**
  A whole log read on every round, a process started per item; the result is right.
- **The branch is behind its base (5).**
  A migration number that the main branch took meanwhile; the build of the branch passes and the merged tree does not start.

### 2.3 Where the defects gather

- Three in ten (110, 30.3%) are one change that should have reached more than one place: the other place left (47), broken (35), written twice (23) or on a moved base (5).
- A fifth (78, 21.5%) are about failure, time and kept state: a failing step (35), something kept too long (23), order (20).
- A fifth (70, 19.3%) are a text or a value read wrongly: a misread text (57) or an edge value (13).
- Ten branches hold 90 of the 363 defects, and 26 branches hold exactly one.
- The branch that built the reviewer's read-only guard holds 20, with at least one in each of its eleven review rounds: every repair of the guard's reading of shell text left a form the real shell reads differently.
- The branch that reads replies for speech holds 10, eight of them a misread sentence.
- By where the file lies, on the laptop: delivery and the following of merges 41 (25 in the application layer and 16 in the domain), the console 23, the guards 22, the command line 13, worker supervision 12, validation 18, dispatch 10.

### 2.4 The repair as a source

- 95 of the 363 (26.2%) are faults that the repair of an earlier finding brought in or left behind, by the reading of EDI-489.
- On the laptop 115 of the 302 defects were raised in the second review round or a later one, and 187 in the first.
- The causes that a repair feeds most are the misread text (25 of 57), the place that was left (23 of 47) and the change that broke something else (10 of 35).
- 20 findings say that an existing test asserts the faulty behaviour, so the test was written from the code and not from what was asked ([Q8](#q8)).
- Five findings are an earlier finding of the same branch raised again unchanged in a later round, by the notes of the first reading.
- The repairs on record were made by the pipeline's own fix agent, which sees one finding at a time.
- Since 2 December 2026 a project on EDI's own validation has the worker repair its findings in its own session, and the next review reads only what changed ([docs/decisions/validation-fix-loop.md](../decisions/validation-fix-loop.md)); the record holds no finding of that loop yet.

## 3. What would have caught them

### 3.1 The earliest check per finding

The columns are as in section 2.1 ([Q6](#q6)).

| The earliest check that would have shown the fault | Findings | Share | Error | Warning | Note | Branches | From a repair |
|---|---|---|---|---|---|---|---|
| A test that plays a sequence of events through the application, with stand-ins for the outside world | 129 | 35.5% | 11 | 95 | 23 | 59 | 35 |
| A unit test with one more example input | 107 | 29.5% | 5 | 48 | 54 | 52 | 30 |
| A test or a trial against the real outside program | 47 | 12.9% | 18 | 27 | 2 | 27 | 19 |
| Only a reading finds it | 34 | 9.4% | 0 | 20 | 14 | 27 | 1 |
| A component test of the console, or a look at the page | 24 | 6.6% | 1 | 12 | 11 | 13 | 5 |
| A test that holds the two sides of one rule together | 16 | 4.4% | 1 | 12 | 3 | 13 | 5 |
| A rule the build or the pipeline checks | 6 | 1.7% | 2 | 4 | 0 | 6 | 0 |
| All | 363 | 100% | 38 | 218 | 107 | 113 | 95 |

- The first three rows hold 283 findings (78.0%) and 34 of the 38 errors.
- A trial against the real program is the smallest of the three and the most severe: 18 of its 47 findings are errors (38%), against 9% for a sequence of events and 5% for one more example.
- The 34 that only a reading finds are the 11 about needless work, 11 of the 12 where the build does what the record says, and 12 judgements about a risk or a trade-off; none is an error.

### 3.2 Each cause against its check

| Cause | Sequence of events | One more example | Real program | Reading | Console | Two sides | Build rule |
|---|---|---|---|---|---|---|---|
| A text read otherwise | 0 | 45 | 11 | 0 | 0 | 1 | 0 |
| The other place left | 21 | 14 | 2 | 2 | 3 | 4 | 1 |
| Broke something else | 20 | 6 | 1 | 1 | 7 | 0 | 0 |
| A failing step | 24 | 7 | 1 | 0 | 3 | 0 | 0 |
| An outside program | 2 | 0 | 25 | 3 | 0 | 0 | 0 |
| A situation not foreseen | 23 | 3 | 0 | 2 | 0 | 0 | 0 |
| A message that is untrue | 8 | 15 | 0 | 1 | 0 | 0 | 0 |
| Kept too long, or twice | 16 | 0 | 1 | 0 | 6 | 0 | 0 |
| One rule written twice | 3 | 4 | 3 | 1 | 1 | 11 | 0 |
| At once or out of order | 11 | 4 | 2 | 2 | 1 | 0 | 0 |
| An edge value | 0 | 9 | 1 | 0 | 3 | 0 | 0 |
| As the record says | 1 | 0 | 0 | 11 | 0 | 0 | 0 |
| Needless work | 0 | 0 | 0 | 11 | 0 | 0 | 0 |
| Behind its base | 0 | 0 | 0 | 0 | 0 | 0 | 5 |

- A misread text never needs a sequence of events: 45 of 57 show with one more example and 11 by running the real program.
- An outside program almost always needs the real program: 25 of 30, and a test with stand-ins passes on them.
- Failure, kept state, order and the situation nobody foresaw are the home of the sequence of events: 74 of those 106 findings.

### 3.3 The situations that recur

- The 129 findings that a sequence of events would have shown were tagged by the situation in which the fault shows ([Q7](#q7)).
- 96 of the 129 fall under nine situations, and each of the nine is a question that can be asked of any feature that keeps state.
- These tags were given by one reader from its notes and were not checked by a second reading, so they give the order of size and no more.

| Situation | Findings | Errors | Branches |
|---|---|---|---|
| A later step fails after an earlier one was recorded | 14 | 1 | 11 |
| The same thing happens a second time: a second run, a second raise, a repeated event | 14 | 0 | 9 |
| A stored copy is read after the world moved on | 14 | 3 | 12 |
| The task takes another route than the usual one: merged elsewhere, kept local, handed over, dropped, taken by the primary session | 14 | 3 | 8 |
| The core or a session stops and comes back: a restart, a resume, a relaunch, an update | 11 | 1 | 10 |
| Two of a kind on one task: two decisions, two holds, two boards, two sessions | 11 | 0 | 7 |
| One of several fails: does the rest go on | 7 | 0 | 5 |
| Two things happen at once, or in another order | 7 | 0 | 7 |
| The store already holds rows from before the change | 4 | 0 | 3 |
| None of these | 33 | 3 | - |

### 3.4 What EDI has today

- The repository holds 442 test classes, 4 integration test classes against the native executables and 30 spec files of the console ([Q9](#q9)).
- It holds 11 stand-in classes for the outside world, such as a forge, a pipeline and a worker runtime, so a sequence of events can be played at the application layer today.
- 33 test classes start a real program, among them the fixture for real git repositories and a private tmux server.
- The review itself names the test to add in at least 74 of the 363 findings, and says in at least 28 that it ran the real thing to show the fault ([Q8](#q8)).
- So no kind of test was missing: the case was.
- No Cucumber library and no feature file is in the repository yet; EDI-502 adds them.

## 4. What the defects cost today

- On the laptop 261 of the 302 defects (86.4%) were chosen for repair, each in a fix round that the review then read again.
- On the laptop, branches with a defect had their last finding in review round 2.85 on average, and branches without one in round 1.38 ([Q10](#q10)).
- A review round costs about 0.9M weighted tokens, the pipeline's other steps included (EDI-489, section 1.6).
- In 80 of the 285 review rounds on the laptop that had something to fix, every finding to fix was a defect, so at most 80 rounds, about 72M weighted tokens in ten weeks, are what earlier checks could have saved outright; the other rounds also carried findings of other kinds.
- 103 of the 363 went to the captain as a question, 19 of them for a change that broke something else and 17 for a situation nobody foresaw.

## 5. The few measures that would have caught the most

Each measure names what it would have shown in this record, what it costs, and what the Cucumber trial of EDI-502 or another slice of EDI-489 already covers.
The first, second and fourth are counted by the earliest check and do not overlap; the third and the fifth cut across them.

### M1 - A sequence of events is written from a fixed list of situations

- **What:** every feature that keeps state is asked the nine questions of section 3.3, and each one that applies becomes a scenario at the application layer with stand-ins.
- **Would have shown:** 129 findings (35.5%) on 59 branches, 11 of them errors; 96 of the 129 under the nine situations.
- **Cost:** no tool is missing and the build has room: the JVM job of the build took 7 minutes 36 seconds on the main branch on 30 December 2026, against the 10 to 15 minutes the captain allows, and a scenario without Spring runs in milliseconds ([Q9](#q9)).
  The cost is the writing: one scenario per situation that applies, which the worker writes, and one more point for the reading before the build.
- **Already covered:** EDI-502 tries scenarios on one feature at exactly this level and names the areas to cover next; EDI-497 has a behaviour criterion name its trigger; EDI-501 reads an item for behaviour in the cases the criteria do not name; EDI-500 lets a criterion be shown by its scenario.
- **Not covered:** the list of situations itself, which makes EDI-501's point "behaviour in the cases the criteria do not name" concrete, and the order of areas that EDI-502 asks for.
  By this record that order is: delivery and the following of merges (21 of the 108 such findings on the laptop), then worker supervision, dispatch with plans, and validation (9 each), then trackers (6).

### M2 - Every reader of text has a table of examples, and the real shell judges the shell guards

- **What:** a pattern or a parser ships with a table of what it accepts and what it refuses, and the guards that read a shell command are also run against the real shell: each command of a list is run in a throwaway directory, and the guard's verdict is compared with what the command did.
- **Would have shown:** 107 findings by one more example (29.5%), and the 11 misread texts that only the real program showed.
  Of the 57 misread texts, 23 are a shell command, with 14 of the record's 38 errors, on 6 branches.
- **Cost:** a table is a parameterised test, written in minutes and run in milliseconds; the cost is knowing its rows.
  For the shell the reviewer found the rows by running the real programs by hand, round after round; a harness that does this in the build is one item of medium size and needs a real shell in the build, which the 33 test classes that start a real program already assume.
- **Already covered:** nothing; EDI-502's decision record keeps technical behaviour and shell scripts with small, quick tests, which is the right level and asks for none.
- **Open:** eleven review rounds on one guard suggest that deciding by reading whether a shell command only reads cannot be finished by examples; whether to decide another way is a question for the captain and not a test (section 9).

### M3 - A repair carries its failing test and names the other places

- **What:** the worker that repairs a finding first writes the test that fails without the repair, and says which other places hold the same rule and whether each was changed or checked.
- **Would have shown:** this cuts across the checks: 95 defects (26.2%) come from a repair, 23 of the 47 places that were left, and 20 findings where a test asserts the fault.
- **Cost:** two sentences in the message that carries the findings to the worker and one in the reviewer's brief; each repair then costs a search and a test, against a review round of about 0.9M weighted tokens.
  As a rule without exception it would be a refusal of an answer to a finding that names no test and no reason for having none, which changes one command.
- **Already covered:** nothing; EDI-500 has a delivery account for each criterion of the item, not for a finding.
- **Open:** the repairs on record were the pipeline's, one finding at a time; whether the worker's own repair, read as a delta, still leaves the other place is not yet measured, and a place the repair did not touch lies outside the delta the next review reads.

### M4 - An assumption about an outside program is tried against it, or written down with its version

- **What:** a change that leans on how git, tmux, the harness, a build tool or the operating system behaves names the test that runs the real program, or the line in `docs/verification` that states the behaviour and the version it was seen on.
- **Would have shown:** 47 findings (12.9%) and 18 of the 38 errors, the densest of the three.
- **Cost:** a test with a real program is slower and skips where the program is missing; some facts, such as an exit code the harness treats as "go on", cannot be tested in the build and can only be written down and checked again when the version changes.
  One line in the review rules and one in the craft rules ask for it.
- **Already covered:** nothing; the review rules say that `docs/verification` owns the evidence about outside tools, and no rule asks a change for it.
  EDI-502's scenarios run with stand-ins and will pass on exactly these faults, so its follow-up should not be expected to find them.

### M5 - One rule lives in one place, or a test holds both places together

- **What:** a rule that is written a second time, in a script beside the code, on the page beside the text report, in a sample beside the words it samples, is either moved to one place or held by one test that feeds both the same input.
- **Would have shown:** 16 findings by such a test; the causes it addresses hold 70 (19.3%): the place that was left (47) and the rule written twice (23).
- **Cost:** one line in the review rules, which today has 34 lines, and one test per pair.
- **Already covered:** nothing.

### What is already answered

- **The branch behind its base (5 findings, 2 errors).**
  Since 2 December 2026 a validation of record fails at once when the target is not an ancestor of the head, and a followed merge steers every delivered task to merge its base ([docs/decisions/validation-fix-loop.md](../decisions/validation-fix-loop.md)).
  The three dated findings of this cause run from 9 November to 2 December, the last on the branch that built that stage.
- **The console (24 findings).**
  A component test is the check, and the console has 30 spec files; the count is too small for a measure of its own.
- **Only a reading (34 findings).**
  The review stays the only check for needless work and for a record that should change.

## 6. How far the sorting can be trusted

| Comparison | Findings | Same cause | Same check | Both the same |
|---|---|---|---|---|
| The first reading against the blind second reading | 363 | 254 (70.0%, kappa 0.67) | 292 (80.4%, kappa 0.74) | 208 |
| A check by hand against the settled sorting | 40 | 36 (90.0%) | 39 (97.5%) | 35 |
| A blind third reading against the settled sorting | 60 | 53 (88.3%, kappa 0.87) | 53 (88.3%, kappa 0.85) | 47 |

- The first two readings were independent: the second never saw the first, and the first was made before the rubric existed ([Q4](#q4)).
- Where they differed, the settled label is the first reading's on 36 findings, the second's on 106 and neither's on 13 ([Q5](#q5)).
- The check by hand took the first 40 of 60 findings drawn at random with a fixed seed; the reader sorted each from its text before looking at the settled label ([Q11](#q11)).
- The same reader had made the first reading and settled the differences, so this check is not independent; the third blind reading, a fresh session with the sharpened rubric and all 60 findings, is.
- The four causes the hand check differs on are a situation nobody foresaw three times and a failing step once; on all four the third blind reading agrees with the settled label, so they were left as they are.
- Because the hand check showed that "a situation nobody foresaw" had been taken where an earlier cause fits, every finding still sorted under it was read once more, which changed one label.
- What can be trusted: the order of the checks and their sizes, which held in all three readings (sequence of events 144, 122 and 129; one more example 91, 106 and 107; real program 59, 43 and 47), and the large causes with a sharp definition.
- The two readings agreed almost fully on a misread text (51 of the first reading's 54), needless work (11 of 11), a moved base (5 of 5) and an outside program (17 of 20).
- What cannot: the count of a cause with a soft border.
  "A situation nobody foresaw" was 65 in the first reading, 34 in the second and is 28 now; "the build does what the record says" was 5, 13 and 12; "the change broke something else" 27, 28 and 35.
- The borders that move are between the place that was left, the rule written twice and the change that broke something else, which is why section 2.3 also counts them together: at the level of five families the two readings agree on 272 of 363 (74.9%).
- A single finding's cause is right about nine times in ten by the hand check and the third reading, and seven in ten by two readers who never compare.
- The set itself has a soft border: the hand check of EDI-489 found the four labels it disagreed with on the line between a defect and a missed or misread criterion, and 12 of the 363 turned out to be a question about a record.

## 7. What is worth sharing between the captain's instances

This section is input for EDI-499, whose figures must come from the store alone, with no reading of findings by a model.

### 7.1 What the store can count without reading

- No count the store can make from a finding's own fields picks out the defects ([Q10](#q10)).
- The best is "an error or a warning that was fixed without asking": 53% of those findings are defects, and they hold 49% of the defects.
- An error alone is a defect 52% of the time and holds 10% of them; on the laptop, a finding in a file of main code is a defect 42% of the time and holds 80%.
- What does move with the defects is the size of the review: per branch, the number of defects and the number of all findings correlate at 0.73, and branches with a defect had their last finding in round 2.85 against 1.38 without.
- So the counts worth keeping and sharing are, per delivery: the number of review rounds, the findings per round by severity and by what the review did with them, how many came in the second round or later, and how many were chosen for repair.
- One figure per week follows from them and needs no reading: the share of deliveries whose first review raised nothing to fix.

### 7.2 What needs a reading

- The kind of a finding (EDI-489) and the cause of a defect (this report) cannot be counted from the store as it is.
- They could be, if the reviewer wrote them down with the finding: one word for the kind and, for a defect, one of the fourteen words of the rubric.
- Two readers who never compared agreed on 70.0% of the causes, so a word written by the reviewer is good for the order of the causes over a month and not for one finding.
- Whether that still counts as "from the store alone" is the captain's call (section 9).
- Without it, the causes can be counted again by a scout with this rubric, each quarter or after a measure has run for a while; the baseline to compare with is section 2.1: 363 defects in 1,101 findings (33.0%), 2.04 per reviewed branch, 26.2% from a repair, 38 errors.

### 7.3 In what form

- The desktop's findings reached this research as a list of four columns: branch, severity, action and description.
- So for 61 of the 363 defects this report cannot say in which round they were raised, on which day, in which file, or whether they were repaired.
- The form that would have answered all of it is one row per finding with: the instance, the project, the branch, the day, the review round, whether the round followed a repair, the severity, what the review did with it, the file, whether it was chosen for repair, and the description.
- One file per instance and week, in JSON lines because a description holds tabs and line breaks, under `files/` of the exchange the instances already use, which checks each file by its sum ([docs/decisions/instance-exchange.md](../decisions/instance-exchange.md)).
- The counts of section 7.1 follow from those rows on either instance, so the weekly board of one instance can show both.
- The rubric travels with the repository, at the end of this report, and needs no exchange.

## 8. Limits

- The record holds what a review noticed; a defect no review raised is not in it, so nothing here says how many defects reach the main branch.
- "Would have caught it" is a judgement of the kind of check, made by reading; no test was written to prove it.
- The situations of section 3.3 and the kinds of text and program of section 2.2 were tagged by one reader and not checked.
- The first reading, the settling of the differences and the hand check were made by one reader; the second and third readings were blind but are model sessions under the same rubric, so a bias of the rubric is in all of them.
- What became of a finding and its round are known for the laptop only.
- The repairs on record were made by the pipeline's fix agent, and the record holds no finding of EDI's own fix loop, so section 2.4 describes the old way of repairing.
- The cost in section 4 is an upper bound from one mean figure per round.
- The measures are derived from where the faults were, not tried: none of them has been run against a branch.

## 9. Questions for the captain

Each recommendation is a question on the research board, and none becomes an item before its answer.

1. Whether the nine situations become requirement lines of the open items EDI-501 and EDI-502, an item of their own after the trial, or neither; recommended: lines in the two open items.
2. Whether every reader of text gets a table of examples by a line in the craft rules and one in the review rules; recommended: yes.
3. Whether the guards that read shell commands get a harness that runs their examples in the real shell, or first a scout on deciding in another way than by reading; recommended: the harness.
4. Whether a repair carries its failing test and names the other places by sentences alone, or by a refusal of an answer that names no test; recommended: the sentences now, and the refusal if the rounds after a repair do not fall.
5. Whether a change that leans on an outside program names its test against the real program or its line in `docs/verification`; recommended: yes, as a review rule.
6. Whether the review flags a rule written a second time that no test holds together with the first; recommended: yes, as a review rule.
7. Whether the reviewer writes the kind and the cause with each finding so that EDI-499 can count them from the store; recommended: yes, added to EDI-499.
8. Whether each instance shares its findings as one row per finding in one file per week; recommended: yes, added to EDI-499.

## Queries

All paths are relative to the scout's task directory.
Every script takes the scratch directory as its first argument and writes nothing outside it.

<a id="q1"></a>**Q1 - the set.**
`scratch/defects.py` joins `scratch/all-findings.jsonl`, the 1,101 findings extracted for EDI-489, with the labels of that reading in `scratch/classified-489/`, keeps the kind `DEFECT`, writes `scratch/defects.jsonl` and prints the shape: 363 rows, 113 branches, severity, action and machine.

<a id="q2"></a>**Q2 - what became of a finding.**
`scratch/outcomes.py` reads the read-only copy of the pipeline's state that EDI-489 made, filtered on the EDI repository's upstream address, and says for each laptop defect its review round, the round's trigger and whether a later round lists it among the findings selected for repair.

<a id="q3"></a>**Q3 - the first reading.**
`scratch/first-reading/batch-1.tsv` to `batch-9.tsv` hold the draft cause, the draft check and the note of each finding; `scratch/consolidate.py` folds the drafts into the rubric's words and writes `scratch/first-reading.tsv`.

<a id="q4"></a>**Q4 - the blind second reading.**
`scratch/blind-batches.py` writes six batches that hold only a finding's id, severity, action and description; each batch was sorted by a fresh model session with `scratch/rubric-509-v1.md` and no other file, into `scratch/second-reading/sorted-1.tsv` to `sorted-6.tsv`.
`scratch/agreement.py first-reading.tsv second-reading.tsv` prints the agreement, Cohen's kappa and the pairs that differ.

<a id="q5"></a>**Q5 - the settled sorting.**
`scratch/adjudicate.py` holds the decision for each of the 155 findings the two readings sorted differently, refuses to run when that list is not exactly the differing findings, and writes `scratch/sorted.tsv`: id, cause, check, which reading the label came from, and a note.

<a id="q6"></a>**Q6 - the figures.**
`scratch/figures.py <scratch> sorted.tsv` first checks that the 363 ids are distinct and that each carries one valid cause and one valid check, then prints every table of sections 2 and 3 and the lists of section 2.3.

<a id="q7"></a>**Q7 - the tags.**
`scratch/tags.py` holds, by finding id, the situation of each finding a sequence of events would have shown, the kind of text of each misread text and the program of each finding about an outside program, and counts them; it refuses a tag on a finding outside its group.

<a id="q8"></a>**Q8 - what the reviewer's own words say.**
`scratch/figures.py` counts the findings whose text says that the reviewer ran the real thing, that a test asserts the faulty behaviour, or that names the test to add, by patterns listed in the script; these are lower bounds.

<a id="q9"></a>**Q9 - what the repository holds.**
`find . -name "*Test.java"`, `-name "*IT.java"` and `-name "*.spec.ts"` outside `node_modules`; the stand-ins are the test classes named `Fake*`, `Recording*` and `Stub*`; `grep -rl ProcessBuilder` over the test sources of the core and the command line; the durations are those of the jobs of the build on the main branch on 30 December 2026, from `gh run view`.

<a id="q10"></a>**Q10 - what the store can count.**
`scratch/proxy.py` takes all 1,101 findings with their kind and prints, for each count that needs no reading, the share of its findings that are defects and the share of the defects it holds, the correlation per branch, and the last round with a finding for branches with and without a defect.

<a id="q11"></a>**Q11 - the checks of the sorting.**
`scratch/sample.py <scratch> 509 60` draws the sample with Python's `random.Random(509).sample` over the sorted ids; `scratch/hand-check/by-hand.tsv` holds the labels given by hand to the first 40, and `scratch/hand-check/third-reading.tsv` those of the third blind reading of all 60.
`scratch/sample.py <scratch> <any seed> 10 --with-labels sorted.tsv` draws ten others and prints each finding with its settled cause and check, for a check by the captain.

## The rubric

This is the rubric in its second version, as sharpened after the two full readings.

### Cause

The cause is why the fault exists, not what it damages.
The first of the fourteen that fits is taken.

1. **As the record says** - the reviewer itself says the behaviour is what a decision record or the item states, or a gap the record already names as known, and asks whether to keep it or only notes it; not when the reviewer argues that the record contradicts itself or does not cover the case.
2. **Behind its base** - the branch is behind the main branch or collides with another open branch, such as a migration number taken twice.
3. **Needless work** - the result is right, but the code does needless work on a path that runs often.
4. **An outside program** - the fault turns on how a program or platform outside the project really behaves, and the code or its instructions assumed otherwise; taken when the reviewer's explanation rests on a fact about that program.
   The language's own library is not outside, and neither is a quote missing in one of the project's scripts.
5. **A text read otherwise** - a pattern or parser of the project's own reads text otherwise than its real reader would: a regular expression, a guard's reading of a shell command, a reader of Markdown, YAML or TOML, a recogniser of a command line, a rule that reads a person's sentence.
   Two readers of the project's own that disagree with each other are a rule written twice.
6. **The other place left** - a change or a repair was made in one place, and another place that holds the same rule was left as it was; taken when the reviewer says so, with words such as "still", "left" or "unchanged".
7. **One rule written twice** - one rule is written twice and apart, and the two never agreed; taken when nothing says that one of the two was changed and the other left.
8. **Broke something else** - the change breaks or burdens something else that worked before and that the change did not set out to touch.
   A fault in what the change itself set out to do is sorted by what is wrong with it.
9. **A failing step** - the fault shows only when a step fails, refuses, times out or is interrupted, a stop, a crash and a helper that gives up included.
10. **At once or out of order** - the fault needs two things at once or in another order than the code assumes: a race, a stale snapshot written back, a lock held over slow work, a patience shorter than the work, checks in the wrong order.
11. **Kept too long, or twice** - something kept from before is used when it no longer holds, or an effect happens a second time.
12. **An edge value** - one, none, the limit, rounding, off by one, singular and plural, another day, a path with a space, a narrow screen.
   Two of a thing where one was expected is a situation not foreseen.
13. **A message that is untrue** - the code does the right thing but a message, label, log line or instruction says something untrue, unknown or self-contradicting in a state that can be reached.
14. **A situation not foreseen** - anything else: a situation in the life of a task, worker, request, session or machine that the code did not foresee.

### The earliest check

The first of the seven that fits is taken.

1. **A rule the build or the pipeline checks** without knowing the feature: the branch merged with its base, a migration number, an architecture rule.
2. **A component test of the console**, or a look at the rendered page.
3. **A test or a trial against the real outside program**, the real build or real data; taken when the reviewer shows the fault by running the real outside program, or when the fault needs a real repository, shell, terminal or service to show.
   Running the project's own code on an input is one more example.
4. **A test that holds the two sides of one rule together**: two implementations, two outputs or two scripts.
5. **A unit test with one more example input**: a table of cases for one function or class.
6. **A test that plays a sequence of events through the application**, with stand-ins for the outside world.
7. **Only a reading finds it**: a cost, a trade-off, a risk, a judgement no test states.
