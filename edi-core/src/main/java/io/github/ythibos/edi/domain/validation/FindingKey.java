package io.github.ythibos.edi.domain.validation;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record FindingKey(ValidationId validation, StageName stage, int number) {

    private static final Pattern KEY = Pattern.compile("([a-z]+)-(\\d{1,18})-(\\d{1,9})");

    public FindingKey {
        Objects.requireNonNull(validation, "A finding's key names its validation.");
        Objects.requireNonNull(stage, "A finding's key names the stage that raised it.");
        if (number < 1) {
            throw new IllegalArgumentException("The findings of a stage are numbered from 1: " + number);
        }
    }

    public static FindingKey parse(String text) {
        Matcher key = KEY.matcher(text == null ? "" : text.strip());
        if (!key.matches()) {
            throw new IllegalArgumentException("A finding's key is its stage, its validation and its number, such as review-12-3, not " + text + ".");
        }
        return new FindingKey(new ValidationId(Long.parseLong(key.group(2))), StageName.keyed(key.group(1)), Integer.parseInt(key.group(3)));
    }

    public String text() {
        return stage.keyWord() + "-" + validation.value() + "-" + number;
    }

    @Override
    public String toString() {
        return text();
    }
}
