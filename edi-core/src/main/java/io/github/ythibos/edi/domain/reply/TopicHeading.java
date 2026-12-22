package io.github.ythibos.edi.domain.reply;

import java.util.Locale;

public record TopicHeading(Integer number, String title) {

    public TopicHeading {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("A heading names its topic.");
        }
        if (number != null && number < 1) {
            throw new IllegalArgumentException("A heading's number is 1 or more, not " + number + ".");
        }
        title = title.strip();
    }

    public String titleInCapitals() {
        return title.toUpperCase(Locale.ROOT);
    }

    public String numbering() {
        return number == null ? "" : number + ". ";
    }
}
