package io.github.ythibos.edi.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.speech.character.EffectCharacter;

class SpeechSocketTest {

    private static final String SETTLED_DELIVERY = "\"delivery\":{\"voice\":\"bf_emma\",\"speed\":0.9,\"melody\":1.7,\"pitch\":-2.0,\"effect\":1.5,"
            + "\"character\":\"room\"}";

    @TempDir
    Path state;

    private Path file;
    private StandInEngine engine;
    private Speaker speaker;
    private SpeechSocket socket;
    private Thread serving;

    @BeforeEach
    void listen() throws IOException {
        file = state.resolve("speech.socket");
        Files.writeString(file, "left behind by a program that crashed");
        engine = StandInEngine.speakingAtOnce();
        speaker = new Speaker(engine, StandInPlayer.holdingEachSoundUntilStopped(), Duration.ofHours(1), _ -> { });
        socket = SpeechSocket.openAt(file);
        serving = Thread.ofVirtual().start(() -> socket.serve(speaker));
    }

    @AfterEach
    void close() throws InterruptedException {
        socket.close();
        serving.join();
        speaker.close();
    }

    @Test
    void listensOnASocketItsOwnerAloneMayUse() throws IOException {
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file))).isEqualTo("rw-------");
    }

    @Test
    void answersEachRequestWithTheSpeakersState() throws IOException {
        assertThat(answerTo("{\"command\":\"state\"}")).isEqualTo("{\"state\":\"idle\",\"words\":\"\",\"spoken\":0}");
        assertThat(answerTo("{\"command\":\"speak\",\"text\":\"An invented reply.\"," + SETTLED_DELIVERY + "}"))
                .isEqualTo("{\"state\":\"speaking\",\"words\":\"\",\"spoken\":0}");
        assertThat(answerTo("{\"command\":\"stop\"}")).isEqualTo("{\"state\":\"idle\",\"words\":\"\",\"spoken\":0}");
    }

    @Test
    void speaksATextInTheDeliveryItCarries() throws IOException, InterruptedException {
        answerTo("{\"command\":\"speak\",\"text\":\"An invented reply.\",\"delivery\":{\"voice\":\"bf_lily\",\"speed\":1.1,\"melody\":1.2,"
                + "\"pitch\":-1.5,\"effect\":0.5,\"character\":\"circuitry\"}}");

        assertThat(engine.nextDeliveryAsked()).isEqualTo(new Delivery("bf_lily", 1.1f, 1.2, -1.5, 0.5, EffectCharacter.CIRCUITRY));
    }

    @Test
    void refusesToSpeakATextThatCarriesNoDelivery() throws IOException {
        assertThat(answerTo("{\"command\":\"speak\",\"text\":\"An invented reply.\"}"))
                .isEqualTo("{\"refused\":\"not a speech request: a speak request carries its delivery\"}");
        assertThat(answerTo("{\"command\":\"state\"}")).isEqualTo("{\"state\":\"idle\",\"words\":\"\",\"spoken\":0}");
        assertThat(engine.wasAskedAnotherSentence()).isFalse();
    }

    @Test
    void refusesWhatIsNotASpeechRequest() throws IOException {
        assertThat(answerTo("{\"command\":\"shout\"}")).startsWith("{\"refused\":\"not a speech request: the command is speak, stop or state");
        assertThat(answerTo("speak")).startsWith("{\"refused\":\"not a speech request:");
    }

    @Test
    void refusesADeliveryItCannotSpeak() throws IOException {
        assertThat(answerTo("{\"command\":\"speak\",\"text\":\"An invented reply.\",\"delivery\":{\"voice\":\"bf_emma\",\"speed\":0.9,\"melody\":1.7,"
                + "\"pitch\":-2,\"effect\":1.5,\"character\":\"cathedral\"}}"))
                .isEqualTo("{\"refused\":\"not a speech request: the effect's character is even, circuitry or room, not cathedral\"}");
        assertThat(answerTo("{\"command\":\"speak\",\"text\":\"An invented reply.\",\"delivery\":{\"voice\":\"bf_emma\"}}"))
                .isEqualTo("{\"refused\":\"not a speech request: the delivery gives no number for its speed\"}");
    }

    @Test
    void removesItsSocketWhenItCloses() throws InterruptedException {
        socket.close();
        serving.join();

        assertThat(file).doesNotExist();
    }

    private String answerTo(String request) throws IOException {
        return SocketRequests.answerTo(file, request);
    }
}
