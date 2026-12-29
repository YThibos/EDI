package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;

@Command(name = "off", description = "Switches speech off at once, ending the speech program and the reply it plays; the switch is kept in"
        + " config/personal.yaml.")
final class SpeechOffCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Override
    public Integer call() {
        return core.post("/api/speech", new JsonBody().with("to", "off"));
    }
}
