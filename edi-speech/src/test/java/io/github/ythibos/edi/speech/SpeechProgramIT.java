package io.github.ythibos.edi.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.Patience;

@NeedsSpeechFiles
class SpeechProgramIT {

    private static final String BINARY_PROPERTY = "edi.speech.binary";
    private static final int WAVE_HEADER = 44;
    private static final int SAMPLE_RATE = 24_000;

    @TempDir
    Path home;

    @Test
    void theNativeProgramSpeaksASentenceOnTheProcessorAndLeavesNoTelemetryBehind() throws Exception {
        Path wave = home.resolve("spoken.wav");

        Process speech = started(List.of("--home", ediHomeWithTheSpeechFiles().toString(), "--device", "cpu", "--to", wave.toString(),
                "The overnight build is green."));

        assertThat(speech.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).as("the program finished").isTrue();
        assertThat(speech.exitValue()).isZero();
        assertThat(secondsOfAudioIn(wave)).isGreaterThan(1.0);
        assertThat(telemetryStoresUnder(home)).isEmpty();
    }

    private Path ediHomeWithTheSpeechFiles() throws IOException {
        Path ediHome = Files.createDirectory(home.resolve("edi-home"));
        Files.createSymbolicLink(ediHome.resolve("speech"), InstalledSpeech.files().directory());
        return ediHome;
    }

    private Process started(List<String> arguments) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(Stream.concat(Stream.of(System.getProperty(BINARY_PROPERTY)), arguments.stream()).toList())
                .redirectErrorStream(true)
                .redirectOutput(home.resolve("program.log").toFile());
        builder.environment().remove("ORT_DISABLE_TELEMETRY");
        builder.environment().put("HOME", home.toString());
        builder.environment().put("XDG_CACHE_HOME", home.resolve(".cache").toString());
        builder.environment().put("TMPDIR", home.toString());
        return builder.start();
    }

    private static double secondsOfAudioIn(Path wave) throws IOException {
        ByteBuffer header = ByteBuffer.wrap(Files.readAllBytes(wave), 0, WAVE_HEADER).order(ByteOrder.LITTLE_ENDIAN);
        return header.getInt(40) / 2.0 / SAMPLE_RATE;
    }

    private static List<Path> telemetryStoresUnder(Path home) throws IOException {
        try (Stream<Path> files = Files.walk(home)) {
            return files.filter(file -> file.toString().contains("Microsoft")).toList();
        }
    }
}
