package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.Map;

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
        core.thenAnswering(200, "ok\n").thenAnswering(200, "");

        int exitCode = commandLine().execute("up", "--core-only");

        assertThat(exitCode).isZero();
        assertThat(out.toString()).isEqualTo("EDI core is already up.\n");
        assertThat(err.toString()).isEmpty();
        assertThat(core.requests()).extracting(StubCore.Request::target).containsExactly("/api/health", "/api/core/validation-service");
    }

    @Test
    void printsWhatTheCoreSaysAboutTheValidationServiceRightAfterTheCoreIsUp() {
        core.thenAnswering(200, "ok\n").thenAnswering(200, "The validation service tool.service runs with proxy settings other than this machine's.\n");

        int exitCode = commandLine().execute("up", "--core-only");

        assertThat(exitCode).isZero();
        assertThat(out.toString()).isEqualTo("EDI core is already up.\nThe validation service tool.service runs with proxy settings other than this machine's.\n");
    }

    @Test
    void saysTheCoreCouldNotAnswerAboutTheValidationServiceAndStillStartsTheCore() {
        core.thenAnswering(200, "ok\n").thenAnswering(500, "the machine profile is unreadable\n");

        int exitCode = commandLine().execute("up", "--core-only");

        assertThat(exitCode).isZero();
        assertThat(out.toString()).isEqualTo("EDI core is already up.\nThe core could not say whether the validation service agrees with this machine: the machine profile is unreadable\n");
    }

    @Test
    void launchesThePrimaryTellingTheCoreToLeaveTheBoardClosedOnlyWhenToldNoBoard() {
        PrimaryWindow withoutTheBoard = upCommandFor("up", "--no-board").primaryWindow();
        PrimaryWindow plain = upCommandFor("up").primaryWindow();

        assertThat(withoutTheBoard.newSession(LAUNCH, Path.of("/edi/home/state/primary-launch-1.handover"))).containsSequence("env", "EDI_PRIMARY_LAUNCH=edi-up-no-board");
        assertThat(plain.newSession(LAUNCH, Path.of("/edi/home/state/primary-launch-1.handover"))).containsSequence("env", "EDI_PRIMARY_LAUNCH=edi-up");
    }

    private UpCommand upCommandFor(String... arguments) {
        return (UpCommand) commandLine().parseArgs(arguments).subcommand().commandSpec().userObject();
    }

    private CommandLine commandLine() {
        return new CommandLine(new Edi(Map.of("EDI_HOME", home.toString()), new ByteArrayInputStream(new byte[0])))
                .setOut(new PrintWriter(out, true))
                .setErr(new PrintWriter(err, true));
    }
}
