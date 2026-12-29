package io.github.ythibos.edi.cli;

import java.util.List;
import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

@Command(name = "sample", description = "Speaks a fixed sample sentence while speech is on, as the next reply would sound, or with the settings given,"
        + " such as pitch -1, without keeping them.")
final class SpeechSampleCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "SETTING VALUE", arity = "0..*", description = "Settings to hear without keeping them, such as speed 1.1.")
    private List<String> change;

    @Override
    public Integer call() {
        return core.post("/api/speech/sample", new JsonBody().with("change", change));
    }
}
