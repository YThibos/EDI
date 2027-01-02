# The GitLab command: the calls EDI makes

Verified on glab 1.106.0 (`glab --version`) on WSL2 Ubuntu 24.04, 16/10/2026, against an on-premises GitLab.
Every call was read-only; `glab mr create` and `glab mr update` are exercised against a recording stand-in in the tests, never against the forge.
The fields EDI reads for a merge request's mergeability, `has_conflicts` and `detailed_merge_status`, are not verified live yet: the adapter's reading of them rests on GitLab's merge request API and on the stand-in, and so does `glab mr update --ready --yes`.
Nor are the reads of `edi forge`, `glab issue view` and `glab api --method GET`, which rest on GitLab's API documentation and on the stand-in.

| Call | Result on 1.106.0 |
|---|---|
| `glab mr list -R https://<host>/<group>/<project> -F json` | Prints an array of merge requests; each carries `iid`, `web_url`, `state`, `draft`, `source_branch`, `target_branch`, `sha`, `merge_commit_sha` and `squash_commit_sha`; `work_in_progress` is absent. |
| `--source-branch <branch>` | Filters the list by source branch; the list holds open merge requests unless `--merged`, `--closed` or `--all` is given, and EDI passes `--all` to find a merged one too. |
| `state` | `opened` while open and `merged` after a merge; a merged request through a merge commit carries `merge_commit_sha` and an empty `squash_commit_sha`. |
| `web_url` | Ends with `/-/merge_requests/<iid>`, which the adapter rebuilds from the registered project and the number. |
| `glab mr view <iid> -R <url> -F json` | Prints one object with the same fields. |
| `glab api user --hostname <host>` | Prints the logged-in user, whose `username` the adapter compares with the bound account. |
| `-R <full URL>` | Accepted, so a call never depends on the directory it runs in. |
| `glab mr note create <iid> --resolvable=false --attach <file>` | A worker's command and none of EDI's own calls: the help of glab 1.141.0 lists both options; read there on 02/01/2027 and not run live, glab 1.106.0 has no `--attach`, so the command needs a newer one. |

EDI's adapter is `adapter.forge.GitLabForge` ([forge-adapters](../decisions/forge-adapters.md)).
