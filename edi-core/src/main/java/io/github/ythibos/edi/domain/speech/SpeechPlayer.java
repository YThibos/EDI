package io.github.ythibos.edi.domain.speech;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public enum SpeechPlayer {
    PULSE,
    WINDOWS;

    public static final SpeechPlayer UNNAMED = PULSE;

    public static SpeechPlayer named(String name) {
        return Arrays.stream(values()).filter(player -> player.profileName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("speech.player holds \"" + name + "\", which is not a player speech plays through: "
                        + Arrays.stream(values()).map(SpeechPlayer::profileName).collect(Collectors.joining(" or ")) + "."));
    }

    public String profileName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
