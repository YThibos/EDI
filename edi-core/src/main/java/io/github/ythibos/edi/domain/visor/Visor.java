package io.github.ythibos.edi.domain.visor;

import java.util.Locale;

public enum Visor implements Face {
    IDLE,
    QUESTION,
    WORKING,
    SPEAKING;

    public static Visor showing(int waitingOnTheCaptain, boolean workUnderWay) {
        if (waitingOnTheCaptain > 0) {
            return QUESTION;
        }
        return workUnderWay ? WORKING : IDLE;
    }

    @Override
    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean givesWayToAnExpression() {
        return this != QUESTION && this != SPEAKING;
    }
}
