package io.github.ythibos.edi.application.dispatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.publish.AgentAttribution;
import io.github.ythibos.edi.domain.publish.SubjectLength;
import io.github.ythibos.edi.testing.AttributionLines;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.RuleCatalogue;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class CommitMsgHookFiringsTest {

    private static final String RECORDING_EDI = "#!/bin/sh\nprintf '%s\\n' \"$*\" >> \"$EDI_CALLS\"\n";

    @TempDir
    private Path directory;

    @Test
    void recordsEachCommitItRefusesThroughEdiUnderTheRuleTheCatalogueNamesIt() throws IOException, InterruptedException {
        Path hook = commitMsgHookOfADispatchedWorker();
        Path calls = directory.resolve("edi-calls");
        Path stubs = StandInScripts.installed(directory.resolve("stubs/edi"), RECORDING_EDI).getParent();

        List<Integer> exitCodes = List.of(
                run(hook, "Fit the lamp\n", stubs, calls),
                run(hook, "HRN-3 Fit the lamp\n\nCo-authored-by: A Person <person@example.org>\n", stubs, calls),
                run(hook, "HRN-3 Fit the lamp\n\nSigned-off-by: Claude Opus <noreply@example.org>\n", stubs, calls),
                run(hook, "HRN-3 Fit the lamp\n\nGenerated with an AI assistant\n", stubs, calls),
                run(hook, "HRN-3 Fit the lamp\n\nReviewed with help from noreply@anthropic.com\n", stubs, calls),
                run(hook, overlongSubject() + "\n", stubs, calls),
                run(hook, "HRN-3 Fit the lamp\n", stubs, calls));

        assertThat(exitCodes).containsExactly(1, 1, 1, 1, 1, 1, 0);
        assertThat(Files.readAllLines(calls)).allSatisfy(call -> assertThat(call).startsWith("rules fired ").contains(" --reason "))
                .extracting(call -> call.split(" ")[2])
                .containsExactlyInAnyOrderElementsOf(RuleCatalogue.ofTheRepository().rulesFiredBy("commit-msg"));
    }

    @Test
    void refusesASubjectOverTheBoundNamingItsLengthAndTheBoundAndTellsWhereTheReportGoes() throws IOException, InterruptedException {
        Path hook = StandInScripts.installed(directory.resolve("hooks/commit-msg"), CopyHooks.commitMsgHookFor(WorkKey.parse("HRN-3")));
        Path stubs = StandInScripts.installed(directory.resolve("stubs/edi"), RECORDING_EDI).getParent();

        HookRun refused = runCapturing(hook, overlongSubject() + "\n\nThe brass one.\n", stubs, directory.resolve("edi-calls"));

        assertThat(refused.exitCode()).isEqualTo(1);
        assertThat(refused.output()).contains("the subject is 201 characters long, over the 200 allowed; " + SubjectLength.ADVICE);
    }

    @Test
    void countsTheSubjectAsGitDoesTheFirstParagraphWithItsLinesJoinedBySpaces() throws IOException, InterruptedException {
        Path hook = StandInScripts.installed(directory.resolve("hooks/commit-msg"), CopyHooks.commitMsgHookFor(WorkKey.parse("HRN-3")));
        Path stubs = StandInScripts.installed(directory.resolve("stubs/edi"), RECORDING_EDI).getParent();

        HookRun refused = runCapturing(hook, "HRN-3 " + "x".repeat(114) + "\n" + "y".repeat(120) + "\n\nThe brass one.\n", stubs,
                directory.resolve("edi-calls"));

        assertThat(refused.exitCode()).isEqualTo(1);
        assertThat(refused.output()).contains("the subject is 241 characters long, over the 200 allowed");
    }

    @Test
    void leavesGitsCommentLinesAndAVerboseDiffOutOfTheSubject() throws IOException, InterruptedException {
        Path hook = StandInScripts.installed(directory.resolve("hooks/commit-msg"), CopyHooks.commitMsgHookFor(WorkKey.parse("HRN-3")));
        Path calls = directory.resolve("edi-calls");
        Path stubs = StandInScripts.installed(directory.resolve("stubs/edi"), RECORDING_EDI).getParent();
        String verbose = "HRN-3 Fit the lamp\n# Please enter the commit message for your changes.\n# "
                + "-".repeat(24) + " >8 " + "-".repeat(24) + "\n# Do not modify or remove the line above.\n"
                + "diff --git a/lamp.txt b/lamp.txt\n+" + "Brass. ".repeat(60) + "\n";

        int exitCode = run(hook, verbose, stubs, calls);

        assertThat(exitCode).isZero();
        assertThat(calls).doesNotExist();
    }

    @Test
    void stillRefusesAnAttributionLineUnderAScissorsLine() throws IOException, InterruptedException {
        Path hook = StandInScripts.installed(directory.resolve("hooks/commit-msg"), CopyHooks.commitMsgHookFor(WorkKey.parse("HRN-3")));
        Path calls = directory.resolve("edi-calls");
        Path stubs = StandInScripts.installed(directory.resolve("stubs/edi"), RECORDING_EDI).getParent();
        String scissors = "# " + "-".repeat(24) + " >8 " + "-".repeat(24);

        int exitCode = run(hook, "HRN-3 Fit the lamp\n\n" + scissors + "\nCo-authored-by: A Person <person@example.org>\n", stubs, calls);

        assertThat(exitCode).isEqualTo(1);
        assertThat(Files.readAllLines(calls)).singleElement().satisfies(call -> assertThat(call.split(" ")[2]).isEqualTo("commit.co-author-trailer"));
    }

    @Test
    void countsCharactersNotBytesAndPassesASubjectAtTheBoundAndAShortSubjectWithALongBody() throws IOException, InterruptedException {
        Path hook = StandInScripts.installed(directory.resolve("hooks/commit-msg"), CopyHooks.commitMsgHookFor(WorkKey.parse("HRN-3")));
        Path calls = directory.resolve("edi-calls");
        Path stubs = StandInScripts.installed(directory.resolve("stubs/edi"), RECORDING_EDI).getParent();
        String atTheBound = "HRN-3 " + "é".repeat(SubjectLength.BOUND - "HRN-3 ".length());

        List<Integer> exitCodes = List.of(
                run(hook, atTheBound + "\n", stubs, calls),
                run(hook, "HRN-3 Fit the lamp\n\n" + "A long report. ".repeat(100) + "\n", stubs, calls));

        assertThat(exitCodes).containsExactly(0, 0);
        assertThat(calls).doesNotExist();
    }

    @ParameterizedTest
    @EnumSource(AgentAttribution.class)
    void refusesACommitThatCarriesEachAttributionLineOfTheListUnderItsRule(AgentAttribution attribution) throws IOException, InterruptedException {
        Path hook = StandInScripts.installed(directory.resolve("hooks/commit-msg"), CopyHooks.commitMsgHookFor(WorkKey.parse("HRN-3")));
        Path calls = directory.resolve("edi-calls");
        Path stubs = StandInScripts.installed(directory.resolve("stubs/edi"), RECORDING_EDI).getParent();

        int exitCode = run(hook, "HRN-3 Fit the lamp\n\nThe brass one.\n\n  " + AttributionLines.sampleOf(attribution) + "\n", stubs, calls);

        assertThat(exitCode).isEqualTo(1);
        assertThat(Files.readAllLines(calls)).singleElement().satisfies(call -> assertThat(call.split(" ")[2]).isEqualTo(attribution.rule().id()));
    }

    private Path commitMsgHookOfADispatchedWorker() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        DispatchOutcome.Launched launched = home.dispatchTask().dispatch(TaskReference.parse("fit-lamp"),
                new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), null), CallingSession.UNNAMED, Actor.PRIMARY).launched();
        return Path.of(FixtureRepository.at(launched.worktree()).run("config", "core.hooksPath").strip()).resolve("commit-msg");
    }

    private static String overlongSubject() {
        return "HRN-3 " + "x".repeat(SubjectLength.BOUND + 1 - "HRN-3 ".length());
    }

    private int run(Path hook, String message, Path stubs, Path calls) throws IOException, InterruptedException {
        return runCapturing(hook, message, stubs, calls).exitCode();
    }

    private HookRun runCapturing(Path hook, String message, Path stubs, Path calls) throws IOException, InterruptedException {
        Path messageFile = Files.writeString(Files.createTempFile(directory, "COMMIT_EDITMSG", ""), message);
        ProcessBuilder commitMsg = new ProcessBuilder("sh", hook.toString(), messageFile.toString()).redirectErrorStream(true);
        commitMsg.environment().keySet().removeIf(variable -> variable.startsWith("EDI_"));
        commitMsg.environment().put("PATH", stubs + ":" + System.getenv("PATH"));
        commitMsg.environment().put("EDI_CALLS", calls.toString());
        Process process = commitMsg.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!process.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IOException("The commit-msg hook did not finish.");
        }
        return new HookRun(process.exitValue(), output);
    }

    private record HookRun(int exitCode, String output) {
    }
}
