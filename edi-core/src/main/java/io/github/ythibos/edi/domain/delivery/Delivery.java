package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import io.github.ythibos.edi.domain.publish.TextVerdict;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.StageTrigger.ForgeObserved;
import io.github.ythibos.edi.domain.task.TaskId;

public record Delivery(
        TaskId task,
        MergeRequestAddress address,
        boolean draft,
        String headCommit,
        HeadChecks checks,
        Mergeability mergeability,
        MergeRequestState state,
        String landedCommit,
        String stackedOn,
        String deliveredHead,
        Instant recordedAt,
        Instant observedAt,
        String textRead,
        boolean textRefused,
        List<String> labels,
        boolean seenOutOfDraft) {

    public Delivery {
        Objects.requireNonNull(task, "A delivery is the delivery of a task.");
        Objects.requireNonNull(address, () -> "The delivery of " + task + " names its merge request.");
        Objects.requireNonNull(mergeability, () -> "The delivery of " + task + " is mergeable, conflicting or undecided.");
        Objects.requireNonNull(state, () -> "The delivery of " + task + " is open, merged or closed.");
        labels = List.copyOf(labels);
        Objects.requireNonNull(recordedAt, () -> "The delivery of " + task + " records when it was first seen.");
        Objects.requireNonNull(observedAt, () -> "The delivery of " + task + " records when it was last looked at.");
    }

    public static Delivery of(TaskId task, MergeRequestView view, BaseBranch base, Instant at) {
        return new Delivery(task, view.address(), view.draft(), view.headCommit(), view.checks(), view.mergeability(), view.state(), view.landedCommit(),
                view.stackedOn(base), null, at, at, null, false, view.labels(), !view.draft());
    }

    public Delivery observed(MergeRequestView view, BaseBranch base, Instant at) {
        if (!view.address().equals(address)) {
            throw new IllegalArgumentException("The delivery of " + task + " is " + address + ", not " + view.address() + ".");
        }
        return new Delivery(task, address, view.draft(), view.headCommit(), view.checks(), view.mergeability(), view.state(), view.landedCommit(),
                view.stackedOn(base), deliveredHead, recordedAt, at, textRead, textRefused, view.labels(),
                seenOutOfDraft || !view.draft());
    }

    public Delivery withTextRead(String reading, TextVerdict verdict) {
        return new Delivery(task, address, draft, headCommit, checks, mergeability, state, landedCommit, stackedOn, deliveredHead, recordedAt, observedAt,
                reading,
                !verdict.allowsPosting(), labels, seenOutOfDraft);
    }

    public Delivery recordedAgainAfter(Delivery earlier) {
        return new Delivery(task, address, draft, headCommit, checks, mergeability, state, landedCommit, stackedOn, deliveredHead, recordedAt, observedAt,
                textRead, textRefused, labels, seenOutOfDraft || earlier.address().equals(address) && earlier.seenOutOfDraft());
    }

    public boolean hasRead(String reading) {
        return reading.equals(textRead);
    }

    public boolean movedPastItsDeliveredHead() {
        return deliveredHead != null && !isAtItsDeliveredHead();
    }

    public ForgeObserved asTheForgeShowsIt(Optional<String> whatHoldsTheReview, Optional<ReleaseLabels> releaseLabels) {
        return new ForgeObserved(draft, whatHoldsTheReview, checksFailed(), isAtItsDeliveredHead(), textRefused,
                releaseLabels.filter(this::lacksOneOf).map(ReleaseLabels::inWords));
    }

    public boolean lacksOneOf(ReleaseLabels releaseLabels) {
        return releaseLabels.areMissingFrom(labels);
    }

    public boolean wasPutBackToDraft() {
        return draft && seenOutOfDraft;
    }

    private boolean isAtItsDeliveredHead() {
        return deliveredHead != null && deliveredHead.equals(headCommit);
    }

    public boolean checksPassed() {
        return checks == HeadChecks.PASSED;
    }

    public boolean checksFailed() {
        return checks == HeadChecks.FAILED;
    }

    public boolean checksSkipped() {
        return checks == HeadChecks.SKIPPED;
    }

    public boolean isMergeable() {
        return mergeability == Mergeability.MERGEABLE;
    }

    public boolean conflictsWithItsTarget() {
        return mergeability == Mergeability.CONFLICTING;
    }

    public boolean isOpen() {
        return state == MergeRequestState.OPEN;
    }

    public boolean isClosed() {
        return state == MergeRequestState.CLOSED;
    }

    public boolean isMerged() {
        return state == MergeRequestState.MERGED;
    }

    public boolean isStacked() {
        return stackedOn != null;
    }

    public BaseBranch target(BaseBranch base) {
        return isStacked() ? new BaseBranch(stackedOn) : base;
    }

    public boolean isLanded() {
        return isMerged() && !isStacked();
    }

    public boolean changesWith(MergeRequestView view) {
        return view.state() != state;
    }
}
