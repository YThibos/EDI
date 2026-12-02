package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

@Command(name = "report", description = "Reports a reviewer's findings once its review is complete, as JSON the core checks before it records them.")
final class ReviewReportCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Option(names = "--findings", required = true, paramLabel = "FILE", description = "The findings as JSON, such as {\"findings\": []}; - reads them"
            + " from standard input.")
    private String findings;

    @Override
    public Integer call() {
        return core.post("/api/reviews/report", new JsonBody().with("findings", core.contentOf(findings)));
    }
}
