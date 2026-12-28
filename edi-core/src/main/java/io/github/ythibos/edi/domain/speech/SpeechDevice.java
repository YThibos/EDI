package io.github.ythibos.edi.domain.speech;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public enum SpeechDevice {
    CPU,
    CUDA;

    public static final SpeechDevice UNNAMED = CPU;

    private static final int NORMAL_PRIORITY = 0;
    private static final int LOWEST_PRIORITY = 19;

    public static SpeechDevice named(String name) {
        return Arrays.stream(values()).filter(device -> device.profileName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("speech.device holds \"" + name + "\", which is not a device speech runs on: "
                        + Arrays.stream(values()).map(SpeechDevice::profileName).collect(Collectors.joining(" or ")) + "."));
    }

    public String profileName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public int usualPriority() {
        return this == CUDA ? NORMAL_PRIORITY : LOWEST_PRIORITY;
    }
}
