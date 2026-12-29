package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import picocli.CommandLine;

@Tag("adapter")
class ClaudeLayerCommandsTest {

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
    void recordsTheCaptainsWordOnATaskOrOnTheHome() {
        edi("", "captain", "said", "--task", "D58", "--text", "Discard the lamp's copy.");
        StubCore.Request onATask = core.received();
        edi("Read the token.\nThen tell me.", "captain", "said", "--text", "-");
        StubCore.Request onTheHome = core.received();

        assertThat(onATask.target()).isEqualTo("/api/captain/said");
        assertThat(onATask.body()).isEqualTo("{\"text\":\"Discard the lamp's copy.\",\"task\":\"D58\"}");
        assertThat(onTheHome.body()).isEqualTo("{\"text\":\"Read the token.\\nThen tell me.\"}");
    }

    @Test
    void recordsTheCaptainsWordFromAStoredMessageOrOneLineOfIt() {
        edi("", "captain", "said", "--task", "fit-lamp", "--message", "3");
        StubCore.Request wholeMessage = core.received();
        edi("", "captain", "said", "--message", "4", "--line", "2");
        StubCore.Request oneLine = core.received();

        assertThat(wholeMessage.body()).isEqualTo("{\"message\":3,\"task\":\"fit-lamp\"}");
        assertThat(oneLine.body()).isEqualTo("{\"message\":4,\"line\":2}");
    }

    @Test
    void refusesToCiteTheCaptainsWordsTwiceOrNotAtAllOrALineWithoutItsMessage() {
        int twice = edi("", "captain", "said", "--message", "3", "--text", "Drop the lamp.");
        int never = edi("", "captain", "said", "--task", "fit-lamp");
        int lineAlone = edi("", "captain", "said", "--line", "2", "--text", "Drop the lamp.");

        assertThat(List.of(twice, never, lineAlone)).containsOnly(2);
        assertThat(err.toString()).contains("Cite the captain's words with --message, or with --text, one of the two.",
                "--line cites one line of a message, so it takes --message.");
        assertThat(core.requests()).isEmpty();
    }

    @Test
    void asksTheCoreForOneHeadingOrForTheHeadingsOfAList() {
        core.answering(200, "the box\n");

        assertThat(edi("", "heading", "The harbour lamp", "--number", "4")).isZero();
        assertThat(core.received()).extracting(StubCore.Request::target, StubCore.Request::body)
                .containsExactly("/api/headings", "{\"title\":\"The harbour lamp\",\"number\":4}");
        assertThat(edi("The lamp\nThe bell\n", "heading", "--list", "-")).isZero();
        assertThat(core.received().body()).isEqualTo("{\"titlesByLine\":\"The lamp\\nThe bell\\n\"}");
        assertThat(out.toString()).isEqualTo("the box\nthe box\n");
    }

    @Test
    void refusesAHeadingWithNoTitleWithTwoSourcesOrWithANumberOnAList() {
        int nothing = edi("", "heading");
        int both = edi("The bell\n", "heading", "The lamp", "--list", "-");
        int numberedList = edi("The bell\n", "heading", "--list", "-", "--number", "2");

        assertThat(List.of(nothing, both, numberedList)).containsOnly(2);
        assertThat(err.toString()).contains("Give one title, or a list of titles with --list -, one of the two.",
                "--number goes with one title; --list numbers its titles from 1.");
        assertThat(core.requests()).isEmpty();
    }

    @Test
    void listsTheCaptainsMessagesOfThisSession() {
        core.answering(200, "The captain's messages in this session (0)\n");

        edi("", "captain", "messages");

        assertThat(core.received().target()).isEqualTo("/api/captain/messages");
        assertThat(out.toString()).isEqualTo("The captain's messages in this session (0)\n");
    }

    @Test
    void recordsTheCaptainsWordOnATaskForEffortAboveHighOnlyWithItsTask() {
        int recorded = edi("", "captain", "said", "--task", "fit-lamp", "--for", "effort-above-high", "--text", "Fit the lamp at xhigh.");
        StubCore.Request forTheLamp = core.received();
        int refused = edi("", "captain", "said", "--for", "effort-above-high", "--text", "Everything at xhigh.");

        assertThat(recorded).isZero();
        assertThat(forTheLamp.body()).isEqualTo("{\"text\":\"Fit the lamp at xhigh.\",\"task\":\"fit-lamp\",\"for\":\"effort-above-high\"}");
        assertThat(refused).isEqualTo(2);
        assertThat(err.toString()).contains("A word for one act is on one task or on one plan, so --for takes --task or --plan.");
        assertThat(core.requests()).containsExactly(forTheLamp);
    }

    @Test
    void recordsTheCaptainsWordToDoOneTaskWithoutAWorkerOnTheTaskOrOnNoTask() {
        edi("", "captain", "said", "--task", "fit-lamp", "--for", "do-it-yourself", "--message", "3");
        StubCore.Request forTheLamp = core.received();
        edi("", "captain", "said", "--for", "do-it-yourself", "--message", "4");
        StubCore.Request forNoTask = core.received();

        assertThat(forTheLamp.body()).isEqualTo("{\"message\":3,\"task\":\"fit-lamp\",\"for\":\"do-it-yourself\"}");
        assertThat(forNoTask.body()).isEqualTo("{\"message\":4,\"for\":\"do-it-yourself\"}");
    }

    @Test
    void recordsTheCaptainsWordOnAPlanForEffortAboveHighOnlyWithItsActAndNotWithATask() {
        int recorded = edi("", "captain", "said", "--plan", "EDI-52", "--for", "effort-above-high", "--text", "The plan runs at xhigh.");
        StubCore.Request forThePlan = core.received();
        int withoutTheAct = edi("", "captain", "said", "--plan", "EDI-52", "--text", "The plan runs at xhigh.");
        int withATask = edi("", "captain", "said", "--plan", "EDI-52", "--task", "fit-lamp", "--for", "effort-above-high", "--text", "Both.");

        assertThat(recorded).isZero();
        assertThat(forThePlan.body()).isEqualTo("{\"text\":\"The plan runs at xhigh.\",\"plan\":\"EDI-52\",\"for\":\"effort-above-high\"}");
        assertThat(List.of(withoutTheAct, withATask)).containsOnly(2);
        assertThat(err.toString()).contains("A word on a plan is for one act, so --plan takes --for.",
                "A word is on one task or on one plan, so --task and --plan do not go together.");
        assertThat(core.requests()).containsExactly(forThePlan);
    }

    @Test
    void promotesDropsAndDiscardsOnTheCaptainsWord() {
        edi("", "task", "promote", "survey-lamps", "--title", "Fit the lamps");
        StubCore.Request promoted = core.received();
        edi("", "task", "drop", "fit-door");
        StubCore.Request dropped = core.received();
        edi("", "task", "drop", "fit-hinge", "--discard-work");
        StubCore.Request droppedWithItsWork = core.received();
        edi("", "worktree", "discard", "fit-lamp");
        StubCore.Request discarded = core.received();

        assertThat(promoted.target()).isEqualTo("/api/tasks/survey-lamps/promote");
        assertThat(promoted.body()).isEqualTo("{\"title\":\"Fit the lamps\"}");
        assertThat(dropped.target()).isEqualTo("/api/tasks/fit-door/drop");
        assertThat(dropped.body()).isEqualTo("{}");
        assertThat(droppedWithItsWork.body()).isEqualTo("{\"discardWork\":true}");
        assertThat(discarded.target()).isEqualTo("/api/tasks/fit-lamp/discard-work");
    }

    @Test
    void failsTheMemoryCheckWithTheCoresFindings() {
        core.answering(409, "The memory check fails: run /stow to curate the memory.\n");

        int failed = edi("", "memory", "check");
        core.answering(200, "To curate (0)\n");
        int listed = edi("", "memory", "stow-list");

        assertThat(failed).isOne();
        assertThat(err).hasToString("The memory check fails: run /stow to curate the memory.\n");
        assertThat(listed).isZero();
        assertThat(core.received().target()).isEqualTo("/api/memory/stow-list");
    }

    @Test
    void asksTheCoreWhatSpeechStillLacksAndFailsUntilItLacksNothing() {
        core.answering(409, "Speech is not ready yet.\n");
        int lacking = edi("", "speech", "check");
        StubCore.Request asked = core.received();
        core.answering(200, "Speech has everything it needs.\n");
        int ready = edi("", "speech", "check");

        assertThat(asked.method()).isEqualTo("GET");
        assertThat(asked.target()).isEqualTo("/api/speech/check");
        assertThat(lacking).isOne();
        assertThat(err).hasToString("Speech is not ready yet.\n");
        assertThat(ready).isZero();
        assertThat(out).hasToString("Speech has everything it needs.\n");
    }

    @Test
    void switchesAndShowsSpeechThroughTheCore() {
        edi("", "speech", "on");
        StubCore.Request on = core.received();
        edi("", "speech", "off");
        StubCore.Request off = core.received();
        edi("", "speech", "show");
        StubCore.Request shown = core.received();

        assertThat(on.method()).isEqualTo("POST");
        assertThat(on.target()).isEqualTo("/api/speech");
        assertThat(on.body()).isEqualTo("{\"to\":\"on\"}");
        assertThat(off.body()).isEqualTo("{\"to\":\"off\"}");
        assertThat(shown.method()).isEqualTo("GET");
        assertThat(shown.target()).isEqualTo("/api/speech");
    }

    @Test
    void setsHowSpeechSoundsAndSpeaksASampleThroughTheCore() {
        edi("", "speech", "set", "pitch", "-1", "voice", "bf_lily");
        StubCore.Request set = core.received();
        edi("", "speech", "sample");
        StubCore.Request sample = core.received();
        edi("", "speech", "sample", "speed", "1.1");
        StubCore.Request draft = core.received();

        assertThat(set.method()).isEqualTo("POST");
        assertThat(set.target()).isEqualTo("/api/speech");
        assertThat(set.body()).isEqualTo("{\"change\":[\"pitch\",\"-1\",\"voice\",\"bf_lily\"]}");
        assertThat(sample.target()).isEqualTo("/api/speech/sample");
        assertThat(sample.body()).isEqualTo("{}");
        assertThat(draft.body()).isEqualTo("{\"change\":[\"speed\",\"1.1\"]}");
    }

    @Test
    void showsAndSetsThePresence() {
        edi("", "presence");
        StubCore.Request shown = core.received();
        edi("", "presence", "quiet");
        StubCore.Request quiet = core.received();
        edi("Back by noon; carry on with the lamp.", "presence", "away", "--mandate", "-");
        StubCore.Request away = core.received();
        edi("", "presence", "demo", "off");
        StubCore.Request demoOff = core.received();
        int refused = edi("", "presence", "quiet", "off");

        assertThat(shown.method()).isEqualTo("GET");
        assertThat(shown.target()).isEqualTo("/api/presence");
        assertThat(quiet.body()).isEqualTo("{\"mode\":\"quiet\"}");
        assertThat(away.body()).isEqualTo("{\"mode\":\"away\",\"mandate\":\"Back by noon; carry on with the lamp.\"}");
        assertThat(demoOff.body()).isEqualTo("{\"mode\":\"demo-off\"}");
        assertThat(refused).isEqualTo(2);
        assertThat(err.toString()).contains("Only a demo is ended with off: edi presence demo off.");
    }

    @Test
    void showsAndChangesThePersonality() {
        edi("", "personality");
        StubCore.Request shown = core.received();
        edi("", "personality", "humour", "2", "formality", "4");
        StubCore.Request changed = core.received();
        edi("", "personality", "plain");
        StubCore.Request preset = core.received();

        assertThat(shown.method()).isEqualTo("GET");
        assertThat(shown.target()).isEqualTo("/api/personality");
        assertThat(changed.target()).isEqualTo("/api/personality");
        assertThat(changed.body()).isEqualTo("{\"change\":[\"humour\",\"2\",\"formality\",\"4\"]}");
        assertThat(preset.body()).isEqualTo("{\"change\":[\"plain\"]}");
    }

    @Test
    void keepsListsAndForgetsTheCaptainsExamples() {
        edi("", "personality", "example", "add", "--said", "Bet the lamp blew because of me ;)", "--fit", "Only if you wired it.",
                "--trait", "humour", "--trait", "warmth");
        StubCore.Request kept = core.received();
        edi("", "personality", "example", "add", "--said", "Kettle on?", "--fit", "Kettle on.", "--trait", "warmth", "--mood", "pleased");
        StubCore.Request keptInAMood = core.received();
        edi("", "personality", "example", "list");
        StubCore.Request listed = core.received();
        edi("", "personality", "example", "forget", "2");
        StubCore.Request forgotten = core.received();

        assertThat(kept.target()).isEqualTo("/api/personality/examples");
        assertThat(kept.body()).isEqualTo("{\"said\":\"Bet the lamp blew because of me ;)\",\"fit\":\"Only if you wired it.\",\"traits\":[\"humour\",\"warmth\"]}");
        assertThat(keptInAMood.body()).endsWith(",\"mood\":\"pleased\"}");
        assertThat(listed.method()).isEqualTo("GET");
        assertThat(listed.target()).isEqualTo("/api/personality/examples");
        assertThat(forgotten.method()).isEqualTo("POST");
        assertThat(forgotten.target()).isEqualTo("/api/personality/examples/2/forget");
    }

    @Test
    void staysUpWhenTheCoreRefusesToStop() {
        core.answering(409, "1 worker is running (fit-lamp#1), so the core stays up.\n");

        int refused = edi("", "down", "--force-stop-workers");

        assertThat(refused).isOne();
        assertThat(core.received().target()).isEqualTo("/api/core/stop");
        assertThat(core.received().body()).isEqualTo("{\"forceStopWorkers\":true}");
        assertThat(err).hasToString("1 worker is running (fit-lamp#1), so the core stays up.\n");
    }

    @Test
    void launchesThePrimaryWithItsSettingsAndTheNameOfItsTmuxSessionSoTheAnchorRidesOnThem() {
        PrimaryLaunch launch = PrimaryLaunch.read("""
                session: edi-261017-0930
                directory: /home/example/.edi
                settings: /home/example/.edi/state/primary/settings.json
                launch key: launch-key-of-the-primary
                """);

        assertThat(launch.session()).isEqualTo("edi-261017-0930");
        assertThat(launch.launchKey()).isEqualTo("launch-key-of-the-primary");
        assertThat(launch.claude()).containsExactly("claude", "--settings", "/home/example/.edi/state/primary/settings.json", "--name", "edi-261017-0930");
    }

    @Test
    void refusesToResumeAPrimarySessionNamedByAnythingButASessionIdBeforeReachingTheCore() {
        int refused = edi("", "up", "--resume", "the-old-primary");

        assertThat(refused).isEqualTo(2);
        assertThat(err.toString()).contains("--resume", "the-old-primary");
        assertThat(core.requests()).isEmpty();
    }

    @Test
    void letsThePrimaryRunPlainEdiCommandsWhileTheCoreIsDown() throws IOException {
        core.stopAnswering();

        int plain = edi("{\"tool_name\":\"Bash\",\"tool_input\":{\"command\":\"edi up --core-only\"}}", "hook", "pre-tool-use");
        int other = edi("{\"tool_name\":\"Bash\",\"tool_input\":{\"command\":\"edi up; rm -rf /tmp/x\"}}", "hook", "pre-tool-use");
        int feedingAHook = edi("{\"tool_name\":\"Bash\",\"tool_input\":{\"command\":\"edi hook post-tool-use\"}}", "hook", "pre-tool-use");
        int forAWorker = new CommandLine(new Edi(Map.of("EDI_HOME", home.toString(), "EDI_TOKEN_FILE", home.resolve("state/core.token").toString()),
                new ByteArrayInputStream("{\"tool_name\":\"Bash\",\"tool_input\":{\"command\":\"edi status working\"}}".getBytes(StandardCharsets.UTF_8))))
                .setOut(new PrintWriter(out, true)).setErr(new PrintWriter(err, true)).execute("hook", "pre-tool-use");

        assertThat(plain).isZero();
        assertThat(other).isEqualTo(2);
        assertThat(feedingAHook).isEqualTo(2);
        assertThat(forAWorker).isEqualTo(2);
        assertThat(Files.readAllLines(home.resolve("state/rules-fired.jsonl")))
                .extracting(line -> line.substring(0, line.indexOf(",\"reason\"")))
                .containsExactly(
                        "{\"rule\":\"guard.core-unreachable\",\"outcome\":\"allowed\"",
                        "{\"rule\":\"guard.core-unreachable\",\"outcome\":\"refused\"",
                        "{\"rule\":\"guard.core-unreachable\",\"outcome\":\"refused\"",
                        "{\"rule\":\"guard.core-unreachable\",\"outcome\":\"refused\"");
        assertThat(Files.readString(home.resolve("state/rules-fired.jsonl"))).contains("\"actor\":\"primary\"", "\"at\":\"");
    }

    @Test
    void letsThePrimaryAskTheCaptainWhileTheCoreIsDownUnlessTheAnswersAreGiven() throws IOException {
        core.stopAnswering();
        String questions = "\"questions\":[{\"question\":\"Shall I bring the core back?\",\"options\":[{\"label\":\"Yes\"}]}]";

        int asked = edi("{\"tool_name\":\"AskUserQuestion\",\"tool_input\":{" + questions + "}}", "hook", "pre-tool-use");
        int answered = edi("{\"tool_name\":\"AskUserQuestion\",\"tool_input\":{" + questions
                + ",\"answers\":{\"Shall I bring the core back?\":\"Yes\"}}}", "hook", "pre-tool-use");
        int annotated = edi("{\"tool_name\":\"AskUserQuestion\",\"tool_input\":{" + questions
                + ",\"annotations\":{\"Shall I bring the core back?\":{\"notes\":\"drop fix-login\"}}}}", "hook", "pre-tool-use");

        assertThat(asked).isZero();
        assertThat(answered).isEqualTo(2);
        assertThat(annotated).isEqualTo(2);
    }

    @Test
    void letsThePrimaryWriteAFileWhileTheCoreIsDownSoItCanRepairWhatKeepsTheCoreDown() throws IOException {
        core.stopAnswering();

        List<Integer> written = List.of("Write", "Edit", "MultiEdit", "NotebookEdit").stream()
                .map(tool -> edi("{\"tool_name\":\"" + tool + "\",\"tool_input\":{\"file_path\":\"" + home.resolve("config/machine.yaml") + "\"}}",
                        "hook", "pre-tool-use"))
                .toList();
        int read = edi("{\"tool_name\":\"Read\",\"tool_input\":{\"file_path\":\"" + home.resolve("config/machine.yaml") + "\"}}", "hook", "pre-tool-use");

        assertThat(written).containsOnly(0);
        assertThat(read).isEqualTo(2);
        assertThat(Files.readString(home.resolve("state/rules-fired.jsonl"))).contains("a file write went ahead while");
    }

    @Test
    void refusesTheWakeStreamFromBashWhileTheCoreIsDownAndLetsOneWaitAloneThrough() throws IOException {
        core.stopAnswering();

        int stream = edi("{\"tool_name\":\"Bash\",\"tool_input\":{\"command\":\"edi wait --follow\",\"run_in_background\":true}}", "hook", "pre-tool-use");
        int oneWait = edi("{\"tool_name\":\"Bash\",\"tool_input\":{\"command\":\"edi wait\",\"run_in_background\":true}}", "hook", "pre-tool-use");

        assertThat(stream).isEqualTo(2);
        assertThat(oneWait).isZero();
    }

    @Test
    void passesTheStatusLinePayloadThroughAndPrintsTheCoresLine() {
        core.answering(200, "\u001b[38;2;200;200;200mOpus 5.5\u001b[0m\n");

        int shown = edi("{\"model\":{\"display_name\":\"Opus 5.5\"}}", "statusline");
        StubCore.Request request = core.received();
        core.answering(400, "A status line names its working directory in workspace.current_dir or cwd.\n");
        int refused = edi("{}", "statusline");

        assertThat(shown).isZero();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.target()).isEqualTo("/api/statusline");
        assertThat(request.accepted()).isEqualTo("text/plain");
        assertThat(request.body()).isEqualTo("{\"model\":{\"display_name\":\"Opus 5.5\"}}");
        assertThat(out).hasToString("\u001b[38;2;200;200;200mOpus 5.5\u001b[0m\n");
        assertThat(refused).isOne();
        assertThat(err).hasToString("The status line could not be written: A status line names its working directory in workspace.current_dir or cwd.\n");
    }

    @Test
    void showsWhyTheCoreIsNotAnsweringInTheStatusLine() throws IOException {
        core.stopAnswering();

        int shown = edi("{}", "statusline");

        assertThat(shown).isZero();
        assertThat(out.toString()).startsWith("EDI core is not answering on ");
        assertThat(err.toString()).isEmpty();
    }

    @Test
    void tellsTheCoreHowEdiUpLaunchedThePrimaryOnItsSessionStartAndOnNoOtherHook() {
        edi(Map.of("EDI_HOME", home.toString(), "EDI_PRIMARY_LAUNCH", "edi-up"), "{}", "hook", "session-start");
        String withTheBoard = core.received().target();
        edi(Map.of("EDI_HOME", home.toString(), "EDI_PRIMARY_LAUNCH", "edi-up-no-board"), "{}", "hook", "session-start");
        String withoutTheBoard = core.received().target();
        edi(Map.of("EDI_HOME", home.toString()), "{}", "hook", "session-start");
        String elsewhere = core.received().target();
        edi(Map.of("EDI_HOME", home.toString(), "EDI_PRIMARY_LAUNCH", "edi-up"), "{}", "hook", "user-prompt-submit");
        String laterHook = core.received().target();

        assertThat(withTheBoard).isEqualTo("/api/hooks/session-start?launch=edi-up");
        assertThat(withoutTheBoard).isEqualTo("/api/hooks/session-start?launch=edi-up-no-board");
        assertThat(elsewhere).isEqualTo("/api/hooks/session-start");
        assertThat(laterHook).isEqualTo("/api/hooks/user-prompt-submit");
    }

    private int edi(String input, String... arguments) {
        return edi(Map.of("EDI_HOME", home.toString()), input, arguments);
    }

    private int edi(Map<String, String> environment, String input, String... arguments) {
        return new CommandLine(new Edi(environment, new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8))))
                .setOut(new PrintWriter(out, true))
                .setErr(new PrintWriter(err, true))
                .execute(arguments);
    }
}
