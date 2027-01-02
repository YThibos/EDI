package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;

@Command(name = "push", description = "Has EDI fetch this isolated copy's branch, run the publish check on it and push it under the project's bound account.")
final class PushCommand implements Callable<Integer> {

    @Mixin
    private CoreExchange core;

    @Override
    public Integer call() {
        return core.postAwaitingLongWork("/api/pushes", new JsonBody());
    }
}
