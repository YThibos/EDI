package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class EnvOptions {

    private static final OptionGrammar GRAMMAR = new OptionGrammar("uCSa", "", Set.of("unset", "chdir", "split-string", "argv0"),
            Set.of("ignore-environment", "null", "block-signal", "default-signal", "ignore-signal", "list-signal-handling", "debug", "help", "version"));
    private static final String CLEARING_DASH = "-";
    private static final String ESCAPED_SEPARATOR = "\\_";
    private static final Pattern ESCAPE_THE_SHELL_READS_OTHERWISE = Pattern.compile("\\\\[^_$\"'\\\\#]");

    private final int nesting;
    private final Set<String> changed = new TreeSet<>();
    private List<ShellWord> remaining;
    private boolean clears;
    private boolean unsets;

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
        remaining = read.rest();
        read.options().forEach(this::apply);
    }

    private void readAnAssignment() {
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
            case "S", "split-string" -> remaining = Stream.concat(splitWords(option.value()).stream(), remaining.stream()).toList();
            default -> {
            }
        }
    }

    private List<ShellWord> splitWords(String value) {
        if (ESCAPE_THE_SHELL_READS_OTHERWISE.matcher(value).find()) {
            throw new UnreadableCommand("The string env -S splits holds an escape the shell reads otherwise, so the guard cannot tell what env runs.");
        }
        return ShellParser.simpleCommandsIn(value.replace(ESCAPED_SEPARATOR, " "), nesting + 1).stream().flatMap(List::stream).toList();
    }
}
