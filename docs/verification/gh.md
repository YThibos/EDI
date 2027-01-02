# The GitHub command: the calls EDI makes

Verified on gh 2.96.0 (`gh --version`) on WSL2 Ubuntu 24.04, 16/10/2026, with two accounts logged in to `github.com`.
Every call was read-only, apart from `gh pr ready` and `gh pr comment`; `gh pr create`, `gh pr edit` and `gh pr ready` are exercised against a recording stand-in in the tests.

| Call | Result on 2.96.0 |
|---|---|
| `gh auth token --hostname github.com --user <account>` | Prints the named account's token whichever account is active. |
| `gh auth status --hostname github.com --json hosts` | Prints `{"hosts":{"github.com":[...]}}` with one object per account, carrying `login`, `active`, `state` and `scopes` as one comma-separated string such as `gist, read:org, repo, workflow`. |
| `gh pr view <n> --repo github.com/<owner>/<repo> --json number,url,state,isDraft,headRefName,baseRefName,headRefOid,mergeCommit,mergedAt` | Prints one object; `state` is `OPEN`, `MERGED` or `CLOSED`, `isDraft` a boolean, `mergeCommit` is `null` until the merge, then `{"oid": "<commit>"}`, and `mergedAt` is `null` until the merge, then a UTC moment such as `2026-10-21T12:37:04Z`; `mergedAt` verified on 22/10/2026 with `gh pr list --state all`. |
| `gh pr list --repo ... --head <branch> --state all --json ...` | Prints an array of the same objects for every pull request from that branch, open, merged or closed, and an empty array when there is none; verified again on 21/10/2026 on a merged pull request, which showed `MERGED`, `isDraft` false and its `mergeCommit`. |
| `mergeable` | Added to the fields EDI reads; verified on 07/12/2026 with `gh pr list --state open --json number,isDraft,mergeable`, which printed `"mergeable":"CONFLICTING"` for a pull request that conflicts with its base; the other values, `MERGEABLE` and `UNKNOWN` while GitHub has not computed the merge, are GitHub's documented ones and were not observed live, and EDI reads anything but `MERGEABLE` and `CONFLICTING` as undecided. |
| `gh pr ready <n> --repo github.com/<owner>/<repo>` | Verified on 07/12/2026 on a draft pull request whose checks had passed: prints `✓ Pull request <owner>/<repo>#<n> is marked as "ready for review"`, exits 0, and `isDraft` then reads `false`. |
| `gh issue list --repo github.com/<owner>/<repo> --state open --limit 1000 --json title,labels` | Verified on gh 2.108.0 on 01/01/2027: prints an array with one object per open issue, 74 of them in one call, each with its `title` and its `labels`, a list of objects with `id`, `name`, `description` and `color`, and an empty list for an issue without a label; EDI reads only each label's `name`. |
| `gh issue view <n> --repo github.com/<owner>/<repo> --json number,url,state,author,labels,title,body,comments` | Verified on gh 2.108.0 on 02/01/2027: prints one object. |
| `gh pr view <n> --repo ... --json ...,author,title,body,comments,reviews` | Verified on gh 2.108.0 on 02/01/2027: prints one object with the fields above and these; `reviews` is an empty array without one. |
| `gh run view --log-failed --job <job> --repo ...` | Verified on gh 2.108.0 on 02/01/2027 on a finished run: prints the failed steps' log, one line per log line, 15,090 lines for one failed build; while the run is still going it exits 1 with `run <id> is still in progress; logs will be available when it is complete`, also for a job that is done. |
| `gh api --method GET --hostname github.com "repos/<owner>/<repo>/pulls/<n>/comments?per_page=100&page=1"` | Verified on gh 2.108.0 on 02/01/2027: prints an array, empty when nobody commented on a line. |
| `gh issue list --repo github.com/<owner>/<repo> --state all --search "\"<key>\" in:title" --limit 100 --json number,title,body` | Verified on gh 2.108.0 on 02/01/2027: prints an array with the one issue whose title holds the key, closed ones included, with its `body` as the Markdown it was written in, and an empty array for a key no title holds, also when a longer key opens with it; on a repository with issues turned off it exits 1 with `the '<owner>/<repo>' repository has disabled issues`. |
| `--repo <host>/<owner>/<repo>` | Accepted with the host written out, so the registered host is named on every call. |
| `GH_TOKEN` in the environment | Used for the call instead of the stored login. |
| `gh auth status --active --hostname github.com` | Verified on gh 2.108.0 on 02/01/2027: names only the account a call without `GH_TOKEN` runs under; neither EDI nor a worker runs it. |
| `gh pr comment <url> --attach <file>` | Neither EDI nor a worker runs it: verified on gh 2.108.0 on 02/01/2027 on a draft pull request: without a text it asks nothing, prints the comment's address, and the comment shows the picture, with what follows `#` after the file's path as its alternative text. gh 2.96.0 has no `--attach`, so the command needs a newer one. |

EDI's adapter is `adapter.forge.GitHubForge` ([forge-adapters](../decisions/forge-adapters.md)).
