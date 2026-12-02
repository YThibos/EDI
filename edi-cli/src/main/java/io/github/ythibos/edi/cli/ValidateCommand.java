package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;

@Command(name = "validate", description = "Starts EDI's validation of this isolated copy's head and returns at once, on a project EDI validates.")
final class ValidateCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Override
    public Integer call() {
        return core.post("/api/validations", new JsonBody());
    }
}
