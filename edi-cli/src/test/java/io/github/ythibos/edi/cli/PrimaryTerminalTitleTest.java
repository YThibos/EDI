package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.TestProcesses;
import picocli.CommandLine;

@Tag("adapter")
class PrimaryTerminalTitleTest {

    private static final String SESSION = "edi-261222-2100";
    private static final String OTHER_SESSION = "scratch";
    private static final String REPLACEMENT = "claude";
    private static final String SENTINEL = "sentinel";
    private static final String TITLE_CHANGED = "titled";
    private static final String TITLES_CARRIED = "@titles";
    private static final String SESSION_START_PAYLOAD = "{\"hook_event_name\":\"SessionStart\",\"source\":\"startup\"}";

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path home;

    @TempDir
    private Path tools;

    private final String terminal = "edi-test-terminal-" + UUID.randomUUID();
    private final String primary = "edi-test-primary-" + UUID.randomUUID();
    private StubCore core;
    private boolean started;

    @BeforeEach
    void startTheStubCoreAndTheTerminalThatReportsItsTitle() throws Exception {
        assumeTrue(InstalledPrograms.answers("tmux", "-V") && InstalledPrograms.answers("sh", "-c", "exit 0"), "tmux is not installed");
        core = StubCore.recordedIn(home).answering(200, "{}");
        Files.createDirectories(home.resolve("state"));
        installAClaudeThatWaits();
        started = true;
        assertThat(run(inTheTerminal("new-session", "-d", "-s", "terminal", "-x", "100", "-y", "30", "sleep", "600")).exitCode()).isZero();
        assertThat(run(inTheTerminal("set-option", "-g", "remain-on-exit", "on")).exitCode()).isZero();
        assertThat(run(inTheTerminal("set-hook", "-g", "pane-title-changed",
                "set-option -gaF " + TITLES_CARRIED + " ' #{pane_title}' ; wait-for -S " + TITLE_CHANGED)).exitCode()).isZero();
    }

    @AfterEach
    void stopTheStubCoreAndBothTmuxServers() throws Exception {
        core.close();
        if (started) {
            stopAndRemoveTheSocketOf(terminal);
            stopAndRemoveTheSocketOf(primary);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"session-start", "user-prompt-submit"})
    void givesTheTerminalTheSessionNameAgainAtTheHookAfterItsTitleWasReplaced(String hook) throws Exception {
        startThePrimary(launch());
        attachTheTerminalTo(SESSION);
        awaitTheTerminalTitle(SESSION);
        replaceTheTerminalTitle();

        assertThat(hook(inThePrimaryPane(), hook, SESSION_START_PAYLOAD)).isZero();

        awaitTheTerminalTitle(SESSION);
    }

    @Test
    void givesTheTerminalOfAResumedSessionItsNameToo() throws Exception {
        startThePrimary(launch().resuming(UUID.fromString("0f6c3b2a-0000-4000-8000-00000000c0de")));
        attachTheTerminalTo(SESSION);
        awaitTheTerminalTitle(SESSION);
        replaceTheTerminalTitle();

        assertThat(hook(inThePrimaryPane(), "session-start", "{\"hook_event_name\":\"SessionStart\",\"source\":\"resume\"}")).isZero();

        awaitTheTerminalTitle(SESSION);
    }

    @Test
    void givesTheTerminalOfAClientSwitchedToTheSessionItsNameToo() throws Exception {
        assertThat(run(inThePrimaryServer("new-session", "-d", "-s", OTHER_SESSION, "-x", "80", "-y", "24", "sleep", "600",
                ";", "set-option", "-t", OTHER_SESSION, "set-titles", "on", ";", "set-option", "-t", OTHER_SESSION, "set-titles-string", "#S")).exitCode()).isZero();
        attachTheTerminalTo(OTHER_SESSION);
        awaitTheTerminalTitle(OTHER_SESSION);
        startThePrimary(launch());
        String client = run(inThePrimaryServer("list-clients", "-F", "#{client_name}")).output().strip();
        assertThat(run(inThePrimaryServer("switch-client", "-c", client, "-t", SESSION)).exitCode()).isZero();
        awaitTheTerminalTitle(SESSION);
        replaceTheTerminalTitle();

        assertThat(hook(inThePrimaryPane(), "user-prompt-submit", "{}")).isZero();

        awaitTheTerminalTitle(SESSION);
    }

    @Test
    void leavesTheTerminalTitleAloneWhenTheSessionDoesNotRunInsideTmux() throws Exception {
        startThePrimary(launch());
        attachTheTerminalTo(SESSION);
        awaitTheTerminalTitle(SESSION);
        replaceTheTerminalTitle();

        assertThat(hook(Map.of("EDI_HOME", home.toString()), "session-start", SESSION_START_PAYLOAD)).isZero();
        sendTheSentinelTitleThroughThePrimaryPane();

        assertThat(theTitlesTheTerminalCarried()).endsWith(REPLACEMENT, SENTINEL);
    }

    @Test
    void leavesTheTerminalTitleToTheSessionsOwnWorkersAlone() throws Exception {
        startThePrimary(launch());
        attachTheTerminalTo(SESSION);
        awaitTheTerminalTitle(SESSION);
        replaceTheTerminalTitle();
        Map<String, String> worker = new HashMap<>(inThePrimaryPane());
        worker.put("EDI_ROLE", "worker");
        worker.put("EDI_TOKEN_FILE", home.resolve("state/core.token").toString());

        assertThat(hook(worker, "session-start", SESSION_START_PAYLOAD)).isZero();
        sendTheSentinelTitleThroughThePrimaryPane();

        assertThat(theTitlesTheTerminalCarried()).endsWith(REPLACEMENT, SENTINEL);
    }

    private PrimaryLaunch launch() {
        return new PrimaryLaunch(SESSION, home, home.resolve("settings.json"), "launch-key-of-the-primary", null);
    }

    private void installAClaudeThatWaits() throws IOException {
        Path claude = Files.writeString(tools.resolve("claude"), "#!/bin/sh\nexec sleep 600\n");
        Files.setPosixFilePermissions(claude, PosixFilePermissions.fromString("rwx------"));
    }

    private void stopAndRemoveTheSocketOf(String server) throws Exception {
        run(tmux(server, "kill-server"));
        Files.deleteIfExists(Path.of(System.getenv().getOrDefault("TMUX_TMPDIR", "/tmp"),
                "tmux-" + Files.getAttribute(Path.of("/proc/self"), "unix:uid"), server));
    }

    private void startThePrimary(PrimaryLaunch launch) throws Exception {
        PrimaryWindow window = new PrimaryWindow(Map.of(), home, UpLaunch.WITH_THE_BOARD);
        List<String> step = window.newSession(launch, window.writtenLaunchKey(launch));
        assertThat(run(inThePrimaryServer(step.subList(1, step.size()).toArray(String[]::new))).exitCode()).isZero();
    }

    private void attachTheTerminalTo(String session) throws Exception {
        String attach = "env -u TMUX tmux -T title -L " + primary + " -f /dev/null attach-session -t " + session;
        assertThat(run(inTheTerminal("respawn-pane", "-k", "-t", "terminal", attach)).exitCode()).isZero();
    }

    private void replaceTheTerminalTitle() throws Exception {
        assertThat(run(inTheTerminal("select-pane", "-t", "terminal", "-T", REPLACEMENT)).exitCode()).isZero();
        assertThat(theTerminalTitle()).isEqualTo(REPLACEMENT);
    }

    private String theTerminalTitle() throws Exception {
        return run(inTheTerminal("display-message", "-p", "-t", "terminal", "#{pane_title}")).output().strip();
    }

    private void awaitTheTerminalTitle(String expected) throws Exception {
        long giveUp = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        while (!theTerminalTitle().equals(expected) && System.nanoTime() < giveUp) {
            awaitATitleChange(giveUp);
        }
        assertThat(theTerminalTitle()).as(theTerminalScreen()).isEqualTo(expected);
    }

    private String theTerminalScreen() throws Exception {
        return run(inTheTerminal("capture-pane", "-p", "-t", "terminal")).output().strip();
    }

    private void awaitATitleChange(long giveUp) throws Exception {
        Process waiting = processes.register(new ProcessBuilder(inTheTerminal("wait-for", TITLE_CHANGED)).redirectErrorStream(true).start());
        waiting.getOutputStream().close();
        if (!waiting.waitFor(Math.max(1, giveUp - System.nanoTime()), TimeUnit.NANOSECONDS)) {
            waiting.destroyForcibly();
        }
    }

    private void sendTheSentinelTitleThroughThePrimaryPane() throws Exception {
        assertThat(run(inThePrimaryServer("set-option", "-p", "-t", SESSION, "allow-passthrough", "on")).exitCode()).isZero();
        String tty = run(inThePrimaryServer("display-message", "-p", "-t", SESSION, "#{pane_tty}")).output().strip();
        Files.writeString(Path.of(tty), "\u001bPtmux;\u001b\u001b]0;" + SENTINEL + "\u0007\u001b\\", StandardOpenOption.WRITE);
        awaitTheTerminalTitle(SENTINEL);
    }

    private List<String> theTitlesTheTerminalCarried() throws Exception {
        return Arrays.asList(run(inTheTerminal("show-options", "-gv", TITLES_CARRIED)).output().strip().split(" "));
    }

    private Map<String, String> inThePrimaryPane() throws Exception {
        String socket = run(inThePrimaryServer("display-message", "-p", "-t", SESSION, "#{socket_path}")).output().strip();
        String pane = run(inThePrimaryServer("display-message", "-p", "-t", SESSION, "#{pane_id}")).output().strip();
        return Map.of("EDI_HOME", home.toString(), "TMUX", socket + ",0,0", "TMUX_PANE", pane);
    }

    private int hook(Map<String, String> environment, String event, String payload) {
        return new CommandLine(new Edi(environment, new ByteArrayInputStream(payload.getBytes(StandardCharsets.UTF_8))))
                .setOut(new PrintWriter(new StringWriter(), true))
                .setErr(new PrintWriter(new StringWriter(), true))
                .execute("hook", event);
    }

    private List<String> inTheTerminal(String... step) {
        return tmux(terminal, step);
    }

    private List<String> inThePrimaryServer(String... step) {
        return tmux(primary, step);
    }

    private static List<String> tmux(String server, String... step) {
        List<String> command = new ArrayList<>(List.of("tmux", "-L", server, "-f", "/dev/null"));
        command.addAll(List.of(step));
        return command;
    }

    private ProgramRun run(List<String> commandLine) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(commandLine).redirectErrorStream(true);
        builder.environment().remove("TMUX");
        builder.environment().put("PATH", tools + ":" + System.getenv("PATH"));
        Process program = processes.register(builder.start());
        program.getOutputStream().close();
        if (!program.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            program.destroyForcibly();
            throw new IOException(String.join(" ", commandLine) + " did not finish within " + Patience.FOR_REAL_WORK.toSeconds() + " seconds");
        }
        return new ProgramRun(program.exitValue(), new String(program.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
    }

    private record ProgramRun(int exitCode, String output) {
    }
}
