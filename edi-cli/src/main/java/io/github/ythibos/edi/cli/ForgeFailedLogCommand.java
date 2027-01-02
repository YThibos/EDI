package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;

@Command(name = "failed-log", description = "Prints the log of the failed steps of each failing check on this task's own merge or pull request.")
final class ForgeFailedLogCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Override
    public Integer call() {
        return core.getAwaitingLongWork("/api/forge/failed-log");
    }
}
