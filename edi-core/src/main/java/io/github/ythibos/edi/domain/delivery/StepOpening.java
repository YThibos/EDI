package io.github.ythibos.edi.domain.delivery;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

record StepOpening(StepKind kind, String reason, String act) {

    private static final Pattern WITH_A_REASON = Pattern.compile("^(" + openersOf(StepKind::needsAReason) + ") \\(([^()]*)\\):(.*)$", Pattern.DOTALL);
    private static final Pattern WITHOUT_A_REASON = Pattern.compile("^(" + openersOf(kind -> !kind.needsAReason()) + "):(.*)$", Pattern.DOTALL);
    private static final Pattern MISWRITTEN = Pattern.compile("^(?:" + openersOf(_ -> true) + ")\\s*(?:\\([^()]*\\))?\\s*:\\s*", Pattern.CASE_INSENSITIVE);

    static StepOpening of(String written) {
        Matcher reasoned = WITH_A_REASON.matcher(written);
        if (reasoned.matches()) {
            return new StepOpening(kindOpeningWith(reasoned.group(1)), reasoned.group(2).strip(), reasoned.group(3).strip());
        }
        Matcher plain = WITHOUT_A_REASON.matcher(written);
        return plain.matches()
                ? new StepOpening(kindOpeningWith(plain.group(1)), null, plain.group(2).strip())
                : new StepOpening(StepKind.UNMARKED, null, written.strip());
    }

    static String actAfterAMiswrittenOpening(String text) {
        return MISWRITTEN.matcher(text).replaceFirst("");
    }

    private static StepKind kindOpeningWith(String opener) {
        return StepKind.named(opener.toLowerCase(Locale.ROOT));
    }

    private static String openersOf(Predicate<StepKind> chosen) {
        return Arrays.stream(StepKind.values()).filter(StepKind::isMarked).filter(chosen).map(StepKind::opener).collect(Collectors.joining("|"));
    }
}
