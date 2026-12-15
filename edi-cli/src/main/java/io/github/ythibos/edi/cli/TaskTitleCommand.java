package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

@Command(name = "title", description = "Gives a task not yet dispatched a new title, which passes the same vocabulary check as a title at intake.")
final class TaskTitleCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(index = "0", paramLabel = "TASK", description = "A task id, or the D number of its decision.")
    private String task;

    @Parameters(index = "1", paramLabel = "TITLE", description = "The task's new title, which becomes the comment of the worklogs booked for it.")
    private String title;

    @Override
    public Integer call() {
        return core.post("/api/tasks/" + CoreExchange.encoded(task) + "/title", new JsonBody().with("title", title));
    }
}
