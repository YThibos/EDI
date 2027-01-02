package io.github.ythibos.edi.domain.dispatch;

import java.util.Objects;

import io.github.ythibos.edi.domain.project.WorkKey;

public record CaptainOverride(Route route, String reason, WorkKey liftedByPlan) {

    public CaptainOverride {
        Objects.requireNonNull(route, "The captain's override names the model to run on.");
        reason = Objects.requireNonNullElse(reason, "").strip();
        if (reason.isEmpty()) {
            throw new IllegalArgumentException("An override of the dispatch rules records the captain's reason for it.");
        }
    }

    public CaptainOverride(Route route, String reason) {
        this(route, reason, null);
    }

    public static CaptainOverride liftedByThePlan(WorkKey plan, Route route) {
        return new CaptainOverride(route, "the effort word for the plan " + plan, plan);
    }

    public boolean namesOnlyAnEffort() {
        return liftedByPlan != null;
    }

    public ChosenRoute chosen() {
        return ChosenRoute.chosenBy(route, "the captain's override: " + reason);
    }
}
