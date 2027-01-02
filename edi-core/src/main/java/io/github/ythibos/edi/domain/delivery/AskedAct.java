package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

public record AskedAct(WrittenStep step) {

    public static final String WHERE = "Where:";
    public static final String UNDO = "Undo:";

    public Optional<String> where() {
        return saidAfter(WHERE);
    }

    public Optional<String> undo() {
        return saidAfter(UNDO);
    }

    public List<String> checklist() {
        return step.checklist().stream().filter(item -> !opensWith(WHERE, item) && !opensWith(UNDO, item)).toList();
    }

    Optional<String> gap(int number) {
        return unsaid().isEmpty() ? Optional.empty() : Optional.of("step " + number + " after the merge asks for the captain's word and leaves out "
                + String.join(" and ", unsaid().stream().map(CodeSpans::around).toList()) + ", so write under it, indented, `- " + WHERE
                + " <the place the act changes>` and `- " + UNDO + " <how to take it back>`, or `- " + UNDO + " <why nothing takes it back>`, since he reads both"
                + " before he says do it");
    }

    private List<String> unsaid() {
        return Stream.of(WHERE, UNDO).filter(opener -> saidAfter(opener).isEmpty()).toList();
    }

    private Optional<String> saidAfter(String opener) {
        return step.checklist().stream()
                .filter(item -> opensWith(opener, item))
                .map(item -> item.substring(opener.length()).strip())
                .filter(said -> !said.isEmpty())
                .findFirst();
    }

    private static boolean opensWith(String opener, String item) {
        return item.toLowerCase(Locale.ROOT).startsWith(opener.toLowerCase(Locale.ROOT));
    }
}
