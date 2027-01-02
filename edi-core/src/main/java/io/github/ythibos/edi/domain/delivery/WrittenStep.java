package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record WrittenStep(StepKind kind, String reason, String text, String fact, List<String> checklist) {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern CLOSING_PUNCTUATION = Pattern.compile("[;,.]$");

    public WrittenStep {
        checklist = List.copyOf(checklist);
    }

    public WrittenStep(StepKind kind, String reason, String text, List<String> checklist) {
        this(kind, reason, text, null, checklist);
    }

    public WrittenStep(StepKind kind, String text, List<String> checklist) {
        this(kind, null, text, checklist);
    }

    public static WrittenStep unmarked(String text) {
        return new WrittenStep(StepKind.UNMARKED, text, List.of());
    }

    static WrittenStep of(String written, List<String> checklist) {
        StepOpening opening = StepOpening.of(written);
        StepClosing closing = StepClosing.of(opening.act());
        return new WrittenStep(opening.kind(), opening.reason(), closing.act(), closing.fact(), checklist);
    }

    public boolean namesAFact() {
        return fact != null;
    }

    public String textWithItsFact() {
        return namesAFact() ? text + " " + StepClosing.naming(fact) : text;
    }

    public String wording() {
        String marked = kind.isMarked() ? kind.markerFor(reason) + " " + textWithItsFact() : textWithItsFact();
        return checklist.isEmpty() ? marked : marked + " (" + String.join("; ", checklist.stream().map(WrittenStep::asListed).toList()) + ")";
    }

    private static String asListed(String item) {
        return CLOSING_PUNCTUATION.matcher(item).replaceFirst("");
    }

    String wholeText() {
        return Stream.concat(Stream.of(text), checklist.stream()).collect(Collectors.joining("\n"));
    }

    public boolean asksTheSameAs(WrittenStep other) {
        return kind.mayAskTheSameAs(other.kind) && comparable(text).equals(comparable(other.text))
                && comparableChecklist().equals(other.comparableChecklist());
    }

    boolean namesTheSameFactAs(WrittenStep other) {
        return namesAFact() ? other.namesAFact() && comparable(fact).equals(comparable(other.fact)) : !other.namesAFact();
    }

    private static String comparable(String text) {
        return WHITESPACE.matcher(text).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private List<String> comparableChecklist() {
        return checklist.stream().map(WrittenStep::comparable).toList();
    }
}
