package io.github.ythibos.edi.domain.primary;

public record TurnCircumstances(boolean workInFlight, boolean waitIsLive, boolean answerUndelivered, boolean headingsMissing) {

    boolean needsAWait() {
        return workInFlight && !waitIsLive;
    }
}
