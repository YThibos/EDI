package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;

@Command(
        name = "exchange",
        description = "Fetches the exchange between this captain's instances and shows the messages addressed to this instance that its read.txt"
                + " does not confirm yet, each with its text; confirms one once read.",
        subcommands = {ExchangeConfirmCommand.class})
final class ExchangeCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Override
    public Integer call() {
        return core.get("/api/exchange");
    }
}
