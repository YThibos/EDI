package io.github.ythibos.edi.cli;

import java.util.List;
import java.util.concurrent.Callable;

import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "questions", description = "Records what reading a ship's item before its build found open: nothing, or the questions the captain answered.")
final class TaskQuestionsCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(index = "0", paramLabel = "TASK", description = "A task id, or the D number of its decision.")
    private String task;

    @ArgGroup(multiplicity = "1")
    private Reading reading;

    @Override
    public Integer call() {
        return core.post("/api/tasks/" + CoreExchange.encoded(task) + "/item-reading",
                new JsonBody().with("nothingOpen", reading.nothingOpen).with("asked", reading.asked));
    }

    static final class Reading {

        @Option(names = "--none", required = true, description = "The reading found no open point.")
        private boolean nothingOpen;

        @Option(names = "--asked", required = true, split = ",", paramLabel = "DECISION",
                description = "The answered decisions the reading asked the captain, five at most, such as D212,D213.")
        private List<String> asked;
    }
}
