package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestProcesses;
import io.github.ythibos.edi.testing.TypedPrompts;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("a primary session with nothing in flight listens for wakes from its first turn on")
class NativeIdleSessionIT {

    private static final JsonMapper JSON = new JsonMapper();
    private static final UUID SESSION = UUID.randomUUID();
    private static final String MACHINE_PROFILE = """
            exchange:
              clone: %s
              ownBranch: laptop
              checkEvery: PT1S
            """;
    private static final String MESSAGE = "20261222T193500Z-hall-lamp.md";
    private static final String MESSAGE_TEXT = """
            ---
            from: desktop
            to: laptop
            sent: 2026-12-22T19:35:00Z
            answers: -
            needs-reply: yes
            files: -
            ---
            The lamp in the hall is fitted.
            """;
    private static final String HELD = "{\"decision\":\"block\",\"reason\":\"No wake stream is live, so no wake would reach this session:"
            + " start edi wait --follow alone with the Monitor tool, then stop.\"}";
    private static final String NONE_IS_LIVE = "No edi wait is live, and no task is in flight: start edi wait --follow alone with the Monitor tool.\n";

    @RegisterExtension
    private static final TestProcesses processes = new TestProcesses();

    @TempDir
    private static Path home;

    private static Process core;

    @BeforeAll
    static void startTheNativeCoreOnAHomeWithAnExchange() throws Exception {
        cloneAnExchange();
        Files.createDirectories(home.resolve("config"));
        Files.writeString(home.resolve("config/machine.yaml"), MACHINE_PROFILE.formatted(home.resolve("exchange")));
        ProcessBuilder launch = withoutTheCallersVariables(new ProcessBuilder(binary("edi.core.binary").toString(),
                "--edi.workers.socket=edi-idle-" + UUID.randomUUID(),
                "--edi.console.browser=" + StandInScripts.installed(home.resolve("browser"), "#!/bin/sh\nexit 0\n"),
                "--edi.console.windows-directory=" + home,
                "--edi.exchange.round=PT1S"))
                .redirectOutput(home.resolve("core.log").toFile());
        launch.environment().put("EDI_WORKERS_DIRECTORY", home.resolve("workers").toString());
        launch.environment().put("SERVER_PORT", "0");
        core = processes.register(launch.start());
        awaited(() -> Files.exists(home.resolve("state/core.port")) ? edi("", "health").output() : "", "EDI core is up");
    }

    @AfterAll
    static void stopTheNativeCore() throws Exception {
        if (core != null) {
            core.destroy();
            core.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS);
        }
    }

    @Test
    void theStopIsHeldOnceForEachMissingStreamAndAMessageFromAnotherInstanceReachesTheLiveOne() throws Exception {
        edi(payload("{\"source\":\"startup\"}"), "hook", "session-start");
        edi(payload("{\"prompt\":\"Good morning.\"}"), "hook", "user-prompt-submit");
        String heldAtTheFirstStop = stopped();
        String letGo = stopped();
        String healthWithoutAStream = edi("", "health").output();
        String lineWithoutAStream = statusLine();

        Path heard = Files.createFile(home.resolve("heard"));
        Process stream = followedInto(heard);
        awaited(() -> edi("", "health").output(), "The wake stream is live");
        String whileListening = stopped();
        String lineWhileListening = statusLine();
        sendAMessageFromTheOtherInstance();
        String wake = awaited(() -> Files.readString(heard), MESSAGE);

        stream.destroy();
        TestProcesses.awaitExit(stream.toHandle());
        edi(payload("{\"prompt\":\"And now?\"}"), "hook", "user-prompt-submit");
        String heldAfterTheStreamEnded = stopped();
        String letGoAgain = stopped();

        assertThat(List.of(heldAtTheFirstStop, heldAfterTheStreamEnded)).allSatisfy(held -> assertThat(held.strip()).isEqualTo(HELD));
        assertThat(List.of(letGo, whileListening, letGoAgain)).containsOnly("");
        assertThat(healthWithoutAStream).contains(NONE_IS_LIVE);
        assertThat(lineWithoutAStream).endsWith(" -- Wait: none\n");
        assertThat(lineWhileListening).doesNotContain("Wait");
        assertThat(wake).contains("EDI wake: ", MESSAGE + " from desktop, which wants a reply");
    }

    private static String stopped() throws Exception {
        return edi(payload("{\"stop_hook_active\":false,\"last_assistant_message\":\"Good morning.\"}"), "hook", "stop").output();
    }

    private static String statusLine() throws Exception {
        return edi(payload("{\"cwd\":\"" + home + "\"}"), "statusline").output().replaceAll("\u001b\\[[0-9;]*m", "");
    }

    private static String payload(String fields) {
        return TypedPrompts.payload(home, SESSION, fields);
    }

    private static void cloneAnExchange() throws Exception {
        Path upstream = Files.createDirectories(home.resolve("upstream"));
        git(upstream, "init", "--quiet", "--initial-branch=main");
        git(upstream, "commit", "--quiet", "--allow-empty", "--message", "Start the exchange");
        git(upstream, "branch", "laptop");
        git(upstream, "branch", "desktop");
        git(home, "clone", "--quiet", upstream.toString(), home.resolve("exchange").toString());
    }

    private static void sendAMessageFromTheOtherInstance() throws Exception {
        Path upstream = home.resolve("upstream");
        git(upstream, "switch", "--quiet", "desktop");
        Files.writeString(Files.createDirectories(upstream.resolve("messages")).resolve(MESSAGE), MESSAGE_TEXT);
        git(upstream, "add", "messages");
        git(upstream, "commit", "--quiet", "--message", "Send a message");
    }

    private static Process followedInto(Path heard) throws IOException {
        return processes.register(inTheSession(new ProcessBuilder(binary("edi.cli.binary").toString(), "wait", "--follow"))
                .redirectOutput(heard.toFile()).start());
    }

    private static String awaited(Callable<String> reading, String expected) throws Exception {
        long deadline = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        String read = reading.call();
        while (!read.contains(expected)) {
            assertThat(System.nanoTime()).as("\"%s\" came in time; last read: %s", expected, read).isLessThan(deadline);
            Thread.sleep(100);
            read = reading.call();
        }
        return read;
    }

    private static CommandRun edi(String input, String... arguments) throws Exception {
        List<String> commandLine = new ArrayList<>(List.of(binary("edi.cli.binary").toString()));
        commandLine.addAll(List.of(arguments));
        return run(inTheSession(new ProcessBuilder(commandLine)), input);
    }

    private static ProcessBuilder inTheSession(ProcessBuilder launch) throws IOException {
        withoutTheCallersVariables(launch).environment().putAll(Map.of(
                "CLAUDE_CODE_SESSION_ID", SESSION.toString(),
                "EDI_PRIMARY_LAUNCH_KEY", Files.readString(home.resolve("state/primary-launch.key")).strip()));
        return launch;
    }

    private static void git(Path repository, String... arguments) throws Exception {
        List<String> commandLine = new ArrayList<>(List.of("git", "-c", "user.name=Idle", "-c", "user.email=idle@example.org"));
        commandLine.addAll(List.of(arguments));
        ProcessBuilder launch = withoutTheCallersVariables(new ProcessBuilder(commandLine)).directory(repository.toFile());
        launch.environment().putAll(Map.of("GIT_CONFIG_GLOBAL", "/dev/null", "GIT_CONFIG_NOSYSTEM", "1"));
        assertThat(run(launch, "").exitCode()).as("git %s", String.join(" ", arguments)).isZero();
    }

    private static ProcessBuilder withoutTheCallersVariables(ProcessBuilder launch) {
        launch.environment().keySet().removeIf(variable -> variable.startsWith("TMUX") || variable.startsWith("CLAUDE") || variable.startsWith("EDI_")
                || variable.startsWith("GIT_CONFIG_"));
        launch.environment().put("EDI_HOME", home.toString());
        return launch.redirectErrorStream(true);
    }

    private static CommandRun run(ProcessBuilder launch, String input) throws Exception {
        Process command = processes.register(launch.start());
        try (OutputStream standardInput = command.getOutputStream()) {
            standardInput.write(input.getBytes(StandardCharsets.UTF_8));
        }
        String output = new String(command.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!command.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            command.destroyForcibly();
        }
        return new CommandRun(command.exitValue(), output);
    }

    private static Path binary(String property) {
        return Path.of(System.getProperty(property));
    }

    private record CommandRun(int exitCode, String output) {
    }
}
