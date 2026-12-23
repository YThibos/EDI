package io.github.ythibos.edi.adapter.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import io.github.ythibos.edi.domain.validation.ProxySettings;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.Installed;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.NotInstalled;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.Unreadable;

@Tag("adapter")
class ValidationServiceDefinitionTest {

    private static final String SERVICE = "no-mistakes-daemon-0a1b2c3d.service";

    @TempDir
    private Path directory;

    private Path units;
    private Path pipelineHome;
    private Path systemd;

    @BeforeEach
    void prepareAUnitDirectory() throws IOException {
        units = Files.createDirectories(directory.resolve("units"));
        systemd = Files.createDirectories(directory.resolve("run-systemd"));
        pipelineHome = directory.resolve("no-mistakes");
    }

    @Test
    void findsNoServiceWhenThereIsNoUnitDirectory() throws IOException {
        Files.delete(units);

        assertThat(definition().read()).isEqualTo(new NotInstalled());
    }

    @Test
    void findsNoServiceAmongUnitsOfOtherPrograms() throws IOException {
        Files.writeString(units.resolve("timer.service"), unit(pipelineHome, "Environment=\"HTTPS_PROXY=http://proxy.example.org:3128\""));

        assertThat(definition().read()).isEqualTo(new NotInstalled());
    }

    @Test
    void ignoresTheServiceOfAnotherPipelineHome() throws IOException {
        Files.writeString(units.resolve(SERVICE), unit(directory.resolve("other-home"), "Environment=\"HTTPS_PROXY=http://proxy.example.org:3128\""));

        assertThat(definition().read()).isEqualTo(new NotInstalled());
    }

    @Test
    void readsTheProxyVariablesOfTheServiceAndNoOtherVariable() throws IOException {
        Files.writeString(units.resolve(SERVICE), unit(pipelineHome, """
                Environment="HOME=/home/someone"
                Environment="HTTPS_PROXY=http://proxy.example.org:3128" "no_proxy=localhost,127.0.0.1"
                Environment=HTTP_PROXY=http://proxy.example.org:3128
                """));

        assertThat(definition().read()).isEqualTo(new Installed(SERVICE, new ProxySettings(Map.of("HTTPS_PROXY", "http://proxy.example.org:3128",
                "no_proxy", "localhost,127.0.0.1", "HTTP_PROXY", "http://proxy.example.org:3128"))));
    }

    @Test
    void readsTheQuotesTheEscapesAndTheDoubledPercentSignsOfAnAssignmentAsSystemdDoes() throws IOException {
        Files.writeString(units.resolve(SERVICE), unit(pipelineHome, """
                Environment="HTTPS_PROXY=http://user:p%%40s\\"s@proxy.example.org:3128" 'NO_PROXY=localhost, 127.0.0.1'
                """));

        assertThat(definition().read()).isEqualTo(new Installed(SERVICE, new ProxySettings(Map.of(
                "HTTPS_PROXY", "http://user:p%40s\"s@proxy.example.org:3128", "NO_PROXY", "localhost, 127.0.0.1"))));
    }

    @Test
    void findsTheServiceOfAPipelineHomeWhosePathIsQuotedForItsSpace() throws IOException {
        pipelineHome = directory.resolve("no mistakes");
        Files.writeString(units.resolve(SERVICE), """
                [Service]
                ExecStart="/opt/my tools/no-mistakes" daemon run --root "%s"
                Environment="NO_PROXY=localhost"
                """.formatted(pipelineHome));

        assertThat(definition().read()).isEqualTo(new Installed(SERVICE, new ProxySettings(Map.of("NO_PROXY", "localhost"))));
    }

    @Test
    void looksForTheServiceInTheUnitDirectoryUnderTheUsersHomeWhereverXdgConfigHomePoints() throws IOException {
        Path underTheHome = Files.createDirectories(directory.resolve(".config/systemd/user"));
        Files.writeString(underTheHome.resolve(SERVICE), unit(pipelineHome, "Environment=\"NO_PROXY=localhost\""));

        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("machine", Map.of("user.home", directory.toString(),
                    "XDG_CONFIG_HOME", directory.resolve("elsewhere").toString(), "edi.pipeline.systemd-runtime", systemd.toString(),
                    "edi.pipeline.home", pipelineHome.toString())));
            context.register(ValidationServiceDefinition.class);
            context.refresh();

            assertThat(context.getBean(ValidationServiceDefinition.class).read())
                    .isEqualTo(new Installed(SERVICE, new ProxySettings(Map.of("NO_PROXY", "localhost"))));
        }
    }

    @Test
    void readsAnAssignmentOutsideTheServiceSectionAsNoneAndAnEmptyOneAsAReset() throws IOException {
        Files.writeString(units.resolve(SERVICE), """
                [Unit]
                Environment="HTTPS_PROXY=http://unit.example.org:3128"

                [Service]
                ExecStart=/opt/tools/no-mistakes daemon run --root %s
                Environment="HTTPS_PROXY=http://proxy.example.org:3128"
                Environment=
                Environment="NO_PROXY=localhost"
                """.formatted(pipelineHome));

        assertThat(definition().read()).isEqualTo(new Installed(SERVICE, new ProxySettings(Map.of("NO_PROXY", "localhost"))));
    }

    @Test
    void appliesTheDropInsOfTheServiceInOrderAfterTheDefinition() throws IOException {
        Files.writeString(units.resolve(SERVICE), unit(pipelineHome, "Environment=\"HTTPS_PROXY=http://proxy.example.org:3128\""));
        Path dropIns = Files.createDirectories(units.resolve(SERVICE + ".d"));
        Files.writeString(dropIns.resolve("20-proxy.conf"), "[Service]\nEnvironment=\"HTTPS_PROXY=http://second.example.org:3128\"\n");
        Files.writeString(dropIns.resolve("10-proxy.conf"), "[Service]\nEnvironment=\"HTTPS_PROXY=http://first.example.org:3128\"\n");
        Files.writeString(dropIns.resolve("30-notes.txt"), "[Service]\nEnvironment=\"HTTPS_PROXY=http://ignored.example.org:3128\"\n");

        assertThat(definition().read()).isEqualTo(new Installed(SERVICE, new ProxySettings(Map.of("HTTPS_PROXY", "http://second.example.org:3128"))));
    }

    @Test
    void saysWhyItCannotReadTheServiceOnAMachineWithoutSystemd() throws IOException {
        Files.delete(systemd);

        assertThat(definition().read()).isEqualTo(new Unreadable("this machine does not run systemd, which holds the service definition."));
    }

    @Test
    void saysWhyItCannotReadAServiceDefinitionThatIsUnreadable() throws IOException {
        Files.createDirectory(units.resolve(SERVICE));

        ValidationServiceReading reading = definition().read();

        assertThat(reading).isInstanceOfSatisfying(Unreadable.class, unreadable -> assertThat(unreadable.reason())
                .startsWith("the service definition cannot be read: "));
    }

    private ValidationServiceDefinition definition() {
        return new ValidationServiceDefinition(units, systemd, pipelineHome);
    }

    private static String unit(Path pipelineHome, String environment) {
        return """
                [Unit]
                Description=no-mistakes background daemon

                [Service]
                ExecStart=/opt/tools/no-mistakes daemon run --root %s
                %s
                Restart=always
                """.formatted(pipelineHome, environment);
    }
}
