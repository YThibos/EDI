package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;
import java.util.Locale;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;

public record StepCheck(String command, String answer, CheckVerdict verdict, Instant at) implements StepEvidence {

    static final int LONGEST_ANSWER = 2000;

    public static StepCheck reported(String command, String answer, String verdict, Instant at) {
        return new StepCheck(given(command, "command you ran"), shortEnough(given(answer, "answer it gave")), CheckVerdict.named(given(verdict, "verdict")), at);
    }

    public boolean passed() {
        return verdict == CheckVerdict.PASSED;
    }

    private static String given(String part, String name) {
        if (part == null || part.isBlank()) {
            throw new Refusal(Rule.STEP_EVIDENCE,
                    "A check of a step names the command you ran, the answer it gave and a verdict, passed or failed; the " + name + " is missing.");
        }
        return part.strip();
    }

    private static String shortEnough(String answer) {
        if (answer.length() > LONGEST_ANSWER) {
            throw new Refusal(Rule.STEP_EVIDENCE, String.format(Locale.ROOT,
                    "The answer is %,d characters long; give the lines of it that show the verdict, %,d characters at most.", answer.length(), LONGEST_ANSWER));
        }
        return answer;
    }
}
