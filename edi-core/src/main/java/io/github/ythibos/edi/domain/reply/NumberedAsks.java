package io.github.ythibos.edi.domain.reply;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.authority.MessageLine;
import io.github.ythibos.edi.domain.authority.TypedMessage;

public record NumberedAsks(int count) {

    private static final int FEWEST_THAT_NEED_HEADINGS = 3;
    private static final Pattern NUMBER_OPENING_A_LINE = Pattern.compile("(?m)^\\h*(\\d{1,2})[.)](?=\\s)");
    private static final Pattern NUMBER_ANYWHERE = Pattern.compile("(?<!\\S)(\\d{1,2})[.)](?=\\s)");

    public static NumberedAsks in(TypedMessage message) {
        String words = wordsTypedIn(message);
        int asksOpeningALine = countRising(numbersFound(NUMBER_OPENING_A_LINE, words));
        int asksAnywhere = countRunFromOne(numbersFound(NUMBER_ANYWHERE, words));
        return new NumberedAsks(Math.max(asksOpeningALine, asksAnywhere));
    }

    public boolean needHeadings() {
        return count >= FEWEST_THAT_NEED_HEADINGS;
    }

    private static String wordsTypedIn(TypedMessage message) {
        return message.lines().stream().filter(MessageLine::isCitable).map(MessageLine::text).collect(Collectors.joining("\n"));
    }

    private static List<Integer> numbersFound(Pattern pattern, String words) {
        return pattern.matcher(words).results().map(number -> Integer.valueOf(number.group(1))).toList();
    }

    private static int countRising(List<Integer> numbers) {
        int count = 0;
        int lastCounted = -1;
        for (int number : numbers) {
            if (number > lastCounted) {
                lastCounted = number;
                count++;
            }
        }
        return count;
    }

    private static int countRunFromOne(List<Integer> numbers) {
        int count = 0;
        for (int number : numbers) {
            if (number == count + 1) {
                count++;
            }
        }
        return count;
    }
}
