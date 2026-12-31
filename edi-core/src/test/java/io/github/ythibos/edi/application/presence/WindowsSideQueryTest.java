package io.github.ythibos.edi.application.presence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.windows.WindowsPowerShell;
import io.github.ythibos.edi.testing.TestHome;

@Tag("application")
class WindowsSideQueryTest {

    private static final String NO_WINDOWS_FOLDER = "/usr/bin" + File.pathSeparator + "/bin";
    private static final String USES_THE_WINDOWS_SIDE = "notify:\n  windowsToast: true\n";

    @TempDir
    private Path directory;

    @Test
    void namesTheSettingWhenTheWindowsSideIsUsedAndNoProgramIsFound() throws IOException {
        TestHome home = TestHome.in(directory).searchingThePath(NO_WINDOWS_FOLDER).writing("config/machine.yaml", USES_THE_WINDOWS_SIDE);

        assertThat(queryIn(home).current().missingPowershell()).hasValueSatisfying(sentence -> assertThat(sentence).contains("windows.powershell"));
    }

    @Test
    void saysNothingWhenTheProgramIsFound() throws IOException {
        TestHome home = TestHome.in(directory).writing("config/machine.yaml", USES_THE_WINDOWS_SIDE);
        home.windowsSide();

        assertThat(queryIn(home).current().missingPowershell()).isEmpty();
    }

    @Test
    void saysNothingWhenNoWindowsSideIsUsed() throws IOException {
        TestHome home = TestHome.in(directory).searchingThePath(NO_WINDOWS_FOLDER);

        assertThat(queryIn(home).current().missingPowershell()).isEmpty();
    }

    @Test
    void saysNothingWhereNoWindowsDriveIsMounted() throws IOException {
        TestHome home = TestHome.in(directory).writing("config/machine.yaml", USES_THE_WINDOWS_SIDE);
        WindowsPowerShell withoutADrive = new WindowsPowerShell(home.machineProfile(), directory.resolve("no-windows"), "");

        assertThat(new WindowsSideQuery(home.machineProfile(), withoutADrive).current().missingPowershell()).isEmpty();
    }

    private static WindowsSideQuery queryIn(TestHome home) {
        return new WindowsSideQuery(home.machineProfile(), home.windowsPowerShell());
    }
}
