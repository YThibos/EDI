package io.github.ythibos.edi.adapter.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.speech.SpeechPart;
import io.github.ythibos.edi.domain.speech.SpeechPartState;

@Tag("adapter")
class SpeechFilesTest {

    private static final Path REPOSITORY = Path.of(System.getProperty("edi.repository.root", "..")).toAbsolutePath().normalize();
    private static final Map<String, String> ESPEAK_NG = Map.of("libespeak-ng.so.1", "a library", "espeak-ng-data/en_dict", "a dictionary",
            "espeak-ng-data/voices/!v/f1", "a variant");

    @TempDir
    private Path home;

    @Test
    void findsAPartNotInstalledUntilItsChecksumsAreWritten() throws IOException {
        Files.createDirectories(speech().resolve("kokoro"));
        Files.writeString(speech().resolve("kokoro/kokoro-v1.0.onnx"), "a model");

        assertThat(files().stateOf(SpeechPart.KOKORO)).isEqualTo(SpeechPartState.notInstalled(SpeechPart.KOKORO));
        assertThat(files().stateOf(SpeechPart.NVIDIA_LIBRARIES)).isEqualTo(SpeechPartState.notInstalled(SpeechPart.NVIDIA_LIBRARIES));
    }

    @Test
    void findsAPartReadyWhenEveryFileMatchesItsChecksumInSubdirectoriesToo() throws IOException {
        install("espeak-ng", ESPEAK_NG);

        assertThat(files().stateOf(SpeechPart.ESPEAK_NG).isReady()).isTrue();
    }

    @Test
    void namesEachFileThatDiffersFromItsChecksumAndEachThatIsGone() throws IOException {
        install("espeak-ng", ESPEAK_NG);
        Files.writeString(speech().resolve("espeak-ng/espeak-ng-data/en_dict"), "a damaged dictionary");
        Files.delete(speech().resolve("espeak-ng/espeak-ng-data/voices/!v/f1"));

        assertThat(files().stateOf(SpeechPart.ESPEAK_NG)).isEqualTo(SpeechPartState.checked(SpeechPart.ESPEAK_NG,
                List.of("espeak-ng/espeak-ng-data/voices/!v/f1"), List.of("espeak-ng/espeak-ng-data/en_dict")));
    }

    @Test
    void namesTheChecksumListItselfWhenALineOfItIsNoChecksum() throws IOException {
        install("kokoro", Map.of("voices-v1.0.bin", "voices"));
        Files.writeString(speech().resolve("kokoro/SHA256SUMS"), "not a checksum line\n", StandardOpenOption.APPEND);

        assertThat(files().stateOf(SpeechPart.KOKORO).damagedFiles()).containsExactly("kokoro/SHA256SUMS");
    }

    @Test
    void knowsEveryPartTheInstallPutsInPlace() throws IOException {
        try (Stream<String> downloads = Files.lines(REPOSITORY.resolve("ops/speech/downloads.tsv")).skip(1)) {
            assertThat(downloads.map(line -> line.split("\t")[0]).collect(Collectors.toSet()))
                    .isEqualTo(Arrays.stream(SpeechPart.values()).map(SpeechPart::directory).collect(Collectors.toSet()));
        }
    }

    private Path speech() {
        return home.resolve("speech");
    }

    private SpeechFiles files() {
        return new SpeechFiles(new EdiHome(home));
    }

    private void install(String part, Map<String, String> contents) throws IOException {
        Path installed = speech().resolve(part);
        StringBuilder checksums = new StringBuilder();
        for (Map.Entry<String, String> file : contents.entrySet()) {
            Files.createDirectories(installed.resolve(file.getKey()).getParent());
            Files.writeString(installed.resolve(file.getKey()), file.getValue());
            checksums.append(sha256Of(file.getValue())).append("  ").append(file.getKey()).append('\n');
        }
        Files.writeString(installed.resolve(SpeechFiles.CHECKSUMS), checksums);
    }

    private static String sha256Of(String content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }
}
