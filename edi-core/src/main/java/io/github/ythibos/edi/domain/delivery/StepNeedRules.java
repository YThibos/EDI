package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

final class StepNeedRules {

    private static final String CHECK_FORM = "`` Check: `<command>` -> <the answer that passes> ``";
    private static final String CHECK_EXAMPLE = "`` Check: `edi health` -> it names the worker user and a running service ``";
    private static final String PROVE_IT_WITH_A_TEST = "prove it with a test before the done and list it under `## " + DeliveryNote.PROVEN_HEADING + "`";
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
        factOnALook(number, step).ifPresent(gaps::add);
        unknownFact(number, step).ifPresent(gaps::add);
        factOutOfPlace(number, step).ifPresent(gaps::add);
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
        WrittenStep reasoned = new WrittenStep(kind, kind.reasons().getFirst(), step.text(), step.fact(), step.checklist());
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

    private static Optional<StepGap> factOnALook(int number, WrittenStep step) {
        if (!step.kind().isAStop() || !step.namesAFact() && !StrayFact.isWrittenIn(step.wholeText())) {
            return Optional.empty();
        }
        return Optional.of(new StepGap(number, "names a fact on a `" + StepKind.LOOK.opener() + "`, which only the captain's own tick closes",
                "leave the fact and the words `met once` out, or write the step as a `" + StepKind.WORD.opener() + "` or a `" + StepKind.CHECK.opener() + ":` when a fact can show it done"));
    }

    private static Optional<StepGap> unknownFact(int number, WrittenStep step) {
        return step.factToRead().filter(fact -> StepFact.written(fact).isEmpty())
                .map(fact -> new StepGap(number, "is met once " + CodeSpans.around(fact) + ", which is not on the closed list of facts",
                        "name one of these: " + StepFact.FORMS + "; or leave the fact out when none of them shows the step done"));
    }

    private static Optional<StepGap> factOutOfPlace(int number, WrittenStep step) {
        if (step.kind().isAStop() || !StrayFact.isWrittenIn(step.wholeText())) {
            return Optional.empty();
        }
        return Optional.of(new StepGap(number, "names a fact otherwise than in one `" + StepFact.MARKER + "` at its end",
                "end the step itself, before its checklist, with one fact in a code span, as in"
                        + " \"Met once: `merged https://forge.example.org/harbour/tides/pull/12`.\", or leave the words out when it names no fact"));
    }

    private static boolean asksAFixedAnswer(WrittenStep step) {
        return FixedAnswer.isAskedIn(askedBy(step));
    }

    private static String askedBy(WrittenStep step) {
        return Links.removedFrom(step.wholeText());
    }

    private static String openedAs(StepKind kind, WrittenStep step) {
        return CodeSpans.around(kind.markerFor(kind.reasons().getFirst()) + " " + StepOpening.actAfterAMiswrittenOpening(step.text()));
    }
}
