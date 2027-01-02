package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

public record NumberedCriteria(List<String> wordings) {

    public static final NumberedCriteria NONE = new NumberedCriteria(List.of());

    private static final Pattern LIST_ITEM = Pattern.compile("^(?:(?<number>\\d{1,3})\\.|[-*+])\\s+(?<wording>\\S.*)$");

    public NumberedCriteria {
        wordings = List.copyOf(wordings);
    }

    public static NumberedCriteria in(String acceptanceCriteria) {
        List<String> lines = outsideFences(acceptanceCriteria.lines().toList());
        return countFromOne(lines) ? new NumberedCriteria(wordingsIn(lines)) : NONE;
    }

    public boolean isEmpty() {
        return wordings.isEmpty();
    }

    public List<Integer> numbers() {
        return IntStream.rangeClosed(1, wordings.size()).boxed().toList();
    }

    public String wordingOf(int number) {
        return wordings.get(number - 1);
    }

    private static List<String> outsideFences(List<String> lines) {
        CodeFence fence = new CodeFence();
        return lines.stream().filter(line -> fence.read(line) == CodeFence.Line.TEXT).toList();
    }

    private static boolean countFromOne(List<String> lines) {
        List<String> numbers = lines.stream().map(LIST_ITEM::matcher).filter(Matcher::matches).map(item -> String.valueOf(item.group("number"))).toList();
        return numbers.equals(IntStream.rangeClosed(1, numbers.size()).mapToObj(String::valueOf).toList());
    }

    private static List<String> wordingsIn(List<String> lines) {
        List<String> wordings = new ArrayList<>();
        for (String line : lines) {
            Matcher item = LIST_ITEM.matcher(line);
            if (item.matches()) {
                wordings.add(item.group("wording").strip());
            } else if (!wordings.isEmpty() && continuesAnItem(line)) {
                wordings.add(wordings.removeLast() + " " + line.strip());
            }
        }
        return wordings;
    }

    private static boolean continuesAnItem(String line) {
        return !line.isBlank() && Character.isWhitespace(line.charAt(0));
    }
}
