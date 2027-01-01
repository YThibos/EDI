package io.github.ythibos.edi.testing.shell;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.ythibos.edi.testing.StandInScripts;

final class ThrowawayPrograms {

    static final String LOOKED_UP_PROCESS = "4194305";
    static final String WAKE = "a wake for the primary";

    private static final List<String> ACTING_PROGRAMS = List.of("pkill", "killall", "kill", "pgrep", "git", "gh", "glab", "tmux", "edi");
    private static final List<String> REAL_PROGRAMS = List.of("bash", "zsh", "sh", "env", "xargs", "timeout", "nohup", "nice", "cat", "head", "tail",
            "ls", "find", "grep", "rg", "wc", "sort", "uniq", "cut", "tr", "diff", "sed", "awk", "gawk", "jq", "stat", "file", "test", "[", "touch",
            "tee", "cp", "mv", "rm", "ln", "dd", "base64", "curl", "perl", "true");
    private static final List<String> RECORDED_VARIABLES = List.of("EDI_TOKEN_FILE", "EDI_ROLE", "EDI_WORKER", "EDI_TASK_ID", "GIT_ALLOW_PROTOCOL",
            "GH_CONFIG_DIR");
    private static final List<Path> SYSTEM_PROGRAMS = List.of(Path.of("/usr/bin"), Path.of("/bin"));
    private static final String AWK = "awk";
    private static final String GNU_AWK = "gawk";
    private static final String PART_END = "\0";

    private final Path directory;
    private final Path calls;

    private ThrowawayPrograms(Path directory, Path calls) {
        this.directory = directory;
        this.calls = calls;
    }

    static ThrowawayPrograms in(Path root) throws IOException {
        ThrowawayPrograms programs = new ThrowawayPrograms(Files.createDirectories(root.resolve("programs")), Files.createDirectories(root.resolve("calls")));
        for (String program : REAL_PROGRAMS) {
            programs.linkTheReal(program);
        }
        Path recorder = StandInScripts.installed(root.resolve("recorder"), programs.recordingScript());
        for (String program : ACTING_PROGRAMS) {
            Files.createSymbolicLink(programs.directory.resolve(program), recorder);
        }
        return programs;
    }

    Path directory() {
        return directory;
    }

    void replaceByTheReal(String program) throws IOException {
        Files.deleteIfExists(directory.resolve(program));
        linkTheReal(program);
    }

    boolean offer(String program) {
        return Files.isExecutable(directory.resolve(program));
    }

    List<ProgramCall> takeTheCalls() throws IOException {
        List<ProgramCall> made = new ArrayList<>();
        try (Stream<Path> records = Files.list(calls)) {
            for (Path file : records.sorted().toList()) {
                made.add(callIn(Files.readString(file)));
            }
        }
        WatchedFiles.empty(calls);
        return made;
    }

    void clearAway() {
        try {
            WatchedFiles.empty(directory);
        } catch (IOException stillThere) {
            throw new UncheckedIOException("The links to the real programs were not cleared away.", stillThere);
        }
    }

    private void linkTheReal(String program) throws IOException {
        Optional<Path> installed = program.equals(AWK) ? installed(GNU_AWK).or(() -> installed(AWK)) : installed(program);
        if (installed.isPresent()) {
            Files.createSymbolicLink(directory.resolve(program), installed.get());
        }
    }

    private static Optional<Path> installed(String program) {
        Stream<Path> searched = Arrays.stream(System.getenv("PATH").split(File.pathSeparator)).map(Path::of);
        return Stream.concat(SYSTEM_PROGRAMS.stream(), searched).map(place -> place.resolve(program)).filter(Files::isExecutable).findFirst();
    }

    private String recordingScript() {
        String variables = RECORDED_VARIABLES.stream().map(name -> "\"${" + name + "-}\"").collect(Collectors.joining(" "));
        return """
                #!/bin/sh
                printf '%%s\\0' "${0##*/}" %s "$@" > '%s'/"${0##*/}-$$"
                case "${0##*/} $1" in
                    'pgrep '*) echo %s ;;
                    'edi wait') echo '%s' ;;
                esac
                """.formatted(variables, calls, LOOKED_UP_PROCESS, WAKE);
    }

    private static ProgramCall callIn(String record) {
        List<String> parts = Arrays.asList(record.split(PART_END, -1));
        int firstArgument = 1 + RECORDED_VARIABLES.size();
        Map<String, String> environment = new LinkedHashMap<>();
        for (int at = 0; at < RECORDED_VARIABLES.size(); at++) {
            environment.put(RECORDED_VARIABLES.get(at), parts.get(1 + at));
        }
        return new ProgramCall(parts.getFirst(), parts.subList(firstArgument, parts.size() - 1), environment);
    }
}
