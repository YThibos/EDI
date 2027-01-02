package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

@Command(name = "tick", description = "Ticks the steps after a merge the captain has done off the sitrep page's list, on the captain's cited word.")
final class TickCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "CALL", description = "The step or steps as the sitrep names them: step:<task>:<number>, steps:<task> for every step a merged delivery has on the list, or ticket:<key> for every one a ticket has on it;"
            + " a walk-through that waits while a slice is at work is not on the list, so its stops are ticked one by one, and an ask for the captain's word is an entry of its own, ticked with its own step:<task>:<number>.")
    private String call;

    @Mixin
    private CaptainsWordsCited words;

    @Override
    public Integer call() {
        return core.post("/api/calls/" + CoreExchange.encoded(call) + "/tick", words.addedTo(new JsonBody(), core));
    }
}
