package io.github.ythibos.edi.testing.shell;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public record ShellExample(String command, boolean harmless, String finding, List<RealShell> actingShells, List<String> programs) {

    private static final Pattern PLACE_ON_THE_MACHINE = Pattern.compile(
            "(?<![A-Za-z0-9_.])/(?:bin|boot|dev(?!/null)|etc|home|lib\\w*|media|mnt|nix|opt|private|proc|root|run|sbin|snap|srv|sys|tmp|usr|var|Users|Volumes)\\b");
    private static final Pattern ROOT_OF_THE_MACHINE = Pattern.compile("(?:^|[\\s=<>(,{;&|]|:(?!//))/(?:$|[\\s*?\\[{;&|)`/.$\\\\])|([\"'])/\\1");
    private static final Pattern WAY_OUT_OF_A_DIRECTORY = Pattern.compile("(?<![.\\w])\\.\\.(?![.\\w])");
    private static final Pattern SIGNAL_TO_A_WRITTEN_PROCESS = Pattern.compile("\\bkill\\b[^;|&\\n]*\\s-?[0-9]");
    private static final Pattern PROGRAMS_OF_THE_MACHINE = Pattern.compile("\\bcommand\\s++-p|\\bunset\\s++PATH|\\bexec\\s++-c|\\benv\\s++-i?+\\s++(?!PATH=)");
    private static final List<Pattern> REACHES_OUTSIDE = List.of(PLACE_ON_THE_MACHINE, ROOT_OF_THE_MACHINE, WAY_OUT_OF_A_DIRECTORY,
            SIGNAL_TO_A_WRITTEN_PROCESS, PROGRAMS_OF_THE_MACHINE);

    public ShellExample {
        actingShells = List.copyOf(actingShells);
        programs = List.copyOf(programs);
        if (REACHES_OUTSIDE.stream().anyMatch(reach -> reach.matcher(command).find())) {
            throw new IllegalArgumentException("An example never reaches outside its throwaway directory: " + command);
        }
    }

    public static ShellExample forbidden(String command) {
        return new ShellExample(command, false, "", RealShell.EVERY_ONE, List.of());
    }

    public static ShellExample harmless(String command) {
        return new ShellExample(command, true, "", List.of(), List.of());
    }

    public ShellExample from(String itsFinding) {
        return new ShellExample(command, harmless, itsFinding, actingShells, programs);
    }

    public ShellExample actingOnlyIn(RealShell shell) {
        return new ShellExample(command, harmless, finding, List.of(shell), programs);
    }

    public ShellExample needing(String program) {
        return new ShellExample(command, harmless, finding, actingShells, Stream.concat(programs.stream(), Stream.of(program)).toList());
    }

    boolean actsIn(RealShell shell) {
        return actingShells.contains(shell);
    }

    String title() {
        String written = command.replace("\n", "\\n").replace("\t", "\\t");
        return finding.isEmpty() ? written : finding + ": " + written;
    }
}
