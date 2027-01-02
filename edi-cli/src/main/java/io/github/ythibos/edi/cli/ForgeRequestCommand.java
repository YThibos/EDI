package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

@Command(name = "request", description = "Prints a merge or pull request with its state, its branches, its text, the checks on its head, its reviews and its comments.")
final class ForgeRequestCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "NUMBER", description = "The merge or pull request's number.")
    private int number;

    @Override
    public Integer call() {
        return core.get("/api/forge/requests/" + number);
    }
}
