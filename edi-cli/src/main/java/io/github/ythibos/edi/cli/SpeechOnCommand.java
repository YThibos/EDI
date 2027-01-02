package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;

@Command(name = "on", description = "Switches speech on: the primary's finished replies of the kinds chosen, those to what the captain typed unless"
        + " speech.speaks lists others, are read aloud while the captain is present, from the next reply; the switch is kept in config/personal.yaml.")
final class SpeechOnCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Override
    public Integer call() {
        return core.post("/api/speech", new JsonBody().with("to", "on"));
    }
}
