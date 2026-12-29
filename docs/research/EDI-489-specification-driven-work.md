# EDI-489: every build starts from a specification that says what to build, what to leave out and when to ask

This report answers backlog item EDI-489 (issue 489).
It measures EDI's own record first, then describes how specification-driven development with coding agents is done today, compares each practice with what EDI does, designs the rule on additions, and ends in a plan of six slices.
It was written on 29 December 2026 from the store and the pipeline's record of the captain's two machines, read through read-only copies, and from outside sources fetched and read that day.
It authorises nothing by itself: the plan is on a research board, and only the captain's answer to its decision card ships it.
The scripts and the read-only copies live in the scout's task directory on the captain's machine and are not in this repository; the section "Queries" at the end names each query.
Every figure covers the EDI project only.

## Summary

- The reviews of 178 branches of EDI raised 1,101 findings in eleven weeks, and 398 of them (36.1%) say the change did not match what was asked: 184 missed something the item asks for, 124 misread it, and 90 added something no criterion asks for.
- An addition is not rare: 90 findings on 69 of the 178 branches, of which 34, on 28 branches, are something a person would see or use, such as an extra option, button, mode or wording.
- A pattern search over the same findings had found 1 addition; reading them finds 11 on that machine alone, so this record cannot be counted by keyword.
- An addition reaches a person only after it is built: 84 of the 90 arrived as a question from the review, and on the machine where the outcome is recorded 48 of 79 were then changed again.
- Review asks a question on 147 of the 178 branches, 420 questions in all, and a sentence in the item could have settled 233 of them (55.5%); 61 (14.5%) were purely technical.
- More specification does not fix a missed criterion: for 129 of the 184 missed findings the item already said it clearly, so the cure there is a check at delivery, not more words.
- The share of added, missed and misread findings did not fall from October to December (35.0%, 38.2%, 34.5%), so the rules in the brief did not move it.
- Outside EDI the practice is young and its evidence is thin: the makers of Spec Kit and Kiro give no measurement, the one timed comparison is a single small application that took about ten times longer with Spec Kit, and the research that measures anything shows that asking helps and that a longer specification alone does not.
- What the sources agree on, makers and critics alike, is narrow and matches EDI's record: say what is out of scope, ask a few pointed questions before building, check every requirement at the end, and put a rule that has no exception in the harness instead of in the prompt.
- EDI already has most of the frame: an item with acceptance criteria, a brief, a plan of slices, an independent read-only review and a done the core can refuse; it lacks a place that says what is left out, a rule on additions, an account of each criterion at delivery, and a round of questions before the build.
- The rule on additions costs one line of the brief and no waiting: an addition is by definition outside the item, so the worker asks, keeps building the item, and leaves the addition out until the answer says to build it.
- The plan has six slices, each one pull request: the rule on additions with the done that enforces it, the review that checks it, the item that says what is left out, the account of every criterion, the questions before the build, and the record that shows whether it worked.

## 1. EDI's own record

### 1.1 What was counted

- The pipeline's record on the laptop holds 328 runs on 182 branches of EDI from 15 October to 23 December 2026, with 673 review rounds that carry findings and 951 distinct findings on 163 branches ([Q1](#q1), [Q2](#q2)).
- The desktop's record, handed over as a file, holds 60 runs on 23 branches from 12 November to 29 December 2026, with 150 findings.
- Eight branches were reviewed on both machines, so the two records together cover 178 branches and 1,101 findings.
- Each finding carries the action the review gave it: 618 were fixed without asking (56.1%), 420 asked a question (38.1%) and 63 needed nothing ([Q3](#q3)).
- The store holds 323 EDI tasks from 21 October to 29 December 2026, of which 180 were ships with a written brief; it records the questions, the decisions and their turnaround ([Q6](#q6), [Q7](#q7)).

### 1.2 How the findings were read

- A search for words such as "beyond", "not asked" or "no criterion" finds 1 addition in the desktop's 150 findings.
- That count is wrong, because the review does not use a fixed word: it writes "Simplification:", "goes further", "not required by the intent" or only describes the narrower form.
- So every finding was read and given one kind by a written rubric ([Q4](#q4)): added, missed, misread, documentation, test, craft, defect or none.
- An addition was also marked as seen or not seen by a person, each finding as raised on the first review or on a fix round, and each as preventable or not by one more sentence in the item or the brief.
- Each question was marked by what it asks: behaviour, scope, a technical choice, a risk, the intent or something else.
- The reading was done by ten model sessions over ten batches of the 1,101 findings under the one rubric, and checked by hand on a seeded sample of 30 ([Q5](#q5)).
- On that sample 26 of 30 labels agree with a second reading, and the four that differ sit on the border between a defect and a missed or misread criterion, so the missed and misread counts are upper bounds and the added count is not affected.
- All 34 additions marked as seen by a person were read one by one: about 24 are a new surface and about 10 are behaviour widened beyond a criterion.

### 1.3 What the review found

| Kind of finding | All | Share | Desktop | Laptop | Asked as a question |
|---|---|---|---|---|---|
| Defect in what was built | 363 | 33.0% | 61 | 302 | 103 |
| Missed: the item asks for it and the change lacks it | 184 | 16.7% | 24 | 160 | 102 |
| Misread: built, but not as the item means it | 124 | 11.3% | 22 | 102 | 102 |
| Documentation does not follow the change | 123 | 11.2% | 10 | 113 | 8 |
| Craft | 117 | 10.6% | 14 | 103 | 12 |
| Added: no criterion asks for it | 90 | 8.2% | 11 | 79 | 84 |
| Test | 63 | 5.7% | 5 | 58 | 8 |
| None | 37 | 3.4% | 3 | 34 | 1 |
| All | 1,101 | 100% | 150 | 951 | 420 |

- Added, missed and misread together are 398 findings (36.1%), on 138 of the 178 branches ([Q4](#q4)).
- A missed criterion appears on 91 branches, a misreading on 69, and an addition on 69.
- An addition a person would see or use appears on 28 branches: 34 findings, such as the options `--since`, `--days` and `--offline`, a second input form of a command, an extra button, a switch, a mode and a configuration option.
- The other 56 additions are technical: an abstraction, a tolerance or a test for a case the item does not have.
- The incident that started this item is in the record as two such findings on one branch: a button that resets every setting, and a way to hear settings that were not yet kept, on an item that asks for a switch, seven settings and one sample button.
- By month the share of added, missed and misread findings on the laptop was 35.0% in October, 38.2% in November and 34.5% in December, so nothing done in that time lowered it.
- 247 findings (22.4%) were raised on a fix round, against the repair of an earlier finding and not against the first build.

### 1.4 What became of an addition

- 84 of the 90 additions reached someone as a question from the review, 3 were removed without asking and 3 were left as noted.
- No addition was asked before it was built: none of the 50 questions that workers asked of their own accord on EDI ships proposes one, read by their keys and opening sentences, so the review's question is the first time anyone hears of it ([Q11](#q11)).
- On the laptop, where each round records what was chosen for repair, 48 of the 79 additions were then changed or removed and 31 stayed as built ([Q8](#q8)).
- Of the 30 additions there that a person would see, 17 were changed and 13 stayed, so in about four cases of ten the addition was kept after all, and in the other six the build, a review round and a question were spent on something one question up front would have settled.

### 1.5 What the questions were about

| What the question asks | Questions | A sentence in the item could have settled it |
|---|---|---|
| Behaviour: what should happen in a case the item does not name | 184 | 133 |
| Scope: whether something belongs to the item | 113 | 71 |
| A technical choice | 61 | 7 |
| A risk the change takes | 28 | 6 |
| The intent | 25 | 16 |
| Something else | 9 | 0 |
| All | 420 | 233 |

- A sentence in the item could have settled 233 of the 420 questions (55.5%), and the share is the same on both machines: 35 of 63 on the desktop and 198 of 357 on the laptop ([Q4](#q4)).
- 61 questions (14.5%) are purely technical, and with the 35 questions about an addition no person would see that is 96 (22.9%) that need no person's word.
- For a missed criterion the item is seldom at fault: 129 of the 184 missed findings concern something the item states clearly, and 55 could have been prevented by one more sentence.
- For a misreading the item is at fault more often: 68 of 124 could have been settled by one more sentence.

### 1.6 What a question costs

- A ship reports a question from the pipeline's review 273 times on 134 of 180 ships, and EDI's primary session settles most of them itself: the median wait is under a minute and three quarters end within a minute ([Q6](#q6)).
- The tail is long: the 249 waits that ended add up to 74 hours, so a few questions wait for hours.
- A decision that goes to the captain costs more: 65 were raised on EDI tasks and 64 answered, at a median of 35 minutes and a third quartile of 112 minutes ([Q7](#q7)).
- On a ship, a decision answered in the chat took a median of 25 minutes and one answered in the console 54 minutes; since 1 December the console's median is 75 minutes and its third quartile about 11 hours, most likely because a decision raised in the evening waits until morning.
- A board round on a scout took a median of 95 minutes for its whole set of answers.
- A review round is not free either: an EDI ship has a mean of 3.78 review rounds, and its pipeline costs a mean of 3.36M weighted tokens, so a round costs about 0.9M, the pipeline's other steps included ([Q9](#q9)).
- Token totals are weighted as in [EDI-75](EDI-75-measurements.md): input times 1, cache read times 0.1, cache write times 1.25, output times 5.

### 1.7 The trial of one sentence

- Two briefs written on 29 December carried the sentence "Anything a person would see or use beyond the acceptance criteria is asked with `needs-decision` before it is built, never added; the pull request says what was added beyond them, or "nothing"."
- Pull request 487 (EDI-480, 60 files) answered it with a section "Beyond the acceptance criteria" that says "Nothing." and one line on a change to a test, and its review raised four findings, none of them an addition.
- Pull request 491 (EDI-490) carried the sentence in its brief and has no such section, because on EDI the pull request's text is written by the pipeline and not by the worker.
- Two briefs are a trial and no finding, but they show two things: a worker follows the sentence when it can, and the statement must live where the worker writes and the core reads, which is the delivery note.

### 1.8 Limits of this record

- The record counts what a review noticed, so an addition no review raised is not in it, and every count of additions is a lower bound.
- The kinds were assigned by reading, with a measured agreement of 26 in 30 on a sample; a second full reading by another reader was not done.
- The desktop's findings came as a file without rounds, so what became of an addition is known for the laptop only.
- Whether a merged addition later caused a defect or a cost cannot be read from either record.

## 2. How specification-driven work with agents is done today

Each practice below names what it is reported to improve and how strong that evidence is.
The strength is one of four: measured (a study that states its method and its numbers), one case (a single timed or described experience), maker's claim (stated by the maker of the tool with no data), and opinion (a practitioner's judgement).
The list of sources at the end of this section says which were read in full.

### 2.1 GitHub Spec Kit

- Spec Kit is an open-source set of templates and commands that leads an agent through a constitution, a specification, a plan, a task list and the build ([S1](#s1), [S6](#s6)).
- Its standing principles are the constitution, a file of rules that every plan is checked against before any code: the sample has nine articles, among them library first, a command-line interface for every library, tests before code, simplicity, no needless abstraction and integration tests first ([S1](#s1)).
- The plan template turns those articles into gates a plan passes or justifies in writing before any code, and the templates carry the check "No speculative or 'might need' features" ([S1](#s1)).
- The specification template forbids guessing: an unclear point is marked `[NEEDS CLARIFICATION: question]`, at most three such markers stay, ranked scope first, then security, then what the user experiences, then technical detail, and everything else takes a reasonable default written down as an assumption ([S2](#s2)).
- The clarification step scans the specification against a fixed list of categories, one of which is "explicit out-of-scope declarations", and asks at most five questions, one at a time, each multiple choice with a recommended option or a five-word answer, and writes each answer back into the specification ([S3](#s3)).
- The consistency check reads the specification, the plan and the tasks without changing them and reports duplication, ambiguity, underspecification, conflicts with the constitution, requirements no task covers and tasks no requirement asks for, with a conflict with the constitution always critical ([S4](#s4)).
- Reported to improve: less guessing by the agent, fewer features nobody asked for, and a specification that stays the source of truth ([S1](#s1), [S6](#s6)).
- Strength: maker's claim; the documents give no measurement, and the one figure, 12 hours of documentation work turned into 15 minutes, is stated without a method ([S1](#s1)).

### 2.2 Kiro and the EARS form

- Kiro is an editor that turns a request into three files, requirements, design and tasks, each approved in turn before the next ([S7](#s7)).
- Its requirements are user stories with acceptance criteria in the EARS form: "WHEN [condition/event] THE SYSTEM SHALL [expected behavior]" ([S7](#s7)).
- EARS, the Easy Approach to Requirements Syntax, was published in 2009 from work at an aircraft engine maker, and has five patterns: always true, while a state holds, when an event happens, where a feature is present, and if an unwanted condition then a response ([S9](#s9)).
- Kiro offers a check of the requirements for conflicts, ambiguity and gaps before design, a short path without approval gates for a feature that is well understood, and for a bug a third kind of criterion that names what must not change: "WHEN [condition] THEN the system SHALL CONTINUE TO [existing behavior]" ([S8](#s8)).
- Reported to improve: clarity, testability, traceability and completeness of the requirements ([S7](#s7)), and for EARS a reduction of the usual faults of free-text requirements ([S9](#s9)).
- Strength: maker's claim for Kiro; for EARS the account on its first author's page, which rests on a 2009 paper about requirements written for people to read, not read here and older than coding agents.

### 2.3 The makers of coding agents

- Anthropic's guide to Claude Code separates two kinds of instruction: a sentence in a prompt or a rules file, which the model reads with "no guarantee that it'll follow", and a hook, a deny rule or a setting, which the harness applies every time; it reserves the second for "a rule with zero exceptions" ([S10](#s10)).
- The same guide starts a larger build with an interview: the model asks multiple-choice questions, among them what is out of scope, until it can write the specification to a file, and a fresh session builds from that file ([S10](#s10)).
- It ends a build with a review against that specification, "check every requirement is implemented", and warns that "a reviewer that's asked to find problems will always find something", so the review is told what to skip ([S10](#s10)).
- Anthropic's prompting guide names the tendency directly: recent models "overengineer by creating extra files, adding unnecessary abstractions, or building in flexibility that wasn't requested", and its sample instruction is "Don't add features, refactor code, or make "improvements" beyond what was asked" ([S11](#s11)).
- OpenAI's guide for GPT-5 calls the same thing agentic eagerness, and sets how sure the agent must be by the kind of act, so that deleting a file needs more certainty than a search; where the agent is told to keep going, it proceeds on the most reasonable assumption and writes that down for the user afterwards ([S12](#s12)).
- OpenAI's execution plans are one self-contained living document per larger task, with a decision log and acceptance "phrased as behavior a human can verify", in milestones that can each be checked alone ([S13](#s13)).
- GitHub's guidance for its coding agent asks for a well-scoped issue: a clear description, complete acceptance criteria and the files to change ([S14](#s14)).
- Reported to improve: fewer unrequested changes, fewer wrong assumptions and less rework.
- Strength: maker's claim, with the weight of the party that trains the model; none of these pages gives a measurement.

### 2.4 Research that measures something

- A benchmark of underspecified coding tasks, Ambig-SWE, finds that models seldom tell a clear task from an unclear one and seldom ask by themselves, and that letting the model ask raises the tasks it solves by up to 74% over working without questions ([S19](#s19)).
- A study of underspecified prompts in applications built on a model finds that a model fills an unstated requirement correctly 41.1% of the time, that an underspecified prompt is twice as likely to regress when the model or the prompt changes, and that "simply specifying all requirements does not consistently help, as models have limited instruction-following ability" ([S20](#s20)).
- A technical report on specification-driven development with agents is a guide, not a study: its figures, such as "error reductions of up to 50%", come from trade articles it cites, and it warns of specification as bureaucracy and advises "the minimum level of specification rigor that removes ambiguity" ([S18](#s18)).
- Strength: measured for the first two, on benchmarks and not on a team's daily work, read here from their abstracts; opinion for the third.

### 2.5 Criticism, and what the approach costs

- A review of Kiro, Spec Kit and a third tool on martinfowler.com finds the workflow too heavy for a small problem, where a bug became four user stories with sixteen acceptance criteria; the author would "rather review code than all these markdown files" and saw agents ignore instructions or follow them too eagerly despite all the files, and asks whether that is a false sense of control ([S15](#s15)).
- A timed trial at Scott Logic built one small application both ways: with Spec Kit the first feature took 33 minutes 30 seconds of agent time, 2,577 lines of Markdown for 689 lines of code and 3.5 hours of review, with a bug on the first run, and the second 23 minutes 30 seconds, 2,262 lines of Markdown for about 300 lines of code and about 2 hours of review; without it the whole took 8 minutes of agent time, 15 minutes of review and 9 minutes of testing, with no bug; the author puts it at "around ten times faster" without ([S16](#s16)).
- An essay at Marmelab calls it waterfall returned: the specification and the code are both reviewed, the specification gives false security, and the return falls on a large existing codebase; it argues for small increments instead ([S17](#s17)).
- The Thoughtworks Technology Radar places the technique at "Assess", the level below trying it, and notes that handwritten detailed rules for a model may not scale ([S5](#s5)).
- Strength: one case for the timed trial, opinion for the rest; no critic measured a team over weeks.
- What the cost evidence rules out for EDI is the heavy form: several generated files per change that a person must review before any code.
- What it does not touch is the light form the makers and the research agree on: a stated boundary, a few questions, and a check of each requirement.

### 2.6 Sources

Every source was fetched on 29 December 2026 and read by the author of this report; "in full" means the whole page, and "passages" means the sections quoted here.

| Id | Source | Read |
|---|---|---|
| <a id="s1"></a>S1 | Spec Kit, [spec-driven.md](https://github.com/github/spec-kit/blob/571736d35db0f0611f2faf90bc0703f2eb632670/spec-driven.md), at commit 571736d | in full |
| <a id="s2"></a>S2 | Spec Kit, [templates/commands/specify.md](https://github.com/github/spec-kit/blob/571736d35db0f0611f2faf90bc0703f2eb632670/templates/commands/specify.md) and [templates/spec-template.md](https://github.com/github/spec-kit/blob/571736d35db0f0611f2faf90bc0703f2eb632670/templates/spec-template.md) | passages on clarification and assumptions; the template in full |
| <a id="s3"></a>S3 | Spec Kit, [templates/commands/clarify.md](https://github.com/github/spec-kit/blob/571736d35db0f0611f2faf90bc0703f2eb632670/templates/commands/clarify.md) | in full |
| <a id="s4"></a>S4 | Spec Kit, [templates/commands/analyze.md](https://github.com/github/spec-kit/blob/571736d35db0f0611f2faf90bc0703f2eb632670/templates/commands/analyze.md) | in full |
| <a id="s5"></a>S5 | Thoughtworks Technology Radar, [Spec-driven development](https://www.thoughtworks.com/radar/techniques/spec-driven-development) | in full |
| <a id="s6"></a>S6 | The GitHub Blog, 2 September 2025, [Spec-driven development with AI: get started with a new open source toolkit](https://github.blog/ai-and-ml/generative-ai/spec-driven-development-with-ai-get-started-with-a-new-open-source-toolkit/) | in full |
| <a id="s7"></a>S7 | Kiro documentation, [Specs](https://kiro.dev/docs/specs/), [Feature specs](https://kiro.dev/docs/specs/feature-specs/) and [Best practices](https://kiro.dev/docs/specs/best-practices/) | in full |
| <a id="s8"></a>S8 | Kiro documentation, [Analyze requirements](https://kiro.dev/docs/specs/analyze-requirements/) and [Quick spec](https://kiro.dev/docs/specs/quick-spec/) | in full |
| <a id="s9"></a>S9 | [EARS, the Easy Approach to Requirements Syntax](https://alistairmavin.com/ears/), by its first author | in full |
| <a id="s10"></a>S10 | Claude Code documentation, [Best practices](https://code.claude.com/docs/en/best-practices) | in full |
| <a id="s11"></a>S11 | Claude platform documentation, [Prompting best practices](https://platform.claude.com/docs/en/build-with-claude/prompt-engineering/claude-4-best-practices) | passages on overeagerness and scope |
| <a id="s12"></a>S12 | OpenAI Cookbook, [GPT-5 prompting guide](https://cookbook.openai.com/examples/gpt-5/gpt-5_prompting_guide) | passages on agentic eagerness |
| <a id="s13"></a>S13 | OpenAI Cookbook, [Using PLANS.md for multi-hour problem solving](https://cookbook.openai.com/articles/codex_exec_plans) | in full |
| <a id="s14"></a>S14 | GitHub Docs, [Best practices for using GitHub Copilot to work on tasks](https://docs.github.com/en/copilot/tutorials/coding-agent/get-the-best-results) | in full |
| <a id="s15"></a>S15 | martinfowler.com, 15 October 2025, [Understanding spec-driven development: Kiro, spec-kit and Tessl](https://martinfowler.com/articles/exploring-gen-ai/sdd-3-tools.html) | in full |
| <a id="s16"></a>S16 | Scott Logic blog, 26 November 2025, [Putting Spec Kit through its paces: radical idea or reinvented waterfall?](https://blog.scottlogic.com/2025/11/26/putting-spec-kit-through-its-paces-radical-idea-or-reinvented-waterfall.html) | in full |
| <a id="s17"></a>S17 | Marmelab blog, 12 November 2025, [Spec-driven development: the waterfall strikes back](https://marmelab.com/blog/2025/11/12/spec-driven-development-waterfall-strikes-back.html) | in full |
| <a id="s18"></a>S18 | arXiv 2602.00180, 30 January 2026, [Spec-driven development: from code to contract in the age of AI coding assistants](https://arxiv.org/abs/2602.00180) | in full |
| <a id="s19"></a>S19 | arXiv 2502.13069, [Ambig-SWE: interactive agents to overcome underspecificity in software engineering](https://arxiv.org/abs/2502.13069) | abstract |
| <a id="s20"></a>S20 | arXiv 2505.13360, [What prompts don't say: understanding and managing underspecification in LLM prompts](https://arxiv.org/abs/2505.13360) | abstract |

## 3. Each practice against what EDI does now

EDI's frame today is the backlog item with its sections ([backlog item template](../../.github/ISSUE_TEMPLATE/backlog-item.md)), the brief built from a fixed template and held to 120 lines ([worker-brief](../decisions/worker-brief.md)), the plan of slices from a research board ([research-first](../decisions/research-first.md), [plans](../decisions/plans.md)), the validation with its independent read-only review ([validation-reviewer](../decisions/validation-reviewer.md)), and the delivery note the core reads at done ([delivery](../decisions/delivery.md)).

| Practice | Where EDI stands | Verdict | Reason |
|---|---|---|---|
| Standing principles the plan is checked against (Spec Kit's constitution) | `AGENTS.md`, the decision log, the craft rules in every brief, the review rules in `.edi/review.md`, and `ArchitectureRulesTest` | Keep | EDI already holds its principles, and holds the hard ones in tests; a second file of articles would repeat them. |
| A gate against speculative features (Spec Kit's simplicity gate, the makers' "nothing beyond what was asked") | One sentence for mechanical tasks only: "make exactly the change the spec states, and nothing else" | Add | 90 additions on 69 branches, none asked first; this is the rule on additions of section 4. |
| The item says what is out of scope (Spec Kit's clarify list, the Claude Code interview) | The item has seven sections and none for what is left out | Add | 113 questions were about scope, and 71 of them a sentence in the item could have settled. |
| Acceptance criteria a person can verify | The item has "Acceptance criteria" and "How to verify" | Keep | It is what every source asks for, and the review already judges against it. |
| Criteria in the EARS form (Kiro) | Criteria are free sentences | Change, lightly | Only the when and the if-then pattern, and only for a criterion about behaviour: 184 questions were about behaviour in a case the item did not name; the full form on every criterion has no evidence and a known cost in length. |
| A criterion for what must not change (Kiro's bug specification) | Not asked for | Add, as a line under "Left out" | It is the same boundary seen from the other side, and costs one line when it applies. |
| Questions before the build, at most five, multiple choice, answers written back (Spec Kit's clarify, the Claude Code interview, Ambig-SWE) | Questions come during or after the build, one at a time, most of them from the review | Add | 233 of 420 questions could have been settled by a sentence; the store already carries decision rounds and the item is already updated when an answer changes it. |
| Reasonable defaults written down as assumptions (Spec Kit, OpenAI) | A worker decides and says nothing, or asks | Change | It becomes the line between the two halves of the rule: a technical default is the worker's and needs no note, and a default a person would notice is an addition and is asked. |
| Requirements, design and tasks as three generated files approved in turn (Kiro, Spec Kit) | One item, one brief, one plan of slices on a board | Keep EDI's form | The cost evidence is against the heavy form, and EDI's captain already reads a board, not files. |
| The specification as the source the code is generated from | Not done | Reject | No evidence, and the Radar's own caution. |
| A consistency check across specification, plan and tasks (Spec Kit's analyze) | The independent review reads the change against the intent and the rules | Change | The useful half is coverage: every criterion accounted for and nothing built that no criterion asks for; 184 missed findings, 129 of them on a clear item, say the account is missing. |
| A review against the specification that is told what to skip (Claude Code) | The reviewer judges "against the intent and every rule above, and only that", and is not told to look for additions or to leave a technical choice to the author | Change | 61 questions were technical, and 22.4% of all findings come from fix rounds. |
| A rule with no exception lives in the harness (Claude Code) | The done refuses a delivery without its steps after the merge; the rule against additions is a sentence, where it exists at all | Add | The share of added, missed and misread findings did not move in three months of sentences. |
| One living plan document with a decision log (OpenAI) | The plan of slices in the store, the decisions in the store, the delivery note | Keep | Same function, already queryable. |
| A short path for small, well-understood work (Kiro's quick spec) | Mechanical tasks and the size on the item | Keep | The critics' main cost is the heavy path forced on a small change. |

## 4. The rule on additions

### 4.1 The rule

- An addition is anything a person would see or use that no acceptance criterion and no requirement of the item asks for.
- That covers a command, an option or a flag, a setting or a configuration key, a page, a button, a column, a message or a wording a person reads, an output or a file format another tool or person reads, a changed default, and behaviour widened to a case the item does not name.
- The test is one question: would a person who uses EDI or reads what it writes notice this without reading the code.
- An addition is asked before it is built: the worker reports the question with options and a recommendation, and builds it only when the answer says so.
- The worker does not wait: an addition is outside the item, so the item is built meanwhile, and an addition still unanswered when the item is done is left out; its question stays open with the captain, and a later yes becomes an item of its own.
- A purely technical choice stays with the worker and is never asked: names, structure, helpers, the layout of data no person reads, the tests, and the handling of the item's own failure cases.
- A technical extra the item does not need is not asked either; it is not built, and the review keeps removing what it finds, as it does now.
- Something the item cannot be built without is not an addition but a gap in the item, and is asked as a question that does hold the work, as today.
- Every delivery states what it added beyond the item, or says "Nothing."

### 4.2 The statement

- The statement is a section of the delivery note, `## Added beyond the item`, beside `## After the merge`.
- It holds either the single line `Nothing.` or one list line per addition, each naming what a person sees or uses and the decision that allowed it by its number, such as `- D212: the option --since on the report command`.
- The delivery note is the right place because the worker writes it, the core already parses it at done, and it reaches the pull request's description where EDI composes that text; the trial showed that a section in the pull request alone is lost where the pipeline writes the text.
- An answered decision is the right proof because it is the one record of the captain's word the core can check, and an answer in the chat is already recorded as a decision.

### 4.3 What the core enforces

- A ship's done is refused when the delivery note has no `## Added beyond the item` section, when the section is empty, or when a line in it is neither `Nothing.` nor a list line that names a decision.
- It is refused when a named decision is not an answered decision of this task; whether the answer allowed the addition is for the review to read.
- The refusal names the section, the line and the form it must take, as the refusal for `## After the merge` does today (`DoneClaims`, `DeliveryNote`).
- A scout builds nothing and is exempt; a mechanical task is not.
- The independent review is given the statement with the intent and is told to check it against the change: something a person would see or use that neither the item nor the statement names is a finding for the captain, an addition the statement names with its decision is no finding, and a technical choice is never put to the captain (`ReviewBrief`, and the same sentences in `PipelineIntent` for a project the pipeline reviews).
- The core cannot see an addition in a diff, so the two checks divide the work: the core makes the statement exist and be backed by a decision, and the review makes it true.

### 4.4 How a brief stays under 120 lines

- The 180 briefs of EDI ships have a median of 106 counted lines, with the intent counted as one, and a 90th percentile of 112; two had 117 lines or more, and one of those was over the limit ([Q10](#q10)).
- The rule takes one line: a bullet under "Hard rules" that carries the rule and the worker's freedom in one sentence.
- The statement takes no line: the sentence of the definition of done that names `## After the merge` names the second section too.
- So the fixed text grows by one line, and 178 of the 180 briefs on record would have held it with three lines to spare.
- The other changes of the plan add nothing to the brief: what is left out and the numbered criteria live in the item the brief points to, the account of the criteria is refused by the core with words that say what is missing, and the questions before the build happen before a brief exists.
- The limit itself stays at 120, and a brief that goes over is shortened in its spec, as the refusal already says, by pointing to a file in the task directory.

### 4.5 What it costs

- In tokens for the brief: one line of about 45 words in a brief whose median size is 8,523 bytes, so about 3% of the brief, and well under 0.1% of a ship's mean 4.23M weighted worker tokens even when the brief is read again from the cache on every turn ([Q9](#q9), [Q10](#q10)).
- In tokens for the review: three sentences and the statement, per round, against a round that costs about 0.9M weighted tokens.
- In tokens saved: each addition that is not built saves its build and, on the record, a review round in six cases of ten; 48 additions were built and then changed on one machine in ten weeks.
- In waiting on the captain for an addition: none on the delivery, because the item does not wait for the answer.
- In the captain's attention: the record shows 34 additions a person would see in eleven weeks, so about three questions a week on both machines together, as a lower bound, each with options and a recommendation, gathered into the decision rounds that exist.
- Against that, the 84 questions the review asked about additions after the build go away as the additions do.
- In waiting for the questions before the build (slice 5): one round per item that has open points, at the median of a decision round, 35 to 95 minutes, before the work starts and not during it; an item without open points starts at once.
- What cannot be put in a number is the risk the critics name: a rule that makes workers ask about everything; the rule limits it by leaving every technical choice with the worker, and slice 6 counts the questions so that the captain sees it if it happens.

## 5. The plan of slices

Each slice is one pull request with its own acceptance criteria.
S1 comes first, S2 needs S1, S4 and S5 need S3, and S6 needs S1.

### S1 - A delivery says what it added beyond the item, and a done without that is refused

Size M.

- The brief of every ship carries one bullet under "Hard rules": nothing a person would see or use beyond the item is built before it is asked and answered, the item is built meanwhile, and technical choices are the worker's.
- The definition of done of every ship names the section `## Added beyond the item` in the sentence that names `## After the merge`.
- The delivery note is read for that section: the single line `Nothing.`, or one list line per addition that names an answered decision by its number.
- A ship's done is refused without the section, with an empty section, with a line of another form, and with a decision that is not an answered decision of the task; each refusal names the line and the form.
- A done is not refused for a question about an addition that is still open: the addition is then not in the change.
- A scout's done is not affected.
- The fixed text of the brief grows by one line at most, the limit stays 120, and a test holds both.
- Where EDI composes the pull request's description the section appears in it with the delivery note.
- The invariant catalogue gains the rule, and the records `worker-brief` and `delivery` say what changed and why.

### S2 - The review checks the statement against the change

Size M.
Needs S1.

- The reviewer's brief shows the statement of the delivery note beside the intent, or says that the delivery states none yet.
- It tells the reviewer to raise, for the captain, anything a person would see or use that neither the item nor the statement names, and to raise nothing for an addition the statement names with its decision.
- It tells the reviewer that a purely technical choice is the author's: a fault in it is a finding to fix or a note, never a question for the captain.
- The intent given to the pipeline's review carries the same sentences, so a project the pipeline reviews is judged alike.
- The validation of a ship is refused before the delivery note carries the section, so the review never runs without it.
- A test holds the brief's text for a change with a statement, without one and with `Nothing.`
- A trial on five ships in shadow is recorded in the pull request: what the reviewer raised about additions, and whether each was right.

### S3 - The item says what is left out, and its criteria are numbered

Size S.

- The backlog item template gains a section "Left out" after "Acceptance criteria": what the item does not ask for although a reader might expect it, what must not change, or the single line `Nothing.`
- The acceptance criteria of an item are a numbered list, so a criterion has a number a delivery and a review can name.
- The skill that writes an item says that a criterion about behaviour names its trigger and the response a person can check, as "When ..., EDI ..." or "If ..., then EDI ...", and gives one example of each.
- The script that reads an item counts "Left out" among the sections an item must have, and the pickup refuses an item without it or with unnumbered criteria, naming what is missing.
- Open items written before this slice are not refused: the check applies from the issue number at which the slice merges.
- The pickup protocol and the record `backlog-in-the-repository` say what changed.

### S4 - A delivery accounts for every criterion

Size M.
Needs S3.

- The delivery note of a ship has a section `## Acceptance criteria` with one line per numbered criterion of the item: the number, then the test or the command that shows it, or "not met" with the reason.
- A done is refused when a numbered criterion of the item has no line, and the refusal names the numbers that are missing.
- A criterion reported as not met is not refused by the core; it goes to the captain as a question with the delivery.
- The reviewer's brief shows the account and tells the reviewer to check each line against the change, and to report a criterion whose evidence does not show it.
- A task whose item has no numbered criteria, such as one from another tracker, is not refused, and its brief does not ask for the section.
- The records `delivery` and `validation-reviewer` say what changed.

### S5 - The questions an item leaves open are asked before the build

Size M.
Needs S3.

- Before a ship is dispatched from an item, EDI's primary session reads the item against a fixed list of five points: what is left out, behaviour in the cases the criteria do not name, what a person will see, defaults, and what must not change.
- A criterion about behaviour that names no trigger or no response a person can check becomes one of the questions.
- It puts at most five questions to the captain in one round, each with lettered options and a recommendation, and none on a technical choice.
- Each answer is written back into the item as a requirement, and the item is dispatched after the round is answered.
- An item with no open point is dispatched at once, and the store records that the reading found none.
- The dispatch of a ship from an item is refused while that record is missing, and names the command that makes it.
- An item marked as mechanical or of size XS skips the reading.
- The skill for dispatching and the record `research-first` say what changed.

### S6 - The record shows whether it worked

Size S.
Needs S1.

- The store keeps, per delivery, how many additions the statement named, and per review finding whether it is about an addition the statement did not name.
- The weekly gardening board shows, for the week and the four weeks before it: deliveries that said `Nothing.`, deliveries with additions, additions the review found unnamed, questions asked before the build, and questions the review asked after it.
- The board shows the same week's count of questions put to the captain about additions, so a rise is seen.
- The figures come from the store alone, with no reading of findings by a model.

## 6. Decisions for the captain

The board asks the first six as its own questions 1 to 6, each with a recommendation, and the last as its decision card.

1. Whether a named addition must carry the number of an answered decision, which the core checks (recommended), or may be described in words only.
2. Whether an addition still unanswered when the item is done is left out (recommended), the delivery waits for the answer, or the worker builds it on a branch of its own beside the delivery.
3. Whether the statement covers only what a person would see or use (recommended), or also every technical extra.
4. Whether the item gains "Left out" and numbered criteria for every new item from the slice on (recommended), only for items of size M and L, or not at all.
5. Whether a behaviour criterion takes the when and if-then form checked by the reading before the build, which turns one without a trigger into a question (recommended), as a pattern the pickup refuses on, or not at all.
6. Whether the questions before the build run for every item except mechanical and XS ones (recommended), only for items of size M and L, or not at all.
7. Whether the decision card's plan is built as six slices in the order above.

## 7. Limits

- Every outside claim of benefit is a maker's claim or a single case; the only measurements are two benchmark studies read from their abstracts.
- EDI's own record is the strongest evidence here, and it is a record of what reviews noticed, read by a model under a rubric with a small hand check.
- The estimate of three questions a week assumes workers ask only where reviews found a visible addition; a worker told to ask may ask more, which is why S6 counts it.
- The reviewer's check of the statement is a sentence in a brief and can be missed; the core's check cannot, but it only proves that a statement exists and that each named addition was allowed.
- The plan was not tried beyond the two briefs of section 1.7.

## Queries

The copies are read-only backups of the store (`edi.db`) and of the pipeline's state (`state.sqlite`), made with SQLite's backup call and opened with `mode=ro`.
`EDI` below stands for the filter on the EDI project: `task_project.project = 'EDI'` in the store, and the repository's upstream address in the pipeline's state.

<a id="q1"></a>**Q1 - runs and branches of the pipeline.**
`select count(distinct r.id), count(distinct r.branch), min(r.created_at), max(r.created_at) from runs r join repos p on p.id = r.repo_id where EDI`, and the same joined to `step_results` with `step_name = 'review'` and to `step_rounds` for the runs that have a review round.

<a id="q2"></a>**Q2 - distinct findings.**
Every `step_rounds.findings_json` of a review step of an EDI run is parsed, and a finding is counted once per branch, file and description; the action, the severity, the round and its trigger are kept.

<a id="q3"></a>**Q3 - findings by action.**
A count of Q2's rows and of the desktop's file by their action: fixed without asking, asked, nothing to do.

<a id="q4"></a>**Q4 - the kinds.**
Each of the 1,101 rows is given `kind` (ADDED, MISSED, MISREAD, DOCS, TEST, CRAFT, DEFECT, NONE), `seen` (for ADDED: would a person see or use it), `origin` (first review or fix round), `spec` (could one more sentence in the item or the brief have prevented it) and `asks` (for a question: BEHAVIOUR, SCOPE, TECH, RISK, INTENT, OTHER), by the written rubric; the tables are counts over those columns, by machine, by branch and by month.

<a id="q5"></a>**Q5 - the hand check.**
Thirty ids drawn with Python's `random.Random(489).sample` from the 1,101, each label compared with a second reading of the finding's text.

<a id="q6"></a>**Q6 - waits on a question.**
From the store's events of EDI tasks: each `StatusReported` with state `needs-decision` and a key is paired with the next `resolved` status of the same task and key, and the wait is the time between them; keys that start with `nm-` are the pipeline's findings.

<a id="q7"></a>**Q7 - decisions.**
`select d.id, d.raised_at, d.answered_at, d.channel, t.kind from decision d join task t on t.id = d.task_id join task_project p on p.task_id = d.task_id where EDI`, with the turnaround as the time from raised to answered, by the task's kind and the channel of the answer.

<a id="q8"></a>**Q8 - what became of a finding.**
For each laptop finding, whether a later round of the same review step lists it among the findings selected for repair.

<a id="q9"></a>**Q9 - cost and rounds of a ship.**
`select avg(worker_input_tokens + 0.1 * worker_cache_read_tokens + 1.25 * worker_cache_write_tokens + 5 * worker_output_tokens)` and the same for the pipeline's columns from `task_cost`, and `avg(rounds), avg(findings)` from `task_review`, for EDI ships.

<a id="q10"></a>**Q10 - the briefs.**
The `brief.md` of each of the 180 EDI ships that has one: its lines, its lines with the section "Captain's intent" counted as one, its lines per section, and its bytes.

<a id="q11"></a>**Q11 - the questions workers asked of their own accord.**
The `StatusReported` events of EDI ships with state `needs-decision` whose key does not start with `nm-`, `review-` or `validation-`: 50 questions, each read by its key and its opening sentence.
