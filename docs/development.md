# Development

[AGENTS.md](../AGENTS.md) holds the rules for agents changing EDI, and [docs/decisions](decisions/README.md) holds every architecture and design decision with its why.

## Toolchain

The toolchain is pinned in [mise.toml](../mise.toml): GraalVM Community Edition for Java 25, the Node that builds the console, and gitleaks ([java-toolchain-and-build](decisions/java-toolchain-and-build.md), [core-lifecycle](decisions/core-lifecycle.md)).
Maven 4 runs through its wrapper, since the POMs use model 4.1.0 that Maven 3 cannot read, and Node runs only in the console's build, never at run time ([open-source-tools](decisions/open-source-tools.md)).

## Build and test

```sh
mise trust                  # once per clone, see java-toolchain-and-build
mise install
./mvnw verify               # the JVM build and every test
./mvnw test -Pfast          # domain, application and architecture tests only
./mvnw -Pnative verify      # the three native executables, then the native tests
./mvnw -Pnative,quick-build verify   # the same in GraalVM's quick-build mode, the local native check
```

`./mvnw verify` runs the whole invariant catalogue; an acceptance test a later slice owns would be reported as skipped ([invariant-catalogue](decisions/invariant-catalogue.md)).
The suite runs under both machine profiles ([machine-and-person-specifics](decisions/machine-and-person-specifics.md)), Claude Code is replaced by a stand-in in the tests ([native-smoke-test](decisions/native-smoke-test.md)), and tests stop every process they start ([test-isolation](decisions/test-isolation.md)).
The native smoke test runs the built executables end to end ([native-smoke-test](decisions/native-smoke-test.md)).
Every test, script and validation step that runs `edi` sets `EDI_HOME` to a throwaway home it made itself and never unsets it; `edi` refuses the default home under a test runner, in an isolated copy and in a validation's working directory, and the core refuses the home token without the primary's launch key every change to the fleet, keeping for it only `edi up`, `edi health`, `edi down` and the reads ([api-access](decisions/api-access.md), [test-isolation](decisions/test-isolation.md)).
CI runs the full build, `./mvnw verify` and the optimised native build, on every pull request, and its run on the last commit is the full-build evidence; locally a change runs the tests it touches, the fast profile and its own end-to-end checks, and a wider build only to diagnose a CI failure ([worker-brief](decisions/worker-brief.md)).
Where CI cannot run, `./mvnw verify` is the fallback evidence, with a local native check in quick-build mode only when the change can reach the native image; the install builds the optimised image ([local-native-builds](decisions/local-native-builds.md)).

## Scenarios

Behaviour a person sees is specified in the feature files under `edi-core/src/test/resources/behaviour`, and [behaviour-scenarios](decisions/behaviour-scenarios.md) says which behaviour gets a scenario.
Every test run plays them, and the report names each scenario.
This plays one scenario by its name, once under each machine profile, and fails when it does not hold or when no scenario has that name; a dot stands for an apostrophe in the name:

```sh
./mvnw test -pl edi-core -am -Dtest=BehaviourAtTheApplicationLayerTest -Dsurefire.failIfNoSpecifiedTests=false \
  -Dcucumber.filter.name='^An answered question is not answered a second time$'
```

## Looking at the console

`ops/throwaway-console.mjs` starts a core in a home of its own, away from the real home, the workers' tmux server and the developer's browser, and prints a link that signs in to its console once ([workers-browser](decisions/workers-browser.md)).
It runs until it is stopped, and then deletes that home.
Take the picture with a tool that keeps the page open, as here: the browser's own `--screenshot` takes it before the console has read its data.

```sh
./mvnw -pl edi-core -am package -DskipTests        # build the core it starts
node ops/throwaway-console.mjs <directory>         # the home is made inside this directory; the link is printed
chrome-devtools-axi open "<the link>"               # signed in, and it stays so for the next commands
chrome-devtools-axi screenshot sitrep.png
chrome-devtools-axi stop
```

## Continuous integration

`.github/workflows/ci.yml` builds and tests on the JVM, builds the native executables and runs the smoke test, and runs four scanners on every push and pull request ([dependency-upkeep-and-scanners](decisions/dependency-upkeep-and-scanners.md)): OWASP Dependency-Check, `npm audit` over the console's build dependencies, whose exceptions, each for an advisory with no fixed version, are kept with their reason and review date in `edi-console/npm-audit-exceptions.json`, a SonarQube Community Build quality gate, and the publish guard with gitleaks ([publish-guard](decisions/publish-guard.md)).
`node ../ops/npm-audit/npm-audit-check.mjs` run in `edi-console` is the same `npm audit` check CI runs, and it needs `gh` to read the advisory database.
The same SonarQube image runs locally for a deeper look: `docker compose -f ops/sonar.yml up -d`, then `ops/sonar-setup.sh`, then `./mvnw -Psonar verify org.sonarsource.scanner.maven:sonar-maven-plugin:sonar` with the printed token in `SONAR_TOKEN`.
`ops/catalogue-summary.sh` reports the acceptance tests still pending, and `ops/main-code-size.sh` reports the size of the main code.

## Dependency upkeep

Renovate runs from `.github/workflows/renovate.yml` every night and opens draft pull requests under the work key `EDI-1`, never merging one itself ([dependency-upkeep-and-scanners](decisions/dependency-upkeep-and-scanners.md)); its rules are in [renovate.json](../renovate.json).
The weekly upkeep's `claude/skills/edi-upkeep/versions.mjs` checks the `mise.toml` tools, the Maven wrapper's Maven and the JDK line against their latest releases beside it.

## Code and writing

The code carries no explanatory comments ([decision-log](decisions/decision-log.md)): a decision record names the classes, files and settings it governs, so a search for any of those names finds the why.
Nothing tracked names a particular person, employer, account, host or machine path; those belong in the EDI home or the gitignored `personal/` directory ([machine-and-person-specifics](decisions/machine-and-person-specifics.md)).
