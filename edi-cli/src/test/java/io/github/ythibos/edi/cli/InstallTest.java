package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestProcesses;

@Tag("adapter")
class InstallTest {

    private static final Path REPOSITORY = Path.of(System.getProperty("edi.repository.root", "..")).toAbsolutePath().normalize();
    private static final String MISE_TRUSTED_CONFIG_PATHS = "MISE_TRUSTED_CONFIG_PATHS";
    private static final List<String> ROOT_STEP_VARIABLES = List.of("EDI_CONFIRM_ROOT_STEPS", "EDI_AS_ROOT", "EDI_SYSTEMD_UNITS", "EDI_WORK_DIRECTORY");
    private static final String MAVEN_NOTING_ITS_JAVA = """
            #!/bin/sh
            echo "$JAVA_HOME" > java-home-of-the-build
            mkdir -p edi-cli/target edi-core/target edi-speech/target/lib edi-speech/target/licences/onnxruntime edi-console/dist/edi-console
            touch edi-cli/target/edi edi-core/target/edi-core edi-speech/target/edi-speech
            printf '#!/bin/sh\\ntest "$1" != check-start || test ! -e "$EDI_HOME/refused" || { cat "$EDI_HOME/refused" >&2; exit 1; }\\n' > edi-core/target/edi-core
            chmod +x edi-core/target/edi-core
            echo 'the vocoder' > edi-speech/target/lib/libworld.so
            echo 'the runtime' > edi-speech/target/lib/libonnxruntime.so
            for library in libonnxruntime4j_jni.so libonnxruntime_providers_shared.so libonnxruntime_providers_cuda.so; do
                echo 'a part of the runtime' > "edi-speech/target/lib/$library"
            done
            for module in edi-cli edi-core edi-speech; do
                mkdir -p "$module/target/generated-sources/license"
                echo 'Lists of 0 third-party dependencies.' > "$module/target/generated-sources/license/THIRD-PARTY.txt"
            done
            echo 'the console licences' > edi-console/dist/edi-console/3rdpartylicenses.txt
            echo 'the runtime notices' > edi-speech/target/licences/onnxruntime/ThirdPartyNotices.txt
            """;
    private static final String PINNED_TOOLCHAIN = """
            [tools]
            node = "0.0.1"
            """;
    private static final String MISE_REPORTING_WHAT_IS_MISSING = """
            #!/bin/sh
            state='%1$s'
            case "$1" in
            ls) [ -e "$state/installed" ] || printf '%2$s' ;;
            install)
                echo "$@" >> "$state/calls"
                echo 'mise: installing the pinned tools'
                [ %3$d -eq 0 ] && touch "$state/installed"
                exit %3$d ;;
            exec) shift 2; exec "$@" ;;
            esac
            """;
    private static final String GETENT_OF_THE_STAND_IN_MACHINE = """
            #!/bin/sh
            grep -qx "$2" "$EDI_TEST_MACHINE/$1"
            """;
    private static final String ID_OF_THE_STAND_IN_MACHINE = """
            #!/bin/sh
            case "$1" in
            -un) echo alice ;;
            -nG) cat "$EDI_TEST_MACHINE/members" ;;
            esac
            """;
    private static final String GROUPADD_OF_THE_STAND_IN_MACHINE = """
            #!/bin/sh
            echo "groupadd $*" >> "$EDI_TEST_MACHINE/calls"
            for last; do :; done
            echo "$last" >> "$EDI_TEST_MACHINE/group"
            """;
    private static final String USERADD_OF_THE_STAND_IN_MACHINE = """
            #!/bin/sh
            echo "useradd $*" >> "$EDI_TEST_MACHINE/calls"
            for last; do :; done
            echo "$last" >> "$EDI_TEST_MACHINE/passwd"
            """;
    private static final String USERMOD_OF_THE_STAND_IN_MACHINE = """
            #!/bin/sh
            echo "usermod $*" >> "$EDI_TEST_MACHINE/calls"
            echo "$3" >> "$EDI_TEST_MACHINE/members"
            """;
    private static final String CHOWN_OF_THE_STAND_IN_MACHINE = """
            #!/bin/sh
            echo "chown $*" >> "$EDI_TEST_MACHINE/calls"
            """;
    private static final String SYSTEMCTL_OF_THE_STAND_IN_MACHINE = """
            #!/bin/sh
            case "$1" in
            is-system-running) echo "$(cat "$EDI_TEST_MACHINE/systemd")" ;;
            is-enabled) [ -e "$EDI_TEST_MACHINE/enabled" ] ;;
            is-active) [ -e "$EDI_TEST_MACHINE/active" ] ;;
            enable) echo "systemctl $*" >> "$EDI_TEST_MACHINE/calls"; touch "$EDI_TEST_MACHINE/enabled" ;;
            restart) echo "systemctl $*" >> "$EDI_TEST_MACHINE/calls"; touch "$EDI_TEST_MACHINE/active" ;;
            daemon-reload) echo "systemctl $*" >> "$EDI_TEST_MACHINE/calls" ;;
            esac
            """;
    private static final String ROOT_OF_THE_STAND_IN_MACHINE = """
            #!/bin/sh
            echo "root: $1 $2" >> "$EDI_TEST_MACHINE/calls"
            exec "$@"
            """;
    private static final String ROOT_KILLING_THE_INSTALL = """
            #!/bin/sh
            kill -TERM "$PPID"
            """;
    private static final String TMUX_ANSWERING_ITS_VERSION = """
            #!/bin/sh
            [ "$*" = -V ] && echo '%s'
            """;
    private static final String GITHUB_ANSWERING_FROM_ITS_STATE = """
            #!/bin/sh
            state='%s'
            if [ -n "${GITHUB_TOKEN:-}${GH_TOKEN:-}" ]; then
                echo "$*" >> "$state/calls-with-a-token"
            fi
            case "$1" in
            auth) [ -e "$state/signed-in" ] ;;
            api)
                answer="$state/api/$(printf '%%s' "$2" | tr '/?&=' '____')"
                [ -e "$answer" ] || exit 1
                shift 2
                [ "${1:-}" != --paginate ] || shift
                if [ "${1:-}" = --jq ]; then
                    exec jq -r "$2" "$answer"
                fi
                cat "$answer" ;;
            esac
            """;
    private static final String CORE_OF_THE_CI_BUILD = """
            #!/bin/sh
            test "$1" != check-start || test ! -e "$EDI_HOME/refused" || { cat "$EDI_HOME/refused" >&2; exit 1; }
            """;
    private static final String COMMAND_OF_THE_CI_BUILD = """
            #!/bin/sh
            echo 'edi 0.1.0 as CI built it'
            """;
    private static final String SPEECH_PROGRAM_OF_THE_CI_BUILD = """
            #!/bin/sh
            echo 'usage: edi-speech --home <EDI home> --device cpu|cuda' >&2
            exit 2
            """;
    private static final String COMMAND_THAT_DOES_NOT_START = """
            #!/bin/sh
            echo 'edi: version `GLIBC_2.99' not found' >&2
            exit 1
            """;
    private static final List<String> SYSTEM_PROGRAMS = List.of("/usr/bin", "/bin");
    private static final String ORIGIN = "https://github.com/acme/edi.git";
    private static final String CI_RUN = "https://github.com/acme/edi/actions/runs/42";
    private static final String NODE_MISSING = "node  0.0.1  mise.toml  0.0.1\n";
    private static final String NODE_AND_GITLEAKS_MISSING = NODE_MISSING + "aqua:gitleaks/gitleaks  0.0.2  mise.toml  0.0.2\n";

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path directory;

    @Test
    void buildsWithTheJavaTheCheckoutPinsWhateverTheCallersDirectoryAndJavaHome() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(Files.readString(REPOSITORY.resolve("mise.toml")));
        assumeTrue(everyPinnedToolIsInstalled(checkout), "mise or a tool the checkout pins is not installed");

        InstallRun install = install(checkout, System.getenv("PATH"));

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(Path.of(Files.readString(javaHomeOfTheBuild(checkout)).strip(), "bin", "native-image")).isExecutable();
        assertThat(directory.resolve("bin/edi")).isExecutable();
    }

    @Test
    void installsTheLauncherAndRecordsTheCommitItBuilt() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(Files.readString(REPOSITORY.resolve("mise.toml")));
        assumeTrue(everyPinnedToolIsInstalled(checkout), "mise or a tool the checkout pins is not installed");

        InstallRun install = install(checkout, System.getenv("PATH"));

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(directory.resolve("bin/helloedi")).isExecutable();
        assertThat(directory.resolve("home/state/installed-build")).hasContent(FixtureRepository.at(checkout).head());
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(directory.resolve("home")))).isEqualTo("rwx------");
    }

    @Test
    void installsTheSpeechProgramWithItsLibrariesBesideItReplacingEachLibraryWhole() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(Files.readString(REPOSITORY.resolve("mise.toml")));
        assumeTrue(everyPinnedToolIsInstalled(checkout), "mise or a tool the checkout pins is not installed");
        Path libraries = Files.createDirectories(directory.resolve("bin/lib"));
        Path loaded = Files.writeString(libraries.resolve("libworld.so"), "the vocoder a running speech program has loaded");
        Object loadedFile = Files.readAttributes(loaded, BasicFileAttributes.class).fileKey();

        InstallRun install = install(checkout, System.getenv("PATH"));

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(directory.resolve("bin/edi-speech")).isExecutable();
        assertThat(libraries.resolve("libworld.so")).hasContent("the vocoder");
        assertThat(libraries.resolve("libonnxruntime.so")).hasContent("the runtime");
        assertThat(Files.readAttributes(libraries.resolve("libworld.so"), BasicFileAttributes.class).fileKey())
                .as("a new file, so the running program keeps the one it loaded").isNotEqualTo(loadedFile);
        try (Stream<Path> leftOver = Files.list(libraries)) {
            assertThat(leftOver.map(Path::getFileName).map(Path::toString)).containsExactlyInAnyOrder("libworld.so", "libonnxruntime.so",
                    "libonnxruntime4j_jni.so", "libonnxruntime_providers_shared.so", "libonnxruntime_providers_cuda.so");
        }
    }

    @Test
    void installsTheMissingPinnedToolThenBuilds() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);

        InstallRun install = install(checkout, withMise(NODE_MISSING, 0));

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(install.output()).contains("Installing the pinned tools this machine lacks: node" + System.lineSeparator() + "mise: installing the pinned tools");
        assertThat(miseInstallCalls()).hasContent("install node" + System.lineSeparator());
        assertThat(javaHomeOfTheBuild(checkout)).exists();
        assertThat(directory.resolve("bin/edi")).isExecutable();
    }

    @Test
    void namesEveryMissingPinnedToolInOneLine() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);

        InstallRun install = install(checkout, withMise(NODE_AND_GITLEAKS_MISSING, 0));

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(install.output()).contains("Installing the pinned tools this machine lacks: node, aqua:gitleaks/gitleaks" + System.lineSeparator());
        assertThat(miseInstallCalls()).hasContent("install node aqua:gitleaks/gitleaks" + System.lineSeparator());
    }

    @Test
    void stopsBeforeTheBuildNamingTheToolMiseCouldNotInstall() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);

        InstallRun install = install(checkout, withMise(NODE_MISSING, 1));

        assertThat(install.exitCode()).isEqualTo(1);
        assertThat(install.output()).contains("mise: installing the pinned tools").contains("could not install the pinned tools").contains(": node;");
        assertThat(miseInstallCalls()).hasContent("install node" + System.lineSeparator());
        assertThat(javaHomeOfTheBuild(checkout)).doesNotExist();
        assertThat(directory.resolve("bin")).doesNotExist();
        assertThat(directory.resolve("home")).doesNotExist();
    }

    @Test
    void installsNothingWhenNothingPinnedIsMissing() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);

        InstallRun install = install(checkout, withMise("", 0));

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(install.output()).doesNotContain("Installing");
        assertThat(miseInstallCalls()).doesNotExist();
        assertThat(javaHomeOfTheBuild(checkout)).exists();
    }

    @Test
    void refusesToBuildWhenMiseIsNotOnThePath() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(Files.readString(REPOSITORY.resolve("mise.toml")));

        InstallRun install = install(checkout, programsWithoutMise().toString());

        assertThat(install.exitCode()).isEqualTo(1);
        assertThat(install.output()).contains("EDI builds with the toolchain " + checkout.resolve("mise.toml") + " pins, and mise, which runs it, is not on the PATH; install mise and try again.");
        assertThat(javaHomeOfTheBuild(checkout)).doesNotExist();
    }

    @Test
    void setsUpTheWorkerUserInOneConfirmedRootStepAndRepeatsNothingTheSecondTime() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        StandInMachine machine = standInMachine();

        InstallRun first = install(checkout, machine.searchPath(), machine.environmentConfirming());
        String afterTheFirst = machine.calls();
        InstallRun second = install(checkout, machine.searchPath(), machine.environmentConfirming());

        assertThat(first.exitCode()).as(first.output()).isZero();
        assertThat(first.output()).contains("Setting up the worker user needs root", "  1. create the group edi-work", "     groupadd --system edi-work",
                "  2. create the user edi-worker, in the group edi-work, with a home of its own",
                "     useradd --system --create-home --shell /bin/bash --gid edi-work edi-worker", "  3. put alice in the group edi-work",
                "     usermod --append --groups edi-work alice", "  4. create " + workDirectory() + " for the isolated copies and the task directories, owned by alice and shared with the group edi-work",
                "  5. install the workers' service unit " + machine.units().resolve("edi-workers.service"),
                "  6. enable the workers' service edi-workers.service and start it", "     systemctl enable edi-workers.service; systemctl restart edi-workers.service",
                "The root steps are done.", "    user: edi-worker", "    directory: " + workDirectory(), "Log in again and then restart the core");
        assertThat(afterTheFirst).isEqualTo("""
                root: bash -c
                groupadd --system edi-work
                useradd --system --create-home --shell /bin/bash --gid edi-work edi-worker
                usermod --append --groups edi-work alice
                chown alice:edi-work %s
                systemctl daemon-reload
                systemctl enable edi-workers.service
                systemctl restart edi-workers.service
                """.formatted(workDirectory()));
        assertThat(machine.units().resolve("edi-workers.service")).hasSameTextualContentAs(checkout.resolve("ops/edi-workers.service"));
        assertThat(second.exitCode()).as(second.output()).isZero();
        assertThat(second.output()).contains("The worker user edi-worker, its group edi-work, " + workDirectory() + " and the workers' service are in place.")
                .doesNotContain("Setting up the worker user needs root");
        assertThat(machine.calls()).isEqualTo(afterTheFirst);
    }

    @Test
    void setsUpNothingWithoutTheConfirmationOfThePerson() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        StandInMachine machine = standInMachine();

        InstallRun install = install(checkout, machine.searchPath(), machine.environment());

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(install.output()).contains("Setting up the worker user needs root", "still to be done", "  - create the group edi-work",
                "  - put alice in the group edi-work", "EDI keeps launching workers as alice").doesNotContain("Log in again", "The root steps are done.");
        assertThat(machine.calls()).isEmpty();
        assertThat(machine.units().resolve("edi-workers.service")).doesNotExist();
    }

    @Test
    void repeatsOnlyTheStepsOfAChangedServiceUnit() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        StandInMachine machine = standInMachine();
        install(checkout, machine.searchPath(), machine.environmentConfirming());
        Files.writeString(machine.units().resolve("edi-workers.service"), "[Service]\nExecStart=/bin/true\n");
        Files.writeString(machine.callsFile(), "");

        InstallRun install = install(checkout, machine.searchPath(), machine.environmentConfirming());

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(install.output()).contains("  1. install the workers' service unit", "  2. enable the workers' service", "The root steps are done.")
                .doesNotContain("create the", "Log in again");
        assertThat(machine.calls()).isEqualTo("""
                root: bash -c
                systemctl daemon-reload
                systemctl enable edi-workers.service
                systemctl restart edi-workers.service
                """);
        assertThat(machine.units().resolve("edi-workers.service")).hasSameTextualContentAs(checkout.resolve("ops/edi-workers.service"));
    }

    @Test
    void namesOnlyTheServiceAsStillMissingWhenThePersonDeclinesAChangedUnit() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        StandInMachine machine = standInMachine();
        install(checkout, machine.searchPath(), machine.environmentConfirming());
        Files.writeString(machine.units().resolve("edi-workers.service"), "[Service]\nExecStart=/bin/true\n");
        Files.writeString(machine.callsFile(), "");

        InstallRun install = install(checkout, machine.searchPath(), machine.environment());

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(install.output()).contains("still to be done", "  - install the workers' service unit", "  - enable the workers' service")
                .doesNotContain("  - create the", "  - put alice", "Log in again", "The root steps are done.");
        assertThat(machine.calls()).isEmpty();
    }

    @Test
    void asksForANewLoginOnlyInTheRunThatPutThePersonInTheGroupEvenWhenALaterStepFails() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        StandInMachine machine = standInMachine();
        Files.delete(machine.units());

        InstallRun failing = install(checkout, machine.searchPath(), machine.environmentConfirming());
        Files.createDirectories(machine.units());
        InstallRun repaired = install(checkout, machine.searchPath(), machine.environmentConfirming());

        assertThat(failing.exitCode()).as(failing.output()).isZero();
        assertThat(failing.output()).contains("The root steps failed", "Log in again and then restart the core").doesNotContain("The root steps are done.");
        assertThat(repaired.exitCode()).as(repaired.output()).isZero();
        assertThat(repaired.output()).contains("The root steps are done.", "    user: edi-worker").doesNotContain("Log in again");
    }

    @Test
    void installsTheServiceUnitOfACheckoutWhosePathTheShellWouldSplitOrInterpret() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN, directory.resolve("My Projects (work)/EDI"));
        StandInMachine machine = standInMachine();

        InstallRun install = install(checkout, machine.searchPath(), machine.environmentConfirming());

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(install.output()).contains("The root steps are done.");
        assertThat(machine.units().resolve("edi-workers.service")).hasSameTextualContentAs(checkout.resolve("ops/edi-workers.service"));
    }

    @Test
    void leavesTheWorkersServiceAloneWhereSystemdIsNotRunning() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        StandInMachine machine = standInMachine();
        Files.writeString(machine.directory().resolve("systemd"), "offline\n");

        InstallRun first = install(checkout, machine.searchPath(), machine.environmentConfirming());
        InstallRun second = install(checkout, machine.searchPath(), machine.environmentConfirming());

        assertThat(first.exitCode()).as(first.output()).isZero();
        assertThat(first.output()).contains("systemd is not running here, so the workers' service edi-workers.service is not installed.");
        assertThat(second.exitCode()).as(second.output()).isZero();
        assertThat(second.output()).contains("systemd is not running here, so the workers' service edi-workers.service is not installed.",
                "The worker user edi-worker, its group edi-work and " + workDirectory() + " are in place.").doesNotContain("Setting up the worker user needs root");
        assertThat(machine.calls()).isEqualTo("""
                root: bash -c
                groupadd --system edi-work
                useradd --system --create-home --shell /bin/bash --gid edi-work edi-worker
                usermod --append --groups edi-work alice
                chown alice:edi-work %s
                """.formatted(workDirectory()));
        assertThat(machine.units().resolve("edi-workers.service")).doesNotExist();
    }

    @Test
    void leavesTheWorkersServiceOutUntilTmuxIsInstalledSystemWideWhateverThePersonsOwnPathHolds() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        StandInMachine machine = standInMachine();
        Files.delete(systemTmux());
        StandInScripts.installed(machine.directory().resolve("programs/tmux"), TMUX_ANSWERING_ITS_VERSION.formatted("tmux 3.4"));

        InstallRun first = install(checkout, machine.searchPath(), machine.environmentConfirming());
        InstallRun second = install(checkout, machine.searchPath(), machine.environmentConfirming());
        String withoutTmux = machine.calls();
        installSystemTmux("tmux 3.4");
        Files.writeString(machine.callsFile(), "");
        InstallRun withTmux = install(checkout, machine.searchPath(), machine.environmentConfirming());

        assertThat(first.exitCode()).as(first.output()).isZero();
        assertThat(first.output()).contains("needs tmux 3.2 or later installed system-wide as " + systemTmux()).doesNotContain("install the workers' service unit");
        assertThat(second.exitCode()).as(second.output()).isZero();
        assertThat(second.output()).contains("needs tmux 3.2 or later installed system-wide as " + systemTmux(),
                "The worker user edi-worker, its group edi-work and " + workDirectory() + " are in place.").doesNotContain("Setting up the worker user needs root");
        assertThat(withoutTmux).isEqualTo("""
                root: bash -c
                groupadd --system edi-work
                useradd --system --create-home --shell /bin/bash --gid edi-work edi-worker
                usermod --append --groups edi-work alice
                chown alice:edi-work %s
                """.formatted(workDirectory()));
        assertThat(withTmux.exitCode()).as(withTmux.output()).isZero();
        assertThat(machine.calls()).isEqualTo("""
                root: bash -c
                systemctl daemon-reload
                systemctl enable edi-workers.service
                systemctl restart edi-workers.service
                """);
    }

    @Test
    void installsTheWorkersServiceOnlyForATmuxThatRunsInTheForeground() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        StandInMachine machine = standInMachine();
        Path unit = machine.units().resolve("edi-workers.service");

        for (String tooOld : List.of("tmux 2.9", "tmux 3.0a", "tmux 3.1c")) {
            installSystemTmux(tooOld);
            InstallRun install = install(checkout, machine.searchPath(), machine.environmentConfirming());
            assertThat(install.output()).as(tooOld).contains("needs tmux 3.2 or later installed system-wide as " + systemTmux());
            assertThat(unit).as(tooOld).doesNotExist();
        }
        for (String recentEnough : List.of("tmux 3.2", "tmux 3.3a", "tmux 3.10", "tmux 4.0")) {
            installSystemTmux(recentEnough);
            InstallRun install = install(checkout, machine.searchPath(), machine.environmentConfirming());
            assertThat(install.output()).as(recentEnough).doesNotContain("needs tmux");
            assertThat(unit).as(recentEnough).exists();
            Files.delete(unit);
        }
    }

    @Test
    void recordsTheBuildOnlyOnceTheRootStepIsBehindItSoAnInterruptedInstallIsRepeated() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        StandInMachine machine = standInMachine();
        Path record = directory.resolve("home/state/installed-build");
        install(checkout, machine.searchPath(), machine.environment());
        String installedBefore = FixtureRepository.at(checkout).head();
        FixtureRepository.at(checkout).write("README.md", "A newer build\n").commit("Move on");
        Map<String, String> interrupting = machine.environmentConfirming();
        interrupting.put("EDI_AS_ROOT", StandInScripts.installed(machine.directory().resolve("programs/interrupting-root"), ROOT_KILLING_THE_INSTALL).toString());

        InstallRun interrupted = install(checkout, machine.searchPath(), interrupting);

        assertThat(interrupted.exitCode()).as(interrupted.output()).isNotZero();
        assertThat(record).hasContent(installedBefore);
        InstallRun declined = install(checkout, machine.searchPath(), machine.environment());
        assertThat(declined.exitCode()).as(declined.output()).isZero();
        assertThat(record).hasContent(FixtureRepository.at(checkout).head());
    }

    @Test
    void leavesTheInstalledProgramsAloneWhenTheCoreItBuiltWouldNotStartOnTheHome() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        Files.createDirectories(directory.resolve("home"));
        Files.writeString(directory.resolve("home/refused"), "fit-lamp still has a copy in another place\n");

        InstallRun refused = install(checkout, withMise("", 0));

        assertThat(refused.exitCode()).as(refused.output()).isEqualTo(1);
        assertThat(refused.output()).contains("fit-lamp still has a copy in another place",
                "The new core would not start on " + directory.resolve("home") + ", for the reason above; the installed EDI is unchanged.");
        assertThat(directory.resolve("bin")).doesNotExist();
        assertThat(directory.resolve("home/state/installed-build")).doesNotExist();
    }

    @Test
    void installsTheBuildCiMadeForTheCommitWithoutBuildingItAndSaysSo() throws IOException, InterruptedException {
        assumeTrue(InstalledPrograms.answers("jq", "--version"), "jq, which the stand-in for gh filters with, is not installed");
        Path checkout = checkoutOnGitHub();
        StandInGitHub github = standInGitHub().signedIn().greenRunOn(head(checkout)).handingOut(head(checkout), ciBuild(COMMAND_OF_THE_CI_BUILD));

        InstallRun install = install(checkout, github.searchPath(), withTokensOfAnotherAccount());

        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(install.output()).contains("Installing the build CI made and tested for " + shortOf(head(checkout)) + " in " + CI_RUN + ".",
                "the build CI made and tested for " + shortOf(head(checkout)) + " in " + CI_RUN + ", with the skills linked");
        assertThat(javaHomeOfTheBuild(checkout)).as("no local build").doesNotExist();
        assertThat(directory.resolve("bin/edi")).isExecutable().content().contains("as CI built it");
        assertThat(directory.resolve("bin/lib/libonnxruntime_providers_cuda.so")).hasContent("the CUDA provider CI handed out");
        assertThat(directory.resolve("home/state/installed-build")).hasContent(head(checkout));
        assertThat(github.callsWithAToken()).as("gh runs without GITHUB_TOKEN and GH_TOKEN").doesNotExist();
    }

    @Test
    void buildsHereSayingWhyWhenTheCommitHasNoFinishedGreenRun() throws IOException, InterruptedException {
        assumeTrue(InstalledPrograms.answers("jq", "--version"), "jq, which the stand-in for gh filters with, is not installed");
        Path checkout = checkoutOnGitHub();
        String commit = shortOf(head(checkout));
        StandInGitHub github = standInGitHub().signedIn().withoutARunOn(head(checkout)).handingOut(head(checkout), ciBuild(COMMAND_OF_THE_CI_BUILD));

        assertBuiltHere(install(checkout, github.searchPath()), checkout,
                "No build from CI is installed: CI has no run of a push to main on " + commit + ", as a newer push replaces a run still waiting to start.");
        assertBuiltHere(install(checkout, github.withRunOn(head(checkout), "in_progress", "null").searchPath()), checkout,
                "No build from CI is installed: CI's run on " + commit + " has not finished.");
        assertBuiltHere(install(checkout, github.withRunOn(head(checkout), "completed", "\"cancelled\"").searchPath()), checkout,
                "No build from CI is installed: CI's run on " + commit + " did not succeed: cancelled.");
    }

    @Test
    void buildsHereNamingEveryCheckOfTheCommitThatIsNotGreen() throws IOException, InterruptedException {
        assumeTrue(InstalledPrograms.answers("jq", "--version"), "jq, which the stand-in for gh filters with, is not installed");
        Path checkout = checkoutOnGitHub();
        StandInGitHub github = standInGitHub().signedIn().greenRunOn(head(checkout)).handingOut(head(checkout), ciBuild(COMMAND_OF_THE_CI_BUILD))
                .withChecks(head(checkout), "{\"name\": \"Verify on the JVM\", \"conclusion\": \"success\"}",
                        "{\"name\": \"Dependency-Check\", \"conclusion\": null}", "{\"name\": \"SonarQube quality gate\", \"conclusion\": \"failure\"}");

        InstallRun install = install(checkout, github.searchPath());

        assertBuiltHere(install, checkout, "No build from CI is installed: not every check of " + shortOf(head(checkout))
                + " is green: Dependency-Check, SonarQube quality gate.");
    }

    @Test
    void buildsHereWhenTheGreenRunKeepsNoBuild() throws IOException, InterruptedException {
        assumeTrue(InstalledPrograms.answers("jq", "--version"), "jq, which the stand-in for gh filters with, is not installed");
        Path checkout = checkoutOnGitHub();
        StandInGitHub github = standInGitHub().signedIn().greenRunOn(head(checkout)).keepingNoBuild();

        InstallRun install = install(checkout, github.searchPath());

        assertBuiltHere(install, checkout, "No build from CI is installed: CI's run on " + shortOf(head(checkout))
                + " keeps no build, as it was never handed out or was withdrawn.");
    }

    @Test
    void buildsHereWhenTheBuildOfTheRunExpiredOrIsNotTheOnlyOneOfItsName() throws IOException, InterruptedException {
        assumeTrue(InstalledPrograms.answers("jq", "--version"), "jq, which the stand-in for gh filters with, is not installed");
        Path checkout = checkoutOnGitHub();
        String commit = shortOf(head(checkout));
        StandInGitHub github = standInGitHub().signedIn().greenRunOn(head(checkout));

        assertBuiltHere(install(checkout, github.handingOutExpired(head(checkout), ciBuild(COMMAND_OF_THE_CI_BUILD)).searchPath()), checkout,
                "No build from CI is installed: CI's build of " + commit + " expired, as a build is kept 30 days.");
        assertBuiltHere(install(checkout, github.handingOutTwice(head(checkout), ciBuild(COMMAND_OF_THE_CI_BUILD)).searchPath()), checkout,
                "No build from CI is installed: CI's run on " + commit + " holds more than one build named edi-linux-x64.");
    }

    @Test
    void buildsHereWhenTheBuildCannotBeDownloadedOrHoldsNoTarball() throws IOException, InterruptedException {
        assumeTrue(InstalledPrograms.answers("jq", "--version"), "jq, which the stand-in for gh filters with, is not installed");
        Path checkout = checkoutOnGitHub();
        String commit = shortOf(head(checkout));
        StandInGitHub github = standInGitHub().signedIn().greenRunOn(head(checkout));
        byte[] withoutATarball = zipHolding("README.txt", "Not a build.".getBytes(StandardCharsets.UTF_8));

        assertBuiltHere(install(checkout, github.handingOut(head(checkout), ciBuild(COMMAND_OF_THE_CI_BUILD)).servingNothing().searchPath()), checkout,
                "No build from CI is installed: CI's build of " + commit + " could not be downloaded.");
        assertBuiltHere(install(checkout, github.handingOut(head(checkout), withoutATarball).searchPath()), checkout,
                "No build from CI is installed: CI's build of " + commit + " holds no edi-linux-x64.tar.gz.");
    }

    @Test
    void buildsHereWhenTheCloneDoesNotComeFromGitHub() throws IOException, InterruptedException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        InstallRun withoutAnOrigin = install(checkout, withMise("", 0));
        FixtureRepository.at(checkout).run("remote", "add", "origin", "https://forge.example/acme/edi.git");
        InstallRun elsewhere = install(checkout, withMise("", 0));

        assertThat(withoutAnOrigin.output()).contains("No build from CI is installed: the clone has no origin to find CI's build on.");
        assertThat(elsewhere.output()).contains("No build from CI is installed: the clone's origin is not a repository on GitHub.");
    }

    @Test
    void refusesABuildChangedAfterItsRunUploadedIt() throws IOException, InterruptedException {
        assumeTrue(InstalledPrograms.answers("jq", "--version"), "jq, which the stand-in for gh filters with, is not installed");
        Path checkout = checkoutOnGitHub();
        byte[] uploaded = ciBuild(COMMAND_OF_THE_CI_BUILD);
        StandInGitHub github = standInGitHub().signedIn().greenRunOn(head(checkout)).handingOut(head(checkout), uploaded)
                .servingInstead(ciBuild(COMMAND_THAT_DOES_NOT_START));

        InstallRun install = install(checkout, github.searchPath());

        assertBuiltHere(install, checkout, "No build from CI is installed: CI's build of " + shortOf(head(checkout))
                + " differs from the one its run uploaded.");
    }

    @Test
    void refusesABuildWhoseRecordNamesAnotherCommit() throws IOException, InterruptedException {
        assumeTrue(InstalledPrograms.answers("jq", "--version"), "jq, which the stand-in for gh filters with, is not installed");
        Path checkout = checkoutOnGitHub();
        String another = "0123456789abcdef0123456789abcdef01234567";
        StandInGitHub github = standInGitHub().signedIn().greenRunOn(head(checkout)).handingOut(another, ciBuild(COMMAND_OF_THE_CI_BUILD));

        InstallRun install = install(checkout, github.searchPath());

        assertBuiltHere(install, checkout, "No build from CI is installed: GitHub's record of the build names another run or commit than CI's run on "
                + shortOf(head(checkout)) + ".");
    }

    @Test
    void buildsHereNamingTheAccountProblemWhenGhIsNotSignedIn() throws IOException, InterruptedException {
        Path checkout = checkoutOnGitHub();
        StandInGitHub github = standInGitHub();

        InstallRun install = install(checkout, github.searchPath(), withTokensOfAnotherAccount());

        assertBuiltHere(install, checkout, "No build from CI is installed: gh is not signed in to GitHub, and GITHUB_TOKEN and GH_TOKEN are left out of"
                + " its calls; gh auth login signs it in.");
        assertThat(github.callsWithAToken()).doesNotExist();
    }

    @Test
    void buildsHereWhenTheBuildCiMadeDoesNotStartOnThisMachine() throws IOException, InterruptedException {
        assumeTrue(InstalledPrograms.answers("jq", "--version"), "jq, which the stand-in for gh filters with, is not installed");
        Path checkout = checkoutOnGitHub();
        StandInGitHub github = standInGitHub().signedIn().greenRunOn(head(checkout)).handingOut(head(checkout), ciBuild(COMMAND_THAT_DOES_NOT_START));

        InstallRun install = install(checkout, github.searchPath());

        assertBuiltHere(install, checkout, "No build from CI is installed: the build CI made for " + shortOf(head(checkout))
                + " does not start on this machine.");
        assertThat(directory.resolve("bin/edi")).content().doesNotContain("GLIBC");
    }

    @Test
    void leavesTheInstalledProgramsAloneWhenTheCoreCiBuiltWouldNotStartOnTheHome() throws IOException, InterruptedException {
        assumeTrue(InstalledPrograms.answers("jq", "--version"), "jq, which the stand-in for gh filters with, is not installed");
        Path checkout = checkoutOnGitHub();
        StandInGitHub github = standInGitHub().signedIn().greenRunOn(head(checkout)).handingOut(head(checkout), ciBuild(COMMAND_OF_THE_CI_BUILD));
        Files.createDirectories(directory.resolve("home"));
        Files.writeString(directory.resolve("home/refused"), "fit-lamp still has a copy in another place\n");

        InstallRun refused = install(checkout, github.searchPath());

        assertThat(refused.exitCode()).as(refused.output()).isEqualTo(1);
        assertThat(refused.output()).contains("Installing the build CI made", "fit-lamp still has a copy in another place",
                "The new core would not start on " + directory.resolve("home") + ", for the reason above; the installed EDI is unchanged.");
        assertThat(directory.resolve("bin")).doesNotExist();
        assertThat(directory.resolve("home/state/installed-build")).doesNotExist();
    }

    private Path checkoutOnGitHub() throws IOException {
        Path checkout = checkoutPinning(PINNED_TOOLCHAIN);
        FixtureRepository.at(checkout).run("remote", "add", "origin", ORIGIN);
        return checkout;
    }

    private static String head(Path checkout) throws IOException {
        return FixtureRepository.at(checkout).head();
    }

    private static String shortOf(String commit) {
        return commit.substring(0, 7);
    }

    private StandInGitHub standInGitHub() throws IOException {
        Path state = Files.createDirectories(directory.resolve("github-state/api"));
        Path programs = directory.resolve("stand-in-github");
        StandInScripts.installed(programs.resolve("gh"), GITHUB_ANSWERING_FROM_ITS_STATE.formatted(state.getParent()));
        return new StandInGitHub(state.getParent(), programs + File.pathSeparator + withMise("", 0));
    }

    private static Map<String, String> withTokensOfAnotherAccount() {
        return Map.of("GITHUB_TOKEN", "a-token-of-another-account", "GH_TOKEN", "a-token-of-another-account");
    }

    private byte[] ciBuild(String command) throws IOException, InterruptedException {
        Path build = Files.createTempDirectory(directory, "ci-build");
        StandInScripts.installed(build.resolve("edi"), command);
        StandInScripts.installed(build.resolve("edi-core"), CORE_OF_THE_CI_BUILD);
        StandInScripts.installed(build.resolve("edi-speech"), SPEECH_PROGRAM_OF_THE_CI_BUILD);
        Files.createDirectories(build.resolve("lib"));
        Files.writeString(build.resolve("lib/libworld.so"), "the vocoder CI handed out");
        Files.writeString(build.resolve("lib/libonnxruntime_providers_cuda.so"), "the CUDA provider CI handed out");
        Path tarball = directory.resolve(build.getFileName() + ".tar.gz");
        Process tar = processes.register(new ProcessBuilder("tar", "-czf", tarball.toString(), "-C", build.toString(), ".").inheritIO().start());
        assertThat(tar.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS) && tar.exitValue() == 0).as("tar packs the stand-in build").isTrue();
        return zipHolding("edi-linux-x64.tar.gz", Files.readAllBytes(tarball));
    }

    private static byte[] zipHolding(String name, byte[] content) throws IOException {
        ByteArrayOutputStream zipped = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(zipped)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content);
            zip.closeEntry();
        }
        return zipped.toByteArray();
    }

    private void assertBuiltHere(InstallRun install, Path checkout, String reason) throws IOException {
        assertThat(install.exitCode()).as(install.output()).isZero();
        assertThat(install.output()).contains(reason + System.lineSeparator() + "Building and testing it here instead.",
                "built here from " + head(checkout));
        assertThat(javaHomeOfTheBuild(checkout)).exists();
        Files.delete(javaHomeOfTheBuild(checkout));
    }

    private StandInMachine standInMachine() throws IOException {
        Path machine = Files.createDirectories(directory.resolve("stand-in-machine"));
        for (String database : List.of("group", "passwd", "members", "calls")) {
            Files.writeString(machine.resolve(database), "");
        }
        Files.writeString(machine.resolve("systemd"), "running\n");
        Path programs = machine.resolve("programs");
        Map<String, String> scripts = Map.of("chown", CHOWN_OF_THE_STAND_IN_MACHINE, "getent", GETENT_OF_THE_STAND_IN_MACHINE, "id", ID_OF_THE_STAND_IN_MACHINE, "groupadd",
                GROUPADD_OF_THE_STAND_IN_MACHINE, "useradd", USERADD_OF_THE_STAND_IN_MACHINE, "usermod", USERMOD_OF_THE_STAND_IN_MACHINE, "systemctl",
                SYSTEMCTL_OF_THE_STAND_IN_MACHINE, "root", ROOT_OF_THE_STAND_IN_MACHINE);
        for (Map.Entry<String, String> script : scripts.entrySet()) {
            StandInScripts.installed(programs.resolve(script.getKey()), script.getValue());
        }
        String searchPath = programs + File.pathSeparator + withMise("", 0);
        installSystemTmux("tmux 3.2");
        return new StandInMachine(machine, Files.createDirectories(directory.resolve("systemd-units")), searchPath);
    }

    private void installSystemTmux(String version) throws IOException {
        StandInScripts.installed(systemTmux(), TMUX_ANSWERING_ITS_VERSION.formatted(version));
    }

    private Path workDirectory() {
        return directory.resolve("var/edi-work");
    }

    private Path systemTmux() {
        return directory.resolve("system-wide/tmux");
    }

    private Path checkoutPinning(String toolchain) throws IOException {
        return checkoutPinning(toolchain, directory.resolve("EDI"));
    }

    private Path checkoutPinning(String toolchain, Path checkout) throws IOException {
        for (String script : List.of("ops/install.sh", "ops/helloedi", "ops/ci-build/fetch.sh", "ops/ci-build/pack.sh")) {
            StandInScripts.installed(checkout.resolve(script), Files.readString(REPOSITORY.resolve(script)));
        }
        for (String licence : List.of("LICENSE", "ops/ci-build/onnxruntime-LICENSE.txt", "edi-speech/src/main/native/world/LICENSE.txt")) {
            Files.createDirectories(checkout.resolve(licence).getParent());
            Files.copy(REPOSITORY.resolve(licence), checkout.resolve(licence));
        }
        Files.writeString(checkout.resolve("ops/edi-workers.service"), workersUnitStarting(systemTmux()));
        StandInScripts.installed(checkout.resolve("mvnw"), MAVEN_NOTING_ITS_JAVA);
        FixtureRepository.initialise(checkout).write("mise.toml", toolchain).commit("Pin the toolchain");
        return checkout;
    }

    private static String workersUnitStarting(Path tmux) throws IOException {
        return Files.readString(REPOSITORY.resolve("ops/edi-workers.service")).replace("/usr/bin/tmux", tmux.toString());
    }

    private static boolean everyPinnedToolIsInstalled(Path checkout) throws InterruptedException {
        try {
            ProcessBuilder listing = new ProcessBuilder("mise", "ls", "--local", "--missing", "--no-header").directory(checkout.toFile())
                    .redirectError(ProcessBuilder.Redirect.DISCARD);
            listing.environment().put(MISE_TRUSTED_CONFIG_PATHS, checkout.toString());
            Process listed = listing.start();
            String missing = new String(listed.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return listed.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS) && listed.exitValue() == 0 && missing.isBlank();
        } catch (IOException miseIsMissing) {
            return false;
        }
    }

    private InstallRun install(Path checkout, String searchPath) throws IOException, InterruptedException {
        return install(checkout, searchPath, Map.of());
    }

    private InstallRun install(Path checkout, String searchPath, Map<String, String> environment) throws IOException, InterruptedException {
        ProcessBuilder launch = new ProcessBuilder(checkout.resolve("ops/install.sh").toString())
                .directory(Files.createDirectories(directory.resolve("elsewhere")).toFile())
                .redirectErrorStream(true);
        launch.environment().put("PATH", searchPath);
        launch.environment().put("JAVA_HOME", Files.createDirectories(directory.resolve("a-java-without-native-image")).toString());
        launch.environment().put("EDI_HOME", directory.resolve("home").toString());
        launch.environment().put("EDI_BIN", directory.resolve("bin").toString());
        launch.environment().put("GIT_CONFIG_GLOBAL", "/dev/null");
        launch.environment().put("GIT_CONFIG_NOSYSTEM", "1");
        launch.environment().put(MISE_TRUSTED_CONFIG_PATHS, checkout.toString());
        launch.environment().keySet().removeAll(ROOT_STEP_VARIABLES);
        launch.environment().put("EDI_WORK_DIRECTORY", workDirectory().toString());
        launch.environment().putAll(environment);
        Process install = processes.register(launch.start());
        install.getOutputStream().close();
        String output = new String(install.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!install.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            install.destroyForcibly();
            throw new IOException("ops/install.sh did not finish within " + Patience.FOR_REAL_WORK.toSeconds() + " seconds");
        }
        return new InstallRun(install.exitValue(), output);
    }

    private String withMise(String missingListing, int installExitCode) throws IOException {
        Path state = Files.createDirectories(directory.resolve("mise-state"));
        Path programs = directory.resolve("stand-in-mise");
        StandInScripts.installed(programs.resolve("mise"), MISE_REPORTING_WHAT_IS_MISSING.formatted(state, missingListing, installExitCode));
        return programs + File.pathSeparator + System.getenv("PATH");
    }

    private Path miseInstallCalls() {
        return directory.resolve("mise-state/calls");
    }

    private static Path javaHomeOfTheBuild(Path checkout) {
        return checkout.resolve("java-home-of-the-build");
    }

    private Path programsWithoutMise() throws IOException {
        Path programs = directory.resolve("programs");
        for (String program : List.of("bash", "dirname", "git", "mktemp", "mkdir", "rm")) {
            StandInScripts.installed(programs.resolve(program), "#!/bin/sh\nexec '" + onThePath(program) + "' \"$@\"\n");
        }
        return programs;
    }

    private static Path onThePath(String program) {
        return Stream.concat(SYSTEM_PROGRAMS.stream(), Stream.of(System.getenv("PATH").split(File.pathSeparator)))
                .map(entry -> Path.of(entry, program)).filter(Files::isExecutable).findFirst().orElseThrow();
    }

    private record InstallRun(int exitCode, String output) {
    }

    private record StandInGitHub(Path state, String searchPath) {

        private static final String REPOSITORY = "repos/acme/edi/";
        private static final String ARTIFACT_ID = "9";
        private static final String ARTIFACTS = "actions/runs/42/artifacts?name=edi-linux-x64";

        StandInGitHub signedIn() throws IOException {
            Files.writeString(state.resolve("signed-in"), "");
            return this;
        }

        StandInGitHub greenRunOn(String commit) throws IOException {
            return withRunOn(commit, "completed", "\"success\"").withChecks(commit,
                    "{\"name\": \"Verify on the JVM\", \"conclusion\": \"success\"}", "{\"name\": \"npm audit\", \"conclusion\": \"skipped\"}");
        }

        StandInGitHub withoutARunOn(String commit) throws IOException {
            answer(runsOf(commit), "{\"workflow_runs\": []}");
            return this;
        }

        StandInGitHub withRunOn(String commit, String status, String conclusion) throws IOException {
            answer(runsOf(commit), """
                    {"workflow_runs": [
                      {"id": 41, "run_number": 6, "path": ".github/workflows/renovate.yml", "status": "completed", "conclusion": "success",
                       "repository": {"full_name": "acme/edi"}, "head_repository": {"full_name": "acme/edi"}},
                      {"id": 43, "run_number": 8, "path": ".github/workflows/ci.yml", "status": "completed", "conclusion": "success",
                       "repository": {"full_name": "acme/edi"}, "head_repository": {"full_name": "a-fork/edi"}},
                      {"id": 42, "run_number": 7, "path": ".github/workflows/ci.yml", "status": "%s", "conclusion": %s,
                       "repository": {"full_name": "acme/edi"}, "head_repository": {"full_name": "Acme/EDI"}}
                    ]}
                    """.formatted(status, conclusion));
            return this;
        }

        StandInGitHub withChecks(String commit, String... checks) throws IOException {
            answer("commits/" + commit + "/check-runs?per_page=100", "{\"check_runs\": [" + String.join(", ", checks) + "]}");
            return this;
        }

        StandInGitHub keepingNoBuild() throws IOException {
            answer(ARTIFACTS, "{\"artifacts\": []}");
            return this;
        }

        StandInGitHub handingOut(String commit, byte[] zip) throws IOException {
            answer(ARTIFACTS, "{\"artifacts\": [" + recordOf(commit, zip, false) + "]}");
            return servingInstead(zip);
        }

        StandInGitHub handingOutTwice(String commit, byte[] zip) throws IOException {
            answer(ARTIFACTS, "{\"artifacts\": [" + recordOf(commit, zip, false) + ", " + recordOf(commit, zip, false) + "]}");
            return servingInstead(zip);
        }

        StandInGitHub handingOutExpired(String commit, byte[] zip) throws IOException {
            answer(ARTIFACTS, "{\"artifacts\": [" + recordOf(commit, zip, true) + "]}");
            return servingInstead(zip);
        }

        StandInGitHub servingNothing() throws IOException {
            Files.delete(answerFile("actions/artifacts/" + ARTIFACT_ID + "/zip"));
            return this;
        }

        private static String recordOf(String commit, byte[] zip, boolean expired) {
            return """
                    {"id": %s, "digest": "sha256:%s", "expired": %s, "workflow_run": {"id": 42, "head_sha": "%s"}}"""
                    .formatted(ARTIFACT_ID, sha256Of(zip), expired, commit);
        }

        StandInGitHub servingInstead(byte[] zip) throws IOException {
            Files.write(answerFile("actions/artifacts/" + ARTIFACT_ID + "/zip"), zip);
            return this;
        }

        Path callsWithAToken() {
            return state.resolve("calls-with-a-token");
        }

        private static String runsOf(String commit) {
            return "actions/runs?head_sha=" + commit + "&event=push&branch=main&per_page=100";
        }

        private void answer(String endpoint, String json) throws IOException {
            Files.writeString(answerFile(endpoint), json);
        }

        private Path answerFile(String endpoint) {
            return state.resolve("api").resolve((REPOSITORY + endpoint).replaceAll("[/?&=]", "_"));
        }

        private static String sha256Of(byte[] content) {
            try {
                return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
            } catch (NoSuchAlgorithmException absent) {
                throw new IllegalStateException(absent);
            }
        }
    }

    private record StandInMachine(Path directory, Path units, String searchPath, Path callsFile) {

        StandInMachine(Path directory, Path units, String searchPath) {
            this(directory, units, searchPath, directory.resolve("calls"));
        }

        Map<String, String> environment() {
            return Map.of("EDI_TEST_MACHINE", directory.toString(), "EDI_SYSTEMD_UNITS", units.toString(), "EDI_AS_ROOT", directory.resolve("programs/root").toString());
        }

        Map<String, String> environmentConfirming() {
            Map<String, String> confirming = new HashMap<>(environment());
            confirming.put("EDI_CONFIRM_ROOT_STEPS", "yes");
            return confirming;
        }

        String calls() throws IOException {
            return Files.readString(callsFile);
        }
    }
}
