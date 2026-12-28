package io.github.ythibos.edi.speech;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Writer;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SpeechSocketTest {

    @TempDir
    Path state;

    private Path file;
    private Speaker speaker;
    private SpeechSocket socket;
    private Thread serving;

    @BeforeEach
    void listen() throws IOException {
        file = state.resolve("speech.socket");
        Files.writeString(file, "left behind by a program that crashed");
        speaker = new Speaker(StandInEngine.speakingAtOnce(), StandInPlayer.holdingEachSoundUntilStopped(), Duration.ofHours(1), _ -> { });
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
        assertThat(answerTo("{\"command\":\"speak\",\"text\":\"An invented reply.\"}")).isEqualTo("{\"state\":\"speaking\",\"words\":\"\",\"spoken\":0}");
        assertThat(answerTo("{\"command\":\"stop\"}")).isEqualTo("{\"state\":\"idle\",\"words\":\"\",\"spoken\":0}");
    }

    @Test
    void refusesWhatIsNotASpeechRequest() throws IOException {
        assertThat(answerTo("{\"command\":\"shout\"}")).startsWith("{\"refused\":\"not a speech request: the command is speak, stop or state");
        assertThat(answerTo("speak")).startsWith("{\"refused\":\"not a speech request:");
    }

    @Test
    void removesItsSocketWhenItCloses() throws InterruptedException {
        socket.close();
        serving.join();

        assertThat(file).doesNotExist();
    }

    private String answerTo(String request) throws IOException {
        try (SocketChannel connection = SocketChannel.open(StandardProtocolFamily.UNIX)) {
            connection.connect(UnixDomainSocketAddress.of(file));
            Writer requests = Channels.newWriter(connection, UTF_8);
            requests.write(request + "\n");
            requests.flush();
            return new BufferedReader(Channels.newReader(connection, UTF_8)).readLine();
        }
    }
}
