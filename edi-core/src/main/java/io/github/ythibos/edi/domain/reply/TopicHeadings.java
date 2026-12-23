package io.github.ythibos.edi.domain.reply;

import static java.util.function.Predicate.not;

import java.util.List;
import java.util.stream.IntStream;

public record TopicHeadings(List<TopicHeading> headings) {

    public TopicHeadings {
        if (headings.isEmpty()) {
            throw new IllegalArgumentException("The list names no topic; give one title per line.");
        }
        headings = List.copyOf(headings);
    }

    public static TopicHeadings of(TopicHeading heading) {
        return new TopicHeadings(List.of(heading));
    }

    public static TopicHeadings numberedInOrder(String titlesByLine) {
        List<String> titles = titlesByLine.lines().filter(not(String::isBlank)).toList();
        return new TopicHeadings(IntStream.range(0, titles.size()).mapToObj(place -> new TopicHeading(place + 1, titles.get(place))).toList());
    }
}
