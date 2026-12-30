package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;

public record ReleaseLabels(List<String> oneOf, String byDefault) {

    public static final String LINE_IN_THE_NOTE = "Release label:";

    private static final Pattern NAMED_IN_THE_NOTE = Pattern.compile("^\\s{0,3}(?:[-*]\\s++)?" + LINE_IN_THE_NOTE + "\\s*+`?+([^`]++)`?+\\s*+$",
            Pattern.CASE_INSENSITIVE);

    public ReleaseLabels {
        oneOf = List.copyOf(oneOf);
        if (oneOf.stream().anyMatch(ReleaseLabels::isNoLabel)) {
            throw new IllegalArgumentException("A release label is a name of one line without a comma: " + oneOf);
        }
        if (byDefault == null || !oneOf.contains(byDefault)) {
            throw new IllegalArgumentException("The default release label is one of " + oneOf + ", not " + byDefault + ".");
        }
    }

    public String chosenBy(String deliveryNote) {
        return namedIn(deliveryNote).map(this::requireOneOfThese).orElse(byDefault);
    }

    public List<String> among(List<String> labels) {
        return labels.stream().filter(oneOf::contains).toList();
    }

    public boolean areMissingFrom(List<String> labels) {
        return among(labels).isEmpty();
    }

    public String inWords() {
        return String.join(", ", oneOf);
    }

    private static boolean isNoLabel(String label) {
        return label.isBlank() || label.indexOf(',') >= 0 || label.lines().count() != 1;
    }

    private static Optional<String> namedIn(String deliveryNote) {
        CodeFence fence = new CodeFence();
        return deliveryNote.lines()
                .filter(line -> fence.read(line) == CodeFence.Line.TEXT)
                .map(NAMED_IN_THE_NOTE::matcher)
                .filter(Matcher::matches)
                .map(line -> line.group(1).strip())
                .findFirst();
    }

    private String requireOneOfThese(String named) {
        if (!oneOf.contains(named)) {
            throw new Refusal(Rule.RELEASE_LABEL, "The delivery note names the release label " + named + ", which is none of " + inWords()
                    + "; name one of those on its line `" + LINE_IN_THE_NOTE + "`, or leave the line out for " + byDefault + ".");
        }
        return named;
    }
}
