package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.task.BaseBranch;

public record MergeRequestView(
        MergeRequestAddress address,
        MergeRequestState state,
        boolean draft,
        String sourceBranch,
        String targetBranch,
        String headCommit,
        HeadChecks checks,
        Mergeability mergeability,
        String landedCommit,
        Instant mergedAt,
        List<String> labels) {

    private static final int SHORT_COMMIT = 12;

    public MergeRequestView {
        labels = List.copyOf(labels);
        Objects.requireNonNull(address, "A merge request is seen at its address.");
        Objects.requireNonNull(state, () -> address + " is seen open, merged or closed.");
        Objects.requireNonNull(mergeability, () -> address + " is seen mergeable, conflicting or undecided.");
        if (state == MergeRequestState.MERGED && (landedCommit == null || landedCommit.isBlank())) {
            throw new IllegalArgumentException(address + " is merged, so the forge names the commit it landed on its base.");
        }
        if (state == MergeRequestState.MERGED && mergedAt == null) {
            throw new IllegalArgumentException(address + " is merged, so the forge names when it was merged.");
        }
    }

    public MergeRequestView(MergeRequestAddress address, MergeRequestState state, boolean draft, String sourceBranch, String targetBranch,
            String headCommit, HeadChecks checks, Mergeability mergeability, String landedCommit, Instant mergedAt) {
        this(address, state, draft, sourceBranch, targetBranch, headCommit, checks, mergeability, landedCommit, mergedAt, List.of());
    }

    public static Optional<MergeRequestView> deliveryAmong(List<MergeRequestView> fromOneBranch, Predicate<MergeRequestView> ownedMerge) {
        return openAmong(fromOneBranch).or(() -> latestMergeAmong(fromOneBranch, ownedMerge));
    }

    public static Optional<MergeRequestView> openAmong(List<MergeRequestView> fromOneBranch) {
        return fromOneBranch.stream().filter(request -> request.state() == MergeRequestState.OPEN).findFirst();
    }

    private static Optional<MergeRequestView> latestMergeAmong(List<MergeRequestView> fromOneBranch, Predicate<MergeRequestView> ownedMerge) {
        return fromOneBranch.stream().filter(MergeRequestView::isMerged).filter(ownedMerge).max(Comparator.comparing(MergeRequestView::mergedAt));
    }

    public boolean isMerged() {
        return state == MergeRequestState.MERGED;
    }

    public boolean targets(BaseBranch base) {
        return base.name().equals(targetBranch);
    }

    public boolean isMergedIntoTheBase(BaseBranch base) {
        return isMerged() && targets(base);
    }

    public String stackedOn(BaseBranch base) {
        return targets(base) ? null : targetBranch;
    }

    public boolean mergedSince(Instant moment) {
        return isMerged() && !mergedAt.isBefore(moment);
    }

    public List<String> gapsAsTheDeliveryOf(BranchName branch, BaseBranch base, String head) {
        List<String> gaps = new ArrayList<>();
        if (state == MergeRequestState.CLOSED) {
            gaps.add(address + " is closed without a merge");
        }
        if (!branch.toString().equals(sourceBranch)) {
            gaps.add(address + " comes from " + sourceBranch + ", not from " + branch);
        }
        if (!targets(base)) {
            gaps.add(address + " targets " + targetBranch + ", not " + base);
        }
        if (!head.equals(headCommit)) {
            gaps.add(address + " shows head " + abbreviated(headCommit) + ", but the isolated copy is at " + abbreviated(head)
                    + "; push the copy's head first");
        }
        return List.copyOf(gaps);
    }

    public List<String> gapsAsTheHandOverOf(BranchName branch, BaseBranch base, String head) {
        List<String> gaps = new ArrayList<>(gapsAsTheDeliveryOf(branch, base, head));
        if (state == MergeRequestState.OPEN) {
            gaps.addAll(gapsWhileOpen());
        }
        return List.copyOf(gaps);
    }

    private List<String> gapsWhileOpen() {
        List<String> gaps = new ArrayList<>();
        if (mergeability == Mergeability.CONFLICTING) {
            gaps.add(address + " conflicts with " + targetBranch + "; merge " + targetBranch + " into " + sourceBranch + " with a merge commit");
        }
        if (checks == HeadChecks.FAILED) {
            gaps.add("the checks on " + address + " fail on its head " + abbreviated(headCommit) + "; make them pass");
        }
        return gaps;
    }

    private static String abbreviated(String commit) {
        return commit == null ? "none" : commit.substring(0, Math.min(commit.length(), SHORT_COMMIT));
    }
}
