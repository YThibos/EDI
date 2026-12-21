package io.github.ythibos.edi.domain.task;

import io.github.ythibos.edi.domain.status.StatusState;

public enum ChangeCause {
    STEER_SENT("a steer was sent"),
    PIPELINE_RUN_STARTED("a pipeline run started"),
    HEAD_VALIDATED_AGAIN("its head is validated again"),
    WORKER_WORKING("its worker is back at work"),
    WORKER_FAILED("its worker reported failed"),
    WORKER_BLOCKED("its worker is blocked"),
    WORKER_ASKS("its worker asks a question"),
    WORKER_PAUSED("its worker paused"),
    REQUEST_HEAD_MOVED("its request's head moved"),
    BASE_MOVED("its base moved"),
    CHECKS_FAILED("its checks fail on its head"),
    REQUEST_CLOSED("its request was closed");

    private final String sentence;

    ChangeCause(String sentence) {
        this.sentence = sentence;
    }

    public static ChangeCause ofItsWorkerReporting(StatusState state) {
        return switch (state) {
            case WORKING, RESOLVED -> WORKER_WORKING;
            case FAILED -> WORKER_FAILED;
            case BLOCKED -> WORKER_BLOCKED;
            case NEEDS_DECISION -> WORKER_ASKS;
            case PAUSED -> WORKER_PAUSED;
            case DONE -> throw new IllegalArgumentException("A done hands the work over again, so it changes nothing.");
        };
    }

    public String sentence() {
        return sentence;
    }
}
