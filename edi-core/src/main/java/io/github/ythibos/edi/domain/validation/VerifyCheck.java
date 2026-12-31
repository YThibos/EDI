package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;

public enum VerifyCheck {
    QUICK_CHECKS("quick-checks", "the quick checks", "the project's quick checks"),
    VERIFY("verify", "the verify command", "the project's full build and its tests"),
    NATIVE_BUILD("native-build", "the native quick build", "the native build"),
    PUBLISH_CHECK("publish-check", "the publish check", "the scan for secrets and private details");

    private final String word;
    private final String words;
    private final String forTheRequestsReaders;

    VerifyCheck(String word, String words, String forTheRequestsReaders) {
        this.word = word;
        this.words = words;
        this.forTheRequestsReaders = forTheRequestsReaders;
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

    public String forTheRequestsReaders() {
        return forTheRequestsReaders;
    }

    public String logFile() {
        return word + ".log";
    }
}
