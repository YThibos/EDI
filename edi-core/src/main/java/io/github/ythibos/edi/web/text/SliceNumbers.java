package io.github.ythibos.edi.web.text;

import java.util.ArrayList;
import java.util.List;

public final class SliceNumbers {

    private static final int RUN_NEEDED_FOR_A_RANGE = 3;

    private SliceNumbers() {
    }

    public static String slices(List<Integer> numbers) {
        return (numbers.size() == 1 ? "slice " : "slices ") + words(numbers);
    }

    private static String words(List<Integer> numbers) {
        List<String> parts = partsOf(numbers);
        if (parts.size() == 1) {
            return parts.getFirst();
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
    }

    private static List<String> partsOf(List<Integer> numbers) {
        List<String> parts = new ArrayList<>();
        int from = 0;
        while (from < numbers.size()) {
            int to = endOfTheRunFrom(numbers, from);
            parts.addAll(run(numbers.subList(from, to + 1)));
            from = to + 1;
        }
        return parts;
    }

    private static int endOfTheRunFrom(List<Integer> numbers, int from) {
        int to = from;
        while (to + 1 < numbers.size() && numbers.get(to + 1) == numbers.get(to) + 1) {
            to++;
        }
        return to;
    }

    private static List<String> run(List<Integer> run) {
        return run.size() >= RUN_NEEDED_FOR_A_RANGE ? List.of(run.getFirst() + " to " + run.getLast()) : run.stream().map(String::valueOf).toList();
    }
}
