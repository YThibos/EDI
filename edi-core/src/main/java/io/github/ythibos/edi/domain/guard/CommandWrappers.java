package io.github.ythibos.edi.domain.guard;

import static java.util.Map.entry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class CommandWrappers {

    private static final Set<String> KEYWORDS = Set.of(
            "if", "then", "else", "elif", "fi", "do", "done", "while", "until", "for", "select",
            "case", "esac", "function", "coproc", "!", "{", "}", "]]");
    static final OptionGrammar XARGS = new OptionGrammar("ILnPsdEa", "eil",
            Set.of("max-args", "max-procs", "max-chars", "delimiter", "arg-file", "process-slot-var"), Set.of("replace", "eof", "max-lines"));

    private static final OptionGrammar SUDO = OptionGrammar.withValuesFor("ughpCDrtUTR", "user", "group", "host", "prompt", "close-from", "chdir", "role",
            "type", "other-user", "command-timeout", "chroot");
    private static final OptionGrammar DOAS = OptionGrammar.withValuesFor("aCu");
    private static final OptionGrammar TIMEOUT = OptionGrammar.withValuesFor("sk", "signal", "kill-after");
    private static final OptionGrammar NICE = OptionGrammar.withValuesFor("n", "adjustment");
    private static final OptionGrammar IONICE = OptionGrammar.withValuesFor("cn", "class", "classdata");
    private static final OptionGrammar STDBUF = OptionGrammar.withValuesFor("ioe", "input", "output", "error");
    private static final OptionGrammar TIME = OptionGrammar.withValuesFor("fo", "format", "output");
    private static final OptionGrammar WATCH = new OptionGrammar("nq", "d", Set.of("interval", "equexit"), Set.of("differences"));
    private static final OptionGrammar EXEC = OptionGrammar.withValuesFor("a");
    private static final OptionGrammar NO_VALUES = OptionGrammar.withValuesFor("");
    private static final Set<String> EXECUTING_FIND_ACTIONS = Set.of("-exec", "-execdir", "-ok", "-okdir");
    private static final Set<String> FIND_ACTION_ENDS = Set.of(";", "+");
    private static final Set<String> COMMAND_LOOKUPS = Set.of("v", "V");
    private static final Wrapper A_SHELL = new Wrapper(ShellInvocation::commandsRunBy, ShellInvocation::isFilledInByTheShell);
    private static final Map<String, Wrapper> WRAPPERS = Map.ofEntries(
            entry("sudo", runningAfter(SUDO)),
            entry("doas", runningAfter(DOAS)),
            entry("env", new Wrapper((arguments, nesting) -> unwrap(EnvOptions.read(arguments, nesting).command(), false, nesting),
                    arguments -> EnvOptions.read(arguments, 0).areFilledInByTheShell())),
            entry("timeout", new Wrapper((arguments, nesting) -> unwrap(afterTheDuration(arguments), false, nesting),
                    arguments -> isFilledInBefore(afterTheDuration(arguments), arguments))),
            entry("nice", runningAfter(NICE)),
            entry("ionice", runningAfter(IONICE)),
            entry("stdbuf", runningAfter(STDBUF)),
            entry("time", runningAfter(TIME)),
            entry("command", new Wrapper(CommandWrappers::commandBuiltin, isFilledInBeforeTheCommandAfter(NO_VALUES))),
            entry("xargs", new Wrapper((arguments, nesting) -> unwrap(XARGS.read(arguments).rest(), true, nesting),
                    isFilledInBeforeTheCommandAfter(XARGS))),
            entry("watch", new Wrapper((arguments, nesting) -> ShellScript.commandsIn(joined(WATCH.read(arguments).rest()), nesting + 1),
                    isFilledInBeforeTheCommandAfter(WATCH))),
            entry("eval", new Wrapper((arguments, nesting) -> ShellScript.commandsIn(joined(arguments), nesting + 1), _ -> false)),
            entry("find", new Wrapper((arguments, nesting) -> findActions(spreadByTheirBraces(arguments), nesting), _ -> false)),
            entry("exec", runningAfter(EXEC)),
            entry("nohup", runningAfter(NO_VALUES)),
            entry("builtin", runningAfter(NO_VALUES)),
            entry("unbuffer", runningAfter(NO_VALUES)),
            entry("chronic", runningAfter(NO_VALUES)),
            entry("setsid", runningAfter(NO_VALUES)),
            entry("noglob", runningAfter(NO_VALUES)),
            entry("nocorrect", runningAfter(NO_VALUES)),
            entry("sh", A_SHELL),
            entry("bash", A_SHELL),
            entry("zsh", A_SHELL),
            entry("dash", A_SHELL),
            entry("ksh", A_SHELL),
            entry("ash", A_SHELL),
            entry("mksh", A_SHELL));

    private CommandWrappers() {
    }

    static List<ShellCommand> unwrapped(List<ShellWord> words, int nesting) {
        return unwrap(words, false, nesting);
    }

    static boolean runsAnotherCommand(String program) {
        return WRAPPERS.containsKey(program);
    }

    static boolean leaveTheirCommandToTheShell(ShellCommand command) {
        return Optional.ofNullable(WRAPPERS.get(command.program())).filter(wrapper -> wrapper.filledInByTheShell().test(command.arguments())).isPresent();
    }

    private static List<ShellCommand> unwrap(List<ShellWord> words, boolean argumentsFromInput, int nesting) {
        int start = firstCommandWord(words);
        List<ShellWord> leading = words.subList(0, start);
        List<ShellWord> leadingRedirections = leading.stream().filter(ShellWord::redirectionTarget).toList();
        List<ShellCommand> leadingSubstitutions = substitutionsIn(Stream.concat(leading.stream().filter(word -> !word.redirectionTarget()),
                words.stream().skip(start).limit(1)));
        List<ShellWord> assigned = assignmentsIn(leading);
        if (start == words.size()) {
            return withoutAProgram(leadingSubstitutions, leadingRedirections, assigned, nesting);
        }
        List<ShellWord> arguments = redirectionsLast(words.subList(start + 1, words.size()), leadingRedirections);
        ShellCommand command = new ShellCommand(words.get(start), arguments, argumentsFromInput, assigned, nesting);
        return Stream.concat(leadingSubstitutions.stream(), withWhatItRuns(command, nesting).stream()).toList();
    }

    private static List<ShellCommand> substitutionsIn(Stream<ShellWord> words) {
        return words.flatMap(word -> word.substitutions().stream()).toList();
    }

    private static List<ShellWord> assignmentsIn(List<ShellWord> leadingWords) {
        return leadingWords.stream().filter(word -> !word.redirectionTarget()).filter(word -> isAssignment(word.text())).toList();
    }

    private static List<ShellCommand> withoutAProgram(List<ShellCommand> leadingSubstitutions, List<ShellWord> redirections, List<ShellWord> assigned,
            int nesting) {
        if (redirections.isEmpty() && assigned.isEmpty()) {
            return leadingSubstitutions;
        }
        return Stream.concat(leadingSubstitutions.stream(), Stream.of(ShellCommand.withoutAProgram(redirections, assigned, nesting))).toList();
    }

    private static List<ShellWord> redirectionsLast(List<ShellWord> words, List<ShellWord> leadingRedirections) {
        return Stream.of(words.stream().filter(word -> !word.redirectionTarget()), words.stream().filter(ShellWord::redirectionTarget),
                leadingRedirections.stream()).flatMap(part -> part).toList();
    }

    private static List<ShellCommand> withWhatItRuns(ShellCommand command, int nesting) {
        List<ShellCommand> run = Optional.ofNullable(WRAPPERS.get(command.program()))
                .map(wrapper -> wrapper.running().commandsRunBy(command.arguments(), nesting))
                .orElse(List.of());
        return Stream.concat(Stream.of(command), run.stream().map(inner -> command.argumentsFromInput() ? inner.withArgumentsFromInput() : inner)).toList();
    }

    private static Wrapper runningAfter(OptionGrammar options) {
        return new Wrapper((arguments, nesting) -> unwrap(options.read(arguments).rest(), false, nesting), isFilledInBeforeTheCommandAfter(options));
    }

    private static Predicate<List<ShellWord>> isFilledInBeforeTheCommandAfter(OptionGrammar options) {
        return arguments -> isFilledInBefore(options.read(arguments).rest(), arguments);
    }

    private static boolean isFilledInBefore(List<ShellWord> command, List<ShellWord> arguments) {
        return arguments.subList(0, arguments.size() - command.size()).stream().anyMatch(ShellWord::isFilledInByTheShell);
    }

    private static List<ShellWord> afterTheDuration(List<ShellWord> arguments) {
        List<ShellWord> durationAndCommand = TIMEOUT.read(arguments).rest();
        return durationAndCommand.subList(Math.min(1, durationAndCommand.size()), durationAndCommand.size());
    }

    private static List<ShellCommand> commandBuiltin(List<ShellWord> arguments, int nesting) {
        OptionGrammar.Reading read = NO_VALUES.read(arguments);
        boolean onlyLooksUp = read.options().stream().map(OptionGrammar.Option::name).anyMatch(COMMAND_LOOKUPS::contains);
        return onlyLooksUp ? List.of() : unwrap(read.rest(), false, nesting);
    }

    private static List<ShellWord> spreadByTheirBraces(List<ShellWord> words) {
        try {
            return words.stream().flatMap(word -> word.spreadByItsBraces().stream()).toList();
        } catch (UntraceablePaths untraceable) {
            throw new UnreadableCommand("The guard cannot tell which words the command holds: " + untraceable.getMessage() + ".");
        }
    }

    private static List<ShellCommand> findActions(List<ShellWord> arguments, int nesting) {
        List<ShellCommand> actions = new ArrayList<>();
        int index = 0;
        while (index < arguments.size()) {
            if (EXECUTING_FIND_ACTIONS.contains(arguments.get(index).text())) {
                int end = actionEnd(arguments, index + 1);
                actions.addAll(unwrap(arguments.subList(index + 1, end), false, nesting).stream().map(CommandWrappers::fedByFind).toList());
                index = end;
            }
            index++;
        }
        return actions;
    }

    private static ShellCommand fedByFind(ShellCommand action) {
        return InPlaceEditor.named(action.program()).isPresent() ? action.withArgumentsFromInput() : action;
    }

    private static int actionEnd(List<ShellWord> arguments, int from) {
        int end = from;
        while (end < arguments.size() && !FIND_ACTION_ENDS.contains(arguments.get(end).text())) {
            end++;
        }
        return end;
    }

    private static int firstCommandWord(List<ShellWord> words) {
        int index = 0;
        while (index < words.size() && precedesTheProgram(words.get(index))) {
            index++;
        }
        return index;
    }

    private static boolean precedesTheProgram(ShellWord word) {
        return word.redirectionTarget() || KEYWORDS.contains(word.text()) || isAssignment(word.text());
    }

    static Optional<String> assignedVariable(String word) {
        int equals = word.indexOf('=');
        if (equals < 1) {
            return Optional.empty();
        }
        String name = variableName(word.substring(0, equals));
        boolean named = !name.isEmpty() && (Character.isLetter(name.charAt(0)) || name.charAt(0) == '_')
                && name.chars().allMatch(character -> Character.isLetterOrDigit(character) || character == '_');
        return named ? Optional.of(name) : Optional.empty();
    }

    private static boolean isAssignment(String word) {
        return assignedVariable(word).isPresent();
    }

    private static String variableName(String assigned) {
        String name = assigned.endsWith("+") ? assigned.substring(0, assigned.length() - 1) : assigned;
        int subscript = name.indexOf('[');
        return subscript > 0 && name.endsWith("]") ? name.substring(0, subscript) : name;
    }

    private static String joined(List<ShellWord> words) {
        return words.stream().map(ShellWord::text).collect(Collectors.joining(" "));
    }

    private record Wrapper(Running running, Predicate<List<ShellWord>> filledInByTheShell) {
    }

    private interface Running {

        List<ShellCommand> commandsRunBy(List<ShellWord> arguments, int nesting);
    }
}
