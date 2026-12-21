package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "take", description = "Takes a queued ship for the primary to do itself, on the captain's word recorded for do-it-yourself in this session:"
        + " makes its isolated copy on a keyed branch from the fresh origin base, the only place the primary may then change.")
final class TaskTakeCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "TASK", description = "A task id, or the D number of its decision.")
    private String task;

    @Option(names = "--category", required = true, paramLabel = "CATEGORY", description = "The dispatch category of the work, which names its branch's kind.")
    private String category;

    @Override
    public Integer call() {
        return core.post("/api/tasks/" + CoreExchange.encoded(task) + "/take", new JsonBody().with("category", category));
    }
}
