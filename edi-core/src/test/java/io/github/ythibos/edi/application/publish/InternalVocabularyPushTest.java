package io.github.ythibos.edi.application.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.publish.PublishFinding;
import io.github.ythibos.edi.domain.publish.PublishRule;
import io.github.ythibos.edi.domain.publish.PublishVerdict;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.PrePushHook;
import io.github.ythibos.edi.testing.PrePushHook.HookRun;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.TestProcesses;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class InternalVocabularyPushTest {

    private static final String HARNESS_REMOTE = "https://github.com/example-owner/harness.git";
    private static final RevisionRange OUTGOING = new RevisionRange("origin/main..HEAD");
    private static final String STORY = """
            ---
            key: %s
            type: Story
            ---

            # Fit the lamp

            %s
            """;

    @TempDir
    private Path directory;

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();
    private TestHome home;

    @BeforeAll
    static void requireGitleaks() {
        assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
    }

    @BeforeEach
    void registerTheProjects() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @Test
    void refusesAPushWhoseStoryFileQuotesTheCaptainWithItsFileAndLine() throws IOException, InterruptedException {
        FixtureRepository worktree = copyOf("fit-lamp", "harness", "HRN-3")
                .write("docs/stories/HRN-3.md", STORY.formatted("HRN-3", "Fitted on the captain's word."))
                .commit("HRN-3 Describe the lamp story");

        HookRun refused = PrePushHook.pushes(worktree, home.home().root(), "feature/HRN-3", HARNESS_REMOTE, processes);

        assertThat(refused.refused()).isTrue();
        assertThat(refused.output()).contains("docs/stories/HRN-3.md:8 in commit " + shortHead(worktree)
                + ": \"captain\" is internal vocabulary; write \"developer\" instead");
    }

    @Test
    void refusesTheHarnessesNameOnAnotherProjectAndSparesItOnEdisOwnWhereTheDenyListHoldsIt() throws IOException {
        home.writing("config/publish-denylist", "EDI\n");
        FixtureRepository harness = copyOf("fit-lamp", "harness", "HRN-3").write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp edi validate judged");
        FixtureRepository edi = copyOf("tune-horn", "EDI", "EDI-5").write("edi-core/horn.txt", "brass\n").commit("EDI-5 Tune the horn");

        assertThat(checked(harness).findings()).extracting(PublishFinding::rule, PublishFinding::location)
                .containsExactly(tuple(PublishRule.DENIED_TERM, "message of commit " + shortHead(harness)));
        assertThat(checked(edi).findings()).isEmpty();
    }

    @Test
    void letsThePushThroughOnceTheStoryFileSaysDeveloper() throws IOException {
        FixtureRepository worktree = copyOf("fit-lamp", "harness", "HRN-3")
                .write("docs/stories/HRN-3.md", STORY.formatted("HRN-3", "Fitted on the developer's word."))
                .commit("HRN-3 Describe the lamp story");

        PublishVerdict verdict = checked(worktree);

        assertThat(verdict.findings()).isEmpty();
        assertThat(verdict.conclusion(OUTGOING))
                .isEqualTo("Clear: no secret, no personal material, no -SNAPSHOT version, no overlong commit subject and no internal vocabulary in origin/main..HEAD");
    }

    @Test
    void refusesACommitMessageAndADecisionRecordThatCarryInternalVocabulary() throws IOException {
        FixtureRepository worktree = copyOf("fit-lamp", "harness", "HRN-3")
                .write("docs/adr/0003-brass-lamps.md", "# Brass lamps\n\nBrass, as Q10 A settled.\n")
                .write("src/Lamp.java", "class Lamp { String commander = \"captain\"; }\n")
                .commit("HRN-3 Fit the lamp the Commander asked for");

        assertThat(checked(worktree).findings()).extracting(PublishFinding::rule, PublishFinding::location).containsExactly(
                tuple(PublishRule.EDI_VOCABULARY, "message of commit " + shortHead(worktree)),
                tuple(PublishRule.EDI_VOCABULARY, "docs/adr/0003-brass-lamps.md:3 in commit " + shortHead(worktree)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"HEAD~1..HEAD", "HEAD^..@", "@{upstream}..HEAD", "main~0..feature/HRN-3", "origin/main...HEAD",
        "refs/remotes/origin/main..refs/heads/feature/HRN-3", "origin/main.."})
    void readsEveryWayToNameTheOutgoingCommitsInTheCopy(String range) throws IOException {
        FixtureRepository worktree = copyOf("fit-lamp", "harness", "HRN-3").write("lamp.txt", "brass\n")
                .commit("HRN-3 Fit the lamp the Commander asked for");
        worktree.run("config", "branch.feature/HRN-3.remote", "origin");
        worktree.run("config", "branch.feature/HRN-3.merge", "refs/heads/main");

        assertThat(checked(worktree, new RevisionRange(range)).findings()).extracting(PublishFinding::location)
                .containsExactly("message of commit " + shortHead(worktree));
    }

    @Test
    void readsAShortenedCommitHashInTheCopy() throws IOException {
        FixtureRepository worktree = copyOf("fit-lamp", "harness", "HRN-3").write("lamp.txt", "brass\n")
                .commit("HRN-3 Fit the lamp the Commander asked for");

        assertThat(checked(worktree, new RevisionRange("origin/main.." + shortHead(worktree))).findings()).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"origin/main..kept", "origin/main..refs/heads/feature/HRN-9", "origin/main..refs/tags/kept", "origin/main..:/Start", "origin/main..HEAD..kept"})
    void refusesANameOnlyTheOwnersCloneHolds(String range) throws IOException {
        FixtureRepository worktree = copyOf("fit-lamp", "harness", "HRN-3").write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
        FixtureRepository clone = FixtureRepository.at(home.home().root().resolve("projects/harness"));
        clone.run("tag", "kept");
        clone.run("branch", "feature/HRN-9");

        assertThatThrownBy(() -> checked(worktree, new RevisionRange(range))).isInstanceOf(Refusal.class)
                .hasMessageStartingWith(range.substring("origin/main..".length()) + " names no commit I can read from ");
        assertThat(checked(worktree).allowsPush()).isTrue();
    }

    @Test
    void refusesAPlaceAmongTheCopiesThatHoldsNone() throws IOException {
        Path gone = copyOf("fit-lamp", "harness", "HRN-3").root().toRealPath().resolveSibling("tune-horn");

        assertThatThrownBy(() -> PublishGuard.publishCheck(home.home().root(), home.workersRoot().directory().toString()).check(gone, OUTGOING)).isInstanceOf(Refusal.class)
                .hasMessage(gone + " holds no isolated copy, so there are no commits to check.");
    }

    @Test
    void refusesARangeFromAnUpstreamTheBranchDoesNotFollow() throws IOException {
        FixtureRepository worktree = copyOf("fit-lamp", "harness", "HRN-3");
        worktree.run("branch", "--quiet", "--unset-upstream");

        assertThatThrownBy(() -> checked(worktree, new RevisionRange("@{upstream}..HEAD"))).isInstanceOf(Refusal.class)
                .hasMessage("feature/HRN-3 follows no branch of the origin in " + worktree.root().toRealPath() + ", so @{upstream} names no commit.");
    }

    @Test
    void letsEdisOwnRepositorySpeakItsOwnVocabulary() throws IOException {
        FixtureRepository worktree = copyOf("tune-voice", "EDI", "EDI-5")
                .write("docs/stories/EDI-5.md", STORY.formatted("EDI-5", "Fitted on the captain's word, as D58 A settled."))
                .commit("EDI-5 Address the captain as the commander");

        PublishVerdict verdict = checked(worktree);

        assertThat(verdict.allowsPush()).isTrue();
        assertThat(verdict.conclusion(OUTGOING)).isEqualTo("Clear: no secret, no personal material, no -SNAPSHOT version and no overlong commit subject in origin/main..HEAD");
    }

    private FixtureRepository copyOf(String task, String project, String key) {
        home.storingWithTheirItemsRead(List.of(WorkerFixtures.queuedShip(task, project, key)));
        Path worktree = home.dispatchTask().dispatch(TaskReference.parse(task), new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), null),
                CallingSession.UNNAMED, Actor.PRIMARY).launched().worktree();
        return FixtureRepository.at(worktree);
    }

    private PublishVerdict checked(FixtureRepository worktree) {
        return checked(worktree, OUTGOING);
    }

    private PublishVerdict checked(FixtureRepository worktree, RevisionRange outgoing) {
        return PublishGuard.publishCheck(home.home().root(), home.workersRoot().directory().toString()).check(worktree.root(), outgoing);
    }

    private static String shortHead(FixtureRepository worktree) throws IOException {
        return worktree.head().substring(0, 7);
    }
}
