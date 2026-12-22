package io.github.ythibos.edi.web.console;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.web.PresenterFixtures;

class FileAddressesTest {

    private static final Path CAVE_MAP = Path.of("/srv/maps/cave map.png");

    @TempDir
    private Path root;

    @Test
    void buildsTheWslAddressWithTheDistributionTheMachineProfileNames() throws IOException {
        EdiHome home = homeWithTheProfile("console:\n  wslDistribution: Lantern OS\n");

        assertThat(PresenterFixtures.fileAddresses(home, "Harbour Linux").addressOf(CAVE_MAP))
                .isEqualTo("file://wsl.localhost/Lantern%20OS/srv/maps/cave%20map.png");
    }

    @Test
    void buildsTheWslAddressWithTheSystemsDistributionWhenTheProfileNamesNone() throws IOException {
        EdiHome home = homeWithTheProfile("console:\n  openSitrepAtSessionStart: true\n");

        assertThat(PresenterFixtures.fileAddresses(home, "Harbour Linux").addressOf(CAVE_MAP))
                .isEqualTo("file://wsl.localhost/Harbour%20Linux/srv/maps/cave%20map.png");
    }

    @Test
    void buildsThePlainLinuxAddressWhenNeitherTheProfileNorTheSystemNamesADistribution() throws IOException {
        EdiHome home = homeWithTheProfile("console:\n  wslDistribution: \" \"\n");

        assertThat(PresenterFixtures.fileAddresses(home, "").addressOf(CAVE_MAP)).isEqualTo("file:///srv/maps/cave%20map.png");
    }

    private EdiHome homeWithTheProfile(String profile) throws IOException {
        EdiHome home = new EdiHome(root);
        Files.createDirectories(home.machineProfile().getParent());
        Files.writeString(home.machineProfile(), profile);
        return home;
    }
}
