package io.github.ythibos.edi.domain.delivery;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.decision.DecisionNumber;

public record AdditionsStatement(boolean isWritten, List<String> lines) {

    public static final String HEADING = "Added beyond the item";
    public static final String NOTHING_ADDED_LINE = "Nothing.";
    public static final String ADDITION_FORM = "- D<n>: <what a person sees or uses>";
    public static final AdditionsStatement UNWRITTEN = new AdditionsStatement(false, List.of());

    private static final Pattern ADDITION = Pattern.compile("^(?<indentation>\\s*)(?<bullet>[-*+])\\s+(?<decision>D[1-9]\\d{0,8}):\\s+(?<what>\\S.*)$");

    public AdditionsStatement {
        lines = lines.stream().filter(line -> !line.isBlank()).map(String::strip).toList();
    }

    public static AdditionsStatement written(List<String> sectionBody) {
        return new AdditionsStatement(true, sectionBody);
    }

    public List<String> gapsIn(String note, Collection<DecisionNumber> answeredDecisions) {
        if (!isWritten) {
            return List.of("the delivery note " + note + " has no `## " + HEADING + "` section holding " + theForm());
        }
        if (lines.isEmpty()) {
            return List.of(sectionOf(note) + " is empty, so write in it " + theForm());
        }
        return saysNothingWasAdded() ? List.of() : lines.stream().flatMap(line -> gapOf(note, line, answeredDecisions).stream()).toList();
    }

    public static String inPlainWords(String line) {
        Matcher addition = ADDITION.matcher(line);
        return addition.matches() ? addition.group("indentation") + addition.group("bullet") + " " + addition.group("what") : line;
    }

    private static String theForm() {
        return "the single line `" + NOTHING_ADDED_LINE + "`, or one line `" + ADDITION_FORM + "` per addition that names the answered decision"
                + " allowing it";
    }

    private static String sectionOf(String note) {
        return "the `## " + HEADING + "` section of the delivery note " + note;
    }

    private boolean saysNothingWasAdded() {
        return lines.equals(List.of(NOTHING_ADDED_LINE));
    }

    private static Optional<String> gapOf(String note, String line, Collection<DecisionNumber> answeredDecisions) {
        Optional<DecisionNumber> decision = decisionOf(line);
        if (decision.isEmpty()) {
            return Optional.of(sectionOf(note) + " holds the line `" + line + "`, which is neither the single line `" + NOTHING_ADDED_LINE
                    + "` nor a line `" + ADDITION_FORM + "`");
        }
        if (!answeredDecisions.contains(decision.get())) {
            return Optional.of(sectionOf(note) + " holds the line `" + line + "`, whose " + decision.get() + " is no answered decision of this task,"
                    + " while a line `" + ADDITION_FORM + "` names one; an addition whose question is still open stays out of the change and"
                    + " out of the section");
        }
        return Optional.empty();
    }

    private static Optional<DecisionNumber> decisionOf(String line) {
        Matcher addition = ADDITION.matcher(line);
        return addition.matches() ? Optional.of(DecisionNumber.parse(addition.group("decision"))) : Optional.empty();
    }
}
