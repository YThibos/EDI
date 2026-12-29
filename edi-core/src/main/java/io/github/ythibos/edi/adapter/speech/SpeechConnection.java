package io.github.ythibos.edi.adapter.speech;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Writer;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.speech.Delivery;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
class SpeechConnection implements AutoCloseable {

    private static final Duration PATIENCE = Duration.ofSeconds(2);

    private final UnixDomainSocketAddress socket;
    private final JsonMapper json = JsonMapper.shared();
    private final ExecutorService exchanges = Executors.newVirtualThreadPerTaskExecutor();

    SpeechConnection(EdiHome home) {
        this.socket = UnixDomainSocketAddress.of(home.speechSocket());
    }

    ProgramAnswer speak(String text, Delivery delivery) {
        ObjectNode request = request("speak").put("text", text);
        request.set("delivery", spoken(delivery));
        return answerTo(request);
    }

    ProgramAnswer stop() {
        return answerTo(request("stop"));
    }

    ProgramAnswer state() {
        return answerTo(request("state"));
    }

    @Override
    public void close() {
        exchanges.close();
    }

    private ObjectNode request(String command) {
        return json.createObjectNode().put("command", command);
    }

    private ObjectNode spoken(Delivery delivery) {
        return json.createObjectNode()
                .put("voice", delivery.voice().word())
                .put("speed", delivery.speed())
                .put("melody", delivery.melody())
                .put("pitch", delivery.pitch())
                .put("effect", delivery.effect())
                .put("character", delivery.character().word());
    }

    private ProgramAnswer answerTo(ObjectNode request) {
        try (SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX)) {
            channel.connect(socket);
            Future<String> answer = exchanges.submit(() -> exchanged(channel, request.toString()));
            return ProgramAnswer.of(json.readTree(answer.get(PATIENCE.toMillis(), TimeUnit.MILLISECONDS)));
        } catch (IOException | ExecutionException | JacksonException unanswered) {
            throw new SpeechUnanswered("the speech program did not answer: " + unanswered.getMessage(), unanswered);
        } catch (TimeoutException silent) {
            throw new SpeechUnanswered("the speech program did not answer within " + PATIENCE.toSeconds() + " seconds", silent);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new SpeechUnanswered("the wait for the speech program was interrupted", interrupted);
        }
    }

    private static String exchanged(SocketChannel channel, String request) throws IOException {
        Writer requests = Channels.newWriter(channel, UTF_8);
        requests.write(request + "\n");
        requests.flush();
        String answer = new BufferedReader(Channels.newReader(channel, UTF_8)).readLine();
        if (answer == null) {
            throw new IOException("the connection closed without an answer");
        }
        return answer;
    }
}
