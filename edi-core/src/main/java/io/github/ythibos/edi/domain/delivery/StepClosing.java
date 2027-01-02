package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

record StepClosing(String act, String fact) {

    private static final Pattern WITH_A_FACT = Pattern.compile("^(?<act>.*\\S)\\s+" + StepFact.MARKER + "\\s*`(?<fact>[^`]+)`\\.?$", Pattern.DOTALL);

    static StepClosing of(String act) {
        Matcher closing = WITH_A_FACT.matcher(act);
        return closing.matches() ? new StepClosing(closing.group("act"), closing.group("fact").strip()) : new StepClosing(act, null);
    }

    static String naming(String fact) {
        return StepFact.MARKER + " " + CodeSpans.around(fact) + ".";
    }
}
