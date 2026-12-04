package io.github.ythibos.edi.cli;

import java.util.List;
import java.util.concurrent.Callable;

import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "answer", description = "Answers findings of this task's latest validation of record: fixed once a commit on top fixes them, or"
        + " dismissed with a reason the next review round reads.")
final class ValidationAnswerCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "STAGE", description = "The stage that raised the findings: Review or Verify.")
    private String stage;

    @ArgGroup(exclusive = true, multiplicity = "1")
    private Answer answer;

    @Option(names = "--why", paramLabel = "REASON", description = "Why the findings are dismissed; a dismissal needs one.")
    private String why;

    @Override
    public Integer call() {
        return core.post("/api/validations/answers", new JsonBody()
                .with("stage", stage)
                .with("answer", answer.kind())
                .withNumbers("findings", answer.numbers())
                .with("why", why));
    }

    static final class Answer {

        @Option(names = "--fixed", split = ",", required = true, paramLabel = "NUMBER", description = "The findings a commit on top fixed, by their"
                + " numbers, such as 1,3.")
        private List<Long> fixed;

        @Option(names = "--dismiss", split = ",", required = true, paramLabel = "NUMBER", description = "The findings you dismiss, by their numbers,"
                + " with --why.")
        private List<Long> dismissed;

        String kind() {
            return fixed != null ? "fixed" : "dismissed";
        }

        List<Long> numbers() {
            return fixed != null ? fixed : dismissed;
        }
    }
}
