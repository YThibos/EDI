package io.github.ythibos.edi.speech;

import java.util.List;
import java.util.regex.Pattern;

final class Sentences {

    private static final Pattern BETWEEN_SENTENCES = Pattern.compile("(?<=[.!?][\"'’”)]{0,3})\\s+");

    private Sentences() {
    }

    static List<String> in(String text) {
        return BETWEEN_SENTENCES.splitAsStream(text.strip()).filter(sentence -> !sentence.isBlank()).toList();
    }
}
