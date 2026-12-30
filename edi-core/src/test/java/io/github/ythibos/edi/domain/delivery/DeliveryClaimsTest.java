package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.publish.AddedLine;
import io.github.ythibos.edi.domain.publish.OutgoingChanges;
import io.github.ythibos.edi.domain.publish.OutgoingCommit;
import io.github.ythibos.edi.domain.publish.PublishFinding;
import io.github.ythibos.edi.domain.publish.PublishRule;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.PipelineRun;

class DeliveryClaimsTest {

    private static final MavenCoordinates HARNESS_REACTOR = new MavenCoordinates("example.harness", "harness", "3.1.0-SNAPSHOT");
    private static final ForgeRepository REPOSITORY = ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness");
    private static final MergeRequestAddress ADDRESS = new MergeRequestAddress(REPOSITORY, 7);
    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");
    private static final BaseBranch MAIN = new BaseBranch("main");
    private static final String HEAD = "1111111111111111111111111111111111111111";
    private static final Instant MERGED_AT = Instant.parse("2026-10-16T10:00:00Z");

    @Test
    void findsNoGapInARequestOfTheBranchAtItsHeadWhetherADraftReadyForReviewOrMerged() {
        assertThat(view(MergeRequestState.OPEN, true, "feature/HRN-3", "main", HEAD).gapsAsTheDeliveryOf(BRANCH, MAIN, HEAD)).isEmpty();
        assertThat(view(MergeRequestState.OPEN, false, "feature/HRN-3", "main", HEAD).gapsAsTheDeliveryOf(BRANCH, MAIN, HEAD)).isEmpty();
        assertThat(new MergeRequestView(ADDRESS, MergeRequestState.MERGED, false, "feature/HRN-3", "main", HEAD, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, "3333", MERGED_AT)
                .gapsAsTheDeliveryOf(BRANCH, MAIN, HEAD)).isEmpty();
    }

    @Test
    void namesEveryGapBetweenAMergeRequestAndTheDeliveryItShouldBe() {
        MergeRequestView wrong = new MergeRequestView(ADDRESS, MergeRequestState.CLOSED, false, "feature/HRN-4", "develop", "2222222222222", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null);

        assertThat(wrong.gapsAsTheDeliveryOf(BRANCH, MAIN, HEAD)).containsExactly(
                ADDRESS + " is closed without a merge",
                ADDRESS + " comes from feature/HRN-4, not from feature/HRN-3",
                ADDRESS + " targets develop, not main",
                ADDRESS + " shows head 222222222222, but the isolated copy is at 111111111111; push the copy's head first");
    }

    @Test
    void handsOverADraftOrAReadyRequestWhoseChecksAreGreenOrPendingAndThatMerges() {
        assertThat(handedOver(true, HeadChecks.UNDECIDED, Mergeability.UNDECIDED).gapsAsTheHandOverOf(BRANCH, MAIN, HEAD)).isEmpty();
        assertThat(handedOver(false, HeadChecks.PASSED, Mergeability.MERGEABLE).gapsAsTheHandOverOf(BRANCH, MAIN, HEAD)).isEmpty();
    }

    @Test
    void refusesToHandOverARequestThatConflictsOrWhoseChecksFailOnItsHead() {
        assertThat(handedOver(false, HeadChecks.FAILED, Mergeability.CONFLICTING).gapsAsTheHandOverOf(BRANCH, MAIN, HEAD)).containsExactly(
                ADDRESS + " conflicts with main; merge main into feature/HRN-3 with a merge commit",
                "the checks on " + ADDRESS + " fail on its head 111111111111; make them pass");
    }

    @Test
    void handsOverAMergedRequestWhoseChecksFailedOrThatTheForgeStillShowsConflictingSinceNoNewCommitCouldMendIt() {
        MergeRequestView merged = new MergeRequestView(ADDRESS, MergeRequestState.MERGED, false, "feature/HRN-3", "main", HEAD, HeadChecks.FAILED,
                Mergeability.CONFLICTING, "3333", MERGED_AT);

        assertThat(merged.gapsAsTheHandOverOf(BRANCH, MAIN, HEAD)).isEmpty();
    }

    @Test
    void recordsADeliveryWhoseChecksFailOrThatConflictsSinceOnlyTheHandOverWaitsForThem() {
        assertThat(handedOver(true, HeadChecks.FAILED, Mergeability.CONFLICTING).gapsAsTheDeliveryOf(BRANCH, MAIN, HEAD)).isEmpty();
    }

    @Test
    void takesTheOpenRequestOfABranchAsItsDeliveryAndOtherwiseItsLatestMerge() {
        MergeRequestView closed = new MergeRequestView(new MergeRequestAddress(REPOSITORY, 9), MergeRequestState.CLOSED, true, "feature/HRN-3",
                "main", HEAD, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null);
        MergeRequestView open = view(MergeRequestState.OPEN, false, "feature/HRN-3", "main", HEAD);
        MergeRequestView merged = new MergeRequestView(new MergeRequestAddress(REPOSITORY, 8), MergeRequestState.MERGED, false, "feature/HRN-3",
                "main", HEAD, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, "3333", MERGED_AT);

        assertThat(MergeRequestView.deliveryAmong(List.of(closed, merged, open), request -> true)).contains(open);
        assertThat(MergeRequestView.deliveryAmong(List.of(closed, merged), request -> true)).contains(merged);
        assertThat(MergeRequestView.deliveryAmong(List.of(closed), request -> true)).isEmpty();
    }

    @Test
    void takesTheLatestOwnedMergeWhateverOrderTheForgeListsThemIn() {
        MergeRequestView earlier = new MergeRequestView(new MergeRequestAddress(REPOSITORY, 4), MergeRequestState.MERGED, false, "feature/HRN-3",
                "main", HEAD, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, "2222", MERGED_AT.minusSeconds(3600));
        MergeRequestView own = new MergeRequestView(new MergeRequestAddress(REPOSITORY, 8), MergeRequestState.MERGED, false, "feature/HRN-3",
                "main", HEAD, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, "3333", MERGED_AT);
        MergeRequestView later = new MergeRequestView(new MergeRequestAddress(REPOSITORY, 9), MergeRequestState.MERGED, false, "feature/HRN-3",
                "main", HEAD, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, "4444", MERGED_AT.plusSeconds(3600));

        assertThat(MergeRequestView.deliveryAmong(List.of(earlier, own), request -> request.mergedSince(MERGED_AT))).contains(own);
        assertThat(MergeRequestView.deliveryAmong(List.of(earlier, own, later), request -> true)).contains(later);
        assertThat(MergeRequestView.deliveryAmong(List.of(earlier, own, later), request -> request != later)).contains(own);
        assertThat(MergeRequestView.deliveryAmong(List.of(earlier), request -> request.mergedSince(MERGED_AT))).isEmpty();
    }

    @Test
    void needsTheLandedCommitOfAMerge() {
        assertThatIllegalArgumentException().isThrownBy(() -> view(MergeRequestState.MERGED, true, "feature/HRN-3", "main", HEAD))
                .withMessageContaining("names the commit it landed");
    }

    @Test
    void needsTheMomentOfAMerge() {
        assertThatIllegalArgumentException().isThrownBy(() -> new MergeRequestView(ADDRESS, MergeRequestState.MERGED, false, "feature/HRN-3", "main",
                HEAD, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, "3333", null)).withMessageContaining("names when it was merged");
    }

    @Test
    void tellsAMergeSinceAMomentFromAnEarlierOne() {
        MergeRequestView merged = new MergeRequestView(ADDRESS, MergeRequestState.MERGED, false, "feature/HRN-3", "main", HEAD, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, "3333", MERGED_AT);

        assertThat(merged.mergedSince(MERGED_AT.minusSeconds(60))).isTrue();
        assertThat(merged.mergedSince(MERGED_AT)).isTrue();
        assertThat(merged.mergedSince(MERGED_AT.plusSeconds(1))).isFalse();
        assertThat(view(MergeRequestState.OPEN, false, "feature/HRN-3", "main", HEAD).mergedSince(MERGED_AT)).isFalse();
    }

    @Test
    void recordsADeliveryAndFollowsItsState() {
        Instant recorded = Instant.parse("2026-10-16T09:00:00Z");
        Delivery delivery = Delivery.of(new TaskId("fit-lamp"), view(MergeRequestState.OPEN, true, "feature/HRN-3", "main", HEAD), new BaseBranch("main"), recorded);
        MergeRequestView merged = new MergeRequestView(ADDRESS, MergeRequestState.MERGED, true, "feature/HRN-3", "main", HEAD, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, "3333", MERGED_AT);

        Delivery observed = delivery.observed(merged, new BaseBranch("main"), recorded.plusSeconds(600));

        assertThat(delivery.state()).isEqualTo(MergeRequestState.OPEN);
        assertThat(delivery.changesWith(merged)).isTrue();
        assertThat(observed.state()).isEqualTo(MergeRequestState.MERGED);
        assertThat(observed.landedCommit()).isEqualTo("3333");
        assertThat(observed.recordedAt()).isEqualTo(recorded);
        assertThatIllegalArgumentException().isThrownBy(() -> delivery.observed(new MergeRequestView(new MergeRequestAddress(REPOSITORY, 8),
                MergeRequestState.OPEN, true, "feature/HRN-3", "main", HEAD, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null), new BaseBranch("main"), recorded));
    }

    @Test
    void aMergeIntoAnotherBranchThanTheBaseIsNeverLanded() {
        Instant recorded = Instant.parse("2026-10-16T09:00:00Z");
        MergeRequestView stackedMerge = new MergeRequestView(ADDRESS, MergeRequestState.MERGED, false, "feature/HRN-3", "slice/lamps", HEAD, HeadChecks.PASSED, Mergeability.UNDECIDED,
                "3333", MERGED_AT);
        MergeRequestView baseMerge = new MergeRequestView(ADDRESS, MergeRequestState.MERGED, false, "feature/HRN-3", "main", HEAD, HeadChecks.PASSED, Mergeability.UNDECIDED, "3333",
                MERGED_AT);

        Delivery stacked = Delivery.of(new TaskId("fit-lamp"), stackedMerge, MAIN, recorded);
        Delivery landed = Delivery.of(new TaskId("fit-lamp"), baseMerge, MAIN, recorded);

        assertThat(stackedMerge.isMergedIntoTheBase(MAIN)).isFalse();
        assertThat(baseMerge.isMergedIntoTheBase(MAIN)).isTrue();
        assertThat(stacked.stackedOn()).isEqualTo("slice/lamps");
        assertThat(stacked.isMerged()).isTrue();
        assertThat(stacked.isLanded()).isFalse();
        assertThat(landed.stackedOn()).isNull();
        assertThat(landed.isLanded()).isTrue();
    }

    @Test
    void findsTheSnapshotVersionsABranchAddsToItsBuildFiles() {
        List<AddedLine> added = List.of(
                new AddedLine("pom.xml", 6, "      <version>1.2.0-SNAPSHOT</version>"),
                new AddedLine("module/pom.xml", 2, "  <version>2.0.0-snapshot</version>"),
                new AddedLine("pom.xml", 9, "      <url>https://repository.example.org/maven-snapshots</url>"),
                new AddedLine("docs/release.md", 3, "Never push 1.0.0-SNAPSHOT."),
                new AddedLine("notpom.xml", 1, "1.0-SNAPSHOT"));

        List<AddedLine> snapshots = SnapshotVersions.addedIn(added);

        assertThat(SnapshotVersions.locationsOf(snapshots)).containsExactly("pom.xml:6", "module/pom.xml:2");
    }

    @Test
    void findsEachOutgoingCommitsSnapshotVersionsAtTheirLines() {
        OutgoingChanges changes = new OutgoingChanges(List.of(
                commitAdding("aaaaaaa1", new AddedLine("pom.xml", 6, "      <version>1.2.0-SNAPSHOT</version>"), new AddedLine("README.md", 1, "1.2.0-SNAPSHOT")),
                commitAdding("bbbbbbb2", new AddedLine("pom.xml", 6, "      <version>1.2.0</version>")),
                commitAdding("ccccccc3", new AddedLine("module/pom.xml", 2, "  <version>2.0.0-SNAPSHOT</version>"))));

        assertThat(SnapshotVersions.findIn(changes, commit -> new Reactor(List.of())))
                .extracting(PublishFinding::rule, PublishFinding::toString)
                .containsExactly(
                        tuple(PublishRule.SNAPSHOT_VERSION, "pom.xml:6 in commit aaaaaaa: a -SNAPSHOT version"),
                        tuple(PublishRule.SNAPSHOT_VERSION, "module/pom.xml:2 in commit ccccccc: a -SNAPSHOT version"));
    }

    @Test
    void admitsOnlyAModulesParentReferenceToItsOwnReactorsVersion() {
        Reactor reactor = new Reactor(List.of(
                new BuildFile("pom.xml", HARNESS_REACTOR, Optional.empty()),
                new BuildFile("lamp/pom.xml", new MavenCoordinates("example.harness", "lamp", "3.1.0-SNAPSHOT"),
                        Optional.of(new ParentReference(HARNESS_REACTOR, 3, 7))),
                new BuildFile("horn/pom.xml", new MavenCoordinates("example.harness", "horn", "3.0.0-SNAPSHOT"),
                        Optional.of(new ParentReference(new MavenCoordinates("example.harness", "harness", "3.0.0-SNAPSHOT"), 3, 7))),
                new BuildFile("bell/pom.xml", new MavenCoordinates("example.harness", "bell", "1.0.0-SNAPSHOT"),
                        Optional.of(new ParentReference(new MavenCoordinates("example.elsewhere", "parent", "1.0.0-SNAPSHOT"), 3, 7)))));
        List<AddedLine> added = List.of(
                new AddedLine("lamp/pom.xml", 6, "    <version>3.1.0-SNAPSHOT</version>"),
                new AddedLine("lamp/pom.xml", 14, "      <version>2.0.0-SNAPSHOT</version>"),
                new AddedLine("horn/pom.xml", 6, "    <version>3.0.0-SNAPSHOT</version>"),
                new AddedLine("bell/pom.xml", 6, "    <version>1.0.0-SNAPSHOT</version>"),
                new AddedLine("pom.xml", 2, "  <version>3.1.0-SNAPSHOT</version>"));

        assertThat(SnapshotVersions.outsideTheReactor(SnapshotVersions.addedIn(added), reactor))
                .extracting(line -> line.path() + ":" + line.number())
                .containsExactly("lamp/pom.xml:14", "horn/pom.xml:6", "bell/pom.xml:6", "pom.xml:2");
    }

    @Test
    void asksForTheReactorOnlyOfACommitThatAddsASnapshotVersion() {
        List<String> asked = new ArrayList<>();
        OutgoingChanges changes = new OutgoingChanges(List.of(
                commitAdding("aaaaaaa1", new AddedLine("lamp/pom.xml", 6, "    <version>3.1.0-SNAPSHOT</version>")),
                commitAdding("bbbbbbb2", new AddedLine("pom.xml", 6, "      <version>1.2.0</version>"))));

        List<PublishFinding> findings = SnapshotVersions.findIn(changes, commit -> {
            asked.add(commit);
            return new Reactor(List.of(new BuildFile("pom.xml", HARNESS_REACTOR, Optional.empty()),
                    new BuildFile("lamp/pom.xml", new MavenCoordinates("example.harness", "lamp", "3.1.0-SNAPSHOT"),
                            Optional.of(new ParentReference(HARNESS_REACTOR, 3, 7)))));
        });

        assertThat(findings).isEmpty();
        assertThat(asked).containsExactly("aaaaaaa1");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Fit the lamp | HRN-3 Fit the lamp",
        "HRN-3 Fit the lamp | HRN-3 Fit the lamp",
        "HRN-3: Fit the lamp | HRN-3 Fit the lamp",
        "HRN-3 - Fit the lamp | HRN-3 Fit the lamp",
        "HRN-3 HRN-3 Fit the lamp | HRN-3 Fit the lamp",
        "HRN-3 S3: fit the lamp | HRN-3 S3: fit the lamp",
        "HRN-31 is the lamp before | HRN-3 HRN-31 is the lamp before"})
    void composesATitleWithItsWorkKeyOnce(String taskTitle, String title) {
        assertThat(DraftProposal.forWork(BRANCH, MAIN, taskTitle, "The brass one.").title()).isEqualTo(title);
    }

    @Test
    void proposesADraftTitledByItsKeyWithAPlainBody() {
        DraftProposal proposal = DraftProposal.forWork(BRANCH, MAIN, "  Fit the lamp ", "The brass one.\n");

        assertThat(proposal.title()).isEqualTo("HRN-3 Fit the lamp");
        assertThat(proposal.description()).isEqualTo("The brass one.");
        for (String footer : List.of("Co-authored-by: Claude <noreply@example.org>", "🤖 Generated with Claude Code")) {
            assertThatIllegalArgumentException().as(footer).isThrownBy(() -> DraftProposal.forWork(BRANCH, MAIN, "Fit the lamp", "Done.\n\n" + footer))
                    .withMessageContaining("names no agent or tool");
        }
        assertThatIllegalArgumentException().isThrownBy(() -> new DraftProposal(BRANCH, MAIN, "Fit the lamp", "", Optional.empty()))
                .withMessageContaining("starts with its work key HRN-3");
        assertThat(DraftProposal.forWork(BRANCH, MAIN, "Fit the lamp", "Files generated with protoc stay as they are.").description())
                .startsWith("Files generated");
    }

    @Test
    void composesThePipelineIntentFromTheCaptainsIntentTheSpecAndTheKeyedCommitsWithTheCraftRulesVerbatim() {
        WorkKey key = WorkKey.parse("HRN-3");
        String commits = "## Commits\n\nThe pipeline starts every commit subject it writes, and the pull request's title, with the work key `HRN-3`.\n"
                + "A fix summary or a title it asks for is one short line that never starts with a work key: not `HRN-3`,"
                + " which the pipeline would then write twice, and no other key either.";
        assertThat(PipelineIntent.of(key, "Fit the lamp.\nAcceptance: it lights.\n", "\nThe switch also dims it.\n", "  Craft rules:\n- Short methods.\n").text())
                .isEqualTo("## Captain's intent\n\nFit the lamp.\nAcceptance: it lights.\n\n## Spec\n\nThe switch also dims it.\n\n" + commits
                        + "\n\nCraft rules:\n- Short methods.");
        assertThat(PipelineIntent.of(key, "Fit the lamp.", "The switch also dims it.", null).text())
                .isEqualTo("## Captain's intent\n\nFit the lamp.\n\n## Spec\n\nThe switch also dims it.\n\n" + commits);
        assertThatIllegalArgumentException().isThrownBy(() -> PipelineIntent.of(key, "  ", "The switch also dims it.", null));
    }

    @Test
    void countsEveryRunStatusButAFinishedOneAsRunning() {
        for (String finished : List.of("completed", "failed", "cancelled", "aborted", "checks_passed", "handed_off", "ci_monitor_interrupted")) {
            assertThat(new PipelineRun("01RUN", finished, null, false, HEAD, null, false).isRunning()).as(finished).isFalse();
        }
        for (String running : List.of("pending", "running", "fixing", "awaiting-review")) {
            assertThat(new PipelineRun("01RUN", running, "ci", false, HEAD, "", false).isRunning()).as(running).isTrue();
        }
        assertThat(new PipelineRun("01RUN", "running", " ", false, HEAD, "", false).step()).isNull();
    }

    @Test
    void stopsChangingTheRequestWhileRunningOnlyWhenItsOnlyStepWatchesChecksThatPassed() {
        PipelineRun watching = new PipelineRun("01RUN", "running", "ci", false, HEAD, ADDRESS.url(), true);

        assertThat(watching.stillChanges(request(false))).isFalse();
        assertThat(watching.withChecksPassed(false).stillChanges(request(false))).as("a watch on pending, failing or fixed checks").isTrue();
        assertThat(new PipelineRun("01RUN", "running", "review", false, HEAD, null, true).stillChanges(request(true))).as("another step").isTrue();
        assertThat(new PipelineRun("01RUN", "completed", null, false, HEAD, null, false).stillChanges(request(false))).as("a completed run").isFalse();
    }

    @Test
    void holdsTheReviewOfARequestWhosePipelineRunHasNotPassedInThePipelinesWords() {
        PipelineRun reviewing = new PipelineRun("01RUN", "running", "review", false, HEAD, null, false);
        PipelineRun completed = new PipelineRun("01RUN", "completed", null, false, HEAD, null, false);

        assertThat(request(false).asTheForgeShowsIt(reviewing.whatHoldsTheReview(request(false)), Optional.empty()).heldByItsRun()).contains("its latest pipeline run has not passed");
        assertThat(request(false).asTheForgeShowsIt(completed.whatHoldsTheReview(request(false)), Optional.empty()).heldByItsRun()).isEmpty();
        assertThat(request(false).asTheForgeShowsIt(Optional.empty(), Optional.empty()).heldByItsRun()).isEmpty();
    }

    @Test
    void stopsChangingTheRequestOnceItEndsWhateverItsCiStepEndedIn() {
        for (String ended : List.of("checks_passed", "handed_off", "ci_monitor_interrupted", "failed", "cancelled")) {
            assertThat(new PipelineRun("01RUN", ended, "ci", false, HEAD, ADDRESS.url(), false).stillChanges(request(false))).as(ended + " in its CI step")
                    .isFalse();
            assertThat(new PipelineRun("01RUN", ended, null, false, HEAD, ADDRESS.url(), false).stillChanges(request(false)))
                    .as(ended + " with every step of its own passed").isFalse();
        }
    }

    @Test
    void keepsChangingTheRequestAfterFailingInAStepOfItsOwnUntilTheForgeShowsItsChecksPassed() {
        for (String ended : List.of("failed", "cancelled", "aborted")) {
            PipelineRun failedItsTests = new PipelineRun("01RUN", ended, "test", false, HEAD, ADDRESS.url(), false);

            assertThat(failedItsTests.stillChanges(request(false))).as(ended + " in its test step").isTrue();
            assertThat(failedItsTests.stillChanges(request(true))).as(ended + " in its test step on green checks").isFalse();
        }
    }

    @Test
    void stopsChangingTheRequestWhenAStopOfThePipelineServiceEndedItsOwnStep() {
        PipelineRun stopped = new PipelineRun("01RUN", "failed", "review", true, HEAD, ADDRESS.url(), false);

        assertThat(stopped.stillChanges(request(false))).isFalse();
    }

    @Test
    void holdsBackTheDestructivePartsOfALocalChange() {
        LocalChange change = new LocalChange(List.of(
                ChangedPath.of("src/Lamp.java", PathChange.MODIFIED),
                ChangedPath.of("src/Horn.java", PathChange.ADDED),
                ChangedPath.of("src/Bell.java", PathChange.DELETED),
                ChangedPath.renamed("docs/old.md", "docs/new.md"),
                ChangedPath.of("run.sh", PathChange.MODE_CHANGED)), "patch");

        assertThat(change.heldForTheCaptain()).extracting(ChangedPath::toString)
                .containsExactly("deleted src/Bell.java", "renamed docs/old.md to docs/new.md", "mode changed run.sh");
        assertThat(change.files()).containsExactly("src/Lamp.java", "src/Horn.java", "src/Bell.java", "docs/old.md", "docs/new.md", "run.sh");
        assertThatIllegalArgumentException().isThrownBy(() -> new ChangedPath("a", PathChange.RENAMED, null));
    }

    @Test
    void waitsForARefreshUntilItIsVerified() {
        Instant asked = Instant.parse("2026-10-16T09:00:00Z");
        CloneRefresh refresh = CloneRefresh.awaiting(new TaskId("fit-lamp"), new ProjectName("harness"), MAIN,
                "3333", asked);

        assertThat(refresh.isPending()).isTrue();
        assertThat(refresh.baseRef()).isEqualTo("origin/main");
        assertThat(refresh.verified(asked).isPending()).isFalse();
    }

    private static Delivery request(boolean checksPassed) {
        return Delivery.of(new TaskId("fit-lamp"), new MergeRequestView(ADDRESS, MergeRequestState.OPEN, false, BRANCH.toString(), MAIN.name(), HEAD,
                checksPassed ? HeadChecks.PASSED : HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null), new BaseBranch("main"), MERGED_AT);
    }

    private static MergeRequestView view(MergeRequestState state, boolean draft, String source, String target, String head) {
        return new MergeRequestView(ADDRESS, state, draft, source, target, head, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null);
    }

    private static OutgoingCommit commitAdding(String id, AddedLine... lines) {
        return new OutgoingCommit(id, "A <a@example.org>", "A <a@example.org>", "HRN-3 Bump the lamp", List.of("pom.xml"), List.of(lines));
    }

    private static MergeRequestView handedOver(boolean draft, HeadChecks checks, Mergeability mergeability) {
        return new MergeRequestView(ADDRESS, MergeRequestState.OPEN, draft, "feature/HRN-3", "main", HEAD, checks, mergeability, null, null);
    }
}
