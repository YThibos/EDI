package io.github.ythibos.edi.domain.speech;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public enum SpeechDevice {
    CPU,
    CUDA;

    public static final SpeechDevice UNNAMED = CPU;

    public static SpeechDevice named(String name) {
        return Arrays.stream(values()).filter(device -> device.profileName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("speech.device holds \"" + name + "\", which is not a device speech runs on: "
                        + Arrays.stream(values()).map(SpeechDevice::profileName).collect(Collectors.joining(" or ")) + "."));
    }

    public String profileName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
