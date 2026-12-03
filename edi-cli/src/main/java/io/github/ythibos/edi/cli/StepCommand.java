package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

@Command(name = "step", description = "Closes one step a merged task's delivery note listed after the merge, on the captain's cited word that he did it.")
final class StepCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(index = "0", paramLabel = "TASK", description = "The task whose step the captain did.")
    private String task;

    @Parameters(index = "1", paramLabel = "STEP", description = "The number of the step, as the turn report and edi merged list it.")
    private int step;

    @Mixin
    private CaptainsWordsCited words;

    @Override
    public Integer call() {
        return core.post("/api/tasks/" + CoreExchange.encoded(task) + "/steps-after-landing/" + step + "/close", words.addedTo(new JsonBody(), core));
    }
}
