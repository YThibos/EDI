package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;
import java.util.Optional;

public enum ValidationSetting {
    NO_MISTAKES("no-mistakes"),
    SHADOW("shadow"),
    EDI("edi");

    private final String word;

    ValidationSetting(String word) {
        this.word = word;
    }

    public static ValidationSetting named(String word) {
        return Arrays.stream(values())
                .filter(setting -> setting.word.equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A project's validation is no-mistakes, shadow or edi, not " + word + "."));
    }

    public String word() {
        return word;
    }

    public boolean marksTheRequestReady() {
        return this == EDI;
    }

    public Optional<ValidationRole> roleOfEdisValidations() {
        return switch (this) {
            case NO_MISTAKES -> Optional.empty();
            case SHADOW -> Optional.of(ValidationRole.SHADOW);
            case EDI -> Optional.of(ValidationRole.RECORD);
        };
    }
}
