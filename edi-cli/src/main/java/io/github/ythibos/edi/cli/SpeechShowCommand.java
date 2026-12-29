package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;

@Command(name = "show", description = "Shows whether speech is on, which replies it reads aloud, how it sounds, and its state: off, idle, speaking or error"
        + " with its cause.")
final class SpeechShowCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Override
    public Integer call() {
        return core.get("/api/speech");
    }
}
