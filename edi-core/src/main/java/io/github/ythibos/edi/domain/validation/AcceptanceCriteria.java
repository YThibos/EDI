package io.github.ythibos.edi.domain.validation;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public record AcceptanceCriteria(String text) {

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.+?)\\s*#*\\s*$");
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

    private static Optional<AcceptanceCriteria> sectionIn(String record) {
        List<String> lines = record == null ? List.of() : record.lines().toList();
        for (int start = 0; start < lines.size(); start++) {
            Matcher heading = HEADING.matcher(lines.get(start));
            if (heading.matches() && heading.group(2).toLowerCase(Locale.ROOT).equals(HEADING_WORDS)) {
                return bodyBelow(lines, start, heading.group(1).length());
            }
        }
        return Optional.empty();
    }

    private static Optional<AcceptanceCriteria> bodyBelow(List<String> lines, int heading, int level) {
        int end = heading + 1;
        while (end < lines.size() && !endsTheSection(lines.get(end), level)) {
            end++;
        }
        String body = String.join("\n", lines.subList(heading + 1, end));
        return body.isBlank() ? Optional.empty() : Optional.of(new AcceptanceCriteria(body));
    }

    private static boolean endsTheSection(String line, int level) {
        Matcher heading = HEADING.matcher(line);
        return heading.matches() && heading.group(1).length() <= level;
    }
}
