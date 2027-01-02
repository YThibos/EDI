package io.github.ythibos.edi.domain.visor;

import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.BranchDeliveryFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.ChangeNotApplied;
import io.github.ythibos.edi.domain.event.DomainEvent.DeferredLaunchFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftMerged;
import io.github.ythibos.edi.domain.event.DomainEvent.StatusReported;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerAskedToTrust;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerLaunchFailed;
import io.github.ythibos.edi.domain.status.StatusReport;

public enum Expression implements Face {
    READING,
    SERIOUS,
    SMILE,
    SMIRK,
    PLEASED,
    GLANCE;

    private static final Duration A_MESSAGE_IS_READ_FOR = Duration.ofSeconds(2);

    public static Optional<Expression> causedBy(DomainEvent event) {
        return Optional.ofNullable(switch (event) {
            case StatusReported reported -> causedBy(reported.report());
            case WorkerLaunchFailed _, WorkerAskedToTrust _, DeferredLaunchFailed _, BranchDeliveryFailed _, ChangeNotApplied _ -> SERIOUS;
            case DraftMerged _ -> PLEASED;
            default -> null;
        });
    }

    public static Expression named(String word) {
        return Arrays.stream(values())
                .filter(expression -> expression.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("\"" + word + "\" is no expression; the expressions are " + listed() + "."));
    }

    @Override
    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Duration shownFor(Duration configured) {
        return this == READING ? A_MESSAGE_IS_READ_FOR : configured;
    }

    boolean onlyAnswersAMessage() {
        return this == SMILE || this == SMIRK;
    }

    boolean isNamedOnce() {
        return this == GLANCE;
    }

    private static Expression causedBy(StatusReport report) {
        return switch (report.state()) {
            case FAILED, BLOCKED -> SERIOUS;
            case WORKING, NEEDS_DECISION, PAUSED, DONE -> GLANCE;
            case RESOLVED -> report.isSettledByASteer() ? null : GLANCE;
        };
    }

    private static String listed() {
        return Arrays.stream(values()).map(Expression::word).collect(Collectors.joining(", "));
    }
}
