package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

record StepClosing(String act, String fact) {

    private static final Pattern FACT_AT_THE_END = Pattern.compile("`(?<fact>[^`]+)`\\.?");

    static StepClosing of(String act) {
        int marker = act.lastIndexOf(StepFact.MARKER);
        if (marker < 1 || act.substring(0, marker).isBlank() || !Character.isWhitespace(act.charAt(marker - 1))) {
            return new StepClosing(act, null);
        }
        Matcher fact = FACT_AT_THE_END.matcher(act.substring(marker + StepFact.MARKER.length()).strip());
        return fact.matches() ? new StepClosing(act.substring(0, marker).strip(), fact.group("fact").strip()) : new StepClosing(act, null);
    }

    static String naming(String fact) {
        return StepFact.MARKER + " " + CodeSpans.around(fact) + ".";
    }
}
