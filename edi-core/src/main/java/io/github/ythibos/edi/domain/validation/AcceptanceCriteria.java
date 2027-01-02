package io.github.ythibos.edi.domain.validation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.delivery.NumberedCriteria;

public record AcceptanceCriteria(String text) {

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s(.*)$");
    private static final Pattern FENCE = Pattern.compile("^ {0,3}(`{3,}|~{3,})");
    private static final String HEADING_WORDS = "acceptance criteria";

    public AcceptanceCriteria {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Acceptance criteria say what the change must meet.");
        }
        text = text.strip();
    }

    public static Optional<AcceptanceCriteria> inTheTasksRecord(String... texts) {
        return Stream.of(texts).flatMap(record -> sectionIn(record).stream()).findFirst();
    }

    public NumberedCriteria numbered() {
        return NumberedCriteria.in(text);
    }

    private static Optional<AcceptanceCriteria> sectionIn(String record) {
        List<String> lines = record == null ? List.of() : record.lines().toList();
        List<Heading> headings = headingsOutsideFencesIn(lines);
        return headings.stream().filter(Heading::namesTheAcceptanceCriteria).findFirst()
                .flatMap(criteria -> bodyBelow(lines, criteria, headings));
    }

    private static List<Heading> headingsOutsideFencesIn(List<String> lines) {
        List<Heading> headings = new ArrayList<>();
        String openFence = null;
        for (int number = 0; number < lines.size(); number++) {
            Matcher fence = FENCE.matcher(lines.get(number));
            if (fence.lookingAt() && (openFence == null || fence.group(1).startsWith(openFence))) {
                openFence = openFence == null ? fence.group(1) : null;
            } else if (openFence == null) {
                headingAt(number, lines.get(number)).ifPresent(headings::add);
            }
        }
        return headings;
    }

    private static Optional<Heading> headingAt(int number, String line) {
        Matcher heading = HEADING.matcher(line);
        return heading.matches() ? Optional.of(new Heading(number, heading.group(1).length(), withoutTheClosingHashes(heading.group(2)))) : Optional.empty();
    }

    private static String withoutTheClosingHashes(String words) {
        String stripped = words.strip();
        int end = stripped.length();
        while (end > 0 && stripped.charAt(end - 1) == '#') {
            end--;
        }
        return end == 0 || Character.isWhitespace(stripped.charAt(end - 1)) ? stripped.substring(0, end).strip() : stripped;
    }

    private static Optional<AcceptanceCriteria> bodyBelow(List<String> lines, Heading criteria, List<Heading> headings) {
        int end = headings.stream().filter(heading -> heading.endsTheSectionOf(criteria)).mapToInt(Heading::line).findFirst().orElse(lines.size());
        String body = String.join("\n", lines.subList(criteria.line() + 1, end));
        return body.isBlank() ? Optional.empty() : Optional.of(new AcceptanceCriteria(body));
    }

    private record Heading(int line, int level, String words) {

        boolean namesTheAcceptanceCriteria() {
            return words.toLowerCase(Locale.ROOT).equals(HEADING_WORDS);
        }

        boolean endsTheSectionOf(Heading section) {
            return line > section.line() && level <= section.level();
        }
    }
}
