# Self-hosted Renovate keeps dependencies current, and open-source scanners gate every push

**Kind:** Architecture

## Context

The harness and its tools should be up to date and in best shape at all times, without a hosted bot ([open-source-tools](open-source-tools.md)).
On another repository, five stalled major upgrades filled a concurrency cap of five, so no patch or minor update was proposed for weeks.
Vulnerabilities and quality regressions should show as a red build like any other failure, and an ephemeral SonarQube server keeps no history to compare new code against.

## Decision

Renovate runs in this repository's GitHub Actions (`renovatebot/github-action`), nightly and on demand, with its policy in `renovate.json`:

- managers for Maven, the wrapper, npm, GitHub Actions, mise and the local SonarQube compose file, plus a regex manager for the Node the frontend plugin downloads; the mise manager reads GraalVM Community's version from its `graal-` release tags through the tool's `version_prefix`, with loose versioning, the only versioning under which Renovate finds updates to its five-part versions ([java-toolchain-and-build](java-toolchain-and-build.md));
- minor, patch, pin and digest updates share a budget of ten pull requests, while each major is its own pull request within a separate budget of three;
- Spring Boot, Angular and the console's Node are grouped, and a release must be three days old;
- every pull request is a draft, nothing is automerged, and subjects and titles start with `EDI-1` ([work-keys-and-branches](work-keys-and-branches.md));
- `pinDigests` is on for the GitHub Actions manager, so every `uses:` in `.github/workflows` names a full commit SHA with its tag as a comment on the same line, and every service or container image names its digest beside its tag, and Renovate moves both together; `PinnedActionsTest` reads the parsed workflows, so it fails on an action named by a tag alone or an image without its digest, in any form YAML allows, and checks only the tag comment line by line.
- Every `jdx/mise-action` step names the mise it installs through its `version:` input, and a regex manager keeps that version current from mise's GitHub releases.

CI runs on every push and pull request:

- OWASP Dependency-Check, failing at CVSS 7 or above, with its vulnerability database cached between runs, kept only from a run that was not cancelled and freed of any update lock a stopped run left in it, and NVD requests spaced to avoid the NVD's 403s;
- `npm audit --json` over the console's build dependencies, read by `ops/npm-audit/npm-audit-check.mjs`, which fails on any high or critical advisory the console's `npm-audit-exceptions.json` does not except, in a job that installs every tool `mise.toml` pins, since mise cannot render `JAVA_HOME` without GraalVM installed;
- SonarQube Community Build as a service container, with a quality gate on overall code: reliability, security and maintainability rated A and at most 3% duplication;
- gitleaks and the publish guard ([publish-guard](publish-guard.md)).

A finding is fixed, not suppressed: when Spring Boot's managed Tomcat carried vulnerabilities and no Spring Boot release fixed them, the parent `pom.xml` overrode `tomcat.version`, kept current by a Renovate regex manager, until Spring Boot 4.1.2 managed the fixed Tomcat.
Likewise the parent `pom.xml` overrides `sqlite-jdbc.version` with 3.54.1.0, kept current by a Renovate regex manager, while Spring Boot 4.1.2 manages a 3.53.4.0 that Dependency-Check scores 8.5; the override goes once Spring Boot manages 3.54.1.0 or later.
Likewise, when the Angular build pinned a vulnerable Vite, the console's `package.json` overrode `vite` with its patched release, until `@angular/build` 22.2.5 brought the fixed Vite.
A finding with no fix anywhere is the one case a suppression is allowed, as an exception in `edi-console/npm-audit-exceptions.json`, which is the only place an exception lives and which `ops/npm-audit/exceptions.mjs` reads:

- an exception names one advisory by its GHSA id and carries its reason, the date it was accepted and the date it is reviewed again, all four; an exception with a field missing, a field of another name, or a date that is not `YYYY-MM-DD` fails the check, so nothing is excepted by severity, by package or by a wildcard;
- the check prints every exception it applied, with its reason and review date, on each run;
- an exception ends by itself: the check fails and names the exception to remove when the advisory no longer applies to the installed tree or no longer reaches the high level, when its review date has passed, or when GitHub's advisory database lists a patched version of the vulnerable package, which the check reads through `gh api advisories/<id>`, so a patched version in any release line asks for a human review;
- the file holds only the exceptions in force, so it is an empty list while nothing is excepted, and no version is pinned or capped to get the check green.

Taking the patched or fixed version stays the first choice, as the Vite override was.
The `edi-upkeep` skill lists Renovate's pull requests with their checks, raises one decision per green batch, and turns a red major into a migration task.
Its `versions.mjs` checks the pins beside Renovate every week: the `mise.toml` tools, the Maven wrapper's Maven and the JDK line.

- It asks `gh api` for the latest hundred releases of each pin's GitHub repository, the Maven wrapper's from `apache/maven` and a core mise tool's from the repository `CORE_TOOL_REPOSITORIES` names, and refuses a tool it cannot place or a `mise.toml` pin it cannot read.
- A stable release is neither a draft nor marked a pre-release, and its version carries no qualifier such as `-rc-7` or `-alpha.0.2.0`, since Node marks its alphas as releases; each pin the newest stable release is newer than is named once, GraalVM Community compared only with releases on its own JDK line.
- The JDK line of a GraalVM Community release is the one its `graalvm-community-jdk-<line>` archive names; when a stable release builds on a newer line than the pinned release, the pinned Spring Boot's system requirements, read from its tag, say up to which Java it supports, and the newest build on the newest line both reach is named as a possible JDK upgrade, ahead of every other line.
- It prints nothing when everything is current, and fails on any lookup it cannot make, so a failed check never reads as a current one; `UpkeepSkillTest` holds it against fixed release data from the stand-in `gh`.

## Why

The same tool the captain already runs elsewhere, configured so a stalled major can never block the rest, and every upgrade proven by the full build, native included.
Security and quality are part of green, and the gate exists to fail on exactly what it finds.
Renovate runs only while GitHub Actions does, which refused every job from 22 October to 3 November 2026, and no manager of Renovate moves `java.version` to a new JDK line, so the weekly check catches what Renovate cannot, and its lookups run on the captain's machine with `gh`'s own credentials, never in a test.
A tag can be moved by whoever maintains an action, and once the repository is public its workflows run on whatever the tag then points at; a commit SHA cannot move, and the tag beside it keeps the pin readable.
An image tag and an unnamed mise version move the same way, and a check that reads lines misses a `uses:` written as a flow mapping or a quoted value.

## Alternatives rejected

- A skill that upgrades by hand - slow and easy to forget.
- Running Renovate without GitHub Actions for the weekly check - Actions runs on the repository again, and the captain dropped that criterion on 3 November 2026.
- Maven Central, the Node release index and the Spring Boot documentation site as lookup sources - every pin publishes its releases on GitHub, so one adapter, `gh api`, serves every lookup and the tests' stand-in.
- The hosted Renovate app or SonarCloud - third-party services.
- A new-code quality gate - meaningless on a server with no history.
- OWASP DockSec - analyses container images, which EDI does not ship.
- Suppressing the Tomcat findings, or waiting for Spring Boot - hides real vulnerabilities, or leaves them in the core and the gate red.
- `audit-ci` and `better-npm-audit` for the exceptions - both accept an exception by package or by wildcard, neither requires the date an exception was accepted, and neither fails on an exception that is unused or whose advisory has been patched, so none does all of the criteria, and each would add a dependency tree to CI; a small script over `npm audit --json`, with its own tests, adds none.
- Capping or pinning `picomatch`, or an override, to silence the check - no release is fixed, so there is nothing to move to, and a pin would hide the day one arrives.

## Consequences

- Good: dependencies, plugins, actions, the wrapper and the toolchain stay current.
- Bad: nightly native builds cost CI minutes, a cold Dependency-Check run downloads its whole database for over three hours, about 10,000 of the NVD's 418,000 records every five minutes, so the job allows five hours, coverage is reported but not gated, and an override must be removed by hand once its upstream catches up.

## When to revisit

When CI minutes become a problem, EDI ships a container image, or coverage becomes a gate.

## How we got here

- 15/10/2026: the captain asked for automatic dependency upgrades, a vulnerability scanner and a code-quality scanner; slice S0 set up Renovate and the four scans, and overrode Tomcat for nine CVEs the scanner found.
- 27/10/2026: GraalVM Community moved to mise's `http` backend and its `graal-` release tags, so its regex manager followed, and `npm audit` found a high-severity Vite the Angular build pinned, which the console overrides (EDI-100).
- 28/10/2026: Spring Boot 4.1.2 manages Tomcat 11.0.27, so the `tomcat.version` override and its regex manager were removed (EDI-100).
- 28/10/2026: every GitHub Action is pinned to a full commit SHA, verified against the action's repository, with its tag beside it, and Renovate pins and keeps the digests, before the repository is made public (EDI-131).
- 30/10/2026: `PinnedActionsTest` reads the parsed workflows, the SonarQube service image is pinned by its digest, verified against Docker Hub, and every mise-action step names the mise version it installs, verified against the tag's commit date and the three-day minimum release age; it went in as mise 2026.10.25, released on 31 October 2026, the version CI ran green on on 3 November 2026 (EDI-140).
- 02/11/2026: `@angular/build` 22.2.5 depends on Vite 8.3.5, which carries the fix, so the console's `vite` override was removed (EDI-1).
- 03/11/2026: CI came back red on main: a cancelled run had cached Dependency-Check's update lock, so every later run waited forty minutes for it and failed, and the `npm audit` job, installing only Node, could not render `JAVA_HOME`; the cache now keeps no cancelled run and drops a stale lock, the job installs every pinned tool, and the Dependency-Check job allows five hours instead of 150 minutes, since a run that reached 79% of a cold download at the limit was cancelled and kept nothing (EDI-168).
- 03/11/2026: the first complete Dependency-Check run found CVEs scored up to 8.5 in sqlite-jdbc 3.53.4.0, the version Spring Boot 4.1.2 manages, so the parent overrides it with 3.54.1.0, which bundles SQLite 3.54.1, under a regex manager as Tomcat's override was (EDI-168).
- 03/11/2026: commonmark joined the core's dependencies, to render a task's report and brief, kept current by Renovate like every Maven dependency (EDI-57).
- 18/11/2026: `npm audit` failed on every pull request for GHSA-fc5q-39xc-vjpf, a ReDoS in `picomatch`, which every published version, up to 4.0.7, carries and no release fixes, and which the Angular build, Vite and Vitest pull in as build tooling; the check now reads `npm audit --json` and honours exceptions kept in one file, each ending by itself, and the picomatch advisory is the first (EDI-295).
- 19/11/2026: GitHub withdrew GHSA-fc5q-39xc-vjpf, so `npm audit` no longer reported it and the check asked for its exception to be removed; the exceptions file is an empty list again (EDI-278).
- 23/11/2026: the GraalVM Community 25.5.5.0.3 update failed every CI job at the tool install, since only its version moved; GraalVM moved to mise's `github` backend, which Renovate's mise manager reads itself, so its regex manager was removed and a package rule sets loose versioning (EDI-1).
- 02/12/2026: the captain asked on 28 October 2026 to be told when a newer JDK becomes possible and which pins outside Renovate's reach have a newer release; the `edi-upkeep` skill's `versions.mjs` checks both every week (EDI-118).
