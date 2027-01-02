package io.github.ythibos.edi.web.task;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.ythibos.edi.testing.Intakes;

@Tag("adapter")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
class ItemReadingApiTest {

    private static final String TEXT = "text/plain";
    private static final String JSON = "application/json";

    @TempDir
    private static Path home;

    @BeforeAll
    static void prepareTheHome() throws IOException {
        Files.createDirectories(home.resolve("config"));
        Files.writeString(home.resolve("config/projects.yaml"), Intakes.REGISTRY);
    }

    @DynamicPropertySource
    static void useTheTemporaryHome(DynamicPropertyRegistry properties) {
        properties.add("edi.home", () -> home.toString());
        properties.add("edi.workers.directory", () -> home.resolve("workers").toString());
        properties.add("edi.checkout", () -> home.resolve("checkout").toString());
        properties.add("edi.workers.socket", () -> "edi-test-" + UUID.randomUUID());
        properties.add("edi.supervision.round", () -> "PT1H");
        properties.add("edi.workers.claude-home", () -> home.resolve("claude-home").toString());
    }

    @Test
    void recordsAReadingThatFoundNothingOpenAndSaysSo() throws Exception {
        assertThat(add("reading-none", "Rework the lantern").statusCode()).isEqualTo(201);

        HttpResponse<String> recorded = post("/api/tasks/reading-none/item-reading", "{\"nothingOpen\":true}");

        assertThat(recorded.statusCode()).isEqualTo(200);
        assertThat(recorded.body()).isEqualTo("Recorded that the item of reading-none leaves nothing open.\n");
    }

    @Test
    void refusesAReadingWhileAQuestionItAskedIsOpen() throws Exception {
        assertThat(add("reading-asked", "Light the harbour").statusCode()).isEqualTo(201);
        String question = post("/api/tasks/reading-asked/decision", """
                {"title":"Which lamp is the default?","options":[{"key":"A","text":"LED"}],"recommend":{"key":"A","why":"It lasts."}}""").body().strip();

        HttpResponse<String> whileOpen = post("/api/tasks/reading-asked/item-reading", "{\"asked\":[\"" + question + "\"]}");

        assertThat(whileOpen.statusCode()).isBetween(400, 499);
        assertThat(whileOpen.body()).contains("there is no " + question);
    }

    @Test
    void refusesAReadingThatSaysNeitherOrBoth() throws Exception {
        assertThat(add("reading-unsaid", "Mend the pier").statusCode()).isEqualTo(201);

        for (String unsaid : List.of("{}", "{\"nothingOpen\":true,\"asked\":[\"D1\"]}")) {
            HttpResponse<String> refused = post("/api/tasks/reading-unsaid/item-reading", unsaid);

            assertThat(refused.statusCode()).isBetween(400, 499);
            assertThat(refused.body()).contains("--none").contains("--asked");
        }
    }

    private static HttpResponse<String> add(String id, String title) throws Exception {
        return post("/api/tasks", """
                {"id":"%s","kind":"ship","projects":["harness"],"title":"%s","key":"HRN-%d","base":"develop","size":"S"}"""
                .formatted(id, title, Math.abs(id.hashCode() % 900) + 100));
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return send(authorised(path).GET());
    }

    private static HttpResponse<String> post(String path, String json) throws Exception {
        return send(authorised(path).header("Content-Type", JSON).POST(BodyPublishers.ofString(json)));
    }

    private static HttpRequest.Builder authorised(String path) throws IOException {
        return HttpRequest.newBuilder(uri(path))
                .header("Authorization", "Bearer " + Files.readString(home.resolve("state/core.token")))
                .header("EDI-Primary-Launch-Key", Files.readString(home.resolve("state/primary-launch.key")).strip())
                .header("Accept", TEXT);
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(request.build(), BodyHandlers.ofString());
        }
    }

    private static URI uri(String path) throws IOException {
        return URI.create("http://127.0.0.1:" + Files.readString(home.resolve("state/core.port")).strip() + path);
    }
}
