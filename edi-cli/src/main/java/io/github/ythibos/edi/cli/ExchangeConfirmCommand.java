package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Parameters;

@Command(name = "confirm", description = "Confirms a message from another instance as read: adds its name to read.txt on this instance's own branch"
        + " of the exchange and pushes it.")
final class ExchangeConfirmCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Parameters(paramLabel = "MESSAGE", description = "The message's file name, as edi exchange shows it.")
    private String message;

    @Override
    public Integer call() {
        return core.post("/api/exchange/confirmations", new JsonBody().with("name", message));
    }
}
