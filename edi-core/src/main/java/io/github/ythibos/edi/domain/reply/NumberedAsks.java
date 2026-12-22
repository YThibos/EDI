package io.github.ythibos.edi.domain.reply;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.authority.MessageLine;
import io.github.ythibos.edi.domain.authority.TypedMessage;

public record NumberedAsks(int count) {

    private static final int FEWEST_THAT_NEED_HEADINGS = 3;
    private static final Pattern ASK_NUMBER = Pattern.compile("(?<!\\S)(\\d{1,2})[.)](?=\\s)");

    public static NumberedAsks in(TypedMessage message) {
        Matcher number = ASK_NUMBER.matcher(wordsTypedIn(message));
        int count = 0;
        while (number.find()) {
            if (Integer.parseInt(number.group(1)) == count + 1) {
                count++;
            }
        }
        return new NumberedAsks(count);
    }

    public boolean needHeadings() {
        return count >= FEWEST_THAT_NEED_HEADINGS;
    }

    private static String wordsTypedIn(TypedMessage message) {
        return message.lines().stream().filter(MessageLine::isCitable).map(MessageLine::text).collect(Collectors.joining("\n"));
    }
}
