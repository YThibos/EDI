package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

@Command(name = "heading", description = "Prints the boxed heading of one topic of a reply, or of every topic in a list, each for a fenced block of its own.")
final class HeadingCommand implements Callable<Integer> {

    @Spec
    private CommandSpec spec;

    @Mixin
    private CoreExchange core;

    @Parameters(arity = "0..1", paramLabel = "TITLE", description = "The topic, in the captain's own nouns.")
    private String title;

    @Option(names = "--number", paramLabel = "N", description = "With TITLE: the number the captain gave the topic.")
    private Integer number;

    @Option(names = "--list", paramLabel = "FILE", description = "One title per line, printed in order and numbered from 1; - reads them from standard input.")
    private String list;

    @Override
    public Integer call() {
        requireOneTitleOrAList();
        return core.post("/api/headings", new JsonBody().with("title", title).with("number", number).with("titlesByLine", listedTitles()));
    }

    private void requireOneTitleOrAList() {
        if ((title == null) == (list == null)) {
            throw new ParameterException(spec.commandLine(), "Give one title, or a list of titles with --list -, one of the two.");
        }
        if (list != null && number != null) {
            throw new ParameterException(spec.commandLine(), "--number goes with one title; --list numbers its titles from 1.");
        }
    }

    private String listedTitles() {
        return list == null ? null : core.contentOf(list);
    }
}
