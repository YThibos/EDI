package io.github.ythibos.edi.speech;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Writer;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.file.Path;

final class SocketRequests {

    private SocketRequests() {
    }

    static String answerTo(Path socket, String request) throws IOException {
        try (SocketChannel connection = SocketChannel.open(StandardProtocolFamily.UNIX)) {
            connection.connect(UnixDomainSocketAddress.of(socket));
            Writer requests = Channels.newWriter(connection, UTF_8);
            requests.write(request + "\n");
            requests.flush();
            return new BufferedReader(Channels.newReader(connection, UTF_8)).readLine();
        }
    }
}
