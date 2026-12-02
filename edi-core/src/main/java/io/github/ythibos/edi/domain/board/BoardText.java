package io.github.ythibos.edi.domain.board;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

public final class BoardText {

    private static final Pattern HIDDEN_PART = Pattern.compile("<!--.*?(?:-->|\\z)|<(style|script|template)\\b[^>]*>.*?(?:</\\1\\s*>|\\z)",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG = Pattern.compile("<(?:/?[A-Za-z]|[!?])[^>\"']*(?:(?:\"[^\"]*\"|'[^']*')[^>\"']*)*>");
    private static final Pattern CHARACTER_REFERENCE = Pattern.compile("&(?:#(\\d{1,7})|#[xX]([0-9A-Fa-f]{1,6})|(amp|lt|gt|quot|apos|nbsp));");
    private static final Map<String, String> NAMED_CHARACTERS = Map.of("amp", "&", "lt", "<", "gt", ">", "quot", "\"", "apos", "'", "nbsp", " ");
    private static final String WHERE_MARKUP_WAS = " ";

    private BoardText() {
    }

    public static String visibleIn(String html) {
        String withoutHiddenParts = HIDDEN_PART.matcher(html).replaceAll(WHERE_MARKUP_WAS);
        String withoutTags = TAG.matcher(withoutHiddenParts).replaceAll(WHERE_MARKUP_WAS);
        return CHARACTER_REFERENCE.matcher(withoutTags).replaceAll(BoardText::decoded);
    }

    private static String decoded(MatchResult reference) {
        return Matcher.quoteReplacement(characterOf(reference));
    }

    private static String characterOf(MatchResult reference) {
        if (reference.group(1) != null) {
            return codePoint(reference.group(), Integer.parseInt(reference.group(1)));
        }
        if (reference.group(2) != null) {
            return codePoint(reference.group(), Integer.parseInt(reference.group(2), 16));
        }
        return NAMED_CHARACTERS.get(reference.group(3));
    }

    private static String codePoint(String reference, int value) {
        return Character.isValidCodePoint(value) ? Character.toString(value) : reference;
    }
}
