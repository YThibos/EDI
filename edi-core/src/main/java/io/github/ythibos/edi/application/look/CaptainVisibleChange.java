package io.github.ythibos.edi.application.look;

import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import io.github.ythibos.edi.adapter.store.LoggedEvent;
import io.github.ythibos.edi.application.presence.Setback;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;

public record CaptainVisibleChange(Kind kind, TaskId task, String title, String reason, Instant at) {

    public enum Kind {
        LANDED,
        READY,
        REPORT_READY,
        FAILED,
        BLOCKED,
        CHANGING,
        DECISION_ANSWERED_ELSEWHERE
    }

    public static final Set<String> EVENTS = eventTypes();

    public static CaptainVisibleChange of(Kind kind, LoggedEvent event, String title) {
        return new CaptainVisibleChange(kind, event.task(), title, reasonOf(event), event.at());
    }

    public static Optional<Kind> kindOf(LoggedEvent event) {
        return switch (event.type()) {
            case "StageChanged" -> kindOfStageReached(TaskStage.named(event.text("to")));
            case "StatusReported" -> kindOfStatus(StatusState.named(event.text("state")));
            case "DecisionAnswered" -> kindOfAnswerGivenIn(AnswerChannel.named(event.text("channel")));
            default -> Setback.isOne(event) ? Optional.of(Kind.FAILED) : Optional.empty();
        };
    }

    public static boolean isAHandOver(LoggedEvent event) {
        return event.type().equals("StageChanged") && TaskStage.named(event.text("to")) == TaskStage.DELIVERED;
    }

    private static Optional<Kind> kindOfStageReached(TaskStage stage) {
        return switch (stage) {
            case LANDED -> Optional.of(Kind.LANDED);
            case READY -> Optional.of(Kind.READY);
            case CHANGING -> Optional.of(Kind.CHANGING);
            case QUEUED, WORKING, DELIVERED, MERGED, RETIRED, DROPPED -> Optional.empty();
        };
    }

    private static Optional<Kind> kindOfStatus(StatusState state) {
        return switch (state) {
            case FAILED -> Optional.of(Kind.FAILED);
            case BLOCKED -> Optional.of(Kind.BLOCKED);
            case WORKING, NEEDS_DECISION, PAUSED, DONE, RESOLVED -> Optional.empty();
        };
    }

    private static Optional<Kind> kindOfAnswerGivenIn(AnswerChannel channel) {
        return channel == AnswerChannel.CHAT ? Optional.empty() : Optional.of(Kind.DECISION_ANSWERED_ELSEWHERE);
    }

    private static String reasonOf(LoggedEvent event) {
        return switch (event.type()) {
            case "StageChanged" -> event.text("reason");
            case "StatusReported" -> event.text("text");
            case "DecisionAnswered" -> event.text("verbatim");
            default -> Setback.detailOf(event);
        };
    }

    private static Set<String> eventTypes() {
        Set<String> types = new HashSet<>(Setback.EVENTS);
        types.addAll(Set.of("StageChanged", "StatusReported", "DecisionAnswered"));
        return Set.copyOf(types);
    }
}
