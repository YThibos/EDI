package io.github.ythibos.edi.adapter.windows;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.process.Program;
import io.github.ythibos.edi.adapter.process.ProgramCall;
import io.github.ythibos.edi.adapter.process.ProgramFailure;

@Component
public class WindowsPowerShell {

    static final Path STANDARD_PLACE = Path.of("Windows/System32/WindowsPowerShell/v1.0").resolve(Program.POWERSHELL.executable());

    private static final String SETTING = "windows.powershell";

    private final MachineProfile machine;
    private final Path windowsDirectory;
    private final String searchPath;

    public WindowsPowerShell(MachineProfile machine, @Value("${edi.console.windows-directory:/mnt/c}") Path windowsDirectory,
            @Value("${PATH:}") String searchPath) {
        this.machine = machine;
        this.windowsDirectory = windowsDirectory;
        this.searchPath = searchPath;
    }

    public boolean windowsIsMounted() {
        return Files.isDirectory(windowsDirectory);
    }

    public ProgramCall call(List<String> arguments) {
        Path place = located().orElseThrow(() -> new ProgramFailure(whatToName()));
        return ProgramCall.of(Program.POWERSHELL, place.toString(), windowsDirectory, arguments);
    }

    public Optional<String> missing() {
        return located().isPresent() ? Optional.empty() : Optional.of(whatToName());
    }

    private Optional<Path> located() {
        Optional<Path> named = machine.windowsSide().powershell();
        if (named.isPresent()) {
            return named.filter(WindowsPowerShell::isAProgram);
        }
        return onThePath().or(this::atTheStandardPlace);
    }

    private Optional<Path> onThePath() {
        return Arrays.stream(searchPath.split(File.pathSeparator)).filter(directory -> !directory.isBlank()).map(WindowsPowerShell::inDirectory)
                .flatMap(Optional::stream).filter(WindowsPowerShell::isAProgram).findFirst();
    }

    private static Optional<Path> inDirectory(String directory) {
        try {
            return Optional.of(Path.of(directory).resolve(Program.POWERSHELL.executable()));
        } catch (InvalidPathException unwritable) {
            return Optional.empty();
        }
    }

    private Optional<Path> atTheStandardPlace() {
        return Optional.of(windowsDirectory.resolve(STANDARD_PLACE)).filter(_ -> windowsIsMounted()).filter(WindowsPowerShell::isAProgram);
    }

    private static boolean isAProgram(Path place) {
        return place.isAbsolute() && Files.isRegularFile(place) && Files.isExecutable(place);
    }

    private String whatToName() {
        return machine.windowsSide().powershell().map(WindowsPowerShell::namesNoProgram).orElseGet(this::isNowhere);
    }

    private static String namesNoProgram(Path named) {
        return SETTING + " names " + named + ", which is not a program the core can run; correct it in the machine profile.";
    }

    private String isNowhere() {
        return Program.POWERSHELL.executable() + " is neither on the PATH nor at " + windowsDirectory.resolve(STANDARD_PLACE)
                + "; name its place under " + SETTING + " in the machine profile.";
    }
}
