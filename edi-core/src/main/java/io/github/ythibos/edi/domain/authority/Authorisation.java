package io.github.ythibos.edi.domain.authority;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;

public record Authorisation(UUID session, TaskId task, WorkKey plan, CaptainWordAct act, String verbatim, Instant saidAt) {

    public Authorisation {
        Objects.requireNonNull(session, "The captain's word is heard in a primary session.");
        Objects.requireNonNull(saidAt, "The captain's word records when it was given.");
        if (verbatim.isBlank()) {
            throw new IllegalArgumentException("The captain's word is the captain's own words.");
        }
        if (task != null && plan != null) {
            throw new IllegalArgumentException("The captain's word is on one task or on one plan, never both.");
        }
        if (act != null && !act.mayBeSaidOnNoTask() && task == null && plan == null) {
            throw new IllegalArgumentException("The captain's word for " + act.word() + " is on " + act.subjects() + ".");
        }
        if (act != null && !act.mayBeSaidOnAPlan() && plan != null) {
            throw new IllegalArgumentException("The captain's word for " + act.word() + " is on " + act.subjects() + ", never on a plan.");
        }
        if (plan != null && act == null) {
            throw new IllegalArgumentException("The captain's word on the plan " + plan + " is for one act.");
        }
    }

    public boolean concernsTheHome() {
        return task == null && plan == null;
    }

    public boolean concernsThePlan(WorkKey other) {
        return other.equals(plan);
    }

    public boolean concerns(TaskId other) {
        return other.equals(task);
    }

    public boolean isGeneral() {
        return act == null;
    }

    public boolean isFor(CaptainWordAct other) {
        return other == act;
    }
}
