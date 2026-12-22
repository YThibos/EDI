package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

@Command(name = "forget", description = "Forgets one of the captain's examples. Prints the line to pass on to the captain, with the count per trait.")
final class PersonalityExampleForgetCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "EXAMPLE", description = "The example's number, as edi personality example list shows it.")
    private int example;

    @Override
    public Integer call() {
        return core.post("/api/personality/examples/" + example + "/forget", new JsonBody());
    }
}
