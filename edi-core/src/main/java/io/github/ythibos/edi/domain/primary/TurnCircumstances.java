package io.github.ythibos.edi.domain.primary;

public record TurnCircumstances(boolean workInFlight, boolean waitIsLive, boolean waitAskedFor, boolean answerUndelivered, boolean headingsMissing) {

    boolean leaveWorkUnheard() {
        return workInFlight && !waitIsLive;
    }

    boolean leaveAnIdleSessionNotListening() {
        return !workInFlight && !waitIsLive && !waitAskedFor;
    }
}
