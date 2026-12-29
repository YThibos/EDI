package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "not-checked", description = "Leaves a step after a merge on the captain's list, with the reason the primary could not check it.")
final class StepNotCheckedCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "STEP", description = "The step as the sitrep names it: step:<task>:<number>.")
    private String step;

    @Option(names = "--because", paramLabel = "REASON", required = true, description = "Why you could not check it, in one sentence the captain reads.")
    private String because;

    @Override
    public Integer call() {
        return core.post("/api/calls/" + CoreExchange.encoded(step) + "/not-checked", new JsonBody().with("because", because));
    }
}
