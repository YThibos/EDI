package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestProcesses;

@Tag("adapter")
class DenyListScanTest {

    private static final Path REPOSITORY = Path.of(System.getProperty("edi.repository.root", "..")).toAbsolutePath().normalize();
    private static final String SCAN = "ops/ci-build/deny-list-scan.sh";
    private static final String DENY_LIST_WRITER = "ops/ci-build/write-deny-list.sh";
    private static final String MAVEN_NOTING_WHAT_IT_SCANS = """
            #!/bin/sh
            for argument; do
                case "$argument" in
                -Dhand-out.build=*) ls "${argument#-Dhand-out.build=}" > scanned-build ;;
                -Dhand-out.home=*) cp "${argument#-Dhand-out.home=}/config/publish-denylist" scanned-deny-list ;;
                esac
            done
            """;

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"", " \n\t\n", "# to be filled\n\n  # later\n"})
    void failsWithoutScanningWhenTheDenyListSecretHoldsNoTerm(String secret) throws IOException, InterruptedException {
        Path checkout = checkout();

        ScanRun scan = scan(checkout, secret);

        assertThat(scan.exitCode()).isEqualTo(1);
        assertThat(scan.output()).contains("The deny-list secret PUBLISH_DENYLIST is missing or holds no term, so nothing can be checked against it;"
                + " the check fails.");
        assertThat(checkout.resolve("scanned-build")).doesNotExist();
    }

    @Test
    void scansTheUnpackedBuildWithTheDenyListWithoutPrintingIt() throws IOException, InterruptedException {
        Path checkout = checkout();

        ScanRun scan = scan(checkout, "jdoe-at-acme\nacme-corp.example");

        assertThat(scan.exitCode()).as(scan.output()).isZero();
        assertThat(scan.output()).doesNotContain("jdoe-at-acme", "acme-corp.example");
        assertThat(checkout.resolve("scanned-build")).hasContent("edi");
        assertThat(checkout.resolve("scanned-deny-list")).hasContent("jdoe-at-acme\nacme-corp.example");
    }

    private Path checkout() throws IOException {
        Path checkout = directory.resolve("EDI");
        StandInScripts.installed(checkout.resolve(SCAN), Files.readString(REPOSITORY.resolve(SCAN)));
        StandInScripts.installed(checkout.resolve(DENY_LIST_WRITER), Files.readString(REPOSITORY.resolve(DENY_LIST_WRITER)));
        StandInScripts.installed(checkout.resolve("mvnw"), MAVEN_NOTING_WHAT_IT_SCANS);
        return checkout;
    }

    private ScanRun scan(Path checkout, String secret) throws IOException, InterruptedException {
        ProcessBuilder launch = new ProcessBuilder(checkout.resolve(SCAN).toString(), tarballOfABuild().toString()).directory(directory.toFile())
                .redirectErrorStream(true);
        launch.environment().put("PUBLISH_DENYLIST", secret);
        Process scan = processes.register(launch.start());
        String output = new String(scan.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!scan.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            scan.destroyForcibly();
            throw new IOException(SCAN + " did not finish within " + Patience.FOR_REAL_WORK.toSeconds() + " seconds");
        }
        return new ScanRun(scan.exitValue(), output);
    }

    private Path tarballOfABuild() throws IOException, InterruptedException {
        Path build = Files.createDirectories(directory.resolve("build"));
        Files.writeString(build.resolve("edi"), "the command");
        Path tarball = directory.resolve("edi-linux-x64.tar.gz");
        Process tar = processes.register(new ProcessBuilder("tar", "-czf", tarball.toString(), "-C", build.toString(), ".").inheritIO().start());
        assertThat(tar.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS) && tar.exitValue() == 0).as("tar packs the build").isTrue();
        return tarball;
    }

    private record ScanRun(int exitCode, String output) {
    }
}
