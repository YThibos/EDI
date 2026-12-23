package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;

@Command(name = "check", description = "Says which speech files in the EDI home are ready, missing or damaged against their checksums, and whether"
        + " the PulseAudio client is installed; exits 1 while anything is missing.")
final class SpeechCheckCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Override
    public Integer call() {
        return core.get("/api/speech/check");
    }
}
