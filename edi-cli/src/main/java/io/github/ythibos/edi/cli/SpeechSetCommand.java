package io.github.ythibos.edi.cli;

import java.util.List;
import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

@Command(name = "set", description = "Changes how speech sounds from the next reply: settings with their values, such as speed 1.0 pitch -1; the settings"
        + " are voice, speed, melody, pitch, effect, character and longestSpoken, and each is kept in config/personal.yaml.")
final class SpeechSetCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "SETTING VALUE", arity = "2..*", description = "Settings with their values, such as voice bf_emma speed 0.9.")
    private List<String> change;

    @Override
    public Integer call() {
        return core.post("/api/speech", new JsonBody().with("change", change));
    }
}
