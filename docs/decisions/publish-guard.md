# Every outgoing commit and every request text EDI posts or follows passes the publish guard, against the machine-wide deny-list and the lists its project names

**Kind:** Architecture

## Context

No secret and no personal material may ever be published, from EDI or from any project EDI pushes (I-38).
Personal material includes an employer's hostnames and account names, which the tracked harness must not hold either ([machine-and-person-specifics](machine-and-person-specifics.md)).
A finding must name its place, never the matched value, since reports and logs are read and kept.
An employer's project names its own forge host, tracker host and keys file in its tracked files.
No pushed `pom.xml` may carry a SNAPSHOT version (I-11), and a ship's done, which checks for one, comes after the push that published it.
A project's business team reads its tracker's stories and tasks and its wiki, where the project's story files and decision records are published, and on 9 November 2026 one project's story files held 73 references to the captain, copied from briefs that quote him; EDI's own way of addressing the captain, and its internal decision and question codes, must stay invisible to those readers, while in EDI's own repository they are part of the domain.
A pull request's or merge request's title and description are published too, and the review of 29 October 2026 found internal addresses, hostnames, an account, home paths and work keys in 17 of 87 descriptions whose every commit had passed the guard.
On 30 December 2026 one machine's single list held none of the words that matter most for the public repository, since a private project writes them every day and one list for every project would have refused its own pushes, and on another machine the list was empty and the guard passed without a word.
Everything is delivered in the captain's name alone, with no co-author, agent or tool attribution, in any repository (I-09).
gitleaks 8.30.1 reads a file in a chunk of 100,000 bytes and then reads ahead up to 25,000 bytes for a blank line; when it finds none it cuts the file at that byte, mid-line, so a secret across the cut lands in two fragments and neither matches, and every later cut falls where its buffering leaves it (gitleaks issue 1651, open, with no release that fixes it).
On 2 December 2026 a scan of one file of 100,000 generated keys missed 47 at those cuts in every run, while the push scan found all 100,000 committed in one commit and every key in 400 trials of 5,000 run side by side; the push misses EDI-168 saw came before EDI-177 and match the odds of a key drawn with FALSE in it.
On 24 November 2026 the external pipeline's agent rewrote a merged request's description after its done and ended it with the coding assistant's "Generated with" line, and two other requests carried home paths, the word "brief" and decision and board codes copied from the task's notes into the pipeline's intent; the text check knew no attribution line, and nothing read a request's text again after the done.

## Decision

Before any push, `PublishCheck` checks the outgoing commits of a revision range six ways:

- a secret scan with gitleaks and its standard rules only, which a repository cannot weaken with its own configuration, ignore file or allow comments, read from a redacted report (`Gitleaks`);
- the captain's deny-lists, the machine-wide `config/publish-denylist` and each `config/publish-denylists/<name>` the project's registry entry names under `denyLists` (`DenyLists`), matched as case-insensitive literals in every added line, every added or changed path, every message and every author and committer identity, and reported by list and entry number, such as `deny-list entry 4` of the machine-wide list and `deny-list public-names entry 2` of a named one (`DenyList`), except the harness's own name `EDI`, which matches as a word of its own, so `edi validate` is refused and "medium" is not, and whose finding says that it names the harness (`DeniedTerm`);
- a path check refusing the gitignored `personal/` layer and anything under the EDI home (`PersonalPaths`);
- a build-file check refusing every line an outgoing commit adds to a `pom.xml` with a `-SNAPSHOT` word, the rule a ship's done applies to its branch (`SnapshotVersions.findIn`), except a line inside a module's `<parent>` element that names a `pom.xml` of the same repository, at the commit, by its groupId and artifactId and that pom's own version (`Reactor`); the poms are read, with a parser that refuses a DOCTYPE, only for a commit that adds a SNAPSHOT line (`Git.reactorAt`);
- a subject-length check refusing every outgoing commit, a merge commit included, whose subject is longer than 200 characters (`SubjectLength`), naming the commit and telling the writer to put the report in the body after a blank line, so a commit made where the hooks did not run, such as an agent's, is held at the push; the subject is git's own, the first paragraph with its lines joined by spaces, read with `%s` (`Git.outgoingSubjects`), and the `commit-msg` hook refuses the same subject under `commit.subject-length`, with the bound and the advice filled in from the same class;
- for a project other than EDI, an internal-vocabulary check refusing "captain" and "commander" in any case, at the start of a word, the word "brief" or "briefs" in any case, which names a worker's instructions, and EDI's internal decision and question codes, such as `D103`, `D139 B`, `Q15`, `Q10 A` or `PLAN2 A`, though not a quarter followed by its year such as `Q1 2027`, in every outgoing commit's message and in every line it adds to a story file or a decision record (`EdiVocabulary`): a story file is a Markdown file that holds a `key: <work key>` line at that commit, read with `Git.contentAt`, and a decision record a Markdown file under a `decisions`, `adr` or `adrs` directory or named `adr-` (`PublishedDocument`).

The machine-wide list a push is checked against leaves out every term equal, whatever its case, to one of the pushing project's own names: its forge host and account from the registry and, when it books on the machine's JIRA, the tracker's host and keys-file name, and in EDI's own project the harness's name (`DenyList.sparing`, `OwnNames`).
A named list applies only to the projects that name it, several may share one, and it spares nothing, since naming it is the declaration.
A named list that is missing, cannot be read or holds no term refuses the check under `core.configuration-valid` with a message that names the list, in the copy's hook, in `edi deliver`, in a validation and at the done, and a name that is no plain file name makes the registry unreadable (`DenyListName`), as does a key that is a near miss of `denyLists`, the same letters in another case, with or without the final s, a dash or an underscore, with a message that names the key to write (`DenyListsKey`).
The machine-wide list may be empty, and `edi health` says from `GET /api/publish-checks/terms` how many terms each project is checked against, its own names spared, or that its every push is refused, never a term (`CheckedTermsQuery`).
The list in the Actions secret `PUBLISH_DENYLIST` never holds the harness's name, since CI scans EDI's own repository from a checkout that no registry names, which spares nothing.
`PublicationTargets.projectClonedTo` finds the project only from the repository's top level, its isolated copy or its registered clone, never from a remote URL; any other repository spares nothing and is checked against the machine-wide list alone.
A path that carries a term of any list the push is checked against, machine-wide or named, is never named: every finding on it names it by its position, such as `line 1 of path 2 of commit abc1234` (`PublishVerdict.hidingPathsDeniedBy`); deleted paths publish nothing and are not checked.
A push judges only the commits new to both the remote branch and the base: the copy's hook checks `origin/<base>..<local head>` excluding the remote branch's head, an exclusion `RevisionRange` hands to both `git rev-list` and gitleaks.
`edi publish-check` exposes the guard, each copy's `pre-push` hook runs it ([isolated-copies](isolated-copies.md)), `edi push` and `edi deliver` run it, and CI runs the same guard over every pushed range through `PublishGuard` with the deny-list from the Actions secret `PUBLISH_DENYLIST`, which `ops/ci-build/write-deny-list.sh` writes into a throwaway home as the machine-wide list and without which, absent or holding no term, the job fails naming the secret.
`POST /api/publish-checks` runs git only in a registered project's clone or a task's isolated copy, `copies/<project>/<task>` in the workers' root ([isolated-copies](isolated-copies.md)), compared by real path after the request's path is normalised, and refuses any other path before git runs (`PublicationTargets.requireCheckable`); a worker may check only its own task's copy, and the console's session is refused.
The copy's place and its task are taken from the listing of the copies EDI made, never from the path the caller sent, which is only compared with them.
`edi push` runs it in the core, on the commits the core fetched from the copy, and pushes the very commit it checked from the project's clone, so nothing a worker does in its copy, its hooks and its settings included, changes what is checked or what is pushed (`PushBranch`).
`edi push` and the validation's Publish stage leave out only what the forge holds at that moment, which they ask the forge itself (`Git.headPublishedAt`): both leave out the base, and when the base is gone from the forge the project's own base instead (`BaseOnTheForge`), and `edi push` also the branch itself.
So the commits of a branch or a base deleted there to take a secret off are judged again before they could go back.
A check on a copy never runs git in it: `ReadOutgoingWork` fetches the copy's commits into the project's clone, translates `HEAD`, `@{upstream}`, the copy's branches and commit hashes in the range to the commits it fetched, and reads a branch of the origin, such as `origin/main`, in the clone after a fetch of its origin.
Any other name, such as a tag, is refused, since the clone could hold another commit under it, and so are a range from an upstream the branch does not follow and a copy whose checked-out branch carries no work key.
`PublishCheckTest` proves it with invented patterns and secrets generated at run time, so the tracked test carries nothing personal.
A generated secret is drawn again while the global allowlist of gitleaks' default configuration would let it through, so the scan always reports it; `SyntheticSecrets` reads that allowlist through `GitleaksAllowlists` from a copy, `gitleaks/default-allowlists.toml` in the core's test resources, which names its gitleaks version, and `SyntheticSecretsTest` fails until the copy is taken again from a gitleaks of another version.

A request's title and description pass the same guard before EDI posts or accepts them (`PublishCheck.checkText`, `TextVerdict`):

- the gitleaks scan, over the title and the description written to a scan workspace (`Gitleaks.secretsIn(RequestText)`), which reads both in full whatever they open with and refuses a title or a description longer than the 99,000 bytes the scan reads whole, counted in UTF-8 bytes, as too long to scan, naming the part and the limit;
- the deny-lists, as for a push, on the title and every line of the description;
- a home path, such as `/home/<name>`, `/Users/<name>`, `/root`, `/mnt/<drive>/Users/<name>` or `C:\Users\<name>` (`HomePaths`);
- an IP address outside the documentation ranges (192.0.2.0/24, 198.51.100.0/24, 203.0.113.0/24 and 2001:db8::/32), loopback and private ranges included, and any host given with its port, such as `localhost:5490`, whatever the deny-list names (`NetworkAddresses`); a file name with its line number, such as `ApiTest.java:192`, is not a host;
- an attribution line, for every project, EDI included: a "Generated with" line, a co-author trailer, a sign-off trailer naming a model, an agent or a tool, or the coding assistant's address (`AgentAttribution`);
- for a project other than EDI, the internal-vocabulary check on the title and every line of the description.

A finding names its place, `the title`, `the description` or `line 3 of the description`, and its rule or deny-list entry, never the value.
`gitleaks dir` skips, without a word, a file whose first 100,000 bytes match the signature of a binary file or an archive, such as `%PDF` or `BZh` at the start, `ustar` at byte 257 or `CD001` at byte 32,769, and a file whose path is on its allowlist.
So every text the guard hands to `gitleaks dir`, a request's title and description and a build's strings ([ci-build-hand-out](ci-build-hand-out.md)) alike, is scanned in full between an opening and an end mark of 1,000 bytes together (`ScannedText`), which the 100,000 bytes gitleaks reads whole include:

- the opening, one line of `#`, takes the first bytes, so every signature but the one at byte 32,769 finds the opening and never the text; `GitleaksTest` proves it with a key behind each signature a text can open with, which leaves out those whose bytes are no valid UTF-8, such as gzip's (`SkippedSignature`);
- the end mark is a line that a rule of the guard's own finds, so the report itself proves that gitleaks read the file, and a text whose end mark is not reported is refused as not scanned, naming the part or the strings and the reason (`TextScan`), whatever made gitleaks skip it.

The scan of a text ignores a `gitleaks:allow` comment, as the push scan does.
The push scan needs no limit: `gitleaks git` reads each hunk of the outgoing commits whole, and `GitleaksTest` proves it with a key across gitleaks' first cut in a committed file, beside the refusals at, over and in multi-byte text past the limit.
It needs no opening and no end mark either: `gitleaks git` asks git, not the signature, whether a file is binary, and `GitleaksTest` proves that it finds a key in a committed text file that opens with each signature holding no NUL byte.
Apart from a build's strings, the request text is the only text the guard scans with `gitleaks dir`: a tracker write passes the internal-vocabulary check alone (`PlainlyWordedTracker`), and EDI posts no comment and writes no issue body, so no other text carries the limit.
`AgentAttribution` is the one list of attribution lines: each entry names its commit rule and a pattern that Java and POSIX extended regular expressions read alike, matched without regard to case on a line stripped of its leading space.
The request-text check and `DraftProposal` read it, and `CopyHooks` writes one check per entry into each copy's `commit-msg` hook, which refuses a commit message holding the line under the entry's rule: `commit.generated-with-line`, `commit.co-author-trailer`, `commit.model-sign-off` or `commit.assistant-address`.
An internal-vocabulary finding is the exception: it names the word or code it found, which is never personal, and says to write "developer" instead, or to leave the code out and say the question and its answer in plain words.
The check applies to a repository that `PublicationTargets.publishesToAProjectsReaders` finds as the isolated copy or registered clone of a project other than the one named `EDI` (`ProjectName.isEdiItself`), so EDI's own repository, and a repository EDI does not know, such as CI's checkout of EDI's own, keep the words.
`edi deliver` checks the draft it would open and refuses to post it, and checks a request the pipeline already opened before it records it; a ship's done is refused while its request's text fails the check, so the request never shows as ready for review, and the refusal tells the worker to rewrite its delivery note and validate again, which publishes the text anew, since it cannot edit the request (`DoneClaims`, [worker-user](worker-user.md)).
The title and the acceptance criteria come from the task and not from the note, and a title a person changed on the forge is kept, so the worker raises a refused place there with `edi status needs-decision` (`TextVerdict`).
Each time EDI records or views a delivered request that is still open ([merge-following](merge-following.md)), it reads the request's title and description as well, and checks them again whenever the request's head or text differs from what it last read, in the project's registered clone (`RequestTextWatch`, `Delivery.textRead`); a read the forge or the check fails is logged and tried again at the next view, and never fails the done or the `edi merged` that led to it.
A text that fails records `RequestTextRefused` with its findings and a `publish.request-text-clean` firing, wakes the task's worker with a message that names each place, and keeps the task out of READY, so its request reads as changing with its text refused, until its worker reports done again on a text that passes (`Delivery.textRefused`, `StageTransitions.readinessGapsOf`, [task-lifecycle](task-lifecycle.md)).
Every agent EDI starts runs with the coding assistant's attribution for commits and pull requests switched off through the documented `attribution` setting, an empty `commit` and `pr` and a `sessionUrl` of `false` ([docs/verification/claude-code.md](../verification/claude-code.md)): the worker and the primary through their settings files, `claude/worker/settings.json` and `claude/primary/settings.json`, and the external pipeline's agents through the settings file their arguments name (`PipelineAgentSettings`, [pipeline-agent](pipeline-agent.md)).
The forges read a request's text through `Forge.textOf`; EDI posts no comment, and edits a request's title and description only with the text it composed, which the check passes first in the validation's Publish stage, where the core also runs the push checks itself before it pushes from the project's registered clone (`PublishCheck.requireACleanText`, `PublishCheck.requireACleanPush`, [validation-publish](validation-publish.md)).

## Why

A leak is stopped before it leaves the machine, whoever pushes, and the guard itself never becomes the leak.
A SNAPSHOT version is stopped at the push that would publish it, not at a done that comes after it, and every commit is checked because each commit a push publishes carries its own `pom.xml`.
A module must name its parent's version, and the parent of a module in the same reactor is released together with it, so that reference is no SNAPSHOT dependency (D82 A).
The registry and the profile already state each project's own names, so sparing them needs no new configuration, while every other term and every secret is refused.
A list belongs to the target it protects, so the public repository can refuse a private project's everyday words while that project keeps writing them, and a list that guards nothing is refused rather than trusted.
Git reads a repository's own configuration, which can name programs to run, so the core runs it only in the repositories EDI keeps for its registered projects.
An agent the pipeline starts writes a request's text outside EDI and after the done, so only a check that reads the text again whenever it changes catches what it writes, and one list keeps the commit hook and the text check from drifting apart.
The setting only lowers how often a line is written, since an agent's own configuration may differ, so the refusals stay the guarantee.
A sentence in memory did not keep the captain out of a project's story files, since every brief quotes him and every worker copies the phrasing, so a refusal that cannot be skipped does; story files and decision records are checked because a project's own sync script and wiki publish them, while its code may name a commander or a code-like word for its own reasons.

A silent miss becomes a refusal, and the proof that a text was read comes from gitleaks' own report, so a signature a later release adds is refused and never missed.
A text is scanned in full rather than refused for its opening because two letters such as `MZ` are a signature, which a build's strings may open with at any build.

## Alternatives rejected

- Rewriting a refused text or commenting on it - EDI posts no comment and replaces no text with anything but its own checked composition; it refuses and wakes, and the worker rewrites the text.
- Sparing EDI's own repository from the attribution lines - nothing is ever delivered under an agent's or a tool's name, in any repository.
- Checking a request's text only when `edi deliver` posts it and at the done - the pipeline's agent rewrote a description after the done.
- Reading the text again only when the head changes - an agent may rewrite a description without pushing.
- The setting alone - a sentence of configuration that an agent's own settings can override is no refusal.
- A registry marking that selects the projects the list applies to - drops every term for an unmarked project, another account's name included.
- A list that applies whole to every project - refuses an employer's own commits for naming their own hosts.
- A per-project exemption list, or sparing a term that contains an own name - more configuration, or a broader term such as an employer's domain let through.
- Scanning a long description in overlapping pieces that gitleaks reads whole, or as a commit in a throwaway repository with `gitleaks git` - machinery for a text no forge holds in practice, since GitHub accepts at most 65,536 characters.
- Refusing a text that opens with a signature on a list of EDI's own - the list must follow gitleaks' own at every release, a signature it lacks passes in silence, and a build is refused for two letters.
- An opening longer than 32,769 bytes, which hides the last signature too - it takes a third of the bytes gitleaks reads whole for a text that happens to hold `CD001` at one exact byte, which the end mark refuses.
- Reading from gitleaks' debug log which files it skipped - a log line's wording is no contract, and a changed one would pass in silence.
- Leaving the text scan as it is until a gitleaks release fixes the cut - a secret at a cut passes silently, and a silent miss becomes a refusal.
- Refusing every unknown key of a registry entry - it changes how the registry is read for every setting, and a home that carries a key EDI does not read is refused until the key is removed.
- One list whose lines each name the projects they apply to - every reader of a term must parse a scope, and a mistyped scope guards nothing in silence.
- Sparing a project's own names from the lists it names too - a term the person put on that very project's list would pass without a word.
- Refusing every push while the machine-wide list is empty - a fresh home could publish nothing before its person has a term to list; `edi health` says the count instead.
- gitleaks alone, regular expressions in the list, or honouring a repository's gitleaks configuration - no personal terms, patterns mistyped into matching nothing, or a branch that switches the scan off.
- The internal-vocabulary check on every added line of a project - refuses a project's own code, such as a field or a library named for a commander, which no tracker or wiki reader sees.
- A story file known by its path - each project keeps its stories where it likes, while the `key:` line is what its sync script reads.
- Checking the internal vocabulary in EDI's own repository too - the words are its domain there, in its code, its records and its backlog.
- Checking only what the range adds as a whole, as the done does - a SNAPSHOT version added in one outgoing commit and removed in a later one would still be published.
- Judging a push from the remote branch's head alone - a merge of a base that gained a refused line brings the base's commits into the range, and the push is stranded, since force-pushing and skipping the hook are refused.
- Judging a push from the base alone - the branch's commits already pushed are judged again after a rule tightens, and stranded the same way.

## Consequences

- Good: one guard for EDI and every project, and the guard CI runs is the guard the test proves.
- Good: a request's text can no longer carry what a commit could not, so the cleaning of the descriptions stays done.
- Good: a worker on any other project learns to write "developer" from the refusal at its push, with the file and line, before a sync script can carry the word to the tracker.
- Bad: a project's word or code that looks like an internal code, such as `PHASE2 A`, a lone `D3` in prose or a quarter `Q4` written without its year, is refused and must be written another way; a code inside a word, a path, a fingerprint or `D3.js` is not one.
- Bad: a story file is known from its content, so each outgoing commit's Markdown files are read once at that commit, and a story file without a `key:` line is not checked.
- Bad: a description that names the core's loopback address and port, or any host with a port, is refused and must say it in words or with a documentation address.
- Good: a description an agent rewrites after the done, with an attribution line or internal text, no longer passes for ready for review, and the worker learns where the line is.
- Bad: the pipeline posts its description before EDI sees it, so a refused text stays on the forge until the worker's next validation publishes another; EDI only keeps the request from counting as ready, and a rewrite nothing else announces is seen at the next view, up to ten minutes later.
- Bad: each view of an open request costs a second forge call for its text, and gitleaks runs again whenever the head or the text changes.
- Bad: a commit message, story file, decision record, tracker text or request text of a project other than EDI cannot say "brief", even as an adjective, and says "short" or "summary" instead.
- Bad: a sign-off naming a person whose name is one of the listed words, such as "Devin", is refused and must be written without the trailer.
- Bad: `edi publish-check` runs only in a registered clone or an isolated copy, from its top level, so a checkout outside EDI's home, the captain's own checkout included, is checked through its push's hook only once it is registered; and a listed term equal to a project's own name no longer guards that project.
- Bad: the path check keeps the core from running git in a directory a caller chose; a worker runs as the captain's own user and can still run git anywhere itself.
- Bad: a key further from `denyLists` than its near misses, such as `blockLists`, is ignored like any unknown key, and only the count in `edi health` shows it.
- Bad: while a named list is missing, unreadable or empty, a delivered request's text that changes is not judged again, and the log alone says so, until the list is filled and the next view reads the text.
- Bad: a pull request from a fork fails the publish guard in CI, since GitHub gives its run no secret.
- Bad: the CI job builds `edi-core` before it scans.
- Bad: a SNAPSHOT version committed and then removed again before a push must be squashed out of the unpushed commits.
- Bad: the parent's lines are found as the first `<parent>` to the first `</parent>` after it in the file, so a `pom.xml` that writes either in a comment above the real one may have its parent misplaced, which refuses the reference rather than admitting another line.
- Bad: what a merge commit itself adds, such as the resolution of a conflict, is read by no part of the check but the one on its subject, since the commits are listed without merges and gitleaks reads a log that shows no change for one; a secret written there reaches the forge, whoever pushes.
- Bad: a commit already on the remote branch or in the base is not judged again by a push, so a tightened rule reaches it only through a ship's done and CI.
- Good: a secret in a request text is found wherever it falls, since every part gitleaks scans fits in its first chunk.
- Good: no request text and no string of a build is skipped in silence, whatever it opens with.
- Bad: a title or description longer than 99,000 bytes is refused even without a secret and must be shortened.
- Bad: a text that holds `CD001` at byte 32,769 counted from the opening is refused even without a secret, and a temporary directory on gitleaks' path allowlist, such as one under `node_modules`, refuses every text.
- Bad: in a push gitleaks scans no file that git takes for binary, an archive and a file holding a NUL byte in its first 8,000 bytes included, since the guard sets no archive depth.

## When to revisit

When EDI pushes from a repository other than an isolated copy or a registered clone.
When a gitleaks release reads a file without cutting a line, which gitleaks issue 1651 tracks: the request text's size limit can then go, while the opening and the end mark stay.

## How we got here

- 15/10/2026: slice S0 built the guard and its CI entry point; slice S3 installed it as the `pre-push` hook.
- 19/10/2026: the registry marking that was to limit the deny-list to personal projects was never added, so every employer push touching its own hosts was refused; the captain chose to keep one list and spare each project's own names.
- 27/10/2026: a SNAPSHOT version was refused only at a ship's done, after the push that published it, so the guard refuses one in any outgoing commit (EDI-78).
- 27/10/2026: a merged base that gained a SNAPSHOT line stranded the branch's next push, so the captain chose to judge only the commits new to both the remote branch and the base (EDI-78).
- 29/10/2026: a request's title and description pass the guard before EDI posts or accepts them, and an IP address outside the documentation ranges or a host with its port is refused in them, after the review found internal addresses and hostnames in descriptions whose commits had passed (EDI-150).
- 30/10/2026: the publish-check endpoint ran git in any absolute path from any caller, so it now checks only registered clones and isolated copies, a worker only its own copy, and never for the console (EDI-130).
- 03/11/2026: a new module's parent reference to its own reactor's SNAPSHOT version was refused at done and push, though every sibling module carries the same line, so the captain allowed it (D82 A) and the guard and the done admit it (EDI-167).
- 04/11/2026: gitleaks reported nothing for a generated AWS key that spelt FALSE, since its global allowlist matches a value that starts with true, holds false or ends in null, whatever the case, so a generated secret is drawn again until that allowlist no longer lets it through (EDI-177).
- 24/11/2026: a project's story files carried the captain into its tracker, copied from the briefs, so a push, a request's text and a tracker write of any project but EDI are refused when they carry "captain", "commander" or an internal decision or question code, on the captain's word of 9 November 2026 (EDI-237).
- 01/12/2026: a merged request carried a "Generated with" line the pipeline's agent wrote after the done, and others carried home paths, the word "brief" and decision codes, so one list of attribution lines serves the commit hook and the text check of every project, the vocabulary gains "brief", a delivered request's text is read again whenever its head or text changes, and every agent EDI starts runs with attribution off, on the captain's word of 24 November 2026 and his answer Q6 A (EDI-331).
- 02/12/2026: gitleaks cuts a file it reads at 100,000 bytes plus up to 25,000 bytes of look-ahead and misses a secret across the cut, which the push scan never does, so a request text longer than gitleaks reads whole is refused as too long to scan, answer B settled from the captain's rule that a silent miss becomes a refusal (EDI-170).
- 04/12/2026: the validation's Publish stage composes the request's text, checks it and the outgoing commits in the core, and only then pushes from the registered clone and posts or updates the request (EDI-147).
- 29/12/2026: the check reads a copy's outgoing commits in the project's clone, after fetching them from the copy (EDI-317).
- 30/12/2026: a decision code followed by a colon and a space, such as `D103: brass`, passed the internal-vocabulary check, so it is refused like any other code, while a code inside a time or a colon-separated value, such as `65:53:D3`, still passes (EDI-496).
- 30/12/2026: a published description named the harness's commands on a client's forge, so the deny-list can hold the harness's name, matched as a word and spared in EDI's own project (EDI-535).
- 31/12/2026: a private project's everyday words could not go on the one list, and an empty list passed in silence, so a project's registry entry names the lists it is checked against, a named list without a term refuses the check, `edi health` counts the terms, and CI fails without its secret; the captain chose that a near miss of the `denyLists` key is refused rather than ignored (EDI-530).
- 31/12/2026: 27 commits on main since 15 October 2026 carried a whole report as their subject, up to 2,503 characters, so the commit hook and the publish check both refuse a subject longer than 200 characters, a bound far above the 95th percentile of 112 on main (EDI-478).
- 02/01/2027: `edi push` checks a worker's branch in the core and pushes the commit it checked, so nothing a worker sets in its copy changes what is checked, and a refused request text is rewritten in the delivery note and published by validating again (EDI-318).
- 02/01/2027: gitleaks skipped without a word a request text or a build's strings that opened like a binary file or an archive, which EDI-170 had found for a request text, so the guard puts an opening before each text it scans and refuses one whose end mark gitleaks does not report, which lowers the longest request text from 100,000 to 99,000 bytes; a `gitleaks:allow` comment in a text no longer hides its line, and the push scan was proven to read a text file whatever it opens with (EDI-361).
