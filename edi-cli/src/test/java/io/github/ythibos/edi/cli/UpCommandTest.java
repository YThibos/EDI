package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import picocli.CommandLine;

@Tag("adapter")
class UpCommandTest {

    private static final PrimaryLaunch LAUNCH = new PrimaryLaunch("edi-261118-0900", Path.of("/edi/home"), Path.of("/edi/home/settings.json"),
            "launch-key-of-the-primary", null);
    private static final String RESUMED = "0f6c3b2a-0000-4000-8000-00000000c0de";

    @TempDir
    private Path home;

    private StubCore core;
    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();

    @BeforeEach
    void startTheStubCore() throws IOException {
        core = StubCore.recordedIn(home);
        core.answering(200, "ok\n");
    }

    @AfterEach
    void stopTheStubCore() {
        core.close();
    }

    @Test
    void startsOnlyTheCoreAndAsksItForNoPrimarySessionWhenToldCoreOnly() {
        core.thenAnswering(200, "ok\n");

        int exitCode = commandLine().execute("up", "--core-only");

        assertThat(exitCode).isZero();
        assertThat(out.toString()).isEqualTo("EDI core is already up.\n");
        assertThat(err.toString()).isEmpty();
        assertThat(core.requests()).extracting(StubCore.Request::target).containsExactly("/api/health");
    }

    @Test
    void launchesThePrimaryTellingTheCoreToLeaveTheBoardClosedOnlyWhenToldNoBoard() {
        PrimaryWindow withoutTheBoard = upCommandFor("up", "--no-board").primaryWindow();
        PrimaryWindow plain = upCommandFor("up").primaryWindow();

        assertThat(withoutTheBoard.newSession(LAUNCH, Path.of("/edi/home/state/primary-launch-1.handover"))).containsSequence("env", "EDI_PRIMARY_LAUNCH=edi-up-no-board");
        assertThat(plain.newSession(LAUNCH, Path.of("/edi/home/state/primary-launch-1.handover"))).containsSequence("env", "EDI_PRIMARY_LAUNCH=edi-up");
    }

    @Test
    void opensNoSecondCopyOfASessionARunningProcessHoldsAndNamesTheWayToTheTerminalItRunsIn() {
        long running = ProcessHandle.current().pid();
        core.thenAnswering(200, "ok\n").thenAnswering(200, running + "\n");

        int exitCode = commandLine().execute("up", "--resume", RESUMED);

        assertThat(exitCode).isOne();
        assertThat(err).hasToString("Session " + RESUMED + " is already open in process " + running + ", so edi up opens no second copy of it."
                + " No tmux session this terminal sees holds it: type in the terminal it was opened in,"
                + " or close it there and run edi up --resume " + RESUMED + " again.\n");
        assertThat(core.requests()).extracting(StubCore.Request::target).containsExactly("/api/health", "/api/primary/sessions/" + RESUMED + "/process");
    }

    @Test
    void asksForTheLaunchOfAResumedSessionWhoseProcessIsGone() {
        core.thenAnswering(200, "ok\n").thenAnswering(204, "").thenAnswering(409, "The stub core launches nothing.\n");

        int exitCode = commandLine().execute("up", "--resume", RESUMED);

        assertThat(exitCode).isOne();
        assertThat(err).hasToString("The stub core launches nothing.\n");
        assertThat(core.requests()).extracting(StubCore.Request::target)
                .containsExactly("/api/health", "/api/primary/sessions/" + RESUMED + "/process", "/api/primary/launch");
    }

    @Test
    void namesTheTmuxCommandThatReachesTheOpenCopy() {
        OpenCopy copy = new OpenCopy(UUID.fromString(RESUMED), 4242, "tmux attach-session -t edi-261118-0900");

        assertThat(copy.refusalOfASecondOne()).isEqualTo("Session " + RESUMED + " is already open in process 4242, so edi up opens no second copy of it."
                + " Reach it with tmux attach-session -t edi-261118-0900, or close it there and run edi up --resume " + RESUMED + " again.");
    }

    private UpCommand upCommandFor(String... arguments) {
        return (UpCommand) commandLine().parseArgs(arguments).subcommand().commandSpec().userObject();
    }

    private CommandLine commandLine() {
        return new CommandLine(new Edi(Map.of("EDI_HOME", home.toString(), "TMUX", home.resolve("no-tmux-server") + ",1,0"), new ByteArrayInputStream(new byte[0])))
                .setOut(new PrintWriter(out, true))
                .setErr(new PrintWriter(err, true));
    }
}
