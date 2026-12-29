package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

@Command(name = "tick", description = "Ticks the steps after a merge the captain has done off the sitrep page's list, on the captain's cited word.")
final class TickCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "CALL", description = "The step or steps as the sitrep names them: step:<task>:<number>, steps:<task> for every open step of a merged delivery, or ticket:<key> for every open step of a ticket's merged slices.")
    private String call;

    @Mixin
    private CaptainsWordsCited words;

    @Override
    public Integer call() {
        return core.post("/api/calls/" + CoreExchange.encoded(call) + "/tick", words.addedTo(new JsonBody(), core));
    }
}
