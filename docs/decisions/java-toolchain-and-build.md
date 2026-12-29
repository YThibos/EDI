# Java 25 on GraalVM Community, native executables, and four Maven modules built by Maven 4

**Kind:** Architecture

## Context

Claude Code's hooks call the command on every turn, so its start-up time is paid constantly, while a native compile takes minutes.
On 15/10/2026 JDK 27 was the newest release, but GraalVM Community Edition published builds on the JDK 25 line only.
Spring Boot 4.1.2 requires Java 17 and supports versions up to and including Java 27 ([system requirements](https://docs.spring.io/spring-boot/system-requirements.html)), so Spring Boot does not hold EDI on the JDK 25 line; GraalVM Community Edition alone does, since it publishes builds on fewer JDK lines.
On 27/10/2026 that still held: GraalVM Community's releases ([graalvm-ce-builds](https://github.com/graalvm/graalvm-ce-builds/releases)) and its [release calendar](https://www.graalvm.org/release-calendar/) list only monthly feature releases on the 25 line, the newest GraalVM Community 25 Innovation 4 (graal 25.4.4.1.1, JDK 25.0.4.1.1), planned through February 2027, and no build on JDK 26 or 27.
mise's `java` plugin indexes GraalVM Community only up to 25.0.2, and does not list the feature releases.
Class files compiled for a newer JDK, preview features above all, cannot be compiled by an older JDK's `native-image`.
Module sprawl is one of the ways complexity creeps in, the command must stay free of Spring, and the console is an Angular application the core serves.

## Decision

EDI builds and runs on Java 25 with GraalVM Community Edition, set as `java.version` in `pom.xml` and pinned in `mise.toml` to its newest release through mise's `github` backend, `github:graalvm/graalvm-ce-builds`, with `JAVA_HOME` set from the installed tool.
The version is the release's `graal-` tag without its prefix (`version_prefix`), each platform picks its archive by an `asset_pattern` that names no version, and mise checks the download against the digest GitHub reports for the asset; `GraalVmToolchainTest` keeps the version the only value an update moves.
The `edi` command is always a native executable, and the core is installed as one; development and tests run on the JVM.
The Maven profile `native` compiles the three executables and runs the native tests ([native-smoke-test](native-smoke-test.md)), with the full optimisation unless the `quick-build` profile asks for GraalVM's quick-build mode ([local-native-builds](local-native-builds.md)); if a native problem blocks a release, the core may run on the JVM until it is fixed, and the command never falls back.
`--enable-preview` is passed to the compiler, the tests, the Spring Boot plugin and `native-image`, and a preview feature EDI starts to use is recorded here with its JEP, in the change that first uses it; none is in use yet.

There are exactly four Maven modules under one parent POM that inherits `spring-boot-starter-parent` and pins every other plugin:

- `edi-console`, the Angular application, built by the frontend Maven plugin into a jar of static resources;
- `edi-core`, the Spring Boot application with the packages `domain`, `application`, `adapter.*` and `web`;
- `edi-cli`, the picocli command, without Spring;
- `edi-speech`, the speech program, without Spring, which the core starts as a child ([speech-program](speech-program.md)).

The Maven wrapper pins Maven 4, now 4.0.0-rc-7, the compiler runs with `-Xlint:all -Werror`, and the enforcer requires Java 25 or later, Maven 4.0.0-rc-7 or later, release versions for the project and every dependency, and no duplicate dependency declarations, so the version is `0.1.0` and never a SNAPSHOT.
Every POM uses model 4.1.0: the parent lists its `subprojects`, a module's `<parent/>` is inferred from the directory above, a dependency on a sibling module carries no version, and paths from the repository root use `${session.rootDirectory}`; installing or deploying would publish Maven 4's generated consumer POM, on model 4.0.0, so nothing reading the artefacts needs Maven 4.
`.mvn/maven.config` passes `--ignore-transitive-repositories`, so dependencies resolve from Maven Central and the repositories the build names, never from one a dependency's POM declares.
The Maven group is `io.github.ythibos` and the Java namespace `io.github.ythibos.edi`.

## Why

The only open-source native toolchain is on JDK 25, so one JDK for the JVM build, the tests and the native images is the only combination that works ([open-source-tools](open-source-tools.md)).
The weekly upkeep names a JDK upgrade the week GraalVM Community publishes a build on a newer JDK line that the pinned Spring Boot supports ([dependency-upkeep-and-scanners](dependency-upkeep-and-scanners.md)), so EDI moves to the newest JDK it can as soon as it can.
The feature releases are stable releases with the newest compiler and Native Image, and the `github` backend installs one with a verified checksum where the `java` plugin cannot.
A feature release's archive name carries the JDK version, which its tag does not spell out, `graalvm-community-jdk-25i5-25.0.5.0.3` under `graal-25.5.5.0.3`, so an archive named or pinned for one release fails for the next; a pattern without the version and the digest of the release's own asset install every version Renovate proposes.
Maven 4 removes the repetition model 4.0.0 needs, a parent's coordinates and a sibling's version in every module, and its consumer POM keeps that from leaking to anything that reads the artefacts.
A repository a dependency declares is one EDI never chose, and probing it slowed every resolution and warned when it asked for credentials.
A native command starts in milliseconds, so hooks cost nothing noticeable, while JVM tests keep `./mvnw verify` within minutes.
Preview on everywhere lets one change adopt a feature without touching the build, and the recorded list of features is the JDK upgrade checklist.
Four modules keep the boundaries that matter without one module per layer, the speech program apart because ONNX Runtime and its native libraries must stay out of the core, and warnings as errors and enforced releases turn quality rules into build failures.

## Alternatives rejected

- Java 27 on the JVM without native images - every hook would pay a JVM start-up.
- Oracle GraalVM - not open source, and on JDK 25 too.
- GraalVM Community 25.0.2 through mise's `java` plugin - the plugin's newest GraalVM, four feature releases behind.
- mise's `http` backend with each platform's archive address and checksum written out - Renovate moves only the version, so every update failed to install until someone moved them by hand.
- mise's `http` backend with an address template derived from the version and the release's `.sha256` files as `checksum_url` - mise verifies against `checksum_url` at install only from 2026.11.11, so the mise CI runs would install an unverified archive.
- A `mise.lock` that Renovate refreshes with each update - Renovate runs `mise lock` only when its self-hosted configuration allows it to execute the repository's configuration.
- Staying on Maven 3 until Maven 4.0.0 is final - the captain chose to start on Maven 4 now, and the move is cheaper while the build is small.
- Native everywhere, tests included - minutes per test run.
- One module per layer, or a shared library module - ceremony, and the command talks to the core over HTTP, so nothing needs sharing.

## Consequences

- Good: the native tests catch native-only failures, such as a `@Value` on a record component or an application class Spring proxied.
- Bad: ahead-of-time processing fixes the bean graph at build time, which shapes how machine differences are chosen ([machine-and-person-specifics](machine-and-person-specifics.md)) and forbids runtime class loading.
- Bad: EDI stays two releases behind the newest JDK, and class files that use a preview feature run only on the JDK that compiled them.
- Bad: every release needs an explicit version change.
- Bad: the digest comes from the release that serves the archive, so it proves the download intact but not that the release is the one first published; Renovate's three-day minimum release age is the wait before a new release is proposed ([dependency-upkeep-and-scanners](dependency-upkeep-and-scanners.md)).
- Bad: a release that names its archives another way fails to install until the patterns in `mise.toml` follow it.
- Bad: mise sets `JAVA_HOME` only for a `mise.toml` it trusts, so a clone needs `mise trust` once, and a worker is launched through `mise exec`, which trusts its copy, only when the clone is trusted ([worker-sessions](worker-sessions.md)).
- Bad: Maven 4 is still a release candidate, and the build is Maven 4 only, so a Maven 3 on the `PATH` cannot build EDI; `./mvnw` always can.

## When to revisit

When GraalVM Community Edition publishes a build on a newer JDK line, which Spring Boot 4.1.2 supports up to and including Java 27 and the weekly upkeep reports, when mise's `java` plugin indexes GraalVM's feature releases, when Maven 4.0.0 is final or the build would gain from Maven 4's concurrent builder, its `before:` and `after:` phases or the 4.0.0 core plugins, still unused, when a preview feature EDI uses changes or becomes final, when JVM start-up becomes fast enough for hooks, or when a fifth module seems necessary.

## How we got here

- 15/10/2026: the captain chose the newest JDK and native images for fast start-up; the toolchain check found no native toolchain beyond JDK 25, so the specification's fallback to Java 25 applied, and slice S0 set up the modules, the build baseline and the native profile.
- 27/10/2026: a worker's local native check moved to quick-build mode through the `quick-build` profile, while CI and the install keep the optimised build (EDI-99).
- 27/10/2026: no GraalVM Community build exists on JDK 27 upstream, so EDI moved to GraalVM Community 25.4.4.1.1 through mise's `http` backend, Maven 4.0.0-rc-7 and model 4.1.0 (EDI-100).
- 23/11/2026: Renovate's update to GraalVM Community 25.5.5.0.3 failed every CI job at the tool install, since `mise.toml` still named the 25.4.4.1.1 archive and checksum under the new tag; GraalVM moved to mise's `github` backend, which finds each platform's archive by a pattern and verifies it against GitHub's digest, so an update installs as Renovate proposes it (EDI-1).
- 02/12/2026: the captain read Spring Boot's system requirements on 28 October 2026: 4.1.2 supports Java up to and including 27, so GraalVM Community Edition alone holds EDI on the JDK 25 line, and the weekly upkeep reports when a newer line is possible (EDI-118).
- 25/12/2026: the speech program became the fourth module, `edi-speech`, a native executable of its own, so ONNX Runtime and the card's memory stay out of the core (EDI-463).
- 29/12/2026: a worker's copy is a repository of its own and takes mise's trust from its launch (EDI-317).
