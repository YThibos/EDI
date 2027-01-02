package io.github.ythibos.edi.behaviour.decisions.http;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.ythibos.edi.behaviour.decisions.steps.PlayedEdi;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.DecisionOption;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.testing.Patience;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public class EdiOverHttp implements PlayedEdi {

    private static final String TEXT = "text/plain";
    private static final String JSON = "application/json";

    private final ServedCore core = new ServedCore();
    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();
    private String consoleSession;

    void starts() throws Exception {
        core.starts();
        consoleSession = signedInToTheConsole();
    }

    void leavesNothingBehind() throws Exception {
        http.close();
        core.stops();
    }

    @Override
    public void takesIn(String task) {
        bodyOf(asThePrimary("/api/tasks", TEXT).POST(written(Map.of("id", task, "kind", "ship", "projects", List.of("harness"), "title", "Work on " + task))));
    }

    @Override
    public DecisionNumber asks(String task, DecisionCard question) {
        return DecisionNumber.parse(bodyOf(asThePrimary("/api/tasks/" + task + "/decision", TEXT).POST(written(cardOf(question)))).strip());
    }

    @Override
    public void isAnswered(String questionOrTask, OptionKey option, String words) {
        Map<String, Object> answer = new HashMap<>();
        answer.put("option", option == null ? null : option.toString());
        answer.put("text", words);
        bodyOf(inTheConsole("/api/decisions/" + questionOrTask + "/answer", TEXT).POST(written(answer)));
    }

    @Override
    public List<String> questionsOnTheCaptainsList() {
        return json.readTree(bodyOf(inTheConsole("/api/sitrep", JSON).GET())).get("decisions").valueStream()
                .map(card -> card.get("title").asString())
                .toList();
    }

    @Override
    public boolean waitsForAnAnswer(String task) {
        return bodyOf(asThePrimary("/api/tasks/" + task, TEXT).GET()).contains("Held (decision,");
    }

    @Override
    public GivenByTheCaptain answerTo(DecisionNumber question) {
        JsonNode answer = json.readTree(bodyOf(asThePrimary("/api/decisions", JSON).GET())).get("decisions").valueStream()
                .filter(decision -> decision.get("number").asString().equals(question.toString()))
                .findFirst()
                .orElseThrow()
                .get("answer");
        return new GivenByTheCaptain(answer.hasNonNull("option") ? OptionKey.parse(answer.get("option").asString()) : null, answer.get("verbatim").asString());
    }

    private String signedInToTheConsole() {
        bodyOf(asThePrimary("/api/console/open", TEXT).POST(written(Map.of())));
        String signInLink = sent(HttpRequest.newBuilder(core.browser().lastOpened()).GET()).headers().firstValue("Location").orElseThrow();
        String token = signInLink.substring(signInLink.indexOf('#') + 1);
        HttpResponse<String> signedIn = sent(fromTheConsolePage("/api/console/session", TEXT).POST(written(Map.of("token", token))));
        return signedIn.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
    }

    private String bodyOf(HttpRequest.Builder request) {
        HttpResponse<String> response = sent(request);
        assertThat(response.statusCode()).as(response.body()).isBetween(200, 299);
        return response.body();
    }

    private HttpResponse<String> sent(HttpRequest.Builder request) {
        try {
            return http.send(request.build(), BodyHandlers.ofString());
        } catch (IOException unsent) {
            throw new UncheckedIOException(unsent);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(stopped);
        }
    }

    private HttpRequest.Builder asThePrimary(String path, String accepted) {
        return requestTo(path, accepted).header("Authorization", "Bearer " + core.homeToken()).header("EDI-Primary-Launch-Key", core.primaryLaunchKey());
    }

    private HttpRequest.Builder requestTo(String path, String accepted) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + core.port() + path)).timeout(Patience.FOR_REAL_WORK)
                .header("Accept", accepted).header("Content-Type", JSON);
    }

    private HttpRequest.BodyPublisher written(Object body) {
        return BodyPublishers.ofString(json.writeValueAsString(body));
    }

    private HttpRequest.Builder fromTheConsolePage(String path, String accepted) {
        return requestTo(path, accepted).header("X-EDI-Console", "1");
    }

    private static Map<String, Object> cardOf(DecisionCard question) {
        return Map.of("title", question.title(), "context", question.context(),
                "options", question.options().stream().map(EdiOverHttp::optionOf).toList(),
                "recommend", Map.of("key", question.recommendation().key().toString(), "why", question.recommendation().why()));
    }

    private static Map<String, String> optionOf(DecisionOption option) {
        return Map.of("key", option.key().toString(), "text", option.text());
    }

    private HttpRequest.Builder inTheConsole(String path, String accepted) {
        return fromTheConsolePage(path, accepted).header("Cookie", consoleSession);
    }
}
