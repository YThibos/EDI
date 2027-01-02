package io.github.ythibos.edi.behaviour.decisions.http;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestContextManager;
import org.springframework.util.FileSystemUtils;

import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.RecordingBrowser;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
class ServedCore {

    private static Path home;

    private final TestContextManager spring = new TestContextManager(ServedCore.class);

    @DynamicPropertySource
    static void useTheThrowawayHome(DynamicPropertyRegistry properties) {
        properties.add("edi.home", () -> home.toString());
        properties.add("edi.workers.directory", () -> home.resolve("workers").toString());
        properties.add("edi.checkout", () -> home.resolve("checkout").toString());
        properties.add("edi.workers.socket", () -> "edi-test-" + UUID.randomUUID());
    }

    void starts() throws Exception {
        home = Files.createTempDirectory("edi-behaviour-");
        Files.createDirectories(home.resolve("config"));
        Files.writeString(home.resolve("config/projects.yaml"), Intakes.REGISTRY);
        spring.beforeTestClass();
        spring.getTestContext().getApplicationContext();
    }

    void stops() throws Exception {
        spring.afterTestClass();
        FileSystemUtils.deleteRecursively(home);
    }

    String homeToken() {
        return stored("core.token");
    }

    String primaryLaunchKey() {
        return stored("primary-launch.key");
    }

    int port() {
        return Integer.parseInt(stored("core.port"));
    }

    RecordingBrowser browser() {
        return spring.getTestContext().getApplicationContext().getBean(RecordingBrowser.class);
    }

    private static String stored(String state) {
        try {
            return Files.readString(home.resolve("state").resolve(state)).strip();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
