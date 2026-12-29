package io.github.ythibos.edi.web.speech;

import io.github.ythibos.edi.web.RequestValues;

record SpeechRequest(String to) {

    private static final String ON = "on";
    private static final String OFF = "off";

    boolean switchesOn() {
        return switch (RequestValues.required(to, "switch, on or off,").strip()) {
            case ON -> true;
            case OFF -> false;
            default -> throw new IllegalArgumentException("Speech is switched on or off, never \"" + to + "\".");
        };
    }
}
