package io.github.ythibos.edi.domain.delivery;

import java.util.Arrays;
import java.util.Locale;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;

public enum CheckVerdict {
    PASSED,
    FAILED;

    public static CheckVerdict named(String word) {
        return Arrays.stream(values())
                .filter(verdict -> verdict.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new Refusal(Rule.STEP_EVIDENCE, "A check's verdict is passed or failed, not " + word + "."));
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }
}
