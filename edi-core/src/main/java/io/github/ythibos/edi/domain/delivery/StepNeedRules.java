package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

final class StepNeedRules {

    private static final String CHECK_FORM = "`` Check: `<command>` -> <the answer that passes> ``";
    private static final String CHECK_EXAMPLE = "`` Check: `edi health` -> it names the worker user and a running service ``";
    private static final String PROVE_IT_WITH_A_TEST = "prove it with a test before the done and list it under `## " + DeliveryNote.PROVEN_HEADING + "`";
    private static final String STATUS_CODE = "`?\\b(?:400|401|403|404|409|410|422|500|502|503)\\b`?";
    private static final String ANSWERED_WITH = "\\b(?:answer\\w*|status|code|error|http|respon\\w*|returns?|gives?|gets?|with|see|shows?|is)\\s+(?:(?:an?|the)\\s+)?";
    private static final String AND_NO_MORE = "(?=\\s*(?:[.,;:)]|$)|\\s+(?:for|when|if|once|twice|again|instead|and|or|on|from|to)\\b)";
    private static final Pattern FIXED_ANSWER = Pattern.compile(
            ANSWERED_WITH + STATUS_CODE + AND_NO_MORE + "|" + STATUS_CODE + "\\s+(?:answers?|status|responses?|errors?)\\b"
                    + "|\\bbyte for byte\\b|\\btest suite\\b|\\b(?:npm|mvnw?|gradlew?)\\s+(?:run\\s+)?(?:test|verify)\\b"
                    + "|\\bmigration\\b.*\\b(?:ran|listed|successful)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
    private static final String A_CODE_SPAN = "\u0000";
    private static final Pattern COMMAND_AND_ITS_ANSWER = Pattern.compile(A_CODE_SPAN + "\\s+->\\s+\\S");

    private StepNeedRules() {
    }

    static List<StepGap> gapsOf(int number, WrittenStep step) {
        List<StepGap> gaps = new ArrayList<>();
        noNeed(number, step).ifPresent(gaps::add);
        unknownReason(number, step).ifPresent(gaps::add);
        noCommandAndAnswer(number, step).ifPresent(gaps::add);
        fixedAnswerForTheEyes(number, step).ifPresent(gaps::add);
        gaps.addAll(NeverAStep.gapsOf(number, askedBy(step)));
        return gaps;
    }

    private static Optional<StepGap> noNeed(int number, WrittenStep step) {
        if (step.kind().saysWhomItNeeds() || !NeverAStep.gapsOf(number, askedBy(step)).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new StepGap(number, "does not say whom it needs",
                (asksAFixedAnswer(step) ? PROVE_IT_WITH_A_TEST : lookOf(step)) + "; write " + openedAs(StepKind.WORD, step)
                        + " when it needs the captain's authority, for " + StepKind.WORD.reasonsInWords() + "; or write " + CHECK_FORM
                        + " when a command can answer it"));
    }

    private static String lookOf(WrittenStep step) {
        return "write " + openedAs(StepKind.LOOK, step) + " when it needs the captain's eyes, for " + StepKind.LOOK.reasonsInWords();
    }

    private static Optional<StepGap> unknownReason(int number, WrittenStep step) {
        StepKind kind = step.kind();
        if (!kind.needsAReason() || kind.reasons().contains(step.reason())) {
            return Optional.empty();
        }
        WrittenStep reasoned = new WrittenStep(kind, kind.reasons().getFirst(), step.text(), step.checklist());
        String example = gapsOf(number, reasoned).isEmpty() ? ", as in " + openedAs(kind, step) : "";
        return Optional.of(new StepGap(number, "gives `" + step.reason() + "` as its reason, which is none of those of a `" + kind.opener() + "`",
                "give " + kind.reasonsInWords() + example + ", or prove it before the done when none of them holds"));
    }

    private static Optional<StepGap> noCommandAndAnswer(int number, WrittenStep step) {
        if (step.kind() != StepKind.CHECK || COMMAND_AND_ITS_ANSWER.matcher(CodeSpans.replacedIn(step.text(), A_CODE_SPAN)).find()) {
            return Optional.empty();
        }
        return Optional.of(new StepGap(number, "is a check without a command and the answer that passes",
                "write it as " + CHECK_FORM + ", as in " + CHECK_EXAMPLE));
    }

    private static Optional<StepGap> fixedAnswerForTheEyes(int number, WrittenStep step) {
        if (step.kind() != StepKind.LOOK || !asksAFixedAnswer(step)) {
            return Optional.empty();
        }
        return Optional.of(new StepGap(number, "asks the captain's eyes for a fixed answer",
                PROVE_IT_WITH_A_TEST + ", or write it as " + CHECK_FORM));
    }

    private static boolean asksAFixedAnswer(WrittenStep step) {
        return FIXED_ANSWER.matcher(askedBy(step)).find();
    }

    private static String askedBy(WrittenStep step) {
        return Links.removedFrom(step.wholeText());
    }

    private static String openedAs(StepKind kind, WrittenStep step) {
        return CodeSpans.around(kind.markerFor(kind.reasons().getFirst()) + " " + StepOpening.actAfterAMiswrittenOpening(step.text()));
    }
}
