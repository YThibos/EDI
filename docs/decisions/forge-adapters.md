# The forge adapters run only an allow-list of gh and glab commands, under the account the registry binds, and push only to the registered repository

**Kind:** Architecture

## Context

Projects live on GitLab on the laptop and GitHub on both machines, so `Forge` has two production implementations.
EDI has no merge capability (I-03), which AT-03b asks to see as command allow-lists without a merge, asserted by a test.
On the laptop `gh` is logged in to two GitHub accounts, and on 14/10/2026 two deliveries failed because the active account decided which one a call used.
EDI pushes and opens drafts only on the repository registered for the task's project, whatever a remote, an account's permissions or ownership say (I-39).
A remote URL may carry a token, and no refusal may repeat a secret (I-32).

## Decision

`ForgeCommand` is the allow-list: `gh auth token`, `gh auth status`, `gh auth git-credential`, `gh pr list`, `gh pr view`, `gh pr create`, `gh pr edit`, `gh pr ready`, `gh issue list`, `gh issue view`, `gh run view --log-failed`, `gh api --method GET`, `glab api user`, `glab api --method GET`, `glab issue view`, `glab mr list`, `glab mr view`, `glab mr create` and `glab mr update`, each a program and its fixed leading words.
`ForgeCalls` is the only class in `adapter.forge` that starts a program, and runs only a `ForgeCommand` followed by flags and values; `GitHubForge` and `GitLabForge` read the tools' JSON output, and `Forges` picks one by the project's registered `kind` at the moment of the call.
Creating always passes `--draft`, and a view whose URL does not match the address rebuilt from the registered repository is refused; only an exact `merged` or `MERGED` counts as merged.
A view carries the checks the forge shows on the request's head (`MergeRequestView.checks`, a `HeadChecks`): on GitHub only the latest run of each check in the `statusCheckRollup` field counts, a check of GitHub Actions being one job of one workflow run as its `detailsUrl` names it, so a re-run replaces the attempt it repeats while the runs of one job that a push and a pull request started both count, and they failed once any such run failed, errored, timed out, needs action or failed to start, were skipped when there is at least one and every one was skipped, and passed when there is at least one and every one succeeded, was neutral or was skipped, not all of them skipped; on GitLab the head pipeline's status `success` passes them, `failed` fails them and `skipped` leaves them skipped, which `glab mr view` gives and `glab mr list` does not, so a listed open request is read through its view; anything else leaves them undecided, a cancelled check or pipeline among them, since cancelling says nothing about the work ([fleet-snapshot](fleet-snapshot.md)).
A view also carries whether the request merges cleanly into its target (`MergeRequestView.mergeability`, a `Mergeability`): on GitHub the `mergeable` field's `MERGEABLE` or `CONFLICTING`, and on GitLab a conflict when `has_conflicts` is true or `detailed_merge_status` is `conflict`, undecided while that status is missing or still being computed, and mergeable for any other status, since those block a merge for reasons other than the code; anything else leaves it undecided ([validation-checks](validation-checks.md)).
`Forge.markReady` takes a draft out of draft, with `gh pr ready` on the bound account or with `glab mr update --ready` once `glab`'s login is the bound account; only the validation's Checks stage calls it ([validation-checks](validation-checks.md)).
A view carries the request's labels, and `Forge.update` sets the text and changes the labels of an open request in one call, with `--label` and `--unlabel` on GitLab and `--add-label` and `--remove-label` on GitHub, so a label must exist in the repository on GitHub.
`Forge.openIssues` lists the title and the labels of a GitHub repository's open issues, from which a waiting review takes its task's priority ([validation-reviewer](validation-reviewer.md)) and a launch takes whether its item is urgent, which decides the model of building work, its refusal when the repository does not answer and the wake for urgent work on a smaller model ([dispatch-routing](dispatch-routing.md)); GitLab's adapter lists none, so a task there counts as normal and the rule for urgent work never applies to it.
`Forge.bodyOfTheIssueKeyed` reads the body of the issue a work key names, open or closed since a merge closes it, the lowest number when several titles open with the key, from which a delivery's numbered acceptance criteria are taken ([delivery](delivery.md)); a repository with its issues turned off holds none, and GitLab's adapter finds none.
A project's `forge` entry is `{ kind, host, path, account }`.
`GitHubForge` reads the bound account's token with `gh auth token --hostname <host> --user <account>` before each call and passes it to that call alone as `GH_TOKEN`, while `ForgeCalls` withholds any inherited `GH_TOKEN` or `GITHUB_TOKEN`; `GitLabForge`, whose tool holds one login per host, checks with `glab api user` that the login is the bound account before it opens a draft or edits a request's title and description.
`IsolatedCopies` binds the clone's git transport to a repository-local credential helper that asks `gh` for the bound account's token at call time, so a push from the clone, `edi push` and the validation's Publish stage ([validation-publish](validation-publish.md)), goes on the bound account whatever account is active; `GitLabForge` binds no helper, so a GitLab push goes on the machine's git credential for the host, and the Publish stage checks `glab`'s login before it pushes (`Forge.requireTheBoundAccount`); the helper is a shell snippet, and it carries the host and the account in single quotes.
A copy gets no helper, and its configuration resets any the machine has, so git in a copy has no login to push or fetch with.
`Forge.issue`, `Forge.read` and `Forge.failedLogsOn` are the reads a worker asks for through `edi forge`: an issue or a request with its description, its comments and, for a request, its checks, and the log of the failed steps on its own open request (`GitHubReadings`, `GitLabReadings`).
A log the forge does not give leaves the others in the answer and says what the forge answered: GitHub gives no log of a run until the whole run is complete.
GitLab keeps one log per job, so there the failed job's whole log is the smallest answer.
A forge host is a DNS name, with a port when the forge needs one, and the account a name of letters, digits, dots, dashes and underscores, so neither can hold a quote or any other character the shell reads (`ForgeRepository`, `RegisteredForge`); a remote whose host is no DNS name is read as no forge at all (`RemoteAddress`), so a push to it, or an import of it, is refused.
`PublicationTargets` refuses a push from an isolated copy or a registered clone unless git's push URL, read as host and path whatever its scheme, names the registered host and path, and refuses one that touches `.github/workflows/` while the bound account lacks the `workflow` scope, naming the `gh auth refresh` to run.

## Why

The allow-list makes I-03 a property of the code that a test reads, and one runner means no forge call can bypass it.
The active `gh` account never decides who acts, so an account switch in another terminal cannot break or misdirect a delivery.
A worker, a tool or a stray command that points a copy elsewhere cannot publish EDI's work there, and the check needs nothing but the registry.
Validating the host and the account where they are read, and quoting them where the snippet is built, means a crafted origin URL or registry entry reaches the shell as one word or not at all.

## Alternatives rejected

- The forges' HTTP APIs from Java - two more clients with their tokens and pagination, where the captain's tools already hold the logins.
- `gh auth switch` before each call - changes the captain's own terminal state.
- Checking the configured `remote.origin.url` - an `insteadOf` rewrite would carry the push elsewhere unseen.
- Keying a GitHub check by its workflow and job name alone - a passed push run of a job would hide its failed pull request run, and a request with a red check would read as ready.
- Reading the checks through `gh pr checks`, which tells runs apart by the event that started them - a new allow-list entry and a second call on every view, worth it only if false holds show up in practice.

## Consequences

- Good: AT-03b runs every adapter operation against recording stand-ins and finds no merge, push or force argument, and AT-43 refuses a push from a copy to another repository, and `edi push` and `edi deliver` from a clone whose origin points at one.
- Bad: every GitHub call costs one extra local `gh auth token`, a new forge feature means a reviewed allow-list entry, and a project behind a mirror registers the mirror as its forge.
- Bad: a host written as an IPv6 literal, or with characters outside a DNS name, is refused, and the snippet's safety rests on that validation, which a test pins; anyone who can write the registry runs as the captain's own user and can reach the shell in other ways, which this does not contain.
- Bad: the rollup does not name the event that started a run, so keying a GitHub check by its workflow run errs towards holding: a new run of a job that the same event started on the same head, such as after a pull request is closed and reopened, leaves the old run's failure in place, and the request reads as changing until the failed jobs are re-run or a new head is pushed.

## When to revisit

When a third forge is registered, `glab` supports several accounts per host, a project publishes to more than one repository, or a false hold from a re-triggered GitHub check is seen in practice.

## How we got here

- 16/10/2026: slice S5 built both adapters on the allow-list, bound every call to the registry's account after the failed deliveries of 14/10/2026, and refused pushes to any other repository.
- 21/10/2026: the adapters learnt to list every request from a branch, merged ones included ([merge-following](merge-following.md)).
- 30/10/2026: the credential helper quotes the host and the account, and a forge host or a remote's host must be a DNS name, since a crafted remote could otherwise reach the helper's shell snippet (EDI-128).
- 17/11/2026: a view reads whether the request's head passed its checks, so a request whose validation run ended before it saw them reads as ready (EDI-265).
- 18/11/2026: a view tells failed checks apart from pending or missing ones, so failed checks hold a handed-over request (EDI-265).
- 18/11/2026: a GitHub view reads only the latest run of each check, so a failed check that passed on its re-run no longer reads as failed (EDI-265).
- 18/11/2026: a check of GitHub Actions is told apart by its workflow run too, so a passed push run of a job no longer hides its failed pull request run (EDI-265).
- 18/11/2026: the captain kept the workflow-run key, which errs towards holding, over one that could call a request with a red check ready, and left reading the checks by event to its own item should false holds show up (EDI-265).
- 18/11/2026: a listed open GitLab request is read through its view, so recording it no longer drops the checks a view read (EDI-265).
- 04/12/2026: the allow-list gains `gh pr edit` and `glab mr update` for the Publish stage, which pushes from the registered clone, on GitHub on the bound account and on GitLab once `glab`'s login is the bound account, so the publication targets are checked for the clone too (EDI-147).
- 07/12/2026: a view reads the request's mergeability, and the allow-list gains `gh pr ready`, with `glab mr update --ready`, for the ready mark of the Checks stage; AT-03b exercises it and still finds no merge argument ([validation-checks](validation-checks.md), EDI-148).
- 29/12/2026: with no-mistakes removed, every push of a delivery goes through EDI's Publish stage on the bound account (EDI-350).
- 30/12/2026: a view reads the request's labels and tells a skipped pipeline apart, a draft is opened with its release label, and `Forge.update` changes text and labels in one call of the commands already allowed (EDI-535).
- 01/01/2027: the allow-list gained `gh issue list`, which reads the priority label of a task's issue for the order of the reviews (EDI-540).
- 02/01/2027: the allow-list gained the reads `edi forge` serves a worker, each pinned to a GET where it goes through the API, and the credential helper is bound in the clone alone (EDI-318).
- 02/01/2027: `gh issue list` also searches the issue a work key names and reads its body, for the criteria a delivery accounts for (EDI-500).
