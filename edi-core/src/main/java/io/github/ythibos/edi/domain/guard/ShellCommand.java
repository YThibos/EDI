package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Map;

public record ShellCommand(ShellWord programWord, List<ShellWord> arguments, boolean argumentsFromInput, List<ShellWord> assignments,
        int nesting) {

    private static final char PATH_SEPARATOR = '/';

    public ShellCommand {
        arguments = List.copyOf(arguments);
        assignments = List.copyOf(assignments);
    }

    static ShellCommand withoutAProgram(List<ShellWord> redirections, List<ShellWord> assignments, int nesting) {
        return new ShellCommand(ShellWord.NONE, redirections, false, assignments, nesting);
    }

    public List<String> assignedVariables() {
        return assignments.stream().map(word -> CommandWrappers.assignedVariable(word.text()).orElseThrow()).toList();
    }

    boolean onlyAssigns() {
        return programAsWritten().isEmpty() && !assignments.isEmpty();
    }

    ShellCommand withArgumentsFromInput() {
        return new ShellCommand(programWord, arguments, true, assignments, nesting);
    }

    boolean isReparsed() {
        return nesting > 0;
    }

    ShellCommand readingVariables(Map<String, String> values) {
        return new ShellCommand(programWord, arguments.stream().map(word -> word.readingVariables(values)).toList(), argumentsFromInput, assignments,
                nesting);
    }

    public String programAsWritten() {
        return programWord.text();
    }

    public String program() {
        return programAsWritten().substring(programAsWritten().lastIndexOf(PATH_SEPARATOR) + 1);
    }

    public boolean runs(String name) {
        return program().equals(name);
    }

    public List<String> argumentTexts() {
        return argumentWords().stream().map(ShellWord::text).toList();
    }

    List<ShellWord> argumentWords() {
        return arguments.stream().filter(word -> !word.redirectionTarget()).toList();
    }

    List<ShellWord> argumentsSpreadByTheirBraces() {
        return arguments.stream().filter(word -> !word.redirectionTarget()).flatMap(word -> word.spreadByItsBraces().stream()).toList();
    }

    public List<String> filesWritten() {
        return arguments.stream().filter(ShellWord::writtenTo).map(ShellWord::text).toList();
    }
}
