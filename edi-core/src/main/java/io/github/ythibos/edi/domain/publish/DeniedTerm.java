package io.github.ythibos.edi.domain.publish;

import java.util.Locale;
import java.util.regex.Pattern;

public record DeniedTerm(String list, int entry, String term) {

    public static final String THE_HARNESS = "edi";

    private static final Pattern THE_HARNESS_AS_A_WORD =
            Pattern.compile("(?<![\\p{L}\\p{N}])" + THE_HARNESS + "(?![\\p{L}\\p{N}])", Pattern.CASE_INSENSITIVE);

    public DeniedTerm {
        term = term.toLowerCase(Locale.ROOT);
    }

    boolean appearsIn(String text) {
        return namesTheHarness() ? THE_HARNESS_AS_A_WORD.matcher(text).find() : text.toLowerCase(Locale.ROOT).contains(term);
    }

    String place() {
        return list + " entry " + entry;
    }

    String reason() {
        return place() + (namesTheHarness() ? ", the name of the harness or one of its commands" : "");
    }

    private boolean namesTheHarness() {
        return term.equals(THE_HARNESS);
    }
}
