package io.github.ythibos.edi.application.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.publish.HandOutVerdict;
import io.github.ythibos.edi.domain.publish.PublishRule;
import io.github.ythibos.edi.domain.publish.TextFinding;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.SyntheticSecrets;

@Tag("adapter")
class HandOutGuardTest {

    @TempDir
    private Path directory;

    @BeforeAll
    static void requireGitleaks() {
        assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
    }

    @Test
    void refusesABuildCarryingASecretADeniedTermOrTheWorkspaceItWasBuiltIn() throws IOException {
        Path build = directory.resolve("build");
        Path workspace = Files.createDirectories(directory.resolve("workspace"));
        Files.createDirectories(build.resolve("lib"));
        handOut(build.resolve("edi-core"), "edi 0.1.0", "cloud.key=" + SyntheticSecrets.awsAccessKeyId(), "made in " + workspace);
        handOut(build.resolve("lib/libonnxruntime.so"), "made for jdoe-at-acme");

        HandOutVerdict verdict = HandOutGuard.verdictOn(build, homeDenying("jdoe-at-acme"), workspace);

        assertThat(verdict.allowsHandOut()).isFalse();
        assertThat(verdict.findings()).extracting(TextFinding::rule, TextFinding::place).containsExactlyInAnyOrder(
                tuple(PublishRule.SECRET, "string 2 of edi-core"),
                tuple(PublishRule.BUILD_MACHINE, "string 3 of edi-core"),
                tuple(PublishRule.DENIED_TERM, "string 1 of lib/libonnxruntime.so"));
    }

    @Test
    void clearsABuildOfPlainStrings() throws IOException {
        Path build = Files.createDirectories(directory.resolve("build"));
        handOut(build.resolve("edi"), "edi 0.1.0", "usage: edi [-hV]");

        HandOutVerdict verdict = HandOutGuard.verdictOn(build, new EdiHome(directory.resolve("home")), directory.resolve("workspace"));

        assertThat(verdict.allowsHandOut()).isTrue();
    }

    private static void handOut(Path file, String... strings) throws IOException {
        Files.write(file, ("\0\1" + String.join("\0\1", strings) + "\0").getBytes(StandardCharsets.US_ASCII));
    }

    private EdiHome homeDenying(String term) throws IOException {
        EdiHome home = new EdiHome(directory.resolve("home"));
        Files.createDirectories(home.publishDenyList().getParent());
        Files.writeString(home.publishDenyList(), term + "\n");
        return home;
    }
}
