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

    List<String> unsaid() {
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
