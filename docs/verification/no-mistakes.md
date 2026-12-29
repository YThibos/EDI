# The validation pipeline: run status, spend and account binding

Verified on no-mistakes 1.84.0 (`no-mistakes --version`) on WSL2 Ubuntu 24.04, 16/10/2026.
EDI reads the pipeline's state and never drives it; the worker drives it through `axi run` and `axi respond`, and EDI writes only its agent's route and each delivered repository's commit keys into its configuration.

## Method

`no-mistakes axi status` ran in a worktree whose branch had no run, in one whose branch had an active run, and with `--run <id>` for runs on other branches, completed and failed.
The pipeline's state database was opened read-only and its schema listed; no row was changed.
The daemon's process and its environment were inspected by variable name only, and the mirror repository the daemon pushes from by configuration key only.

## Run status

| Question | Result on 1.84.0 |
|---|---|
| What `axi status` prints for the current branch | A `run:` block at the top level: `id`, `branch`, `status`, `head`, `head_sha`, `verification_plan`, `pr`, `findings`, then the tables `steps[n]{step,status,findings,duration_ms}` and `active_steps[n]{step,status,active_for,round_active_for,last_activity,agent_pid,round}`, indented by two spaces for fields and four for table rows. |
| What it prints when the branch has no run | `current_branch`, `runs_on_current_branch: 0` and a `runs[n]{id,branch,status,head,pr}` table of other branches' runs, with no `run:` block. |
| What `--run <id>` prints for another branch | An `other_branch_run:` block with the same fields, and for a finished run top-level `outcome:` and `error:` lines. |
| What `--run <id>` prints outside any repository | A `run:` block; read in the source of 1.106.1 on 29/12/2026, not run. The run and its repository are looked up by the id alone, and the heading is `other_branch_run:` only when the working directory is on another branch. |
| Status words seen | `running`, `completed`, `failed`; the database's default is `pending`. |
| Quoting | Values that need it are double-quoted with backslash escapes, such as the `pr` URL and `last_activity`. |

On 1.106.1, 17/11/2026, a completed run started with `--skip rebase,ci` showed both steps as `skipped` in its `steps` table and the outcome `passed`, and a failed or cancelled run marks the step it stopped in `failed` and every later step `pending`, with the reason on a top-level `error:` line, such as `daemon shutting down`, `daemon crashed during execution` or `ci monitor interrupted by daemon restart; PR remains open` when the pipeline's service stopped it.
EDI asks for a run by its id from the pipeline's own home, so `AxiStatus` takes either heading for the run it asked for and still checks the block's branch.
`AxiStatus` reads that block and the top-level `error:` line, taking a running run's step from its `active_steps` table and a finished run's from the first row of its `steps` table that neither completed nor was skipped, and reading an `error:` line that names the daemon shutting down, crashing or restarting as a stop of the pipeline's service, and its fixtures under `edi-core/src/test/resources/no-mistakes/` are these outputs with the repository renamed.

## Spend

The state database is `state.sqlite` in the pipeline's home.
`repos.working_path` is the main checkout of the repository the run belongs to, and `runs` holds `repo_id` and `branch` for each run.
For a run in an isolated copy, which is a clone of its own, that main checkout is the copy itself; `PipelineRunsTest` reads a store written that way, and no run in such a copy was observed yet.
`agent_invocations` holds one row per agent call with `run_id`, `step_name`, `round`, `exit_status`, `input_tokens`, `output_tokens`, `cache_read_tokens`, `cache_creation_tokens` and the per-round deltas `delta_input_tokens`, `delta_output_tokens` and `delta_cache_read_tokens`; failed rounds have rows of their own.
On the runs inspected, every delta equalled its total, because each round started a fresh agent session.

On no-mistakes v1.106.1, read read-only on 09/11/2026, `agent_invocations` also holds `fresh_input_tokens`, and an invocation's input counts its cache reads and writes.
On every one of the 466 invocations with a fresh input, `delta_input_tokens` was `delta_cache_read_tokens` plus `fresh_input_tokens`, and the fresh input held the cache writes, so the uncached input is the input less its cache reads, less its cache writes ([supervision](../decisions/supervision.md)).
The 1,775 invocations from before the change hold no fresh input, and each one's input was below its cache reads and writes together, or it had none.

## Registering a repository

Read in the source and the command reference of no-mistakes 1.106.1, 29/12/2026; the command was not run.

| Question | Result on 1.106.1 |
|---|---|
| What does `no-mistakes init` do in a repository it does not know? | It makes the gate repository in the pipeline's home, adds the `no-mistakes` remote, records the repository in the state database and makes sure the daemon runs. |
| Can it run again? | Yes. A second run refreshes the same wiring and leaves the gate in place. |
| What does `--skip-user-skill` leave out? | Only the installer of the `no-mistakes` skill in the user's own `~/.claude/skills` and `~/.agents/skills`, which it neither creates nor refreshes. |
| Consequence for EDI | A pipeline brief runs `no-mistakes init --skip-user-skill` before the run, since each copy is a repository of its own ([isolated-copies](../decisions/isolated-copies.md)). |

## Agent route

Verified on no-mistakes 1.84.0, 23/10/2026, from `axi run --help`, the commented global configuration and the command lines of the running daemon's agent processes.

| Question | Result on 1.84.0 |
|---|---|
| How is the Claude Code agent given a model and an effort? | Only through `agent_args_override.claude` in the global `config.yaml`, a list of extra command-line words; the key is global-only, so a repository's `.no-mistakes.yaml` cannot set it. |
| Do `axi run --model` and `--effort` reach Claude Code? | No. They pin a profile for the Pi agent only, and conflict with native selection flags. |
| What does the agent run on without the key? | `claude -p` starts with no `--model` and no `--effort`, so it runs at the harness's global defaults. |
| Does an edit reach a run that has already started? | No. Two runs started before the key was edited went on starting agents without the new words after the edit. |
| Does a new run take an edit without a daemon restart? | Yes. A run started hours after the key was edited, under a daemon started before the edit, launched its agents as `claude --model claude-opus-5-5 --effort high -p ...`, the override's words placed before the pipeline's own. |
| Consequence for EDI | EDI writes `agent_args_override.claude` from the dispatch rules' `pipeline` entry at every worker launch ([pipeline-agent](../decisions/pipeline-agent.md)). |

## Commit and title keys

Verified on no-mistakes 1.84.0, 23/10/2026, from the documented global and repository configuration, the source at tag `v1.84.0` (commit `4822244`, the build the installed binary reports), and a test run against that source's own configuration package with a copy of a real global configuration after EDI had written its entries.

| Question | Result on 1.84.0 |
|---|---|
| What titles the pipeline's own fix commits? | `commit.fix_message`, default `no-mistakes({{.Step}}): {{.Summary}}`, for the review, test, document, lint and CI repair paths; the rebase and push steps do not use it. |
| Where does the summary come from? | A `summary` field the fix agent returns as structured output, collapsed to one line and capped at 4,096 bytes; the template cannot shorten or filter it. |
| How does the key get in front? | `{{.Branch}}` renders the capture group of `commit.branch_pattern`, which must hold exactly one group; the same value serves `pr.title_format`, whose `{{.Title}}` is a title the agent is told to write without a branch identifier. |
| Where can a repository get these settings? | Its `.no-mistakes.yaml` on the default branch wins, then a `repository_overrides` entry in the global configuration keyed by remote, then the global `commit` block, then the default; no `axi run` flag or environment variable sets them. |
| Which remote does an override match? | The remote the pipeline recorded for the repository, which on the machine inspected was the clone's `origin` URL as written; `github.com`, `gitlab.com` and `bitbucket.org` paths match without case or `.git`, every other host keeps both, and two entries that normalise to one remote make the whole configuration invalid. |
| What happens on a branch the pattern does not match? | Rendering fails with `commit.branch_pattern did not find an identifier in branch`, so no unkeyed commit is made. |
| Does the entry EDI writes load and render? | Yes. The configuration package loaded the file, kept the agent route, and rendered `JUSTMD-50 Cover the empty basket` and `JUSTMD-50 Show the basket` for a GitLab remote written `git@host:group/repo.git`, `EDI-21 ...` for a follow-up branch on a GitHub remote, and the default `no-mistakes(test): ...` for a remote EDI had not written. |
| Can the template skip a key the summary already carries? | No. Verified 27/10/2026 against the same package: `{{.Branch}} {{.Summary}}` rendered `EDI-49 EDI-49 State five effort levels with high as ceiling` for a summary starting with the key, `EDI-49 State ...` for one without it, and `EDI-49 EDI-21 ...` for one starting with another key, and a template with `{{if ...}}` is refused with `commit.fix_message supports only literal text and {{.Step}}, {{.Summary}}, or {{.Branch}} placeholders`. The pipeline commits with `core.hooksPath` at an empty directory and `--no-verify`, so no `commit-msg` hook reaches the subject, and the source at tag `v1.102.1` has neither changed. |
| Consequence for EDI | EDI sets the commit and title keys in the repository's entry at every draft-review launch ([pipeline-commit-keys](../decisions/pipeline-commit-keys.md)). |

## Skipped steps

Verified on no-mistakes 1.84.0, 27/10/2026, from `axi run --help`, a run started with `--skip`, and the no-mistakes skill text installed with it.

| Question | Result on 1.84.0 |
|---|---|
| Can a run leave steps out? | Yes. `axi run --help` lists `--skip string comma-separated pipeline steps to skip`. |
| Does a skipped step stay out of the run? | Yes. Run `01M5Z6VVRA9TSN4N77YGWP42GH`, started with `--skip rebase,ci`, showed the `rebase` step as skipped. |
| Does the `ci` step rebase? | The installed skill says that when its CI monitor sees an actual conflict with the base, it rebases onto the base, resolves the conflict, revalidates from the review and pushes the branch again. |
| Consequence for EDI | Every run a worker starts skips `rebase`, and `ci` as well on a project whose CI does not run ([pipeline-steps](../decisions/pipeline-steps.md)). |

## Account binding

| Question | Result on 1.84.0 |
|---|---|
| Does a `GH_TOKEN` set for one `axi run` reach the pipeline? | No. `axi run` hands the run to the daemon over its socket, and the daemon (`no-mistakes daemon run`, started once by its service) runs every step in its own environment; its environment held no `GH_TOKEN`, `GITHUB_TOKEN`, `GITLAB_TOKEN` or `GLAB_*` variable, and `axi run --help` offers no way to pass one. |
| How does the daemon push? | From its own mirror repository, whose `credential.https://github.com.helper` entries are an empty entry followed by `gh auth git-credential`, which answers with the active `gh` account. |
| Consequence for EDI | The pipeline publishes under whichever `gh` account is active when it pushes, so EDI's per-call account binding ([forge-adapters](../decisions/forge-adapters.md)) covers EDI's own forge calls and the clone's transport, and `edi deliver` covers a project whose pipeline cannot open the draft under the right account ([delivery](../decisions/delivery.md)). |

## Background service

Verified on no-mistakes 1.106.1, 22/12/2026, from the source at tag `v1.106.1` (`internal/daemon/service.go`, `service_systemd.go` and `service_render.go`) and one installed unit, which held no proxy variable.

| Question | Result on 1.106.1 |
|---|---|
| Where is the service defined on Linux? | In a systemd user unit, `~/.config/systemd/user/no-mistakes-daemon-<suffix>.service`; the suffix is a hash of the pipeline's home, the source reads no `XDG_CONFIG_HOME` for it, and `ExecStart` names the home after `--root`. |
| Which proxy variables does it hold? | Each of `HTTP_PROXY`, `HTTPS_PROXY`, `NO_PROXY` and `ALL_PROXY` and their lower-case forms that the installing shell sets, one `Environment=` line for each spelling. |
| How is a value written? | As one quoted `Environment="NAME=value"` word with every `%` doubled. |
| Does installing it again from a shell without a proxy clear the old lines? | No. When the shell sets none of these variables, the lines of the existing unit are kept, so they are removed by hand. |
| Consequence for EDI | EDI compares the unit's proxy variables with the machine's before a ship starts ([validation-service-proxies](../decisions/validation-service-proxies.md)). |
