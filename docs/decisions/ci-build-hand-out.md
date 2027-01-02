# An update installs the build CI made and tested for its commit, checked against GitHub's record of it, and builds locally only without one

**Kind:** Architecture

## Context

An update built and tested everything again on the machine although CI had built and tested the same commit: on 29 December 2026 a local update took 27 minutes 44 seconds on a laptop with other work running, while the native job on `main` took 20 minutes 10 seconds.
That job ran the core's tests twice, once per machine profile, in about 8 minutes, though the JVM job runs the same tests for the same commit.
The repository is public, so whatever CI hands out can be read by anyone with a GitHub account, and the captain asked to be very sure nothing sensitive is in it.
An artifact of a public repository downloads for any signed-in GitHub user and refuses an anonymous one, and its record names its run, commit and branch and the SHA-256 the runner computed when it uploaded it.
A newer push to `main` no longer cancels a running CI run, so a build once uploaded is always scanned, but it replaces a run still waiting to start, so not every commit on `main` has a build.
One machine's shell exports `GITHUB_TOKEN` with another account's token, which `gh` prefers over the account it is signed in to.
ONNX Runtime's libraries, which the speech program loads, are MIT-licensed and come unchanged from its Maven artifact; espeak-ng and the NVIDIA libraries are installed by `ops/speech/install.sh` on the machine and never pass through the build ([speech-install](speech-install.md)).

## Decision

CI hands out one file per push to `main`, the artifact `edi-linux-x64`, holding the tarball `edi-linux-x64.tar.gz`, kept 30 days, and the captain approved exactly this list of files on 30 December 2026:

| Path in the tarball | What it is |
|---|---|
| `edi`, `edi-core`, `edi-speech` | the three native executables |
| `lib/libworld.so` | the WORLD vocoder, built from its vendored BSD source |
| `lib/libonnxruntime*.so` | ONNX Runtime's four Linux libraries, as its Maven artifact holds them |
| `LICENSE` | EDI's own licence |
| `licences/edi-third-party.txt`, `licences/edi-core-third-party.txt`, `licences/edi-speech-third-party.txt` | the Java libraries compiled into each executable, with their licences, from `license-maven-plugin` |
| `licences/console-third-party.txt` | the console's bundled libraries and their licences, from the Angular build |
| `licences/onnxruntime-LICENSE.txt`, `licences/onnxruntime-ThirdPartyNotices.txt`, `licences/world-LICENSE.txt` | the licences of the libraries in `lib/` |

- `ops/ci-build/pack.sh` gathers exactly those files by name into a directory, so no test report, log, cache, configuration or environment value can enter it; the `hand-out` Maven profile writes the licence lists and takes ONNX Runtime's notices from its artifact.
- The native job, which holds no secret and only `contents: read`, builds with `./mvnw -Pnative,native-tests-only,hand-out verify`: the `native-tests-only` profile skips Surefire and the console's unit tests, which the JVM job runs for the same commit, and keeps the native smoke test.
- Before anything is uploaded, the same job runs `HandOutGuard` through the `hand-out-guard` profile on the gathered files, on every run, pull requests included: gitleaks' standard rules on the printable strings of every file but ONNX Runtime's libraries, the building machine's home directory, workspace and host name in every file, and, in the files the build compiled, a home path, an e-mail address or a private network address (`HandOutVerdict`, `HandOutPart`, `MachineTraces`, `BuildMachine`); a finding names the string and the rule, never the value, and refuses the hand-out.
- The gitleaks part (`StringBatch`) writes the strings into files of at most the 99,000 bytes the scan reads whole (`ScannedText.LONGEST`), so gitleaks never cuts one; each file gets the opening and the end mark of every text the guard scans, so strings that open like a binary file or an archive are read, and a file gitleaks skips all the same refuses the hand-out, naming its strings ([publish-guard](publish-guard.md)); it splits a string longer than 50,000 bytes into pieces that overlap by 25,000 bytes, and starts each file with the last 25,000 bytes of the one before, so a secret of up to 25,000 bytes is always whole in one file, within one string or across several; a secret longer than 25,000 bytes is not caught. The captain chose this over refusing a string gitleaks cannot read whole, which `publish-guard` does for a request text, because the console's JavaScript, embedded in the core, reads as runs of more than 100,000 bytes and would refuse every build.
- `StringBatch` puts a line holding `#` between two strings, so gitleaks' generic rule cannot join a keyword at the end of one string to a value at the start of the next over whitespace alone: a native build is not reproducible, and with a blank line between strings three of six local builds of one commit, and CI's, were refused for neighbouring JDK names such as `SunTls12MasterSecret>` before `SunTls12KeyMaterial`; a rule that matches any character, such as a private key's, still spans strings.
- Only on a push to `main` does it pack the tarball with fixed owners and times and upload it, uncompressed in its zip, as `edi-linux-x64-not-cleared`, kept 1 day, the shortest GitHub allows, with the tarball's SHA-256 as a job output.
- `hand-out-scan`, the only job holding the `PUBLISH_DENYLIST` secret, downloads that artifact, requires the tarball's SHA-256 to be the one the native job packed, and runs `ops/ci-build/deny-list-scan.sh`, which fails before scanning when the secret is absent or holds no term (`ops/ci-build/write-deny-list.sh`), without naming an entry, and otherwise runs `HandOutGuard` again with the captain's deny-list; only a clean scan uploads the same tarball as `edi-linux-x64`, kept 30 days.
- `hand-out-withdrawal`, with `actions: write` alone, then deletes `edi-linux-x64-not-cleared` whatever the scan's result, and deletes `edi-linux-x64` too whenever that scan has any result but success: failed, timed out, cancelled or skipped.
- `ops/install.sh` first runs `ops/ci-build/fetch.sh` for the commit it installs: from the clone's GitHub origin it finds the latest run of `ci.yml` for a push to `main` on that commit in that repository, a fork's excluded, requires it to have succeeded and every check run of the commit to be green or skipped, requires GitHub's record of the run's single `edi-linux-x64` artifact, the cleared one, to name that run and commit, downloads it and requires its SHA-256 to equal the digest GitHub recorded when the runner uploaded it.
- Every `gh` call of the fetch runs without `GITHUB_TOKEN` and `GH_TOKEN`, so the signed-in account answers.
- The install then starts the fetched command, core and speech program on a scratch home; when all start it says it installs the build CI made and tested for the commit, naming the run, and installs it.
- When there is no such build, or it cannot be downloaded, verified or started, the install says why in one line and builds and tests here with `./mvnw -Pnative,hand-out verify`, as before, and installs that.
- Either way the new core's start check on the home runs before anything is replaced, and a refusal leaves the installed build as it was ([core-lifecycle](core-lifecycle.md)).

## Why

The commit's own CI run already proved the build with the full test suite and the native smoke test, so installing what it built saves the machine its longest wait without testing less.
GitHub's own record ties the artifact to the repository, the run and the commit, and the digest the runner recorded at upload ties the bytes installed to it, so neither a changed file nor a build of another commit, workflow or fork is installed, with no service beyond GitHub.
Gathering files by name keeps everything else in the workspace out of the hand-out, and the scans before the upload leave the deny-list as the only part that waits for a job holding a secret.
The job that builds the files holds no secret, as EDI-494 requires, so the deny-list scan runs in a job of its own after the upload, and the build is handed out under its own name only once that scan cleared it.
Leaving the JVM tests to the JVM job removes the duplicate run that made up about 8 minutes of the native job.

## Alternatives rejected

- An artifact attestation through `actions/attest`, checked with `gh attestation verify` - a signature the machine checks itself, but it adds Sigstore's public-good instance, its public log and its trust root, and the `id-token` and `attestations` permissions; the captain chose GitHub's record alone, which works wherever GitHub does.
- Scanning with the deny-list in the build job before any upload - no build would be public before the deny-list scan, but the job that builds the files would hold a secret, which EDI-494 rules out.
- A GitHub Release per commit - downloads without signing in, but needs `contents: write` in the job and keeps every build until someone deletes it.
- Skipping the speech program when it did not change - saves 2 to 4 minutes, where the download saves the whole build.
- Leaving out ONNX Runtime's CUDA provider, 290 MB of the 470 MB - the install would need a second source for it, while its MIT licence allows handing it out.

## Consequences

- Good: an update of a commit with a green run takes the download, the checks and the install, a few minutes, and the local build remains for every other case.
- Good: CI's native job no longer repeats the JVM tests, and every pull request proves the hand-out passes the scans that need no secret.
- Bad: `edi-linux-x64-not-cleared` is downloadable by any signed-in GitHub user from its upload until `hand-out-withdrawal` deletes it.
- Bad: counted from that upload, and estimated until a run on `main` shows them, a clean build is cleared in about 2 to 3 minutes: the scan job sets up and builds `edi-core` like the publish-guard job, about a minute, downloads 306 MB, scans for about 25 seconds and uploads the 306 MB again as `edi-linux-x64`.
- Bad: a refused build is deleted about 30 seconds after the scan job ends, once a runner picks up the withdrawal job, longer by any wait for that runner.
- Bad: a slow or hung scan holds the build until the scan job's 6-minute timeout, which counts from when a runner picks the job up, so about 6 and a half minutes from the upload when neither the scan job nor the withdrawal job waits for a runner, and longer by any such wait, which nothing bounds; a scan that times out withdraws the build, and that commit is built locally.
- Bad: after a run cancelled by hand before the withdrawal, the build stays at most one day, the retention the native job sets, after which GitHub no longer serves it; that day bounds every other case too, whatever a job waits for a runner.
- Bad: a commit whose run is still going, was cancelled or is older than 30 days is built locally; the update never waits for CI.
- Bad: the proof trusts GitHub's answer alone, with no signature the machine checks itself.
- Bad: pushes to `main` in quick succession run CI in turn instead of cancelling, which costs runner time.
- Bad: a run cancelled by hand before the withdrawal runs leaves `edi-linux-x64-not-cleared` scanned only by the checks that need no secret until it expires; the update never takes it.
- Bad: the fetch needs `gh` signed in and `unzip`; without them the machine builds locally.

## When to revisit

When the repository becomes private, when the captain's machines need a build for another platform, or when GitHub changes who may download a public repository's artifacts.

## How we got here

- 30/12/2026: an update installs the build CI made and tested for its commit, checked against GitHub's record, which the captain chose over an attestation, and CI's native job leaves the JVM tests to the JVM job; the captain approved the list of files, once the deny-list secret is filled, on a question that gave a build as public for about two minutes, estimated, and deleted when the scan fails, without naming the time the deletion takes to start; the captain then accepted the estimated times this record gives, each longer by any wait at GitHub and never longer than one day, until the first run on `main` measures them; and a build is handed out under its own name only once the deny-list scan cleared it (EDI-494).
- 02/01/2027: strings that open like a binary file or an archive were skipped by gitleaks without a word, so each file of strings carries an opening and an end mark, and a file whose end mark is not reported refuses the hand-out (EDI-361).
