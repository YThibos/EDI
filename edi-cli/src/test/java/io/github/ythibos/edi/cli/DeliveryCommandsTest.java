package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import picocli.CommandLine;

@Tag("adapter")
class DeliveryCommandsTest {

    @TempDir
    private Path home;

    private StubCore core;
    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();
    private final Map<String, String> environment = new HashMap<>();

    @BeforeEach
    void startTheStubCore() throws IOException {
        core = StubCore.recordedIn(home);
        environment.put("EDI_HOME", home.toString());
    }

    @AfterEach
    void stopTheStubCore() {
        core.close();
    }

    @Test
    void deliversATasksDraftAndCleansUpATask() {
        core.answering(200, "Opened the draft.\n");

        assertThat(edi("deliver", "fit-lamp")).isZero();
        assertThat(core.received().target()).isEqualTo("/api/tasks/fit-lamp/deliver");
        assertThat(out).hasToString("Opened the draft.\n");

        edi("cleanup", "D58");
        assertThat(core.received().target()).isEqualTo("/api/tasks/D58/cleanup");
        assertThat(core.received().method()).isEqualTo("POST");
    }

    @Test
    void asksTheCoreToPushTheBranchOfTheCallingWorkersCopy() {
        core.answering(200, "Pushed.\n");

        assertThat(edi("push")).isZero();

        assertThat(core.received().method()).isEqualTo("POST");
        assertThat(core.received().target()).isEqualTo("/api/pushes");
        assertThat(out).hasToString("Pushed.\n");
    }

    @ParameterizedTest
    @CsvSource({"issue 3, /api/forge/issues/3", "request 7, /api/forge/requests/7", "failed-log, /api/forge/failed-log"})
    void readsTheForgeThroughTheCore(String read, String endpoint) {
        core.answering(200, "As the forge shows it.\n");

        assertThat(edi(("forge " + read).split(" "))).isZero();

        assertThat(core.received().method()).isEqualTo("GET");
        assertThat(core.received().target()).isEqualTo(endpoint);
        assertThat(out).hasToString("As the forge shows it.\n");
    }

    @Test
    void tellsTheCoreWhatTheCaptainMergedByTaskOrByUrl() {
        core.answering(200, "Recorded the merge.\n");

        edi("merged", "https://github.com/example-owner/harness/pull/7");

        assertThat(core.received().target()).isEqualTo("/api/merged");
        assertThat(core.received().body()).isEqualTo("{\"reference\":\"https://github.com/example-owner/harness/pull/7\"}");
    }

    @Test
    void ticksAStepAfterTheMergeNamingTheTaskTheStepAndTheCaptainsCitedMessage() {
        core.answering(200, "Closed step 2.\n");

        assertThat(edi("tick", "step:fit-lamp:2", "--message", "5")).isZero();

        assertThat(core.received().method()).isEqualTo("POST");
        assertThat(core.received().target()).isEqualTo("/api/calls/step%3Afit-lamp%3A2/tick");
        assertThat(core.received().body()).isEqualTo("{\"message\":5}");
        assertThat(out).hasToString("Closed step 2.\n");
    }

    @Test
    void refusesToTickAStepWithoutTheCaptainsCitedWords() {
        assertThat(edi("tick", "step:fit-lamp:2")).isNotZero();
        assertThat(err.toString()).contains("Cite the captain's words");
    }

    @Test
    void ticksAStepOnACheckWithTheCommandItsAnswerAndTheVerdict() {
        core.answering(200, "Ticked step:fit-lamp:2 on your check.\n");

        assertThat(edi("step", "checked", "step:fit-lamp:2", "--command", "gateway health", "--answer", "it runs", "--verdict", "passed")).isZero();

        assertThat(core.received().target()).isEqualTo("/api/calls/step%3Afit-lamp%3A2/checked");
        assertThat(core.received().body()).isEqualTo("{\"command\":\"gateway health\",\"answer\":\"it runs\",\"verdict\":\"passed\"}");
    }

    @Test
    void refusesToTickAStepOnACheckThatLacksItsCommandItsAnswerOrItsVerdict() {
        assertThat(edi("step", "checked", "step:fit-lamp:2", "--answer", "it runs", "--verdict", "passed")).isNotZero();
        assertThat(edi("step", "checked", "step:fit-lamp:2", "--command", "gateway health", "--verdict", "passed")).isNotZero();
        assertThat(edi("step", "checked", "step:fit-lamp:2", "--command", "gateway health", "--answer", "it runs")).isNotZero();
        assertThat(err.toString()).contains("Missing required option: '--command=COMMAND'", "Missing required option: '--answer=TEXT'",
                "Missing required option: '--verdict=VERDICT'");
    }

    @Test
    void saysWhyAStepCouldNotBeChecked() {
        core.answering(200, "step:fit-lamp:2 stays on the captain's list.\n");

        assertThat(edi("step", "not-checked", "step:fit-lamp:2", "--because", "The quay is behind his sign-in.")).isZero();

        assertThat(core.received().target()).isEqualTo("/api/calls/step%3Afit-lamp%3A2/not-checked");
        assertThat(core.received().body()).isEqualTo("{\"because\":\"The quay is behind his sign-in.\"}");
    }

    @Test
    void showsACleanUpRefusalAndExitsWithAFailure() {
        core.answering(409, "fit-lamp is not cleaned up, because its work is not landed: lamp.txt is not committed.\n");

        assertThat(edi("cleanup", "fit-lamp")).isNotZero();
        assertThat(err.toString()).contains("lamp.txt is not committed");
    }

    @Test
    void namesThePushTargetForThePublishCheckAndADeliveryModeForANewTask() {
        core.answering(200, "ok\n");

        edi("publish-check", "--range", "origin/main..HEAD", "--remote-url", "https://github.com/example-owner/harness.git");
        assertThat(core.received().body()).endsWith("\"range\":\"origin/main..HEAD\",\"remoteUrl\":\"https://github.com/example-owner/harness.git\"}");

        edi("task", "add", "--kind", "ship", "--project", "harness", "--title", "Fit the lamp", "--delivery", "local-apply");
        assertThat(core.received().body()).contains("\"delivery\":\"local-apply\"");
    }

    @Test
    void leavesTheExcludedRevisionsOutOfThePublishCheck() {
        core.answering(200, "ok\n");

        edi("publish-check", "--range", "origin/main..HEAD", "--excluding=abc1234", "--excluding", "origin/feature/HRN-3");

        assertThat(core.received().body()).endsWith("\"range\":\"origin/main..HEAD\",\"excluding\":[\"abc1234\",\"origin/feature/HRN-3\"]}");
    }

    private int edi(String... arguments) {
        return new CommandLine(new Edi(Map.copyOf(environment), new ByteArrayInputStream("".getBytes(StandardCharsets.UTF_8))))
                .setOut(new PrintWriter(out, true))
                .setErr(new PrintWriter(err, true))
                .execute(arguments);
    }
}
