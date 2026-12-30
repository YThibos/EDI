package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestProcesses;
import jdk.jfr.consumer.RecordingFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Isolated
@DisplayName("AT-44 the native core starts on a fresh store, answers its health and passes the command's contract")
class NativeSmokeIT {

    private static final RoundTripBudget ROUND_TRIP_BUDGET = new RoundTripBudget(200);
    private static final RoundTripBudget PROOF_BUDGET = new RoundTripBudget(50);
    private static final Duration MACHINE_SLOWDOWN = Duration.ofMillis(60);
    private static final JsonMapper JSON = new JsonMapper();
    private static final Pattern ADDED_TASK_ID = Pattern.compile("\"added\":\\{\"id\":\"([^\"]+)\"");
    private static final String REGISTRY = """
            projects:
              - name: harness
                tracker: { kind: edi, projectKey: HRN }
                base: main
                delivery: local-branch
                captainCheckout: %s
              - name: beacon
                tracker: { kind: edi, projectKey: BCN }
                base: main
                validation: edi
            """;
    private static final String PIPELINE_RUN = """
            insert into pipeline_run (run_id, task_id, status, seen_at, observed_at)
            values ('native-run', 'native-pipeline', 'completed', '2026-12-30T09:00:00Z', '2026-12-30T09:00:00Z')""";
    private static final String VALIDATION = """
            insert into validation (id, task_id, head_commit, target_branch, base_commit, intent, role, outcome, started_at)
            values (4770, 'native-validation', 'feedface', 'main', 'cafebabe', 'Fit the native lamp.', 'record', 'failed', '2026-12-30T09:00:00Z')""";
    private static final String MACHINE_PROFILE = """
            workers:
              models:
                - id: claude-opus-5-5
                - id: claude-sonnet-5-5
                - id: claude-haiku-5-5
                  ignoresEffort: true
            claude:
              logins:
                default: { configDirectory: %s }
            speech:
              device: cuda
            exchange:
              clone: %s
              ownBranch: laptop
            """;
    private static final String FIRST_RUN_FINISHED = "{\"hasCompletedOnboarding\": true}";
    private static final String STUB_SPEC = """
            stub-run: edi status working -- the stub worker started
            stub-run: printf '{"cwd":"%s","context_window":{"used_percentage":84}}' "$PWD" | edi statusline
            stub-run: printf 'stub\\n' > stub.txt && git add stub.txt && git -c user.name=Stub -c user.email=stub@example.org commit -q -m 'HRN-7 Add the stub file'
            stub-run: pkill -f a-pattern-the-guard-refuses
            stub-run: printf '## Added beyond the item\\n\\nNothing.\\n' > ../../../tasks/native-worker/report.md
            stub-run: edi status done -- the stub worker finished
            """;
    private static final String WORKER_SOCKET = "edi-smoke-" + UUID.randomUUID();

    @RegisterExtension
    private static final TestProcesses processes = new TestProcesses();

    @TempDir
    private static Path home;

    private static Process core;
    private static int port;

    @BeforeAll
    static void startTheNativeCore() throws Exception {
        Files.createDirectories(home.resolve("config"));
        Files.writeString(home.resolve("config/projects.yaml"), REGISTRY.formatted(home.resolve("checkouts/harness")));
        Files.writeString(home.resolve("config/machine.yaml"), MACHINE_PROFILE.formatted(claudeLogin(), home.resolve("exchange")));
        Files.writeString(claudeLogin().resolve(".claude.json"), FIRST_RUN_FINISHED);
        Files.copy(Path.of(System.getProperty("edi.repository.root"), "examples/edi-home/config/dispatch-rules.json"),
                home.resolve("config/dispatch-rules.json"));
        cloneAProjectInto(home.resolve("projects/harness"));
        git(home, "clone", "--quiet", home.resolve("upstream/harness").toString(), home.resolve("projects/beacon").toString());
        cloneAnExchangeInto(home.resolve("exchange"));
        git(home, "clone", "--quiet", home.resolve("upstream/harness").toString(), home.resolve("checkouts/harness").toString());
        ProcessBuilder launch = new ProcessBuilder(binary("edi.core.binary").toString(),
                "--edi.workers.socket=" + WORKER_SOCKET,
                "--edi.workers.claude-code=" + stubClaudeCode(),
                "--edi.workers.mise=" + stubMise(),
                "--edi.pipeline.home=" + pipelineHome(),
                "--edi.console.browser=" + stubBrowser(),
                "--edi.console.windows-directory=" + home)
                .directory(home.resolve("checkouts/harness").toFile())
                .redirectErrorStream(true)
                .redirectOutput(home.resolve("core.log").toFile());
        launch.environment().keySet().removeIf(variable -> variable.startsWith("GIT_CONFIG_") || variable.startsWith("TMUX") || variable.startsWith("EDI_")
                || variable.startsWith("CLAUDE"));
        launch.environment().put("PATH", binary("edi.cli.binary").getParent() + ":" + launch.environment().get("PATH"));
        launch.environment().put("EDI_HOME", home.toString());
        launch.environment().put("EDI_WORKERS_DIRECTORY", home.resolve("workers").toString());
        launch.environment().put("SERVER_PORT", "0");
        core = processes.register(launch.start());
        port = awaitRecordedAddress(home.resolve("state/core.port")).port();
    }

    @AfterAll
    static void stopTheNativeCore() throws Exception {
        stopTheWorkerServer();
        if (core == null) {
            return;
        }
        core.destroy();
        if (!core.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            core.descendants().forEach(ProcessHandle::destroyForcibly);
            core.destroyForcibly();
        }
    }

    @Test
    void refusesARunWithoutItsHomeBeforeItReachesAnyCore() throws Exception {
        Path userHome = Files.createDirectories(home.resolve("user-home"));
        Files.createDirectories(userHome.resolve(".edi/state"));
        Files.copy(home.resolve("state/core.port"), userHome.resolve(".edi/state/core.port"));
        Files.copy(home.resolve("state/core.token"), userHome.resolve(".edi/state/core.token"));
        Path isolatedCopy = Files.createDirectories(userHome.resolve(".edi-work/copies/harness/made-up-task"));
        Files.createSymbolicLink(Files.createDirectories(userHome.resolve(".edi/data")).resolve("tasks"),
                Files.createDirectories(userHome.resolve(".edi-work/tasks")));
        String tasksBefore = edi("", "task", "list").output();

        CommandRun refused = ediWithoutItsHome(isolatedCopy, userHome, "task", "add", "--kind", "captain", "--title", "A made-up task");

        assertThat(refused.exitCode()).isEqualTo(1);
        assertThat(refused.output()).startsWith("edi refuses to fall back to the default EDI home " + userHome.resolve(".edi")
                + ": it runs inside a worker's isolated copy, " + isolatedCopy).contains("Set EDI_HOME to a throwaway home this run created.");
        assertThat(edi("", "task", "list").output()).isEqualTo(tasksBefore);
    }

    @Test
    void theCoreAnswersItsHealthOnTheApiPath() throws Exception {
        HttpResponse<String> health = get("/api/health");

        assertThat(health.statusCode()).isEqualTo(200);
        assertThat(health.body()).contains("\"status\":\"UP\"");
    }

    @Test
    void theCoreMeasuresItsOwnHealthAndWritesOutItsFlightRecording() throws Exception {
        edi("", "backlog");

        HttpResponse<String> meters = send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/metrics/edi.store.transaction"))
                .header("Authorization", "Bearer " + Files.readString(home.resolve("state/core.token")).strip()));
        CommandRun health = edi("", "health", "--metrics", "--dump-recording");

        assertThat(meters.statusCode()).isEqualTo(200);
        assertThat(meters.body()).contains("\"name\":\"edi.store.transaction\"", "\"statistic\":\"COUNT\"");
        assertThat(health.exitCode()).as(health.output()).isZero();
        assertThat(health.output()).contains("The core's health since ", "\n  store transaction ", "\nMemory in use: ", "\nFlight recording: running, ",
                "\nThe flight recording is written to " + home.resolve("data/recordings/core-"));
        try (Stream<Path> recordings = Files.list(home.resolve("data/recordings"))) {
            assertThat(recordings.toList()).singleElement().satisfies(recording -> assertThat(RecordingFile.readAllEvents(recording))
                    .isNotEmpty()
                    .extracting(event -> event.getEventType().getName())
                    .isSubsetOf("jdk.ExecutionSample", "jdk.GarbageCollection", "jdk.GCHeapSummary", "jdk.CPULoad", "jdk.ThreadCPULoad",
                            "jdk.JavaMonitorEnter", "jdk.ThreadPark", "jdk.VirtualThreadPinned", "jdk.ObjectAllocationSample"));
        }
    }

    @Test
    void theCoreStartedInAProjectsCheckoutWorksInItsHome() throws Exception {
        Path workingDirectory = Files.readSymbolicLink(Path.of("/proc", Long.toString(core.pid()), "cwd"));

        assertThat(workingDirectory).isEqualTo(home.toRealPath());
    }

    @Test
    void theCoreKeepsAFreshStoreInItsHome() {
        assertThat(home.resolve("data/edi.db")).isRegularFile().isNotEmptyFile();
    }

    @Test
    void theCoreSaysWhetherItCanStartOnAHomeWithoutStarting() throws Exception {
        ProcessBuilder check = new ProcessBuilder(binary("edi.core.binary").toString(), "check-start").redirectErrorStream(true);
        check.environment().put("EDI_HOME", home.toString());
        check.environment().put("EDI_WORKERS_DIRECTORY", home.resolve("workers").toString());
        CommandRun ready = run(check, "");
        Path leftBehind = Files.createDirectories(home.resolve("worktrees/harness/left-behind"));
        edi("", "task", "add", "--kind", "ship", "--project", "harness", "--id", "left-behind", "--title", "A copy in the old place", "--key", "HRN-91");
        CommandRun refused = run(check, "");
        Files.delete(leftBehind);

        assertThat(ready.exitCode()).as(ready.output()).isZero();
        assertThat(refused.exitCode()).isOne();
        assertThat(refused.output()).contains("these open tasks still have a copy in another place: left-behind in " + leftBehind);
    }

    @Test
    void theCoreServesTheConsole() throws Exception {
        HttpResponse<String> console = get("/");

        assertThat(console.statusCode()).isEqualTo(200);
        assertThat(console.body()).contains("<app-root></app-root>");
    }

    @Test
    void theCommandOpensTheConsoleThroughALinkThatSignsInOnce() throws Exception {
        CommandRun opened = edi("", "console");
        HttpResponse<String> signedIn = signedInThroughTheLinkHandedToTheBrowser();
        String cookie = cookieOf(signedIn);

        assertThat(opened.output()).isEqualTo("EDI console: http://127.0.0.1:" + port + "/ is open in your browser.\n");
        assertThat(Files.readString(home.resolve("opened-in-the-browser"))).startsWith("/c start http://127.0.0.1:" + port + "/hand-off/");
        assertThat(signedIn.statusCode()).isEqualTo(204);
        assertThat(send(withTheCookie("/api/sitrep", cookie).header("Accept", "application/json").GET()).body()).contains("\"schema\":\"edi-sitrep.v1\"");
        assertThat(get("/login").body()).contains("<app-root></app-root>");
        assertThat(openingLinesOfTheStream(cookie)).contains(":EDI fleet stream");
    }

    @Test
    void theCommandReportsTheCoreHealthyAndThePrimarysLiveWakeStreamUntilItDies() throws Exception {
        Map<String, String> primary = Map.of("CLAUDE_CODE_SESSION_ID", UUID.randomUUID().toString());
        String session = "{\"session_id\":\"" + primary.get("CLAUDE_CODE_SESSION_ID") + "\"";
        ediIn(Path.of(""), primary, session + "}", "hook", "session-start");
        ediIn(Path.of(""), primary, session + ",\"prompt\":\"How is the native lamp?\"}", "hook", "user-prompt-submit");
        Process stream = followedIn(primary);

        CommandRun live = awaitOutput(List.of("health"), "The wake stream is live");
        CommandRun second = ediIn(Path.of(""), primary, "", "wait", "--follow");
        stream.destroy();
        TestProcesses.awaitExit(stream.toHandle());
        CommandRun afterItDied = edi("", "health");

        assertThat(live.exitCode()).isZero();
        assertThat(live.output()).startsWith("EDI core is up on 127.0.0.1:" + port + ".\n" + "The wake stream is live: edi wait --follow has run since ");
        assertThat(second.exitCode()).isOne();
        assertThat(second.output()).startsWith("The wake stream ended: edi wait is refused: the primary's wake stream is already live as edi wait --follow"
                + " in process " + stream.pid());
        assertThat(afterItDied.output()).contains("\nNo edi wait is live");
    }

    @Test
    void theCommandRefusesAWakeStreamWhoseStandardOutputIsClosed() throws Exception {
        Map<String, String> primary = Map.of("CLAUDE_CODE_SESSION_ID", UUID.randomUUID().toString());

        CommandRun closed = commandIn(Path.of("/bin/sh"), Path.of(""), primary, "", "-c", "exec \"$0\" wait --follow >&-",
                binary("edi.cli.binary").toString());

        assertThat(closed.exitCode()).isOne();
        assertThat(closed.output()).startsWith("edi wait refuses to start: its standard output is closed");
    }

    @Test
    void theCommandNamesItsVersion() throws Exception {
        CommandRun version = edi("", "--version");

        assertThat(version.exitCode()).isZero();
        assertThat(version.output()).matches("edi \\d+\\.\\d+\\.\\d+\\n");
    }

    @Test
    void theCommandKeepsTheBacklog() throws Exception {
        CommandRun added = edi("", "task", "add", "--kind", "ship", "--project", "harness", "--title", "Native lantern", "--key", "HRN-3");
        CommandRun backlog = edi("", "backlog");
        CommandRun shown = edi("", "task", "show", "native-lantern", "--json");

        assertThat(added.output()).isEqualTo("Queued native-lantern on HRN-3.\n");
        assertThat(backlog.output()).contains("native-lantern", "Native lantern");
        assertThat(shown.output()).contains("\"workKey\":\"HRN-3\"", "\"stage\":\"queued\"");
    }

    @Test
    void theCommandEntersAPlanAndShowsItsSlicesWithTheirWaits() throws Exception {
        CommandRun added = edi("""
                {"key":"HRN-60","title":"Native harbour","project":"harness","report":"report.md","decision":"D1","capacity":1,"slices":[
                  {"number":1,"title":"Native quay","category":"implementation","key":"HRN-61"},
                  {"number":2,"title":"Native crane","category":"implementation","key":"HRN-62"}]}""", "plan", "add", "--from", "-");
        CommandRun shown = edi("", "plan", "show", "HRN-60");
        CommandRun asJson = edi("", "plan", "show", "HRN-60", "--json");

        assertThat(added.output()).startsWith("Planned HRN-60: queued 2 slices, native-quay, native-crane;");
        assertThat(shown.output()).contains("  1  native-quay   HRN-61  queued  none            eligible\n",
                "  2  native-crane  HRN-62  queued  after 1 merged\n");
        assertThat(asJson.output()).contains("\"awaits\":\"after 1 merged\"", "\"awaited\":\"merged\"", "\"stage\":\"queued\"");
    }

    @Test
    void theCommandAnswersAChangeInJson() throws Exception {
        CommandRun added = edi("", "task", "add", "--kind", "ship", "--project", "harness", "--title", "Native beacon", "--key", "HRN-4", "--json");
        Matcher addedTask = ADDED_TASK_ID.matcher(added.output());

        assertThat(added.exitCode()).isZero();
        assertThat(addedTask.find()).as(added.output()).isTrue();
        assertThat(edi("", "task", "show", addedTask.group(1), "--json").output()).contains("\"workKey\":\"HRN-4\"", "\"title\":\"Native beacon\"");
    }

    @Test
    void theCommandShowsInJsonATasksRunOfRecordOfEachKind() throws Exception {
        edi("", "task", "add", "--kind", "ship", "--project", "harness", "--id", "native-pipeline", "--title", "Native pipeline", "--key", "HRN-8");
        edi("", "task", "add", "--kind", "ship", "--project", "beacon", "--id", "native-validation", "--title", "Native validation", "--key", "BCN-1");
        JsonNode beforeItsValidation = runOfRecordOf("native-validation");
        recordInTheStore(PIPELINE_RUN, VALIDATION);
        JsonNode pipelineRun = runOfRecordOf("native-pipeline");
        JsonNode validation = runOfRecordOf("native-validation");

        assertThat(beforeItsValidation.path("task").asString()).isEqualTo("native-validation");
        assertThat(pipelineRun.path("id").asString()).isEqualTo("native-run");
        assertThat(pipelineRun.path("status").asString()).isEqualTo("completed");
        assertThat(validation.path("head").asString()).isEqualTo("feedface");
        assertThat(validation.path("target").asString()).isEqualTo("main");
    }

    @Test
    void theCommandShowsInJsonAnExchangeWithNoUnreadMessage() throws Exception {
        CommandRun shown = edi("", "exchange", "--json");

        assertThat(shown.exitCode()).as(shown.output()).isZero();
        JsonNode unread = JSON.readTree(shown.output());
        assertThat(unread.path("own").toString()).contains("laptop");
        assertThat(unread.path("messages").isArray()).isTrue();
        assertThat(unread.path("messages")).isEmpty();
    }

    @Test
    void theCommandRaisesAndAnswersADecision() throws Exception {
        edi("", "task", "add", "--kind", "captain", "--id", "native-choice", "--title", "Choose natively");
        CommandRun raised = edi("{\"title\":\"Which?\",\"context\":\"\",\"options\":[{\"key\":\"A\",\"text\":\"This\"}],\"recommend\":{\"key\":\"A\",\"why\":\"only one\"}}",
                "decision", "raise", "native-choice", "--card", "-");
        String number = raised.output().strip();
        Map<String, String> primary = Map.of("CLAUDE_CODE_SESSION_ID", UUID.randomUUID().toString());
        ediIn(Path.of(""), primary, "{\"session_id\":\"" + primary.get("CLAUDE_CODE_SESSION_ID") + "\"}", "hook", "session-start");
        ediIn(Path.of(""), primary, "{\"session_id\":\"" + primary.get("CLAUDE_CODE_SESSION_ID") + "\",\"prompt\":\"" + number + " A\"}",
                "hook", "user-prompt-submit");
        CommandRun answered = ediIn(Path.of(""), primary, "", "decision", "answer", number, "--option", "A", "--text", number + " A");

        assertThat(number).matches("D\\d+");
        assertThat(answered.output()).isEqualTo("Recorded the answer to " + number + " (option A); native-choice is done.\n");
        assertThat(edi("", "decision", "list", "--open").output()).doesNotContain(number + "  native-choice");
    }

    @Test
    void theCommandChecksTheMemoryAndFollowsThePresence() throws Exception {
        CommandRun memory = edi("", "memory", "check");
        CommandRun quiet = edi("", "presence", "quiet");
        CommandRun shown = edi("", "presence", "--json");
        CommandRun present = edi("", "presence", "present");

        assertThat(memory.exitCode()).isZero();
        assertThat(memory.output()).contains("Startup memory: 0 of 18000 tokens", "The memory check passes.");
        assertThat(quiet.output()).startsWith("Presence: quiet since ").endsWith(", on request.\n");
        assertThat(shown.output()).contains("\"mode\":\"quiet\"", "\"cause\":\"captain\"");
        assertThat(present.output()).isEqualTo("Presence: present.\n");
    }

    @Test
    void theCommandNamesEachSpeechFileThatIsDamagedOrMissingForTheProfilesDevice() throws Exception {
        Files.createDirectories(home.resolve("speech/kokoro"));
        Files.writeString(home.resolve("speech/kokoro/voices-v1.0.bin"), "voices");
        Files.writeString(home.resolve("speech/kokoro/SHA256SUMS"), "0".repeat(64) + "  voices-v1.0.bin\n" + "0".repeat(64) + "  kokoro-v1.0.onnx\n");

        CommandRun check = edi("", "speech", "check");

        assertThat(check.exitCode()).isOne();
        assertThat(check.output()).contains("Speech files in " + home.resolve("speech") + ", for device cuda:\n",
                "  Kokoro model and voices: damaged kokoro/voices-v1.0.bin; missing kokoro/kokoro-v1.0.onnx.\n",
                "  NVIDIA libraries for the graphics card: not installed.\n", "Speech is not ready yet.\n");
    }

    @Test
    void theCommandChangesAndKeepsThePersonality() throws Exception {
        CommandRun changed = edi("", "personality", "humour", "2", "formality", "5");
        CommandRun shown = edi("", "personality");
        CommandRun refused = edi("", "personality", "humour", "6");

        assertThat(changed.output()).startsWith("Personality: you speak at these levels;").contains("\nBad news is ", "\n| humour | 2 | ", "\n| formality | 5 | ");
        assertThat(shown.output()).isEqualTo(changed.output());
        assertThat(Files.readString(home.resolve("config/personal.yaml"))).startsWith("edi-personality:\n  humour: 2\n  formality: 5\n");
        assertThat(refused.exitCode()).isNotZero();
        assertThat(refused.output()).contains("A personality level runs from 1 to 5, not 6.");
    }

    @Test
    void theCommandKeepsAndForgetsAnExampleOfTheCaptains() throws Exception {
        CommandRun kept = edi("", "personality", "example", "add", "--said", "Bet the lamp blew because of me ;)", "--fit", "Only if you wired it.",
                "--trait", "humour");
        CommandRun listed = edi("", "personality", "example", "list");
        CommandRun forgotten = edi("", "personality", "example", "forget", "1");

        assertThat(kept.output()).isEqualTo("Kept as a humour example, 1 of 20.\n");
        assertThat(listed.output()).startsWith("The captain's examples (1)\n1. humour, teasing, kept on ");
        assertThat(forgotten.output()).isEqualTo("Forgot example 1, \"Bet the lamp blew because of me ;)\": humour 0 of 20.\n");
    }

    @Test
    void theCommandPromotesAScoutOnlyOnTheCaptainsWord() throws Exception {
        edi("", "task", "add", "--kind", "scout", "--id", "native-survey", "--project", "harness", "--title", "Survey natively", "--key", "HRN-9");
        Map<String, String> primary = Map.of("CLAUDE_CODE_SESSION_ID", UUID.randomUUID().toString());
        ediIn(Path.of(""), primary, "{\"session_id\":\"" + primary.get("CLAUDE_CODE_SESSION_ID") + "\"}", "hook", "session-start");
        ediIn(Path.of(""), primary, "{\"session_id\":\"" + primary.get("CLAUDE_CODE_SESSION_ID") + "\",\"prompt\":\"Ship the native survey.\"}",
                "hook", "user-prompt-submit");

        CommandRun refused = ediIn(Path.of(""), primary, "", "task", "promote", "native-survey");
        CommandRun heard = ediIn(Path.of(""), primary, "", "captain", "said", "--task", "native-survey", "--message", "1");
        CommandRun promoted = ediIn(Path.of(""), primary, "", "task", "promote", "native-survey", "--title", "Ship natively");
        ediIn(Path.of(""), primary, "{\"session_id\":\"" + primary.get("CLAUDE_CODE_SESSION_ID") + "\",\"tool_name\":\"AskUserQuestion\","
                + "\"tool_response\":{\"answers\":{\"Drop the survey?\":\"drop native-survey\"}}}", "hook", "post-tool-use");
        CommandRun listed = ediIn(Path.of(""), primary, "", "captain", "messages");
        CommandRun listedAsJson = ediIn(Path.of(""), primary, "", "captain", "messages", "--json");

        assertThat(refused.exitCode()).isOne();
        assertThat(refused.output()).contains("you need the captain's word on native-survey in this session");
        assertThat(heard.output()).isEqualTo("Recorded the captain's word on native-survey for this session: \"Ship the native survey.\"\n");
        assertThat(promoted.output()).isEqualTo("Promoted the scout native-survey to the ship ship-natively, queued on the captain's word.\n");
        assertThat(listed.output()).startsWith("The captain's messages in this session (2)\n")
                .contains("  typed          Ship the native survey.\n", "  dialog answer  drop native-survey - to: Drop the survey?\n");
        assertThat(listedAsJson.output()).contains("\"text\":\"Ship the native survey.\"", "\"chosen\":\"drop native-survey\"");
    }

    @Test
    void theCommandCatchesTheCaptainsSparkAndSortsIt() throws Exception {
        Map<String, String> primary = Map.of("CLAUDE_CODE_SESSION_ID", UUID.randomUUID().toString());
        String session = "{\"session_id\":\"" + primary.get("CLAUDE_CODE_SESSION_ID") + "\"";
        ediIn(Path.of(""), primary, session + "}", "hook", "session-start");

        CommandRun heard = ediIn(Path.of(""), primary, session + ",\"prompt\":\"Spark: a native tide clock\"}", "hook", "user-prompt-submit");
        CommandRun listed = edi("", "spark", "list", "--json");
        CommandRun dropped = edi("", "spark", "drop", "1", "--reason", "Natively enough.");

        assertThat(heard.output()).contains("you caught it as spark 1");
        assertThat(listed.output()).contains("\"text\":\"a native tide clock\"", "\"author\":\"captain\"",
                "\"session\":\"" + primary.get("CLAUDE_CODE_SESSION_ID") + "\"");
        assertThat(dropped.output()).isEqualTo("Dropped spark 1: Natively enough.\n");
        assertThat(edi("", "spark", "list").output()).isEqualTo("Open sparks (0)\n");
    }

    @Test
    void theStopHookShowsNoReportAndTheSitrepDrawsTheOpenDecisionInAnyLocale() throws Exception {
        Map<String, String> primary = Map.of("CLAUDE_CODE_SESSION_ID", UUID.randomUUID().toString(), "LANG", "C", "LC_ALL", "C");
        String session = "{\"session_id\":\"" + primary.get("CLAUDE_CODE_SESSION_ID") + "\"";
        ediIn(Path.of(""), primary, session + "}", "hook", "session-start");
        ediIn(Path.of(""), primary, session + ",\"prompt\":\"Ask me about the lantern.\"}", "hook", "user-prompt-submit");
        edi("", "task", "add", "--kind", "captain", "--id", "native-report-call", "--title", "Choose for the report");
        String number = edi("{\"title\":\"Which lantern?\",\"options\":[{\"key\":\"A\",\"text\":\"Brass\"}],\"recommend\":{\"key\":\"A\",\"why\":\"it shines\"}}",
                "decision", "raise", "native-report-call", "--card", "-").output().strip();

        CommandRun stopped = ediIn(Path.of(""), primary, session + ",\"stop_hook_active\":false}", "hook", "stop");
        CommandRun drawn = ediIn(Path.of(""), primary, "", "sitrep");
        CommandRun sitrep = ediInTheCLocale("", "sitrep");
        CommandRun asJson = edi("", "sitrep", "--json");
        ediIn(Path.of(""), primary, session + ",\"reason\":\"prompt_input_exit\"}", "hook", "session-end");

        assertThat(stopped.exitCode()).isZero();
        assertThat(stopped.output()).isEmpty();
        assertThat(drawn.output()).startsWith("╔══ NEEDS YOUR DECISION ══ ")
                .contains("║  %-6sWhich lantern?".formatted(number), "\nAT WORK  (").doesNotContain("THIS TURN", "\nNEXT\n");
        assertThat(sitrep.output()).contains("║  %-6sWhich lantern?\n".formatted(number));
        assertThat(asJson.output()).contains("\"waiting\":{", "\"width\":{\"columns\":120}");
    }

    @Test
    void theCommandPrintsTheHeadingsOfAReplyInAnyLocale() throws Exception {
        CommandRun one = ediInTheCLocale("", "heading", "The café lamp", "--number", "4");
        CommandRun listed = ediInTheCLocale("The lamp\nThe bell\n", "heading", "--list", "-");

        assertThat(one.output()).isEqualTo("""
                ╔══════════════════════════════════════════════════════════════╗
                ║  4. THE CAFÉ LAMP                                            ║
                ╚══════════════════════════════════════════════════════════════╝
                """);
        assertThat(listed.output()).contains("║  1. THE LAMP ", "║  2. THE BELL ");
    }

    @Test
    void theCommandWritesTheStatusLineInAnyLocale() throws Exception {
        Path project = Files.createDirectories(home.resolve("statusline-project"));
        git(project, "init", "--quiet", "--initial-branch=main");
        Files.writeString(project.resolve("draft.txt"), "not yet added\n");
        String payload = """
                {"cwd":"%s","model":{"display_name":"Opus 5.5"},"effort":{"level":"high"},
                 "context_window":{"used_percentage":6,"total_input_tokens":58309,"total_output_tokens":105,
                  "current_usage":{"input_tokens":2,"cache_creation_input_tokens":33163,"cache_read_input_tokens":25144}},
                 "rate_limits":{"five_hour":{"used_percentage":28,"resets_at":4102444800}}}""".formatted(project);

        CommandRun line = ediInTheCLocale(payload, "statusline");
        edi("", "console");
        String fleet = send(withTheCookie("/api/fleet", cookieOf(signedInThroughTheLinkHandedToTheBrowser())).GET()).body();

        assertThat(line.exitCode()).isZero();
        assertThat(line.output()).contains("\u001b[38;2;95;175;175mContext:\u001b[0m \u001b[38;2;54;129;40m6%\u001b[0m");
        assertThat(line.output().replaceAll("\u001b\\[[0-9;]*m", "")).matches("Opus 5\\.5 · high -- Context: 6% -- Session tokens: 58k \\(C 25k/!C 33k\\)"
                + " -- 5-hour: 28% \\([A-Z][a-z]{2} \\d{2}:\\d{2}\\) -- Week: -- -- Branch: main\\* -- Cache: 43%\n");
        assertThat(fleet).contains("\"outdated\":false,\"fiveHour\":{\"usedPercentage\":28,\"resetsAt\":\"2100-01-01T00:00:00Z\",\"ended\":false},\"weekly\":null");
    }

    @Test
    void theCommandPlansTheMigrationOfAnOldHome() throws Exception {
        CommandRun plan = edi("", "migrate", "firstofficer", "--from", System.getProperty("edi.old.home.fixture"), "--dry-run");

        assertThat(plan.exitCode()).isZero();
        assertThat(plan.output()).contains("Tasks to import (17)", "the first new decision is D58", "For the captain (18)",
                "config/dispatch-rules.json  to replace");
    }

    @Test
    void theCommandRefusesInOnePlainSentence() throws Exception {
        CommandRun refused = edi("", "release", "no-such-task");

        assertThat(refused.exitCode()).isOne();
        assertThat(refused.output()).isEqualTo("No task is called no-such-task.\n");
    }

    @Test
    void theCommandReportsAPublishFindingAsJson() throws Exception {
        Path repository = repositoryWithAPersonalFileOn("feature/HRN-90");
        assumeTrue(answersIn(repository, "gitleaks", "version"), "gitleaks is not installed");

        CommandRun check = ediIn(repository, "", "publish-check", "--range", "main..feature/HRN-90", "--json");

        assertThat(check.exitCode()).isOne();
        assertThat(check.output()).contains("\"path\":\"personal/notes.md\"", "\"rule\":\"PERSONAL_PATH\"");
    }

    @Test
    void aStubWorkerRunsItsBriefThroughTheHooksAndTakesASteerAtItsIdlePrompt() throws Exception {
        assumeTrue(answersIn(home, "tmux", "-V"), "tmux is not installed");
        edi("Fit the stub lamp; offline verification is accepted.", "task", "add", "--kind", "ship", "--project", "harness", "--id", "native-worker",
                "--title", "Native stub worker", "--key", "HRN-7", "--body", "-");

        CommandRun dispatched = edi(STUB_SPEC, "dispatch", "native-worker", "--category", "implementation", "--spec", "-");
        workerServer().ifPresent(server -> processes.register(server.pid()));
        CommandRun done = awaitOutput(List.of("worker", "list"), "done, the worker's words: \"the stub worker finished\"");
        awaitOutput(List.of("worker", "peek", "native-worker"), "shows idle-prompt");
        edi("", "console");
        String fleet = send(withTheCookie("/api/fleet", cookieOf(signedInThroughTheLinkHandedToTheBrowser())).GET()).body();
        Path worktree = home.resolve("workers/copies/harness/native-worker");
        CommandRun steered = edi("Look at the lamp again.", "steer", "native-worker");
        CommandRun acknowledged = awaitOutput(List.of("task", "show", "native-worker"), "steer acknowledged");

        assertThat(dispatched.output()).startsWith("Dispatched native-worker to native-worker#1 (implementation, claude-sonnet-5-5 at high,"
                + " chosen by the category implementation) on feature/HRN-7");
        assertThat(home.resolve("no-mistakes/config.yaml")).content()
                .isEqualTo("agent: auto\n\nagent_args_override:\n  claude:\n    - --model\n    - claude-opus-5-5\n    - --effort\n    - high\n"
                        + "    - --settings\n    - " + home.resolve("state/pipeline/settings.json") + "\n");
        JsonNode pipelineGuard = JSON.readTree(Files.readString(home.resolve("state/pipeline/settings.json"))).path("hooks").path("PreToolUse").get(0);
        assertThat(pipelineGuard.path("matcher").asString()).isEqualTo("Bash|Monitor|Read");
        assertThat(pipelineGuard.path("hooks").get(0).path("command").asString()).isEqualTo("EDI_HOME='" + home + "' edi hook pre-tool-use");
        assertThat(done.output()).contains("native-worker#1", "done, the worker's words: \"the stub worker finished\"");
        assertThat(fleet).contains("\"worker\":\"native-worker#1\"", "\"model\":\"claude-sonnet-5-5\",\"effort\":\"high\"",
                "\"context\":{\"percentage\":84,\"high\":true}", "❯");
        assertThat(gitOutput(worktree, "log", "--format=%s", "-1")).isEqualTo("HRN-7 Add the stub file\n");
        assertThat(steered.output()).isEqualTo("Message 1 waits for native-worker#1; its idle prompt was told to run edi inbox.\n");
        assertThat(acknowledged.output()).contains("task dispatched", "worker started", "status reported", "tool call refused", "steer sent",
                "steer received", "steer acknowledged");
        assertThat(edi("", "worker", "peek", "native-worker").output()).startsWith("native-worker#1 shows idle-prompt:\n");
        assertThat(edi("", "brief", "native-worker").output()).contains("# Brief: native-worker", "stub-run: edi status done");
        assertThat(acknowledged.output()).contains("branch delivered to captain");
        assertThat(gitOutput(home.resolve("checkouts/harness"), "rev-parse", "refs/heads/feature/HRN-7")).isEqualTo(gitOutput(worktree, "rev-parse", "HEAD"));
        CommandRun cleanup = edi("", "cleanup", "native-worker");
        assertThat(cleanup.exitCode()).isOne();
        assertThat(cleanup.output()).contains("native-worker is not cleaned up, because its work is not landed", "the worker's words: \"HRN-7 Add the stub file\" is not in origin/main");
        assertThat(edi("", "rules").output()).containsPattern("\n  guard\\.signal-by-pattern +1 +1 refused +last ")
                .containsPattern("\n  cleanup\\.landed-before-discard +1 +1 refused +last ");
        assertThat(worktree).isDirectory();
        stopTheWorkerServer();
    }

    @Test
    @DisplayName("AT-39 the native CLI round trip has a p95 under 50 ms, or a p50 under twice a bare start-up, over 200 calls or 20 seconds")
    void theCommandAnswersQuickly() throws Exception {
        Path command = binary("edi.cli.binary");

        RoundTripBudget.Measurement backlog = ROUND_TRIP_BUDGET.measure(backlogThrough(command), bareStartUpOf(command));

        Files.writeString(Path.of(System.getProperty("edi.smoke.report")), """
                ## Native smoke test

                `edi backlog` against the native core, %s
                """.formatted(backlog.summary()));
        assertThat(backlog.metTheBudget()).as(backlog.summary()).isTrue();
    }

    @Test
    void theRoundTripBudgetsPaceFailsACommandThatDoesItsWorkTwice() throws Exception {
        Path command = binary("edi.cli.binary");
        Path doubled = StandInScripts.installed(home.resolve("doubled-edi"),
                "#!/bin/sh\n'%s' \"$@\" > /dev/null && exec '%s' \"$@\"\n".formatted(command, command));

        RoundTripBudget.Measurement backlog = PROOF_BUDGET.measure(backlogThrough(doubled), bareStartUpOf(command));

        assertThat(backlog.keptPaceWithTheMachine()).as(backlog.summary()).isFalse();
    }

    @Test
    void theRoundTripBudgetKeepsPaceWithAMachineSlowedDown() throws Exception {
        Path slowed = StandInScripts.installed(home.resolve("slowed-edi"),
                "#!/bin/sh\nsleep %s\nexec '%s' \"$@\"\n".formatted(MACHINE_SLOWDOWN.toMillis() / 1000.0, binary("edi.cli.binary")));

        RoundTripBudget.Measurement backlog = PROOF_BUDGET.measure(backlogThrough(slowed), bareStartUpOf(slowed));

        assertThat(backlog.keptToTheLimit()).as(backlog.summary()).isFalse();
        assertThat(backlog.metTheBudget()).as(backlog.summary()).isTrue();
    }

    private static Path claudeLogin() throws IOException {
        return Files.createDirectories(home.resolve("claude-config"));
    }

    private static Path pipelineHome() throws IOException {
        Path pipelineHome = Files.createDirectories(home.resolve("no-mistakes"));
        Files.writeString(pipelineHome.resolve("config.yaml"), "agent: auto\n");
        return pipelineHome;
    }

    private static String signInLinkHandedToTheBrowser() throws Exception {
        URI handOff = URI.create(Files.readString(home.resolve("opened-in-the-browser")).strip().split(" ")[2]);
        return send(HttpRequest.newBuilder(handOff)).headers().firstValue("Location").orElseThrow();
    }

    private static HttpResponse<String> signedInThroughTheLinkHandedToTheBrowser() throws Exception {
        String link = signInLinkHandedToTheBrowser();
        return send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/console/session"))
                .header("X-EDI-Console", "1").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"token\":\"" + link.substring(link.indexOf('#') + 1) + "\"}")));
    }

    private static String cookieOf(HttpResponse<String> signedIn) {
        return signedIn.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
    }

    private static String stubBrowser() throws IOException {
        return StandInScripts.installed(home.resolve("browser"), "#!/bin/sh\nprintf '%s\\n' \"$*\" > '" + home.resolve("opened-in-the-browser") + "'\n")
                .toString();
    }

    private static String stubClaudeCode() throws IOException {
        try (InputStream script = NativeSmokeIT.class.getResourceAsStream("/edi-test-claude")) {
            return StandInScripts.installed(home.resolve("edi-test-claude"), new String(script.readAllBytes(), StandardCharsets.UTF_8)).toString();
        }
    }

    private static String stubMise() throws IOException {
        try (InputStream script = NativeSmokeIT.class.getResourceAsStream("/edi-test-mise")) {
            return StandInScripts.installed(home.resolve("edi-test-mise"), new String(script.readAllBytes(), StandardCharsets.UTF_8)).toString();
        }
    }

    private static void cloneAProjectInto(Path clone) throws Exception {
        Path upstream = Files.createDirectories(home.resolve("upstream/harness"));
        git(upstream, "init", "--quiet", "--initial-branch=main");
        Files.writeString(upstream.resolve("README.md"), "harness\n");
        git(upstream, "add", "README.md");
        git(upstream, "commit", "--quiet", "--message", "Start harness");
        Files.createDirectories(clone.getParent());
        git(clone.getParent(), "clone", "--quiet", upstream.toString(), clone.toString());
    }

    private static void cloneAnExchangeInto(Path clone) throws Exception {
        Path upstream = Files.createDirectories(home.resolve("upstream/exchange"));
        git(upstream, "init", "--quiet", "--initial-branch=main");
        git(upstream, "commit", "--quiet", "--allow-empty", "--message", "Start the exchange");
        git(home, "clone", "--quiet", upstream.toString(), clone.toString());
    }

    private static JsonNode runOfRecordOf(String task) throws Exception {
        CommandRun shown = edi("", "task", "show", task, "--json");
        assertThat(shown.exitCode()).as(shown.output()).isZero();
        return JSON.readTree(shown.output()).path("runOfRecord");
    }

    private static void recordInTheStore(String... rows) throws Exception {
        try (Connection store = DriverManager.getConnection("jdbc:sqlite:" + home.resolve("data/edi.db")); Statement statement = store.createStatement()) {
            statement.execute("pragma busy_timeout = " + Patience.FOR_REAL_WORK.toMillis());
            for (String row : rows) {
                statement.execute(row);
            }
        }
    }

    private static Process followedIn(Map<String, String> primary) throws Exception {
        ProcessBuilder launch = new ProcessBuilder(binary("edi.cli.binary").toString(), "wait", "--follow")
                .redirectErrorStream(true)
                .redirectOutput(Files.createTempFile(home, "wake-stream-", ".out").toFile());
        launch.environment().keySet().removeIf(variable -> variable.startsWith("TMUX") || variable.startsWith("CLAUDE") || variable.startsWith("EDI_"));
        launch.environment().putAll(primary);
        launch.environment().put("EDI_HOME", home.toString());
        launch.environment().put("EDI_PRIMARY_LAUNCH_KEY", launchKey());
        return processes.register(launch.start());
    }

    private static CommandRun awaitOutput(List<String> command, String expected) throws Exception {
        long deadline = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        CommandRun run = edi("", command.toArray(String[]::new));
        while (!run.output().contains(expected) && System.nanoTime() < deadline) {
            Thread.sleep(200);
            run = edi("", command.toArray(String[]::new));
        }
        return run;
    }

    private static String gitOutput(Path repository, String... arguments) throws Exception {
        List<String> commandLine = new ArrayList<>(List.of("git"));
        commandLine.addAll(List.of(arguments));
        return run(new ProcessBuilder(commandLine).directory(repository.toFile()).redirectErrorStream(true), "").output();
    }

    private static void stopTheWorkerServer() throws Exception {
        if (answersIn(home, "tmux", "-V")) {
            workerServer().ifPresent(server -> {
                server.destroy();
                TestProcesses.awaitExit(server);
            });
            Files.deleteIfExists(Path.of(System.getenv().getOrDefault("TMUX_TMPDIR", "/tmp"),
                    "tmux-" + Files.getAttribute(Path.of("/proc/self"), "unix:uid"), WORKER_SOCKET));
        }
    }

    private static Optional<ProcessHandle> workerServer() throws Exception {
        CommandRun pid = run(new ProcessBuilder("tmux", "-L", WORKER_SOCKET, "display-message", "-p", "-t", "workers:", "#{pid}"), "");
        return pid.exitCode() == 0 ? ProcessHandle.of(Long.parseLong(pid.output().strip())) : Optional.empty();
    }

    private static Path binary(String property) {
        Path binary = Path.of(System.getProperty(property));
        assertThat(binary).as("native executable named by %s", property).isExecutable();
        return binary;
    }

    private static CoreAddress awaitRecordedAddress(Path portFile) throws IOException {
        long deadline = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        Optional<CoreAddress> recorded = CoreAddress.recordedIn(portFile);
        while (recorded.isEmpty()) {
            assertThat(core.isAlive()).as("the native core is running; its log:%n%s", log()).isTrue();
            assertThat(System.nanoTime()).as("the native core recorded its port in time").isLessThan(deadline);
            try {
                Thread.sleep(100);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted while waiting for " + portFile, interrupted);
            }
            recorded = CoreAddress.recordedIn(portFile);
        }
        return recorded.get();
    }

    private static String log() throws IOException {
        return Files.readString(home.resolve("core.log"));
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)));
    }

    private static HttpRequest.Builder withTheCookie(String path, String cookie) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).header("Cookie", cookie);
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(request.build(), BodyHandlers.ofString());
        }
    }

    private static List<String> openingLinesOfTheStream(String cookie) throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        try {
            HttpResponse<Stream<String>> stream = http.sendAsync(withTheCookie("/api/stream", cookie).header("Accept", "text/event-stream")
                    .GET().build(), BodyHandlers.ofLines()).get(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS);
            return CompletableFuture.supplyAsync(() -> stream.body().limit(2).toList()).get(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS);
        } finally {
            http.shutdownNow();
        }
    }

    private static Path repositoryWithAPersonalFileOn(String branch) throws Exception {
        Path repository = Files.createDirectories(home.resolve("workers/copies/harness/native-share"));
        git(repository, "init", "--quiet", "--initial-branch=main");
        git(repository, "commit", "--quiet", "--allow-empty", "--message", "Start");
        git(repository, "switch", "--quiet", "--create", branch);
        Files.createDirectories(repository.resolve("personal"));
        Files.writeString(repository.resolve("personal/notes.md"), "Private notes.\n");
        git(repository, "add", "personal/notes.md");
        git(repository, "commit", "--quiet", "--message", "Share the notes");
        return repository;
    }

    private static void git(Path repository, String... arguments) throws Exception {
        List<String> commandLine = new ArrayList<>(List.of("git", "-c", "user.name=Smoke", "-c", "user.email=smoke@example.org"));
        commandLine.addAll(List.of(arguments));
        ProcessBuilder launch = new ProcessBuilder(commandLine).directory(repository.toFile()).redirectErrorStream(true);
        launch.environment().put("GIT_CONFIG_GLOBAL", "/dev/null");
        launch.environment().put("GIT_CONFIG_NOSYSTEM", "1");
        assertThat(run(launch, "").exitCode()).as("git %s", String.join(" ", arguments)).isZero();
    }

    private static boolean answersIn(Path directory, String... versionCommand) {
        try {
            return run(new ProcessBuilder(versionCommand).directory(directory.toFile()).redirectErrorStream(true), "").exitCode() == 0;
        } catch (Exception missing) {
            return false;
        }
    }

    private static RoundTripBudget.RoundTrip backlogThrough(Path command) {
        return () -> assertThat(commandIn(command, Path.of(""), Map.of(), "", "backlog").exitCode()).isZero();
    }

    private static RoundTripBudget.RoundTrip bareStartUpOf(Path command) {
        return () -> assertThat(commandIn(command, Path.of(""), Map.of(), "", "--version").exitCode()).isZero();
    }

    private static CommandRun edi(String input, String... arguments) throws Exception {
        return ediIn(Path.of(""), input, arguments);
    }

    private static CommandRun ediInTheCLocale(String input, String... arguments) throws Exception {
        return ediIn(Path.of(""), Map.of("LANG", "C", "LC_ALL", "C"), input, arguments);
    }

    private static CommandRun ediIn(Path directory, String input, String... arguments) throws Exception {
        return ediIn(directory, Map.of(), input, arguments);
    }

    private static CommandRun ediIn(Path directory, Map<String, String> environment, String input, String... arguments) throws Exception {
        return commandIn(binary("edi.cli.binary"), directory, environment, input, arguments);
    }

    private static CommandRun commandIn(Path command, Path directory, Map<String, String> environment, String input, String... arguments) throws Exception {
        List<String> commandLine = new ArrayList<>(List.of(command.toString()));
        commandLine.addAll(List.of(arguments));
        ProcessBuilder launch = new ProcessBuilder(commandLine).directory(directory.toAbsolutePath().toFile()).redirectErrorStream(true);
        launch.environment().keySet().removeIf(variable -> variable.startsWith("TMUX") || variable.startsWith("CLAUDE") || variable.startsWith("EDI_"));
        launch.environment().putAll(environment);
        launch.environment().put("EDI_HOME", home.toString());
        launch.environment().put("EDI_PRIMARY_LAUNCH_KEY", launchKey());
        return run(launch, input);
    }

    private static CommandRun ediWithoutItsHome(Path directory, Path userHome, String... arguments) throws Exception {
        List<String> commandLine = new ArrayList<>(List.of(binary("edi.cli.binary").toString()));
        commandLine.addAll(List.of(arguments));
        ProcessBuilder launch = new ProcessBuilder(commandLine).directory(directory.toFile()).redirectErrorStream(true);
        launch.environment().keySet().removeIf(variable -> variable.startsWith("TMUX") || variable.startsWith("CLAUDE") || variable.startsWith("EDI_"));
        launch.environment().put("HOME", userHome.toString());
        return run(launch, "");
    }

    private static String launchKey() throws IOException {
        return Files.readString(home.resolve("state/primary-launch.key")).strip();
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

    private record CommandRun(int exitCode, String output) {
    }
}
