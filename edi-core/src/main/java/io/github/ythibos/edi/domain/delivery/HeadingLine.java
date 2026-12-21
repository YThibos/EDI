package io.github.ythibos.edi.domain.delivery;

import java.util.Optional;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record HeadingLine(int level, String title) {

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s(.*)$");
    private static final Pattern CLOSING_HASHES = Pattern.compile("(?:^|\\s+)#+\\s*$");
    private static final Pattern INLINE_MARKUP = Pattern.compile(
            "(?<!`)(`+)(?!`)(.+?)(?<!`)\\1(?!`)|!?\\[([^\\]]*)\\]\\([^)]*\\)|(?<![\\p{L}\\p{N}])_+|_+(?![\\p{L}\\p{N}])");

    public static Optional<HeadingLine> read(String line) {
        Matcher heading = HEADING.matcher(line);
        return heading.matches() ? Optional.of(new HeadingLine(heading.group(1).length(), titleOf(heading.group(2)))) : Optional.empty();
    }

    private static String titleOf(String written) {
        return withoutInlineMarkup(CLOSING_HASHES.matcher(written).replaceFirst("")).strip();
    }

    private static String withoutInlineMarkup(String text) {
        return INLINE_MARKUP.matcher(text).replaceAll(markup -> Matcher.quoteReplacement(textOfTheMarkup(markup)));
    }

    private static String textOfTheMarkup(MatchResult markup) {
        if (markup.group(2) != null) {
            return markup.group(2);
        }
        return markup.group(3) != null ? withoutInlineMarkup(markup.group(3)) : "";
    }
}
