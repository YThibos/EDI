package io.github.ythibos.edi.adapter.windows;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.process.Program;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.testing.StandInScripts;

@Tag("adapter")
class WindowsPowerShellTest {

    private static final String PROGRAM = Program.POWERSHELL.executable();
    private static final List<String> ARGUMENTS = List.of("-NoProfile");

    @TempDir
    private Path directory;

    private Path windowsDirectory;
    private Path onThePath;
    private Path namedElsewhere;

    @BeforeEach
    void layOutAMachine() throws IOException {
        windowsDirectory = Files.createDirectories(directory.resolve("c"));
        onThePath = Files.createDirectories(directory.resolve("tools"));
        namedElsewhere = Files.createDirectories(directory.resolve("named"));
        Files.createDirectories(directory.resolve("config"));
    }

    @Test
    void anEntryInTheMachineProfileWinsOverThePathAndTheStandardPlace() throws IOException {
        Path named = programIn(namedElsewhere);
        programIn(onThePath);
        programAtTheStandardPlace();

        WindowsPowerShell powershell = powershellNamed(named, onThePath.toString());

        assertThat(powershell.call(ARGUMENTS).executable()).isEqualTo(named.toString());
        assertThat(powershell.missing()).isEmpty();
    }

    @Test
    void anEntryThatNamesNoProgramIsNamedAndNotReplacedByAnotherLookup() throws IOException {
        programIn(onThePath);
        programAtTheStandardPlace();
        Path absent = namedElsewhere.resolve(PROGRAM);

        WindowsPowerShell powershell = powershellNamed(absent, onThePath.toString());

        assertThat(powershell.missing()).hasValueSatisfying(sentence -> assertThat(sentence)
                .isEqualTo("windows.powershell names " + absent + ", which is not a program the core can run; correct it in the machine profile."));
        assertThatThrownBy(() -> powershell.call(ARGUMENTS)).isInstanceOf(ProgramFailure.class).hasMessageContaining("windows.powershell names " + absent);
    }

    @Test
    void anEntryThatNamesTheFolderOfTheProgramOrIsNotAbsoluteIsNamedAsNoProgram() throws IOException {
        programIn(namedElsewhere);

        assertThat(powershellNamed(namedElsewhere, "").missing()).hasValueSatisfying(sentence -> assertThat(sentence).startsWith("windows.powershell names " + namedElsewhere));
        assertThat(powershellNamedAs(PROGRAM, "").missing()).hasValueSatisfying(sentence -> assertThat(sentence)
                .isEqualTo("windows.powershell names " + PROGRAM + ", which is not a program the core can run; correct it in the machine profile."));
    }

    @Test
    void aFolderCalledLikeTheProgramIsNoProgramOnThePathOrAtTheStandardPlace() throws IOException {
        Files.createDirectories(onThePath.resolve(PROGRAM));
        Files.createDirectories(windowsDirectory.resolve(WindowsPowerShell.STANDARD_PLACE));

        assertThat(powershellSearching(onThePath.toString()).missing()).isPresent();
    }

    @Test
    void withoutAnEntryThePathComesBeforeTheStandardPlace() throws IOException {
        Path found = programIn(onThePath);
        programAtTheStandardPlace();

        WindowsPowerShell powershell = powershellSearching(onThePath.toString());

        assertThat(powershell.call(ARGUMENTS).executable()).isEqualTo(found.toString());
    }

    @Test
    void thePathIsReadDirectoryByDirectoryAndSkipsWhatIsBlankOrHoldsNoProgram() throws IOException {
        Path found = programIn(onThePath);
        String searched = String.join(File.pathSeparator, "", directory.resolve("missing").toString(), namedElsewhere.toString(), onThePath.toString());

        assertThat(powershellSearching(searched).call(ARGUMENTS).executable()).isEqualTo(found.toString());
    }

    @Test
    void aPathWithNoWindowsFolderFindsTheStandardPlaceUnderTheMountedWindowsDrive() throws IOException {
        Path standard = programAtTheStandardPlace();

        WindowsPowerShell powershell = powershellSearching(String.join(File.pathSeparator, "/usr/bin", "/bin"));

        assertThat(powershell.call(ARGUMENTS)).satisfies(call -> {
            assertThat(call.executable()).isEqualTo(standard.toString());
            assertThat(call.program()).isEqualTo(Program.POWERSHELL);
            assertThat(call.directory()).isEqualTo(windowsDirectory);
            assertThat(call.arguments()).isEqualTo(ARGUMENTS);
        });
    }

    @Test
    void whenNoneIsFoundTheSettingThatWouldFixItIsNamedOnceAndNotTheRawFailureOfTheStart() throws IOException {
        WindowsPowerShell powershell = powershellSearching(onThePath.toString());

        String sentence = powershell.missing().orElseThrow();

        assertThat(sentence).isEqualTo(PROGRAM + " is neither on the PATH nor at " + windowsDirectory.resolve(WindowsPowerShell.STANDARD_PLACE)
                + "; name its place under windows.powershell in the machine profile.");
        assertThat(sentence.split("windows.powershell", -1)).hasSize(2);
        assertThatThrownBy(() -> powershell.call(ARGUMENTS)).isInstanceOf(ProgramFailure.class).hasMessage(sentence)
                .hasMessageNotContaining("Cannot run program").hasMessageNotContaining("error=2");
    }

    @Test
    void whereNoWindowsDriveIsMountedOnlyThePathIsTried() throws IOException {
        Path unmounted = directory.resolve("no-windows");
        Path found = programIn(onThePath);

        WindowsPowerShell withoutAProgram = new WindowsPowerShell(profile(""), unmounted, "");
        WindowsPowerShell onThePathAlone = new WindowsPowerShell(profile(""), unmounted, onThePath.toString());

        assertThat(withoutAProgram.windowsIsMounted()).isFalse();
        assertThat(withoutAProgram.missing()).isPresent();
        assertThat(onThePathAlone.call(ARGUMENTS).executable()).isEqualTo(found.toString());
        assertThat(onThePathAlone.call(ARGUMENTS).directory()).isEqualTo(unmounted);
    }

    private WindowsPowerShell powershellNamed(Path named, String searchPath) throws IOException {
        return powershellNamedAs(named.toString(), searchPath);
    }

    private WindowsPowerShell powershellNamedAs(String written, String searchPath) throws IOException {
        return new WindowsPowerShell(profile("notify:\n  windowsToast: true\nwindows:\n  powershell: " + written + "\n"), windowsDirectory, searchPath);
    }

    private WindowsPowerShell powershellSearching(String searchPath) throws IOException {
        return new WindowsPowerShell(profile("notify:\n  windowsToast: true\n"), windowsDirectory, searchPath);
    }

    private MachineProfile profile(String yaml) throws IOException {
        Files.writeString(directory.resolve("config/machine.yaml"), yaml);
        return new MachineProfile(new EdiHome(directory));
    }

    private Path programAtTheStandardPlace() throws IOException {
        return StandInScripts.installed(windowsDirectory.resolve(WindowsPowerShell.STANDARD_PLACE), "#!/bin/sh\n");
    }

    private static Path programIn(Path folder) throws IOException {
        return StandInScripts.installed(folder.resolve(PROGRAM), "#!/bin/sh\n");
    }
}
