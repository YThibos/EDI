package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.TestProcesses;

@Tag("adapter")
class PrimaryLaunchKeyTest {

    private static final String LAUNCH_KEY = "launch-key-" + UUID.randomUUID();
    private static final String SESSION = "edi-primary-test";
    private static final String RECORDED = "environment-of-claude";

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path home;

    @TempDir
    private Path tools;

    private final String server = "edi-test-" + UUID.randomUUID();
    private Map<String, String> environment;

    @AfterEach
    void stopThePrivateTmuxServer() throws Exception {
        if (environment != null) {
            run(privately(List.of("tmux", "kill-server")));
        }
    }

    @Test
    void handsTheSessionTheLaunchKeyWithoutItEverBeingOnAProcessCommandLine() throws Exception {
        assumeTrue(InstalledPrograms.answers("tmux", "-V") && InstalledPrograms.answers("sh", "-c", "exit 0"), "tmux is not installed");
        Files.createDirectories(home.resolve("state"));
        installAClaudeThatRecordsItsLaunchKey();
        PrimaryWindow window = new PrimaryWindow(Map.of(), home, UpLaunch.WITH_THE_BOARD);
        PrimaryLaunch launch = new PrimaryLaunch(SESSION, home, home.resolve("settings.json"), LAUNCH_KEY, null);
        Path launchKeyFile = window.writtenLaunchKey(launch);
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(launchKeyFile))).isEqualTo("rw-------");
        environment = Map.of("PATH", tools + ":" + System.getenv("PATH"), "TMUX_TMPDIR", Files.createDirectories(home.resolve("tmux")).toString());
        CommandLineWatch watch = CommandLineWatch.forTheText(LAUNCH_KEY);

        try (WatchService recordings = tools.getFileSystem().newWatchService()) {
            tools.register(recordings, StandardWatchEventKinds.ENTRY_CREATE);
            watch.start();
            assertThat(run(privately(window.newSession(launch, launchKeyFile))).exitCode()).isZero();
            awaitRecording(recordings);
        } finally {
            watch.stop();
        }

        assertThat(Files.readString(tools.resolve(RECORDED))).isEqualTo(LAUNCH_KEY);
        assertThat(launchKeyFile).doesNotExist();
        assertThat(run(privately(List.of("tmux", "show-environment", "-t", SESSION, "EDI_PRIMARY_LAUNCH_KEY"))).output().strip())
                .isEqualTo("EDI_PRIMARY_LAUNCH_KEY=" + LAUNCH_KEY);
        assertThat(watch.seen()).isEmpty();
    }

    private void installAClaudeThatRecordsItsLaunchKey() throws IOException {
        Path claude = Files.writeString(tools.resolve("claude"), "#!/bin/sh\nprintf '%s' \"$EDI_PRIMARY_LAUNCH_KEY\" > \"$0.part\"\n"
                + "mv \"$0.part\" \"" + tools.resolve(RECORDED) + "\"\nexec sleep 600\n");
        Files.setPosixFilePermissions(claude, PosixFilePermissions.fromString("rwx------"));
    }

    private void awaitRecording(WatchService recordings) throws InterruptedException {
        long deadline = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        while (!Files.exists(tools.resolve(RECORDED)) && System.nanoTime() < deadline) {
            WatchKey changed = recordings.poll(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS);
            if (changed != null) {
                changed.reset();
            }
        }
    }

    private List<String> privately(List<String> step) {
        List<String> command = new ArrayList<>(List.of("tmux", "-L", server, "-f", "/dev/null"));
        command.addAll(step.subList(1, step.size()));
        return command;
    }

    private ProgramRun run(List<String> commandLine) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(commandLine).redirectErrorStream(true);
        builder.environment().remove("TMUX");
        builder.environment().putAll(environment);
        Process program = processes.register(builder.start());
        program.getOutputStream().close();
        if (!program.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            program.destroyForcibly();
            throw new IOException(String.join(" ", commandLine) + " did not finish within " + Patience.FOR_REAL_WORK.toSeconds() + " seconds");
        }
        return new ProgramRun(program.exitValue(), new String(program.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
    }

    private static final class CommandLineWatch {

        private final String text;
        private final List<String> seen = new CopyOnWriteArrayList<>();
        private final AtomicBoolean watching = new AtomicBoolean();
        private Thread thread;

        private CommandLineWatch(String text) {
            this.text = text;
        }

        static CommandLineWatch forTheText(String text) {
            return new CommandLineWatch(text);
        }

        void start() {
            watching.set(true);
            thread = Thread.ofPlatform().name("command-line-watch").start(this::scanWhileWatching);
        }

        void stop() throws InterruptedException {
            watching.set(false);
            thread.join();
            scan();
        }

        List<String> seen() {
            return seen;
        }

        private void scanWhileWatching() {
            while (watching.get()) {
                scan();
            }
        }

        private void scan() {
            ProcessHandle.allProcesses().map(CommandLineWatch::commandLineOf).filter(commandLine -> commandLine.contains(text)).forEach(seen::add);
        }

        private static String commandLineOf(ProcessHandle process) {
            return String.join(" ", process.info().commandLine().orElse(""), String.join(" ", process.info().arguments().orElse(new String[0])));
        }
    }

    private record ProgramRun(int exitCode, String output) {
    }
}
