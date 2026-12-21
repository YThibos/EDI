package io.github.ythibos.edi.domain.personality;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.authority.MessageLine;
import io.github.ythibos.edi.domain.authority.TypedMessage;
import io.github.ythibos.edi.domain.primary.Prompt;

final class TheCaptainsWords {

    private static final Pattern CODE_FENCE = Pattern.compile("^\\s*(```|~~~)");
    private static final Pattern QUOTED = Pattern.compile("^\\s*>");
    private static final Pattern INLINE_CODE = Pattern.compile("`[^`]*`");
    private static final Pattern LINK = Pattern.compile("\\b(?:https?|file)://\\S+");
    private static final Pattern BETWEEN_WORDS = Pattern.compile("\\s+");
    private static final String SET_ASIDE = " … ";

    private TheCaptainsWords() {
    }

    static List<TypedWord> in(String message) {
        if (!new Prompt(message).isTypedByTheCaptain()) {
            return List.of();
        }
        return typedProse(message).stream().map(TheCaptainsWords::withCodeAndLinksSetAside).flatMap(TheCaptainsWords::wordsOf).toList();
    }

    private static List<String> typedProse(String message) {
        List<String> prose = new ArrayList<>();
        boolean inCode = false;
        for (MessageLine line : TypedMessage.linesOf(message)) {
            if (opensOrClosesCode(line)) {
                inCode = !inCode;
            } else if (!inCode && isTypedProse(line)) {
                prose.add(line.text());
            }
        }
        return prose;
    }

    private static boolean opensOrClosesCode(MessageLine line) {
        return !line.pasted() && CODE_FENCE.matcher(line.text()).find();
    }

    private static boolean isTypedProse(MessageLine line) {
        return !line.pasted() && !isQuoted(line.text());
    }

    private static boolean isQuoted(String line) {
        return QUOTED.matcher(line).find() && !Mood.isAnEmoticon(firstWordOf(line));
    }

    private static String firstWordOf(String line) {
        return BETWEEN_WORDS.split(line.strip(), 2)[0];
    }

    private static String withCodeAndLinksSetAside(String line) {
        return LINK.matcher(INLINE_CODE.matcher(line).replaceAll(SET_ASIDE)).replaceAll(SET_ASIDE);
    }

    private static Stream<TypedWord> wordsOf(String line) {
        List<String> words = BETWEEN_WORDS.splitAsStream(line.strip()).filter(word -> !word.isEmpty()).toList();
        return IntStream.range(0, words.size()).mapToObj(place -> new TypedWord(words.get(place), opensOrEnds(place, words)));
    }

    private static boolean opensOrEnds(int place, List<String> words) {
        return place == 0 || place == words.size() - 1;
    }
}
