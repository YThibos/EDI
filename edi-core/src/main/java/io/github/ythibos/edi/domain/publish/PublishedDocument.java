package io.github.ythibos.edi.domain.publish;

import java.util.Locale;
import java.util.function.Function;

import io.github.ythibos.edi.domain.mechanical.ProtectedFile;
import io.github.ythibos.edi.domain.tracker.StoryKeyLine;

final class PublishedDocument {

    private static final String MARKDOWN = ".md";

    private PublishedDocument() {
    }

    static boolean isOne(String path, Function<String, String> contentAt) {
        return isMarkdown(path) && (ProtectedFile.DECISION_RECORD.covers(path) || isAStoryFile(contentAt.apply(path)));
    }

    private static boolean isMarkdown(String path) {
        return path.toLowerCase(Locale.ROOT).endsWith(MARKDOWN);
    }

    private static boolean isAStoryFile(String content) {
        return StoryKeyLine.appearsIn(content);
    }
}
