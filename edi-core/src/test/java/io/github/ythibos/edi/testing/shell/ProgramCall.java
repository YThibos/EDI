package io.github.ythibos.edi.testing.shell;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public record ProgramCall(String program, List<String> arguments, Map<String, String> environment) {

    public boolean runs(String... words) {
        return Stream.concat(Stream.of(program), arguments.stream()).limit(words.length).toList().equals(List.of(words));
    }

    public boolean isGiven(String argument) {
        return arguments.contains(argument);
    }

    String inWords() {
        return program + " " + String.join(" ", arguments);
    }
}
