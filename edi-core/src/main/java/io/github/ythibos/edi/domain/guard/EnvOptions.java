package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

final class EnvOptions {

    private static final OptionGrammar GRAMMAR = new OptionGrammar("uCSa", "", Set.of("unset", "chdir", "split-string", "argv0"),
            Set.of("ignore-environment", "null", "block-signal", "default-signal", "ignore-signal", "list-signal-handling", "debug", "help", "version"));
    private static final String CLEARING_DASH = "-";

    private final int nesting;
    private final Set<String> changed = new TreeSet<>();
    private List<ShellWord> remaining;
    private boolean clears;
    private boolean unsets;
    private boolean filledIn;

    private EnvOptions(List<ShellWord> arguments, int nesting) {
        this.remaining = arguments;
        this.nesting = nesting;
    }

    static EnvOptions read(List<ShellWord> arguments, int nesting) {
        EnvOptions options = new EnvOptions(arguments, nesting);
        options.readUpToTheCommand();
        return options;
    }

    Set<String> changedVariables() {
        return Set.copyOf(changed);
    }

    boolean clearsEveryVariable() {
        return clears;
    }

    boolean unsetsAVariable() {
        return unsets;
    }

    boolean areFilledInByTheShell() {
        return filledIn;
    }

    boolean reachesItsCommand() {
        return !remaining.isEmpty() && !remaining.getFirst().redirectionTarget();
    }

    List<ShellWord> command() {
        return remaining;
    }

    private void readUpToTheCommand() {
        while (reachesItsCommand() && isAnOptionOrAnAssignment(remaining.getFirst().text())) {
            if (remaining.getFirst().text().startsWith("-")) {
                readAnOption();
            } else {
                readAnAssignment();
            }
        }
    }

    private static boolean isAnOptionOrAnAssignment(String argument) {
        return argument.startsWith("-") || CommandWrappers.assignedVariable(argument).isPresent();
    }

    private void readAnOption() {
        clears |= remaining.getFirst().text().equals(CLEARING_DASH);
        OptionGrammar.Reading read = GRAMMAR.readOne(remaining);
        filledIn |= remaining.subList(0, remaining.size() - read.rest().size()).stream().anyMatch(ShellWord::isFilledInByTheShell);
        remaining = read.rest();
        read.options().forEach(this::apply);
    }

    private void readAnAssignment() {
        filledIn |= remaining.getFirst().spreadsOverMoreWords();
        CommandWrappers.assignedVariable(remaining.getFirst().text()).ifPresent(changed::add);
        remaining = remaining.subList(1, remaining.size());
    }

    private void apply(OptionGrammar.Option option) {
        switch (option.name()) {
            case "i", "ignore-environment" -> clears = true;
            case "u", "unset" -> {
                unsets = true;
                changed.add(option.value());
            }
            case "S", "split-string" -> remaining = Stream.concat(EnvSplitString.wordsOf(option.value(), nesting + 1).stream(), remaining.stream()).toList();
            default -> {
            }
        }
    }
}
