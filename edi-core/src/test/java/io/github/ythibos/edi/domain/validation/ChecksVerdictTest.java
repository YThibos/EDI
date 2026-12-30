package io.github.ythibos.edi.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.ReleaseLabels;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;

class ChecksVerdictTest {

    private static final String PUBLISHED = "2222";
    private static final ReleaseLabels LABELS = new ReleaseLabels(List.of("release::patch", "release::minor"), "release::patch");
    private static final ChecksRule CI_RUNS = new ChecksRule(true, false, Optional.empty());
    private static final ChecksRule SKIPPED_PASSES = new ChecksRule(true, true, Optional.empty());
    private static final ChecksRule NO_CI = new ChecksRule(false, false, Optional.empty());
    private static final ChecksRule RELEASES_BY_LABEL = new ChecksRule(true, false, Optional.of(LABELS));

    @Test
    void readsARequestReadyForReviewOnlyWhenItsChecksPassedAndItMergesCleanlyAtThePublishedHead() {
        assertThat(ChecksVerdict.on(request(PUBLISHED, HeadChecks.PASSED, Mergeability.MERGEABLE), PUBLISHED, CI_RUNS))
                .isEqualTo(ChecksVerdict.READY_FOR_REVIEW);
        assertThat(ChecksVerdict.on(request("3333", HeadChecks.PASSED, Mergeability.MERGEABLE), PUBLISHED, CI_RUNS)).as("another head")
                .isEqualTo(ChecksVerdict.HEAD_AWAITED);
        assertThat(ChecksVerdict.on(request(PUBLISHED, HeadChecks.UNDECIDED, Mergeability.MERGEABLE), PUBLISHED, CI_RUNS)).as("checks still running")
                .isEqualTo(ChecksVerdict.CHECKS_AWAITED);
        assertThat(ChecksVerdict.on(request(PUBLISHED, HeadChecks.PASSED, Mergeability.UNDECIDED), PUBLISHED, CI_RUNS)).as("mergeability not computed")
                .isEqualTo(ChecksVerdict.MERGEABILITY_AWAITED);
    }

    @Test
    void readsAFailingCheckOrAConflictAtThePublishedHeadAsTheWorkersToFix() {
        assertThat(ChecksVerdict.on(request(PUBLISHED, HeadChecks.FAILED, Mergeability.MERGEABLE), PUBLISHED, CI_RUNS)).isEqualTo(ChecksVerdict.FAILING);
        assertThat(ChecksVerdict.on(request(PUBLISHED, HeadChecks.UNDECIDED, Mergeability.CONFLICTING), PUBLISHED, CI_RUNS))
                .isEqualTo(ChecksVerdict.CONFLICTING);
        assertThat(ChecksVerdict.on(request("3333", HeadChecks.FAILED, Mergeability.CONFLICTING), PUBLISHED, CI_RUNS)).as("another head")
                .isEqualTo(ChecksVerdict.HEAD_AWAITED);
    }

    @Test
    void readsNoCheckWhereTheProjectsCiDoesNotRunButStillReadsAConflict() {
        assertThat(ChecksVerdict.on(request(PUBLISHED, HeadChecks.UNDECIDED, Mergeability.MERGEABLE), PUBLISHED, NO_CI))
                .isEqualTo(ChecksVerdict.READY_FOR_REVIEW);
        assertThat(ChecksVerdict.on(request(PUBLISHED, HeadChecks.FAILED, Mergeability.MERGEABLE), PUBLISHED, NO_CI)).as("no CI finding")
                .isEqualTo(ChecksVerdict.READY_FOR_REVIEW);
        assertThat(ChecksVerdict.on(request(PUBLISHED, HeadChecks.UNDECIDED, Mergeability.CONFLICTING), PUBLISHED, NO_CI))
                .isEqualTo(ChecksVerdict.CONFLICTING);
    }

    @Test
    void readsASkippedPipelineAsTheProjectsRuleSaysAndNeverWaitsForIt() {
        Delivery skipped = request(PUBLISHED, HeadChecks.SKIPPED, Mergeability.MERGEABLE);

        assertThat(ChecksVerdict.on(skipped, PUBLISHED, SKIPPED_PASSES)).isEqualTo(ChecksVerdict.READY_FOR_REVIEW);
        assertThat(ChecksVerdict.on(skipped, PUBLISHED, CI_RUNS)).isEqualTo(ChecksVerdict.SKIPPED);
        assertThat(ChecksVerdict.on(skipped, PUBLISHED, NO_CI)).as("no check is read").isEqualTo(ChecksVerdict.READY_FOR_REVIEW);
    }

    @Test
    void readsARequestReadyOnlyWithOneOfTheLabelsItsProjectReleasesBy() {
        MergeRequestView passed = view(MergeRequestState.OPEN, PUBLISHED, HeadChecks.PASSED, Mergeability.MERGEABLE);

        assertThat(ChecksVerdict.on(request(PUBLISHED, HeadChecks.PASSED, Mergeability.MERGEABLE), PUBLISHED, RELEASES_BY_LABEL))
                .isEqualTo(ChecksVerdict.WITHOUT_ITS_RELEASE_LABEL);
        assertThat(ChecksVerdict.on(delivery(labelled(passed, "bug")), PUBLISHED, RELEASES_BY_LABEL)).isEqualTo(ChecksVerdict.WITHOUT_ITS_RELEASE_LABEL);
        assertThat(ChecksVerdict.on(delivery(labelled(passed, "release::minor")), PUBLISHED, RELEASES_BY_LABEL))
                .isEqualTo(ChecksVerdict.READY_FOR_REVIEW);
    }

    @Test
    void stopsReadingARequestNoLongerOpen() {
        Delivery open = request(PUBLISHED, HeadChecks.UNDECIDED, Mergeability.UNDECIDED);
        Delivery closed = open.observed(view(MergeRequestState.CLOSED, PUBLISHED, HeadChecks.UNDECIDED, Mergeability.UNDECIDED), new BaseBranch("main"),
                Instant.EPOCH);

        assertThat(ChecksVerdict.on(closed, PUBLISHED, CI_RUNS)).isEqualTo(ChecksVerdict.NO_LONGER_OPEN);
    }

    private static Delivery request(String head, HeadChecks checks, Mergeability mergeability) {
        return delivery(view(MergeRequestState.OPEN, head, checks, mergeability));
    }

    private static Delivery delivery(MergeRequestView view) {
        return Delivery.of(new TaskId("fit-lamp"), view, new BaseBranch("main"), Instant.EPOCH);
    }

    private static MergeRequestView labelled(MergeRequestView view, String label) {
        return new MergeRequestView(view.address(), view.state(), view.draft(), view.sourceBranch(), view.targetBranch(), view.headCommit(), view.checks(),
                view.mergeability(), view.landedCommit(), view.mergedAt(), List.of(label));
    }

    private static MergeRequestView view(MergeRequestState state, String head, HeadChecks checks, Mergeability mergeability) {
        MergeRequestAddress address = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 7);
        return new MergeRequestView(address, state, true, "feature/HRN-3", "main", head, checks, mergeability, null, null, List.of());
    }
}
