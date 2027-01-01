package io.github.ythibos.edi.domain.validation;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.worker.BootId;
import io.github.ythibos.edi.domain.worker.LimitPark;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.domain.worker.UsageLimit;
import io.github.ythibos.edi.domain.worker.WorkerWindow;

public record Reviewer(
        ValidationId validation,
        ReviewerKind kind,
        int round,
        int attempt,
        UUID session,
        LoginName login,
        WorkerWindow window,
        Instant launchedAt,
        BootId boot,
        String rulesCommit,
        String transcript,
        LimitPark limitPark,
        Instant resumedAt,
        TokenUsage tokens,
        int refusedStops,
        Instant reportedAt,
        Instant endedAt,
        CutOff cutOff) {

    public static final int FIRST_ATTEMPT = 1;
    public static final int STOPS_REFUSED_AT_MOST = 3;

    public Reviewer {
        Objects.requireNonNull(validation, "A reviewer reviews a validation.");
        Objects.requireNonNull(kind, () -> "The reviewer of " + validation + " reads the change or runs it end to end.");
        if (round < Validation.FIRST_ROUND) {
            throw new IllegalArgumentException("The review rounds of " + validation + " are numbered from 1: " + round);
        }
        if (attempt < FIRST_ATTEMPT) {
            throw new IllegalArgumentException("The attempts at a review of " + validation + " are numbered from 1: " + attempt);
        }
        Objects.requireNonNull(session, () -> "The reviewer of " + validation + " has the session id chosen for it.");
        Objects.requireNonNull(login, () -> "The reviewer of " + validation + " runs on a named Claude login.");
        Objects.requireNonNull(window, () -> "The reviewer of " + validation + " lives in a recorded tmux window.");
        Objects.requireNonNull(launchedAt, () -> "The reviewer of " + validation + " records when it was launched.");
        Objects.requireNonNull(tokens, () -> "The reviewer of " + validation + " counts the tokens it spent.");
        if (refusedStops < 0) {
            throw new IllegalArgumentException("The reviewer of " + validation + " counts the stops refused to it from 0: " + refusedStops);
        }
    }

    public static Reviewer launched(Validation validation, ReviewerKind kind, UUID session, LoginName login, WorkerWindow window, Instant at,
            BootId boot, ReviewRules rules) {
        return new Reviewer(validation.id(), kind, validation.round(), FIRST_ATTEMPT, session, login, window, at, boot, rules.commit(), null, null, null,
                TokenUsage.NONE, 0, null, null, null);
    }

    public Reviewer startingAgainAfter(Reviewer cutOffBefore) {
        return new Reviewer(validation, kind, round, cutOffBefore.attempt + 1, session, login, window, launchedAt, boot, rulesCommit, transcript,
                limitPark, resumedAt, tokens, refusedStops, reportedAt, endedAt, cutOff);
    }

    public Reviewer withTranscript(String path) {
        return new Reviewer(validation, kind, round, attempt, session, login, window, launchedAt, boot, rulesCommit, path, limitPark, resumedAt, tokens,
                refusedStops, reportedAt, endedAt, cutOff);
    }

    public Reviewer parkedOn(UsageLimit limit, Instant at) {
        return new Reviewer(validation, kind, round, attempt, session, login, window, launchedAt, boot, rulesCommit, transcript, new LimitPark(limit, at),
                resumedAt, tokens, refusedStops, reportedAt, endedAt, cutOff);
    }

    public Reviewer resumed(Instant at) {
        return new Reviewer(validation, kind, round, attempt, session, login, window, launchedAt, boot, rulesCommit, transcript, null, at, tokens,
                refusedStops, reportedAt, endedAt, cutOff);
    }

    public Reviewer ended(TokenUsage spent, Instant at) {
        return new Reviewer(validation, kind, round, attempt, session, login, window, launchedAt, boot, rulesCommit, transcript, null, resumedAt, spent,
                refusedStops, reportedAt, at, cutOff);
    }

    public Reviewer reported(TokenUsage spent, Instant at) {
        return new Reviewer(validation, kind, round, attempt, session, login, window, launchedAt, boot, rulesCommit, transcript, null, resumedAt, spent,
                refusedStops, at, at, cutOff);
    }

    public Reviewer cutOff(CutOff why, TokenUsage spent, Instant at) {
        return new Reviewer(validation, kind, round, attempt, session, login, window, launchedAt, boot, rulesCommit, transcript, null, resumedAt,
                spent, refusedStops, reportedAt, at, why);
    }

    public Reviewer refusedAStop() {
        return new Reviewer(validation, kind, round, attempt, session, login, window, launchedAt, boot, rulesCommit, transcript, limitPark, resumedAt, tokens,
                refusedStops + 1, reportedAt, endedAt, cutOff);
    }

    public Finding judged(Finding raised) {
        return raised.judgedAgainst(rulesCommit);
    }

    public boolean isReviewing() {
        return endedAt == null;
    }

    public boolean reported() {
        return reportedAt != null;
    }

    public boolean wasCutOff() {
        return cutOff != null;
    }

    public boolean fellSilent() {
        return wasCutOff() && cutOff.isBySilence();
    }

    public boolean mayStillBeToldToReport() {
        return refusedStops < STOPS_REFUSED_AT_MOST;
    }

    public boolean isParked() {
        return limitPark != null;
    }

    public boolean isDueToResume(Instant now) {
        return isParked() && limitPark.limit().hasResetBy(now);
    }

    public Instant turnStartedAt() {
        return resumedAt == null ? launchedAt : resumedAt;
    }

    public Duration silenceAt(Instant now, Optional<Instant> lastWritten) {
        Instant quietSince = Stream.of(Optional.of(turnStartedAt()), lastWritten, limitResetAt())
                .flatMap(Optional::stream)
                .max(Comparator.naturalOrder())
                .orElseThrow();
        return Duration.between(quietSince, now);
    }

    public boolean wasLaunchedBefore(BootId current) {
        return boot != null && !boot.equals(current);
    }

    private Optional<Instant> limitResetAt() {
        return Optional.ofNullable(limitPark).map(park -> park.limit().resetsAt());
    }
}
