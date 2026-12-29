package io.github.ythibos.edi.speech;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import io.github.ythibos.edi.speech.character.EffectCharacter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

final class SpeechSocket implements AutoCloseable {

    private final Path file;
    private final ServerSocketChannel server;

    private SpeechSocket(Path file, ServerSocketChannel server) {
        this.file = file;
        this.server = server;
    }

    static SpeechSocket openAt(Path file) {
        try {
            Files.deleteIfExists(file);
            ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(file));
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
            return new SpeechSocket(file, server);
        } catch (IOException unopenable) {
            throw new SpeechFailure("cannot listen on " + file + ": " + unopenable.getMessage(), unopenable);
        }
    }

    void serve(Speaker speaker) {
        try {
            while (server.isOpen()) {
                SocketChannel connection = server.accept();
                Thread.ofVirtual().name("speech-request").start(() -> answer(connection, speaker));
            }
        } catch (AsynchronousCloseException closed) {
            Thread.interrupted();
        } catch (IOException broken) {
            throw new SpeechFailure("the socket " + file + " stopped taking requests: " + broken.getMessage(), broken);
        }
    }

    @Override
    public void close() {
        try {
            server.close();
            Files.deleteIfExists(file);
        } catch (IOException unclosable) {
            throw new UncheckedIOException(unclosable);
        }
    }

    private static void answer(SocketChannel connection, Speaker speaker) {
        try (connection; BufferedReader requests = new BufferedReader(Channels.newReader(connection, UTF_8));
             Writer answers = Channels.newWriter(connection, UTF_8)) {
            String request = requests.readLine();
            if (request != null) {
                answers.write(answerTo(request, speaker) + "\n");
            }
        } catch (IOException gone) {
            System.err.println("a speech request went unanswered: " + gone.getMessage());
        }
    }

    private static String answerTo(String request, Speaker speaker) {
        try {
            return reported(carriedOut(JsonMapper.shared().readTree(request), speaker));
        } catch (JacksonException | IllegalArgumentException unreadable) {
            return JsonMapper.shared().createObjectNode().put("refused", "not a speech request: " + unreadable.getMessage()).toString();
        }
    }

    private static SpeakerReport carriedOut(JsonNode request, Speaker speaker) {
        return switch (request.path("command").asString("")) {
            case "speak" -> speaker.speak(request.path("text").asString(""), deliveryIn(request));
            case "stop" -> speaker.stop();
            case "state" -> speaker.report();
            default -> throw new IllegalArgumentException("the command is speak, stop or state");
        };
    }

    private static Delivery deliveryIn(JsonNode request) {
        JsonNode delivery = request.path("delivery");
        if (!delivery.isObject()) {
            throw new IllegalArgumentException("a speak request carries its delivery");
        }
        return new Delivery(wordOf(delivery, "voice"), (float) numberOf(delivery, "speed"), numberOf(delivery, "melody"), numberOf(delivery, "pitch"),
                numberOf(delivery, "effect"), EffectCharacter.named(wordOf(delivery, "character")));
    }

    private static String wordOf(JsonNode delivery, String setting) {
        JsonNode value = delivery.path(setting);
        if (!value.isString()) {
            throw new IllegalArgumentException("the delivery names no " + setting);
        }
        return value.asString();
    }

    private static double numberOf(JsonNode delivery, String setting) {
        JsonNode value = delivery.path(setting);
        if (!value.isNumber()) {
            throw new IllegalArgumentException("the delivery gives no number for its " + setting);
        }
        return value.asDouble();
    }

    private static String reported(SpeakerReport report) {
        ObjectNode answer = JsonMapper.shared().createObjectNode()
                .put("state", report.state().word())
                .put("words", report.words())
                .put("spoken", report.spoken());
        return answer.toString();
    }
}
