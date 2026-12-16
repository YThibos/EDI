package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public record WrittenStep(StepKind kind, String text, List<String> checklist) {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern CLOSING_PUNCTUATION = Pattern.compile("[;,.]$");

    public WrittenStep {
        checklist = List.copyOf(checklist);
    }

    public static WrittenStep unmarked(String text) {
        return new WrittenStep(StepKind.UNMARKED, text, List.of());
    }

    static WrittenStep of(String written, List<String> checklist) {
        StepKind kind = StepKind.markedAtTheStartOf(written);
        return new WrittenStep(kind, written.substring(kind.marker().length()).strip(), checklist);
    }

    public String wording() {
        String marked = kind.isMarked() ? kind.marker() + " " + text : text;
        return checklist.isEmpty() ? marked : marked + " (" + String.join("; ", checklist.stream().map(WrittenStep::asListed).toList()) + ")";
    }

    private static String asListed(String item) {
        return CLOSING_PUNCTUATION.matcher(item).replaceFirst("");
    }

    public boolean asksTheSameAs(WrittenStep other) {
        return isOfTheSameKindAs(other) && comparable(text).equals(comparable(other.text))
                && comparableChecklist().equals(other.comparableChecklist());
    }

    private boolean isOfTheSameKindAs(WrittenStep other) {
        return !kind.isMarked() || !other.kind.isMarked() || kind == other.kind;
    }

    private static String comparable(String text) {
        return WHITESPACE.matcher(text).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private List<String> comparableChecklist() {
        return checklist.stream().map(WrittenStep::comparable).toList();
    }
}
