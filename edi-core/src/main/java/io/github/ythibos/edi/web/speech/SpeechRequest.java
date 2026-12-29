package io.github.ythibos.edi.web.speech;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import io.github.ythibos.edi.domain.speech.SpeechChange;
import io.github.ythibos.edi.web.RequestValues;

record SpeechRequest(String to, List<String> change) {

    private static final String ON = "on";
    private static final String OFF = "off";

    SpeechChange chosenChange() {
        return SpeechChange.parse(switchedOn(), words());
    }

    SpeechChange draft() {
        return words().isEmpty() ? new SpeechChange(Optional.empty(), Map.of()) : SpeechChange.parse(Optional.empty(), words());
    }

    private Optional<Boolean> switchedOn() {
        return Optional.ofNullable(RequestValues.optional(to, SpeechRequest::switchNamed));
    }

    private List<String> words() {
        return RequestValues.each(change, Function.identity());
    }

    private static boolean switchNamed(String word) {
        return switch (word) {
            case ON -> true;
            case OFF -> false;
            default -> throw new IllegalArgumentException("Speech is switched on or off, never \"" + word + "\".");
        };
    }
}
