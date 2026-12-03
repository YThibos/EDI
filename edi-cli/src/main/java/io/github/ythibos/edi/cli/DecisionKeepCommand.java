package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "keep", description = "Keeps an open decision waiting on the captain although another decision's answer names it.")
final class DecisionKeepCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "DECISION", description = "The D number of the open decision to keep.")
    private String decision;

    @Option(names = "--despite", required = true, paramLabel = "D", description = "The answered decision whose answer names it.")
    private String despite;

    @Override
    public Integer call() {
        return core.post("/api/decisions/" + CoreExchange.encoded(decision) + "/keep", new JsonBody().with("despite", despite));
    }
}
