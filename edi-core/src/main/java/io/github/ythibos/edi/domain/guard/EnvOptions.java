package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

final class EnvOptions {

    private static final List<String> LONG_OPTIONS = List.of("ignore-environment", "null", "unset", "chdir", "split-string", "block-signal",
            "default-signal", "ignore-signal", "list-signal-handling", "debug", "help", "version", "argv0");
    private static final Set<String> LONG_OPTIONS_WITH_VALUES = Set.of("unset", "chdir", "split-string", "argv0");
    private static final String SHORT_OPTIONS_WITH_VALUES = "uCSa";
    private static final String ESCAPED_SEPARATOR = "\\_";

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
        while (reachesItsCommand() && readsAsAnOptionOrAnAssignment(remaining.getFirst().text())) {
            readOne(remaining.getFirst().text());
        }
    }

    private static boolean readsAsAnOptionOrAnAssignment(String argument) {
        return argument.startsWith("-") || CommandWrappers.assignedVariable(argument).isPresent();
    }

    private void readOne(String argument) {
        skip(1);
        if (argument.equals("-")) {
            clears = true;
        } else if (argument.startsWith("--")) {
            readLongOption(argument.substring(2));
        } else if (argument.startsWith("-")) {
            readShortOptions(argument);
        } else {
            CommandWrappers.assignedVariable(argument).ifPresent(changed::add);
        }
    }

    private void readLongOption(String argument) {
        int equals = argument.indexOf('=');
        String written = equals < 0 ? argument : argument.substring(0, equals);
        longOptionNamed(written).ifPresent(option -> {
            if (!LONG_OPTIONS_WITH_VALUES.contains(option)) {
                apply(option, "");
            } else {
                apply(option, equals < 0 ? takenValue() : argument.substring(equals + 1));
            }
        });
    }

    private void readShortOptions(String cluster) {
        for (int position = 1; position < cluster.length(); position++) {
            String option = String.valueOf(cluster.charAt(position));
            if (SHORT_OPTIONS_WITH_VALUES.contains(option)) {
                String joined = cluster.substring(position + 1);
                apply(option, joined.isEmpty() ? takenValue() : joined);
                return;
            }
            apply(option, "");
        }
    }

    private void apply(String option, String value) {
        switch (option) {
            case "i", "ignore-environment" -> clears = true;
            case "u", "unset" -> {
                unsets = true;
                changed.add(value);
            }
            case "S", "split-string" -> remaining = Stream.concat(splitWords(value).stream(), remaining.stream()).toList();
            default -> {
            }
        }
    }

    private List<ShellWord> splitWords(String value) {
        return ShellParser.simpleCommandsIn(value.replace(ESCAPED_SEPARATOR, " "), nesting + 1).stream().flatMap(List::stream).toList();
    }

    private static Optional<String> longOptionNamed(String written) {
        if (LONG_OPTIONS.contains(written)) {
            return Optional.of(written);
        }
        List<String> candidates = LONG_OPTIONS.stream().filter(option -> option.startsWith(written)).toList();
        return candidates.size() == 1 ? Optional.of(candidates.getFirst()) : Optional.empty();
    }

    private String takenValue() {
        String value = reachesItsCommand() ? remaining.getFirst().text() : "";
        skip(1);
        return value;
    }

    private void skip(int words) {
        remaining = remaining.subList(Math.min(words, remaining.size()), remaining.size());
    }
}
