package io.github.ythibos.edi.domain.primary;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import io.github.ythibos.edi.domain.authority.TypedMessage;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.worker.UsageLimit;

public record PrimarySession(
        UUID id,
        Instant startedAt,
        SessionProcess process,
        Instant claimedAt,
        PrimaryTurn turn,
        Instant typedAt,
        String notification,
        Instant notifiedAt,
        UsageLimit limit,
        Instant limitReachedAt,
        Instant endedAt,
        Instant sitrepOpenedAt,
        Instant waitAskedForAt) {

    public PrimarySession {
        Objects.requireNonNull(id, "A primary session is named by its Claude Code session id.");
        Objects.requireNonNull(startedAt, () -> "Session " + id + " records when it started.");
    }

    public static PrimarySession started(UUID id, SessionProcess process, Instant at) {
        return new PrimarySession(id, at, process, null, null, null, null, null, null, null, null, null, null);
    }

    public PrimarySession restarted(SessionProcess restartedProcess) {
        return new PrimarySession(id, startedAt, restartedProcess == null ? process : restartedProcess, claimedAt,
                turn, typedAt, notification, notifiedAt, limit, limitReachedAt, null, null, waitAskedForAt);
    }

    public PrimarySession claimed(Instant at) {
        return new PrimarySession(id, startedAt, process, at, turn, typedAt,
                notification, notifiedAt, limit, limitReachedAt, endedAt, sitrepOpenedAt, waitAskedForAt);
    }

    public PrimarySession promptSubmitted(TurnKind kind, PromptId promptId, Instant at) {
        return new PrimarySession(id, startedAt, process, claimedAt, turnAfter(kind, promptId, at),
                kind == TurnKind.TYPED ? at : typedAt, notification, notifiedAt, limit, limitReachedAt, endedAt, null, waitAskedForAt);
    }

    public PrimarySession settledAsTypedAt(Instant at, Instant claimMoment) {
        return new PrimarySession(id, startedAt, process, laterOf(claimedAt, claimMoment), turnOfTheMessageTypedAt(at), laterOf(typedAt, at),
                notification, notifiedAt, limit, limitReachedAt, endedAt, sitrepOpenedAt, waitAskedForAt);
    }

    public PrimarySession settledAsScheduledAt(Instant at) {
        return turn == null || turn.startedAfter(at) ? this : withTurn(turn.raisedTo(PromptOrigin.SCHEDULED_TASK.turnKind()));
    }

    public PrimarySession dialogAnswered(PromptId promptId, Instant at) {
        PrimarySession asking = movedToTheTurnOf(promptId, at);
        return asking.turn == null ? asking : asking.withTurn(asking.turn.joinedBy(TurnKind.TYPED));
    }

    public PrimarySession movedToTheTurnOf(PromptId promptId, Instant at) {
        return turn != null && turn.isNotTheTurnOf(promptId) ? withTurn(PrimaryTurn.startedBy(promptId, TurnKind.UPKEEP, at)) : this;
    }

    public PrimarySession stopHeld(TurnEnd hold, Reply reply, Instant at) {
        PrimarySession held = withTurn(turn.stopHeld(hold, reply));
        return hold.asksAnIdleSessionToListen() ? held.askedForAWait(at) : held;
    }

    public PrimarySession turnEnded() {
        return new PrimarySession(id, startedAt, process, claimedAt, turn, typedAt, notification, notifiedAt, null, null, endedAt, null, waitAskedForAt);
    }

    public PrimarySession notified(String kind, Instant at) {
        return new PrimarySession(id, startedAt, process, claimedAt, turn, typedAt, kind, at, limit, limitReachedAt, endedAt, sitrepOpenedAt, waitAskedForAt);
    }

    public PrimarySession stoppedOn(UsageLimit reached, Instant at) {
        return new PrimarySession(id, startedAt, process, claimedAt, turn, typedAt, notification, notifiedAt, reached, at, endedAt, sitrepOpenedAt, waitAskedForAt);
    }

    public PrimarySession ended(Instant at) {
        return new PrimarySession(id, startedAt, null, claimedAt, turn, typedAt,
                notification, notifiedAt, limit, limitReachedAt, at, sitrepOpenedAt, null);
    }

    public PrimarySession openedAgainByTheMessageTypedAt(Instant at) {
        return endedAt == null || endedAt.isAfter(at) ? this
                : new PrimarySession(id, startedAt, process, claimedAt, turn, typedAt, notification, notifiedAt, limit, limitReachedAt, null, sitrepOpenedAt,
                        waitAskedForAt);
    }

    public PrimarySession runningIn(SessionProcess observed) {
        return new PrimarySession(id, startedAt, observed, claimedAt, turn, typedAt,
                notification, notifiedAt, limit, limitReachedAt, endedAt, sitrepOpenedAt, waitAskedForAt);
    }

    public PrimarySession sitrepOpened(Instant at) {
        return new PrimarySession(id, startedAt, process, claimedAt, turn, typedAt, notification, notifiedAt, limit, limitReachedAt, endedAt, at, waitAskedForAt);
    }

    public boolean isInATurnTheCaptainTyped() {
        return turn != null && turn.isTypedByTheCaptain();
    }

    public boolean isInTheTurnThatTook(TypedMessage message) {
        return turn != null && !turn.startedAfter(message.sentAt());
    }

    public TurnKind turnKind() {
        return turn == null ? TurnKind.UPKEEP : turn.kind();
    }

    public Reply answerEndedBy(Reply last) {
        return turn == null ? last : turn.answerEndedBy(last);
    }

    public boolean wasTypedInAfter(Instant at) {
        return typedAt != null && typedAt.isAfter(at);
    }

    public boolean wasAskedForAWaitSince(Optional<Instant> lastStreamStartedAt) {
        return waitAskedForAt != null && lastStreamStartedAt.filter(waitAskedForAt::isBefore).isEmpty();
    }

    public boolean isEnded() {
        return endedAt != null;
    }

    public boolean isRecordedInAnotherProcessThan(Long pid) {
        return process != null && (pid == null || process.pid() != pid);
    }

    public boolean hasClaimedTheRole() {
        return claimedAt != null;
    }

    public boolean showsTheSitrepItsStartOpened() {
        return sitrepOpenedAt != null;
    }

    private PrimaryTurn turnAfter(TurnKind kind, PromptId promptId, Instant at) {
        boolean joins = kind != TurnKind.TYPED && turn != null && turn.runsOn(promptId);
        return joins ? turn.joinedBy(kind) : PrimaryTurn.startedBy(promptId, kind, at);
    }

    private static Instant laterOf(Instant known, Instant given) {
        return known != null && known.isAfter(given) ? known : given;
    }

    private PrimaryTurn turnOfTheMessageTypedAt(Instant at) {
        return turn == null || turn.startedAfter(at) ? turn : turn.countedAsTypedAt(at);
    }

    private PrimarySession withTurn(PrimaryTurn newTurn) {
        return new PrimarySession(id, startedAt, process, claimedAt, newTurn, typedAt,
                notification, notifiedAt, limit, limitReachedAt, endedAt, sitrepOpenedAt, waitAskedForAt);
    }

    private PrimarySession askedForAWait(Instant at) {
        return new PrimarySession(id, startedAt, process, claimedAt, turn, typedAt,
                notification, notifiedAt, limit, limitReachedAt, endedAt, sitrepOpenedAt, at);
    }
}
