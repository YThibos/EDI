package io.github.ythibos.edi.domain.visor;

import java.util.Locale;

public enum Visor {
    IDLE,
    QUESTION,
    WORKING;

    public static Visor showing(int waitingOnTheCaptain, int workersAtWork) {
        if (waitingOnTheCaptain > 0) {
            return QUESTION;
        }
        return workersAtWork > 0 ? WORKING : IDLE;
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }
}
