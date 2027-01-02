package io.github.ythibos.edi.adapter.home;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.delivery.ConfigurationFileName;

@Tag("adapter")
class EdiConfigurationTest {

    @TempDir
    private Path directory;

    private EdiHome home;
    private EdiConfiguration configuration;

    @BeforeEach
    void configureAHome() throws IOException {
        home = new EdiHome(directory);
        configuration = new EdiConfiguration(home);
        Files.createDirectories(home.machineProfile().getParent());
        Files.writeString(home.machineProfile(), "walkThrough:\n  mostStops: 12\nconsole:\n  openSitrepAtSessionStart: false\ntracker:\n");
        Files.writeString(home.projectRegistry(), "projects:\n  - name: lighthouse\n    tracker: none\n  - name: harness\n    tracker: jira\n");
    }

    @Test
    void readsTheValueUnderAKeyWhateverItsType() {
        assertThat(configuration.valueAt(ConfigurationFileName.MACHINE, "walkThrough.mostStops")).contains("12");
        assertThat(configuration.valueAt(ConfigurationFileName.MACHINE, "console.openSitrepAtSessionStart")).contains("false");
    }

    @Test
    void findsAnEntryOfAListByItsName() {
        assertThat(configuration.valueAt(ConfigurationFileName.PROJECTS, "projects.harness.tracker")).contains("jira");
        assertThat(configuration.valueAt(ConfigurationFileName.PROJECTS, "projects.tides.tracker")).isEmpty();
    }

    @Test
    void readsNoValueUnderAKeyThatIsNotSetAndInAFileThatDoesNotExist() {
        assertThat(configuration.valueAt(ConfigurationFileName.MACHINE, "walkThrough.fewestStops")).isEmpty();
        assertThat(configuration.valueAt(ConfigurationFileName.MACHINE, "tracker")).isEmpty();
        assertThat(configuration.valueAt(ConfigurationFileName.MACHINE, "walkThrough.mostStops.ever")).isEmpty();
        assertThat(configuration.valueAt(ConfigurationFileName.PERSONAL, "addressAs")).isEmpty();
    }

    @Test
    void refusesAKeyThatHoldsMoreThanOneValueAndAFileItCannotRead() throws IOException {
        assertThatThrownBy(() -> configuration.valueAt(ConfigurationFileName.MACHINE, "walkThrough")).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("walkThrough holds more than one value.");

        Files.writeString(home.machineProfile(), "walkThrough: [12\n");

        assertThatThrownBy(() -> configuration.valueAt(ConfigurationFileName.MACHINE, "walkThrough.mostStops")).isInstanceOf(InvalidConfiguration.class);
    }
}
