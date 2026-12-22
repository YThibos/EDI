package io.github.ythibos.edi.domain.tracker;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.project.WorkKey;

public final class StoryKeyLine {

    private static final Pattern LINE = Pattern.compile("^key:[ \\t]*([A-Z][A-Z0-9]*-\\d+)[ \\t\\r]*$", Pattern.MULTILINE);

    private StoryKeyLine() {
    }

    public static boolean appearsIn(String content) {
        return LINE.matcher(content).find();
    }

    public static Optional<WorkKey> keyIn(String content) {
        Matcher line = LINE.matcher(content);
        return line.find() ? WorkKey.opening(line.group(1)) : Optional.empty();
    }
}
