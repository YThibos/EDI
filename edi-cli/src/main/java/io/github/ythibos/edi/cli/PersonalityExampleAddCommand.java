package io.github.ythibos.edi.cli;

import java.util.List;
import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

@Command(name = "add", description = "Keeps an exchange of the captain's as an example of the traits it shows; when a trait holds 20 already,"
        + " its oldest example makes room. Prints the line to pass on to the captain, with the count per trait.")
final class PersonalityExampleAddCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Option(names = "--said", required = true, paramLabel = "LINE", description = "The captain's line, as typed.")
    private String said;

    @Option(names = "--fit", required = true, paramLabel = "REPLY", description = "The reply that fit it.")
    private String fit;

    @Option(names = "--trait", required = true, paramLabel = "SCALE",
            description = "A trait the exchange shows, such as humour or warmth; repeat it for each trait.")
    private List<String> traits;

    @Option(names = "--mood", paramLabel = "MOOD",
            description = "The captain's mood in the line, such as teasing or let down; read from the signs in the line when left out.")
    private String mood;

    @Override
    public Integer call() {
        return core.post("/api/personality/examples", new JsonBody().with("said", said).with("fit", fit).with("traits", traits).with("mood", mood));
    }
}
