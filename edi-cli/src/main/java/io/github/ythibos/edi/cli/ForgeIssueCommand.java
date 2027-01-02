package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

@Command(name = "issue", description = "Prints an issue with its state, its labels, its text and its comments.")
final class ForgeIssueCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "NUMBER", description = "The issue's number.")
    private int number;

    @Override
    public Integer call() {
        return core.get("/api/forge/issues/" + number);
    }
}
