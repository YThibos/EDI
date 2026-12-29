package io.github.ythibos.edi.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.StandInScripts;

@NeedsSpeechFiles
class SpeechProgramIT {

    private static final String BINARY_PROPERTY = "edi.speech.binary";
    private static final int BYTES_PER_SECOND = 24_000 * 2;
    private static final String PULSE_AUDIO_CLIENT_WRITING_WHAT_IT_HEARS = """
            #!/bin/sh
            exec cat >> "$EDI_TEST_HEARD"
            """;
    private static final String SETTLED_DELIVERY = "\"delivery\":{\"voice\":\"bf_emma\",\"speed\":0.9,\"melody\":1.7,\"pitch\":-2.0,\"effect\":1.5,"
            + "\"character\":\"room\"}";

    @TempDir
    Path home;

    @Test
    void theNativeProgramSpeaksStopsAndEndsWhenTheCoreLetsGoLeavingNoTelemetryBehind() throws Exception {
        Path ediHome = ediHomeWithTheSpeechFiles();
        Path socket = ediHome.resolve("state/speech.socket");
        Process speech = started(ediHome);
        awaitListening(speech, socket);

        assertThat(SocketRequests.answerTo(socket, "{\"command\":\"speak\",\"text\":\"The overnight build is green. Nothing waits on you.\","
                + SETTLED_DELIVERY + "}"))
                .isEqualTo("{\"state\":\"speaking\",\"words\":\"\",\"spoken\":0}");
        assertThat(awaitTheEndOfTheText(speech, socket)).isEqualTo("{\"state\":\"idle\",\"words\":\"\",\"spoken\":1}");
        assertThat(Files.size(home.resolve("heard.raw"))).as("bytes of audio heard").isGreaterThan(2L * BYTES_PER_SECOND);

        SocketRequests.answerTo(socket, "{\"command\":\"speak\",\"text\":\"A long reply begins here. It goes on for a while. It is never finished.\","
                + SETTLED_DELIVERY + "}");
        assertThat(SocketRequests.answerTo(socket, "{\"command\":\"stop\"}")).isEqualTo("{\"state\":\"idle\",\"words\":\"\",\"spoken\":1}");

        letGo(speech);
        assertThat(speech.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).as("the program ended").isTrue();
        assertThat(speech.exitValue()).isZero();
        assertThat(socket).doesNotExist();
        assertThat(telemetryStoresUnder(home)).isEmpty();
    }

    private Path ediHomeWithTheSpeechFiles() throws IOException {
        Path ediHome = Files.createDirectories(home.resolve("edi-home"));
        Files.createDirectory(ediHome.resolve("state"));
        Files.createSymbolicLink(ediHome.resolve("speech"), InstalledSpeech.files().directory());
        return ediHome;
    }

    private Process started(Path ediHome) throws IOException {
        Path players = home.resolve("bin");
        StandInScripts.installed(players.resolve("pacat"), PULSE_AUDIO_CLIENT_WRITING_WHAT_IT_HEARS);
        ProcessBuilder builder = new ProcessBuilder(System.getProperty(BINARY_PROPERTY), "--home", ediHome.toString(), "--device", "cpu",
                "--threads", "4", "--stale-after", "PT1M", "--player", "pulse")
                .redirectErrorStream(true)
                .redirectOutput(home.resolve("program.log").toFile());
        builder.environment().remove("ORT_DISABLE_TELEMETRY");
        builder.environment().put("PATH", players + ":" + System.getenv("PATH"));
        builder.environment().put("EDI_TEST_HEARD", home.resolve("heard.raw").toString());
        builder.environment().put("HOME", home.toString());
        builder.environment().put("XDG_CACHE_HOME", home.resolve(".cache").toString());
        builder.environment().put("TMPDIR", home.toString());
        return builder.start();
    }

    private static void awaitListening(Process speech, Path socket) throws InterruptedException {
        long patience = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        while (!Files.exists(socket) && speech.isAlive() && System.nanoTime() < patience) {
            Thread.sleep(50);
        }
        assertThat(socket).as("the program's socket").exists();
    }

    private static String awaitTheEndOfTheText(Process speech, Path socket) throws IOException, InterruptedException {
        long patience = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        String state = SocketRequests.answerTo(socket, "{\"command\":\"state\"}");
        while (state.contains("\"speaking\"") && speech.isAlive() && System.nanoTime() < patience) {
            Thread.sleep(50);
            state = SocketRequests.answerTo(socket, "{\"command\":\"state\"}");
        }
        return state;
    }

    private static void letGo(Process speech) throws IOException {
        try (OutputStream input = speech.getOutputStream()) {
            input.flush();
        }
    }

    private static List<Path> telemetryStoresUnder(Path home) throws IOException {
        try (Stream<Path> files = Files.walk(home)) {
            return files.filter(file -> file.toString().contains("Microsoft")).toList();
        }
    }
}
