package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;

public enum VerifyCheck {
    QUICK_CHECKS("quick-checks", "the quick checks"),
    VERIFY("verify", "the verify command"),
    NATIVE_BUILD("native-build", "the native quick build"),
    PUBLISH_CHECK("publish-check", "the publish check");

    private final String word;
    private final String words;

    VerifyCheck(String word, String words) {
        this.word = word;
        this.words = words;
    }

    public static VerifyCheck named(String word) {
        return Arrays.stream(values())
                .filter(check -> check.word.equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A verify check is one of " + Arrays.toString(values()) + ", not " + word + "."));
    }

    public String word() {
        return word;
    }

    public String words() {
        return words;
    }

    public String logFile() {
        return word + ".log";
    }
}
