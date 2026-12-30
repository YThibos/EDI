package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "checked", description = "Ticks a step after a merge on a check that passed, with the command and its answer as the evidence the captain reads;"
        + " a check that failed leaves the step on the captain's list with that evidence.")
final class StepCheckedCommand implements Callable<Integer> {

    private static final String STANDARD_INPUT = "-";

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "STEP", description = "The step as the sitrep names it: step:<task>:<number>.")
    private String step;

    @Option(names = "--command", paramLabel = "COMMAND", required = true, description = "The command you ran, as you typed it.")
    private String command;

    @Option(names = "--answer", paramLabel = "TEXT", required = true, description = "The lines of its answer that show the verdict; - reads them from standard input.")
    private String answer;

    @Option(names = "--verdict", paramLabel = "VERDICT", required = true, description = "passed or failed.")
    private String verdict;

    @Override
    public Integer call() {
        return core.post("/api/calls/" + CoreExchange.encoded(step) + "/checked",
                new JsonBody().with("command", command).with("answer", answerFrom(core)).with("verdict", verdict));
    }

    private String answerFrom(CoreExchange core) {
        return STANDARD_INPUT.equals(answer) ? core.contentOf(STANDARD_INPUT) : answer;
    }
}
