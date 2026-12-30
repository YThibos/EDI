package io.github.ythibos.edi.domain.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class CommandWrappers {

    private static final Set<String> KEYWORDS = Set.of(
            "if", "then", "else", "elif", "fi", "do", "done", "while", "until", "for", "select",
            "case", "esac", "function", "coproc", "!", "{", "}", "]]");
    private static final Set<String> SHELLS = Set.of("sh", "bash", "zsh", "dash", "ksh", "ash", "mksh");
    private static final Set<String> PLAIN_WRAPPERS = Set.of("nohup", "builtin", "unbuffer", "chronic", "setsid", "exec", "noglob",
            "nocorrect");
    private static final Set<String> OTHER_WRAPPERS = Set.of("sudo", "doas", "env", "timeout", "nice", "ionice", "stdbuf", "time", "command",
            "xargs", "watch", "eval", "find");
    private static final Set<String> SUDO_VALUES = Set.of("-u", "-g", "-h", "-p", "-C", "-D", "-r", "-t", "-U", "-T", "-R");
    private static final Set<String> TIMEOUT_VALUES = Set.of("-s", "-k", "--signal", "--kill-after");
    private static final Set<String> NICE_VALUES = Set.of("-n", "--adjustment");
    private static final Set<String> IONICE_VALUES = Set.of("-c", "-n", "--class", "--classdata");
    private static final Set<String> STDBUF_VALUES = Set.of("-i", "-o", "-e");
    private static final Set<String> TIME_VALUES = Set.of("-f", "-o", "--format", "--output");
    private static final Set<String> XARGS_VALUES = Set.of("-I", "-L", "-n", "-P", "-s", "-d", "-E", "-a",
            "--max-args", "--max-procs", "--max-chars", "--delimiter", "--arg-file");
    private static final Set<String> WATCH_VALUES = Set.of("-n", "-q", "--interval");
    private static final Set<String> EXECUTING_FIND_ACTIONS = Set.of("-exec", "-execdir", "-ok", "-okdir");
    private static final Set<String> FIND_ACTION_ENDS = Set.of(";", "+");
    private static final Set<String> COMMAND_LOOKUPS = Set.of("-v", "-V");

    private CommandWrappers() {
    }

    static List<ShellCommand> unwrapped(List<ShellWord> words, int nesting) {
        return unwrap(words, false, nesting);
    }

    static boolean runsAnotherCommand(String program) {
        return PLAIN_WRAPPERS.contains(program) || OTHER_WRAPPERS.contains(program) || SHELLS.contains(program);
    }

    static List<String> xargsOptionsOf(ShellCommand xargs) {
        return xargs.argumentTexts().subList(0, xargs.argumentTexts().size() - commandRunByXargs(xargs).size());
    }

    private static List<ShellWord> commandRunByXargs(ShellCommand xargs) {
        return afterOptions(xargs.arguments(), XARGS_VALUES).stream().filter(word -> !word.redirectionTarget()).toList();
    }

    private static List<ShellCommand> unwrap(List<ShellWord> words, boolean argumentsFromInput, int nesting) {
        int start = firstCommandWord(words);
        List<ShellWord> leading = words.subList(0, start);
        List<ShellWord> leadingRedirections = leading.stream().filter(ShellWord::redirectionTarget).toList();
        List<ShellCommand> leadingSubstitutions = substitutionsIn(Stream.concat(leading.stream().filter(word -> !word.redirectionTarget()),
                words.stream().skip(start).limit(1)));
        List<String> assigned = assignedIn(leading);
        if (start == words.size()) {
            return withoutAProgram(leadingSubstitutions, leadingRedirections, assigned);
        }
        List<ShellWord> arguments = redirectionsLast(words.subList(start + 1, words.size()), leadingRedirections);
        ShellCommand command = new ShellCommand(words.get(start), arguments, argumentsFromInput, assigned);
        return Stream.concat(leadingSubstitutions.stream(), withWhatItRuns(command, nesting).stream()).toList();
    }

    private static List<ShellCommand> substitutionsIn(Stream<ShellWord> words) {
        return words.flatMap(word -> word.substitutions().stream()).toList();
    }

    private static List<String> assignedIn(List<ShellWord> leadingWords) {
        return leadingWords.stream().filter(word -> !word.redirectionTarget()).map(word -> assignedVariable(word.text())).flatMap(Optional::stream).toList();
    }

    private static List<ShellCommand> withoutAProgram(List<ShellCommand> leadingSubstitutions, List<ShellWord> redirections, List<String> assigned) {
        if (redirections.isEmpty() && assigned.isEmpty()) {
            return leadingSubstitutions;
        }
        return Stream.concat(leadingSubstitutions.stream(), Stream.of(ShellCommand.withoutAProgram(redirections, assigned))).toList();
    }

    private static List<ShellWord> redirectionsLast(List<ShellWord> words, List<ShellWord> leadingRedirections) {
        return Stream.of(words.stream().filter(word -> !word.redirectionTarget()), words.stream().filter(ShellWord::redirectionTarget),
                leadingRedirections.stream()).flatMap(part -> part).toList();
    }

    private static List<ShellCommand> withWhatItRuns(ShellCommand command, int nesting) {
        List<ShellWord> arguments = command.arguments();
        List<ShellCommand> run = new ArrayList<>(List.of(command));
        switch (command.program()) {
            case "sudo", "doas" -> run.addAll(unwrap(afterOptions(arguments, SUDO_VALUES), false, nesting));
            case "env" -> run.addAll(unwrap(EnvOptions.read(arguments, nesting).command(), false, nesting));
            case "timeout" -> run.addAll(unwrap(afterFirst(afterOptions(arguments, TIMEOUT_VALUES)), false, nesting));
            case "nice" -> run.addAll(unwrap(afterOptions(arguments, NICE_VALUES), false, nesting));
            case "ionice" -> run.addAll(unwrap(afterOptions(arguments, IONICE_VALUES), false, nesting));
            case "stdbuf" -> run.addAll(unwrap(afterOptions(arguments, STDBUF_VALUES), false, nesting));
            case "time" -> run.addAll(unwrap(afterOptions(arguments, TIME_VALUES), false, nesting));
            case "command" -> run.addAll(commandBuiltin(arguments, nesting));
            case "xargs" -> run.addAll(unwrap(afterOptions(arguments, XARGS_VALUES), true, nesting));
            case "watch" -> run.addAll(ShellScript.commandsIn(joined(afterOptions(arguments, WATCH_VALUES)), nesting + 1));
            case "eval" -> run.addAll(ShellScript.commandsIn(joined(arguments), nesting + 1));
            case "find" -> run.addAll(findActions(arguments, nesting));
            default -> run.addAll(otherWrappers(command, nesting));
        }
        return run;
    }

    private static List<ShellCommand> otherWrappers(ShellCommand command, int nesting) {
        if (PLAIN_WRAPPERS.contains(command.program())) {
            return unwrap(afterOptions(command.arguments(), Set.of("-a")), false, nesting);
        }
        if (SHELLS.contains(command.program())) {
            return ShellInvocation.commandsRunBy(command.arguments(), nesting);
        }
        return List.of();
    }

    private static List<ShellCommand> commandBuiltin(List<ShellWord> arguments, int nesting) {
        boolean onlyLooksUp = arguments.stream().takeWhile(CommandWrappers::isOption).anyMatch(word -> COMMAND_LOOKUPS.contains(word.text()));
        return onlyLooksUp ? List.of() : unwrap(afterOptions(arguments, Set.of()), false, nesting);
    }

    private static List<ShellCommand> findActions(List<ShellWord> arguments, int nesting) {
        List<ShellCommand> actions = new ArrayList<>();
        int index = 0;
        while (index < arguments.size()) {
            if (EXECUTING_FIND_ACTIONS.contains(arguments.get(index).text())) {
                int end = actionEnd(arguments, index + 1);
                actions.addAll(unwrap(arguments.subList(index + 1, end), false, nesting));
                index = end;
            }
            index++;
        }
        return actions;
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

    private static List<ShellWord> afterOptions(List<ShellWord> arguments, Set<String> optionsWithValues) {
        int index = 0;
        while (index < arguments.size() && isOption(arguments.get(index))) {
            String option = arguments.get(index).text();
            index++;
            if (option.equals("--")) {
                break;
            }
            if (takesTheNextWord(option, optionsWithValues)) {
                index++;
            }
        }
        return arguments.subList(Math.min(index, arguments.size()), arguments.size());
    }

    private static boolean takesTheNextWord(String option, Set<String> optionsWithValues) {
        if (option.startsWith("--")) {
            return optionsWithValues.contains(option);
        }
        int firstWithAValue = 1;
        while (firstWithAValue < option.length() && !optionsWithValues.contains("-" + option.charAt(firstWithAValue))) {
            firstWithAValue++;
        }
        return firstWithAValue == option.length() - 1;
    }

    private static List<ShellWord> afterFirst(List<ShellWord> arguments) {
        return arguments.isEmpty() ? arguments : arguments.subList(1, arguments.size());
    }

    private static boolean isOption(ShellWord word) {
        return word.text().length() > 1 && word.text().startsWith("-");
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
}
