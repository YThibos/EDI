package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

import io.github.ythibos.edi.testing.TestProcesses;

import picocli.CommandLine;

@Tag("adapter")
class HealthCommandTest {

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path home;

    @TempDir
    private Path elsewhere;

    private static final String LIVE_WAIT = "The wake stream is live: edi wait --follow has run since 2026-10-26 20:31 CET.\n";
    private static final String NO_QUESTION = "No worker waits on an answer.\n";
    private static final String SAME_USER = "Workers launch as the same user as the core, alice: the machine profile names no worker user under workers.user.\n";
    private static final String CHECKED_TERMS = "Deny-list terms each project's pushes are checked against:\n  harness  12 terms\n";
    private static final String MISSING_WAIT = "No edi wait is live while 2 tasks are in flight: start edi wait --follow alone with the Monitor tool.\n";

    private static final String MEASURED = "The core's health since 2026-11-02 18:00 CET:\n  supervision round  2016 times  mean 41 ms  max 2.3 s\n";
    private static final String DUMPED = "The flight recording is written to /tmp/edi/data/recordings/core-20261109-180000.jfr.\n";

    private HttpServer core;
    private Process coreProcess;
    private final List<String> asked = new ArrayList<>();
    private String primaryWait = LIVE_WAIT;
    private String openQuestions = NO_QUESTION;
    private String windowsSide = "";
    private String workersBrowser = "";
    private String urgentRoute = "";
    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();

    @AfterEach
    void stopTheStubCore() {
        if (core != null) {
            core.stop(0);
        }
        if (coreProcess != null) {
            coreProcess.destroy();
            TestProcesses.awaitExit(coreProcess.toHandle());
        }
    }

    @Test
    void reportsACoreThatAnswersHealthyAndThePrimarysLiveWait() throws IOException {
        int port = startStubCoreAnswering(200);

        int exitCode = edi("health");

        assertThat(exitCode).isZero();
        assertThat(out).hasToString("EDI core is up on 127.0.0.1:" + port + ".\n" + LIVE_WAIT + NO_QUESTION + SAME_USER + CHECKED_TERMS);
        assertThat(err.toString()).isEmpty();
    }

    @Test
    void namesTheWorkingDirectoryOfACoreThatStandsOutsideItsHome() throws IOException {
        Path checkout = Files.createDirectories(elsewhere.resolve("checkouts/lamp")).toRealPath();
        int port = startStubCoreAnswering(200);
        recordCoreProcessStartedIn(checkout);

        int exitCode = edi("health");

        assertThat(exitCode).isZero();
        assertThat(out).hasToString("EDI core is up on 127.0.0.1:" + port + ".\n" + "EDI core works in " + checkout + ", not in its home " + home
                + "; it moves into its home when it restarts.\n" + LIVE_WAIT + NO_QUESTION + SAME_USER + CHECKED_TERMS);
    }

    @Test
    void saysNothingOfTheWorkingDirectoryOfACoreThatStandsInItsHome() throws IOException {
        int port = startStubCoreAnswering(200);
        recordCoreProcessStartedIn(home);

        int exitCode = edi("health");

        assertThat(exitCode).isZero();
        assertThat(out).hasToString("EDI core is up on 127.0.0.1:" + port + ".\n" + LIVE_WAIT + NO_QUESTION + SAME_USER + CHECKED_TERMS);
    }

    @Test
    void listsEachWorkerQuestionThatWaitsOnAnAnswerWithItsAge() throws IOException {
        openQuestions = "Workers waiting on an answer (1):\n  fit-lamp#1 (socket), 25 minutes: Which socket?\n";
        int port = startStubCoreAnswering(200);

        int exitCode = edi("health");

        assertThat(exitCode).isZero();
        assertThat(out).hasToString("EDI core is up on 127.0.0.1:" + port + ".\n" + LIVE_WAIT + openQuestions + SAME_USER + CHECKED_TERMS);
    }

    @Test
    void namesTheSettingThatWouldLetTheCoreFindWindowsPowerShellWhenItFindsNone() throws IOException {
        windowsSide = "powershell.exe is neither on the PATH nor at /mnt/c/Windows/System32/WindowsPowerShell/v1.0/powershell.exe;"
                + " name its place under windows.powershell in the machine profile.\n";
        int port = startStubCoreAnswering(200);

        int exitCode = edi("health");

        assertThat(exitCode).isZero();
        assertThat(out).hasToString("EDI core is up on 127.0.0.1:" + port + ".\n" + LIVE_WAIT + NO_QUESTION + SAME_USER + CHECKED_TERMS + windowsSide);
    }

    @Test
    void saysSoWhenNoBrowserStartsForTheWorkersAndStaysHealthy() throws IOException {
        workersBrowser = "The browser the workers open pages in, /opt/chrome/chrome, does not start: libnspr4.so is missing.\n";
        int port = startStubCoreAnswering(200);

        int exitCode = edi("health");

        assertThat(exitCode).isZero();
        assertThat(out).hasToString("EDI core is up on 127.0.0.1:" + port + ".\n" + LIVE_WAIT + NO_QUESTION + SAME_USER + workersBrowser + CHECKED_TERMS);
    }

    @Test
    void saysSoWhenTheDispatchRulesNameNoRouteForUrgentWorkAndStaysHealthy() throws IOException {
        urgentRoute = "The dispatch rules name no route for urgent work, so an urgent item runs on the model any other item would.\n";
        int port = startStubCoreAnswering(200);

        int exitCode = edi("health");

        assertThat(exitCode).isZero();
        assertThat(err.toString()).isEmpty();
        assertThat(out).hasToString("EDI core is up on 127.0.0.1:" + port + ".\n" + LIVE_WAIT + NO_QUESTION + SAME_USER + CHECKED_TERMS + urgentRoute);
    }

    @Test
    void saysSoWhenWorkIsInFlightAndNoWaitIsLive() throws IOException {
        primaryWait = MISSING_WAIT;
        int port = startStubCoreAnswering(200);

        int exitCode = edi("health");

        assertThat(exitCode).isZero();
        assertThat(out).hasToString("EDI core is up on 127.0.0.1:" + port + ".\n" + MISSING_WAIT + NO_QUESTION + SAME_USER + CHECKED_TERMS);
    }

    @Test
    void namesWhyItCannotAskAboutTheWaitOfAHealthyCore() throws IOException {
        int port = startStubCoreAnswering(200);
        Files.delete(home.resolve("state/core.token"));

        int exitCode = edi("health");

        assertThat(exitCode).isZero();
        assertThat(out).hasToString("EDI core is up on 127.0.0.1:" + port + ".\n");
        assertThat(err).hasToString("Cannot ask whether the primary's edi wait is live: EDI core is not running: "
                + home.resolve("state/core.token") + " holds no token.\n");
    }

    @Test
    void reportsACoreThatAnswersUnhealthy() throws IOException {
        int port = startStubCoreAnswering(503);

        int exitCode = edi("health");

        assertThat(exitCode).isOne();
        assertThat(err).hasToString("EDI core on 127.0.0.1:" + port + " reports that it is not healthy.\n");
    }

    @Test
    void reportsACoreThatRecordedAPortButDoesNotAnswer() throws IOException {
        int port = aPortNobodyListensOn();
        recordCorePort(port);

        int exitCode = edi("health");

        assertThat(exitCode).isOne();
        assertThat(err).hasToString("EDI core is not answering on 127.0.0.1:" + port + ".\n");
    }

    @Test
    void reportsACoreThatNeverRecordedAPort() {
        int exitCode = edi("health");

        assertThat(exitCode).isOne();
        assertThat(err).hasToString("EDI core is not running: " + home.resolve("state/core.port") + " records no port.\n");
    }

    @Test
    void reportsACoreThatHasNotFinishedRecordingItsPort() throws IOException {
        Files.createDirectories(home.resolve("state"));
        Files.writeString(home.resolve("state/core.port"), "");

        int exitCode = edi("health");

        assertThat(exitCode).isOne();
        assertThat(err).hasToString("EDI core is not running: " + home.resolve("state/core.port") + " records no port.\n");
    }

    @Test
    void namesTheVersionItWasBuiltAs() {
        int exitCode = edi("--version");

        assertThat(exitCode).isZero();
        assertThat(out.toString()).matches("edi \\d+\\.\\d+\\.\\d+\\n");
    }

    @Test
    void asksForACommandWhenNoneIsNamed() {
        int exitCode = edi();

        assertThat(exitCode).isEqualTo(2);
        assertThat(err.toString()).startsWith("Name a command; edi --help lists them.");
    }

    private int edi(String... arguments) {
        return new CommandLine(new Edi(Map.of("EDI_HOME", home.toString()), InputStream.nullInputStream()))
                .setOut(new PrintWriter(out, true))
                .setErr(new PrintWriter(err, true))
                .execute(arguments);
    }

    @Test
    void addsTheCoresOwnHealthOverTheLastWeekAndWritesOutItsFlightRecording() throws IOException {
        int port = startStubCoreAnswering(200);

        int exitCode = edi("health", "--metrics", "--dump-recording");

        assertThat(exitCode).isZero();
        assertThat(out).hasToString("EDI core is up on 127.0.0.1:" + port + ".\n" + LIVE_WAIT + NO_QUESTION + SAME_USER + CHECKED_TERMS + MEASURED + DUMPED);
        assertThat(asked).containsExactly("GET /api/telemetry", "POST /api/telemetry/recordings");
    }

    private int startStubCoreAnswering(int status) throws IOException {
        core = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        core.createContext("/api/health", exchange -> {
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        core.createContext("/api/primary/wait", exchange -> {
            byte[] body = primaryWait.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        core.createContext("/api/workers/questions", exchange -> {
            byte[] body = openQuestions.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        core.createContext("/api/workers/user", exchange -> {
            byte[] body = SAME_USER.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        core.createContext("/api/workers/browser", exchange -> {
            byte[] body = workersBrowser.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length == 0 ? -1 : body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        core.createContext("/api/publish-checks/terms", exchange -> {
            byte[] body = CHECKED_TERMS.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        core.createContext("/api/dispatch-rules/urgent-route", exchange -> {
            byte[] body = urgentRoute.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length == 0 ? -1 : body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        core.createContext("/api/windows", exchange -> {
            byte[] body = windowsSide.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length == 0 ? -1 : body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        core.createContext("/api/telemetry", exchange -> {
            asked.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            byte[] body = (exchange.getRequestMethod().equals("POST") ? DUMPED : MEASURED).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(exchange.getRequestMethod().equals("POST") ? 201 : 200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        core.start();
        recordCorePort(core.getAddress().getPort());
        Files.writeString(home.resolve("state/core.token"), "home-token");
        return core.getAddress().getPort();
    }

    private void recordCoreProcessStartedIn(Path directory) throws IOException {
        coreProcess = processes.register(new ProcessBuilder("cat").directory(directory.toFile()).start());
        Files.writeString(home.resolve("state/core.pid"), coreProcess.pid() + "\n");
    }

    private void recordCorePort(int port) throws IOException {
        Files.createDirectories(home.resolve("state"));
        Files.writeString(home.resolve("state/core.port"), Integer.toString(port));
    }

    private static int aPortNobodyListensOn() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        }
    }
}
