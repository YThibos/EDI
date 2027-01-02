package io.github.ythibos.edi.web.console;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Gatherers;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.adapter.store.PipelineReviewStore;
import io.github.ythibos.edi.adapter.store.TaskCostStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.application.visor.VisorChanged;
import io.github.ythibos.edi.application.worker.WorkerTokens;
import io.github.ythibos.edi.domain.branch.BranchKind;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.PipelineReview;
import io.github.ythibos.edi.domain.delivery.TaskCost;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.visor.Visor;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.domain.worker.WorkerLaunch;
import io.github.ythibos.edi.domain.worker.WorkerWindow;
import io.github.ythibos.edi.web.access.ConsoleSessionCookie;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.CapturedLogs;
import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.RecordingBrowser;
import io.github.ythibos.edi.testing.StandInScripts;

@Tag("adapter")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
class ConsoleApiTest {

    private static final String TEXT = "text/plain";
    private static final String JSON = "application/json";
    private static final String CONSOLE_HEADER = "X-EDI-Console";
    private static final int PNG_WIDTH_OFFSET = 16;
    private static final String WEB_LOGGERS = "io.github.ythibos.edi.web";

    @TempDir
    private static Path home;

    @Autowired
    private WorkerStore workers;

    @Autowired
    private DispatchStore dispatches;

    @Autowired
    private TaskCostStore costs;

    @Autowired
    private PipelineReviewStore reviews;

    @Autowired
    private WorkerTokens workerTokens;

    @Autowired
    private RecordingBrowser browser;

    @Autowired
    private DeliveryNotesQuery deliveryNotes;

    @Autowired
    private ApplicationEventPublisher publisher;

    @BeforeAll
    static void prepareTheHome() throws IOException {
        Files.createDirectories(home.resolve("config"));
        Files.writeString(home.resolve("config/projects.yaml"), Intakes.REGISTRY);
        StandInScripts.installed(home.resolve("bin/lavish-axi"), "#!/bin/sh\nprintf 'session:\\n  file: board.html\\n  status: browser_disconnected\\n'\n");
    }

    @DynamicPropertySource
    static void useTheTemporaryHome(DynamicPropertyRegistry properties) {
        properties.add("edi.home", () -> home.toString());
        properties.add("edi.workers.directory", () -> home.resolve("workers").toString());
        properties.add("edi.workers.socket", () -> "edi-test-" + UUID.randomUUID());
        properties.add("edi.boards.lavish", () -> home.resolve("bin/lavish-axi").toString());
        properties.add("edi.boards.round", () -> "PT1H");
    }

    @Test
    void opensTheConsoleInTheBrowserThroughALinkThatSignsInOnce() throws Exception {
        HttpResponse<String> opened = post(withTheHomeToken("/api/console/open", TEXT), "{}");
        String link = signInLinkHandedOff();

        String sessionCookieName = ConsoleSessionCookie.nameServedOn(port());
        HttpResponse<String> signedIn = signIn(tokenOf(link));
        HttpResponse<String> usedAgain = signIn(tokenOf(link));

        assertThat(opened.statusCode()).isEqualTo(200);
        assertThat(opened.body()).isEqualTo("EDI console: " + console() + " is open in your browser.\n");
        assertThat(link).startsWith(console() + "login#");
        assertThat(signedIn.statusCode()).isEqualTo(204);
        assertThat(signedIn.headers().firstValue("Set-Cookie")).hasValueSatisfying(cookie -> assertThat(cookie)
                .startsWith(sessionCookieName + "=").contains("Path=/", "Max-Age=43200", "HttpOnly", "SameSite=Strict"));
        assertThat(usedAgain.statusCode()).isEqualTo(401);
        assertThat(usedAgain.body()).isEqualTo("This sign-in link was used already or has expired: ask the primary session for the console for a new one; edi up opens it first.\n");
    }

    @Test
    void handsTheBrowserAnHttpAddressOfTheConsoleThatLeadsOnToTheSignInLinkOnce() throws Exception {
        post(withTheHomeToken("/api/console/open", TEXT), "{}");
        URI handOff = browser.lastOpened();

        HttpResponse<String> followed = send(HttpRequest.newBuilder(handOff).GET());
        HttpResponse<String> followedAgain = send(HttpRequest.newBuilder(handOff).GET());
        String link = followed.headers().firstValue("Location").orElseThrow();

        assertThat(handOff.toString()).startsWith(console() + "hand-off/").doesNotContain(tokenOf(link));
        assertThat(followed.statusCode()).isEqualTo(303);
        assertThat(followed.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(link).startsWith(console() + "login#");
        assertThat(signIn(tokenOf(link)).statusCode()).isEqualTo(204);
        assertThat(followedAgain.statusCode()).isEqualTo(404);
        assertThat(followedAgain.body()).isEqualTo("This page was opened already or has expired: ask the primary session for the console to open it again; edi up opens it first.\n");
    }

    @Test
    void servesTheSitrepToTheCaptainsSessionAndRefusesEveryoneWithoutOne() throws Exception {
        String cookie = signedInCookie();

        HttpResponse<String> sitrep = send(withTheCookie("/api/sitrep", cookie, JSON).GET());
        HttpResponse<String> forged = send(withTheCookie("/api/sitrep", ConsoleSessionCookie.nameServedOn(port()) + "=forged", JSON).GET());
        HttpResponse<String> wrongTokenWithACookie = send(withTheCookie("/api/sitrep", cookie, JSON).header("Authorization", "Bearer not-a-token").GET());

        assertThat(sitrep.statusCode()).isEqualTo(200);
        assertThat(wrongTokenWithACookie.statusCode()).isEqualTo(401);
        assertThat(sitrep.body()).contains("\"schema\":\"edi-sitrep.v1\"", "\"address\":\"Commander\"", "\"machine\":\"this machine\"");
        assertThat(forged.statusCode()).isEqualTo(401);
    }

    @Test
    void recordsTheCaptainsLookAtThePageOnlyFromTheConsoleWithItsHeader() throws Exception {
        String cookie = signedInCookie();

        HttpResponse<String> withoutHeader = send(withTheCookie("/api/captains-look", cookie).POST(BodyPublishers.noBody()));
        HttpResponse<String> forged = send(withTheCookie("/api/captains-look", ConsoleSessionCookie.nameServedOn(port()) + "=forged")
                .header(CONSOLE_HEADER, "1").POST(BodyPublishers.noBody()));
        HttpResponse<String> looked = send(withTheCookie("/api/captains-look", cookie).header(CONSOLE_HEADER, "1").POST(BodyPublishers.noBody()));

        assertThat(withoutHeader.statusCode()).isEqualTo(403);
        assertThat(forged.statusCode()).isEqualTo(401);
        assertThat(looked.statusCode()).isEqualTo(200);
        assertThat(looked.body()).isEqualTo("Recorded that the captain looked at the page.\n");
    }

    @Test
    void recordsAConsoleAnswerVerbatimOnlyWithTheConsolesHeader() throws Exception {
        String cookie = signedInCookie();
        String number = raisedDecision("console-lamp");
        String answer = "{\"option\":\"A\",\"text\":\"A, and keep \\\"one\\\" oil lamp\\non the bridge\"}";

        HttpResponse<String> withoutHeader = send(withTheCookie("/api/decisions/" + number + "/answer", cookie).header("Content-Type", JSON)
                .POST(BodyPublishers.ofString(answer)));
        HttpResponse<String> answered = send(withTheCookie("/api/decisions/" + number + "/answer", cookie).header(CONSOLE_HEADER, "1")
                .header("Content-Type", JSON).POST(BodyPublishers.ofString(answer)));
        String recorded = send(withTheHomeToken("/api/decisions", JSON).GET()).body();

        assertThat(withoutHeader.statusCode()).isEqualTo(403);
        assertThat(withoutHeader.body()).isEqualTo("A console request that changes the fleet carries the console's own header, X-EDI-Console.\n");
        assertThat(answered.statusCode()).isEqualTo(200);
        assertThat(answered.body()).isEqualTo("Recorded the answer to " + number + " (option A); console-lamp is done.\n");
        assertThat(recorded).contains("\"verbatim\":\"A, and keep \\\"one\\\" oil lamp\\non the bridge\"", "\"channel\":\"console\"");
        assertThat(send(withTheCookie("/api/sitrep", cookie, JSON).GET()).body()).doesNotContain("\"number\":\"" + number + "\"");
    }

    @Test
    void refusesAnAnswerFromASessionTheCoreDoesNotKnowTellsHowToSignInAgainAndLeavesTheDecisionOpen() throws Exception {
        String number = raisedDecision("console-replaced");
        String replaced = ConsoleSessionCookie.nameServedOn(port()) + "=replaced";

        HttpResponse<String> answered;
        List<String> logged;
        try (CapturedLogs logs = CapturedLogs.ofTheLoggersUnder(WEB_LOGGERS)) {
            answered = send(withTheCookie("/api/decisions/" + number + "/answer", replaced).header(CONSOLE_HEADER, "1").header("Content-Type", JSON)
                    .POST(BodyPublishers.ofString("{\"option\":\"A\",\"text\":\"A: LED\"}")));
            logged = logs.lines();
        }

        assertThat(answered.statusCode()).isEqualTo(401);
        assertThat(answered.body()).isEqualTo("This console session has ended, or a newer sign-in replaced it: run edi console in the primary session to sign in again.\n");
        assertThat(logged).contains("Turned away POST /api/decisions/" + number + "/answer with 401: This console session has ended, "
                + "or a newer sign-in replaced it: run edi console in the primary session to sign in again.");
        assertThat(send(withTheHomeToken("/api/decisions?open=true", JSON).GET()).body()).contains("\"number\":\"" + number + "\"");
    }

    @Test
    void keepsTheSessionOfOneCoreOnTheHostFromReplacingTheSessionOfAnotherCore() throws Exception {
        String cookie = signedInCookie();
        String ofAnotherCore = ConsoleSessionCookie.nameServedOn(port() + 1) + "=" + cookie.substring(cookie.indexOf('=') + 1);

        HttpResponse<String> withBothCookies = send(withTheCookie("/api/sitrep", ofAnotherCore + "; " + cookie, JSON).GET());
        HttpResponse<String> withOnlyTheOtherCoresCookie = send(withTheCookie("/api/sitrep", ofAnotherCore, JSON).GET());

        assertThat(cookie).startsWith(ConsoleSessionCookie.nameServedOn(port()) + "=");
        assertThat(withBothCookies.statusCode()).isEqualTo(200);
        assertThat(withOnlyTheOtherCoresCookie.statusCode()).isEqualTo(401);
    }

    @Test
    void logsEachAnswerItReceivesAndEachOneItRefusesWithTheReason() throws Exception {
        String cookie = signedInCookie();
        String number = raisedDecision("console-logged");
        String answer = "{\"option\":\"A\",\"text\":\"A: LED\"}";

        List<String> logged;
        try (CapturedLogs logs = CapturedLogs.ofTheLoggersUnder(WEB_LOGGERS)) {
            sendAnswer(number, cookie, answer);
            sendAnswer(number, cookie, answer);
            logged = logs.lines();
        }

        assertThat(logged).contains(
                "Received an answer to " + number + " from the captain, option A",
                "Stored the answer to " + number + " through the console, option A");
        assertThat(logged).anyMatch(line -> line.startsWith("Refused the answer to " + number + " from the captain: " + number + " is already answered"));
    }

    @Test
    void logsAnAnswerInTheCaptainsOwnWordsWithoutAnOption() throws Exception {
        String cookie = signedInCookie();
        String number = raisedDecision("console-logged-words");

        List<String> logged;
        try (CapturedLogs logs = CapturedLogs.ofTheLoggersUnder(WEB_LOGGERS)) {
            sendAnswer(number, cookie, "{\"option\":null,\"text\":\"Neither, keep the old lamp\"}");
            logged = logs.lines();
        }

        assertThat(logged).contains(
                "Received an answer to " + number + " from the captain",
                "Stored the answer to " + number + " through the console");
    }

    @Test
    void takesAnAnsweredDecisionOffTheListAtOnceAndTicksOnlyStepsFromTheConsoleWithTheConsolesHeader() throws Exception {
        String cookie = signedInCookie();
        String number = raisedDecision("console-bell");
        String before = send(withTheCookie("/api/sitrep", cookie, JSON).GET()).body();
        send(withTheCookie("/api/decisions/" + number + "/answer", cookie).header(CONSOLE_HEADER, "1").header("Content-Type", JSON)
                .POST(BodyPublishers.ofString("{\"option\":\"A\",\"text\":\"A\"}")));

        HttpResponse<String> withoutHeader = send(withTheCookie("/api/calls/steps:console-bell/tick", cookie).POST(BodyPublishers.noBody()));
        HttpResponse<String> theDecision = send(withTheCookie("/api/calls/" + number + "/tick", cookie).header(CONSOLE_HEADER, "1").POST(BodyPublishers.noBody()));
        HttpResponse<String> theBoard = send(withTheCookie("/api/calls/board:41/tick", cookie).header(CONSOLE_HEADER, "1").POST(BodyPublishers.noBody()));
        HttpResponse<String> noStepOpen = send(withTheCookie("/api/calls/steps:console-bell/tick", cookie).header(CONSOLE_HEADER, "1").POST(BodyPublishers.noBody()));

        assertThat(withoutHeader.statusCode()).isEqualTo(403);
        assertThat(theDecision.statusCode()).isEqualTo(400);
        assertThat(theBoard.statusCode()).isEqualTo(400);
        assertThat(noStepOpen.statusCode()).isEqualTo(409);
        assertThat(before).contains("\"number\":\"" + number + "\"");
        assertThat(send(withTheCookie("/api/sitrep", cookie, JSON).GET()).body()).doesNotContain("\"number\":\"" + number + "\"");
    }

    @Test
    void asksForAReCheckFromTheConsoleAndKeepsTheConsoleOutOfThePrimarysCommands() throws Exception {
        String cookie = signedInCookie();
        String number = raisedDecision("console-horn");

        HttpResponse<String> recheck = send(withTheCookie("/api/decisions/" + number + "/recheck", cookie).header(CONSOLE_HEADER, "1")
                .POST(BodyPublishers.noBody()));
        HttpResponse<String> addTask = send(withTheCookie("/api/tasks", cookie).header(CONSOLE_HEADER, "1").header("Content-Type", JSON)
                .POST(BodyPublishers.ofString("{\"kind\":\"ship\",\"projects\":[\"harness\"],\"title\":\"Sneak in\"}")));
        HttpResponse<String> openAnother = send(withTheCookie("/api/console/open", cookie).header(CONSOLE_HEADER, "1").POST(BodyPublishers.noBody()));
        HttpResponse<String> publishCheck = send(withTheCookie("/api/publish-checks", cookie).header(CONSOLE_HEADER, "1").header("Content-Type", JSON)
                .POST(BodyPublishers.ofString("{\"repository\":\"" + home + "\",\"range\":\"main..main\"}")));
        HttpResponse<String> primaryRecheck = post(withTheHomeToken("/api/decisions/" + number + "/recheck", TEXT), "{}");

        assertThat(recheck.statusCode()).isEqualTo(200);
        assertThat(recheck.body()).isEqualTo("You asked for a re-check of " + number + " against reality; it stays open until it is answered.\n");
        assertThat(addTask.statusCode()).isEqualTo(403);
        assertThat(addTask.body()).isEqualTo("edi task add is the primary's to run; the console answers decisions and asks for re-checks.\n");
        assertThat(openAnother.statusCode()).isEqualTo(403);
        assertThat(publishCheck.statusCode()).isEqualTo(403);
        assertThat(publishCheck.body()).isEqualTo("edi publish-check runs under the EDI home's own token or a worker's, never from the console.\n");
        assertThat(primaryRecheck.statusCode()).isEqualTo(403);
        assertThat(primaryRecheck.body()).isEqualTo("Asking for a re-check is the captain's, given in the EDI console.\n");
    }

    @Test
    void refusesAWorkerTheConsoleAndServesTheSignInPageAsTheConsoleItself() throws Exception {
        String worker = workerTokenFor("console-worker");

        HttpResponse<String> refused = post(withToken(worker, "/api/console/open", TEXT), "{}");
        HttpResponse<String> page = send(HttpRequest.newBuilder(uri("/login")).GET());

        assertThat(refused.statusCode()).isEqualTo(403);
        assertThat(refused.body()).isEqualTo("edi console is the primary's to run; a worker reports through edi status and reads edi inbox.\n");
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("<app-root></app-root>");
    }

    @Test
    void makesTheBrowserFetchTheConsoleAgainSoAnUpdatedConsoleShowsAtOnce() throws Exception {
        HttpResponse<String> console = send(HttpRequest.newBuilder(uri("/")).GET());
        HttpResponse<String> signIn = send(HttpRequest.newBuilder(uri("/login")).GET());
        HttpResponse<String> fleet = send(HttpRequest.newBuilder(uri("/fleet")).GET());
        HttpResponse<String> week = send(HttpRequest.newBuilder(uri("/week")).GET());
        HttpResponse<String> landed = send(HttpRequest.newBuilder(uri("/landed")).GET());
        HttpResponse<String> bridge = send(HttpRequest.newBuilder(uri("/bridge")).GET());
        HttpResponse<String> task = send(HttpRequest.newBuilder(uri("/task/fit-lamp")).GET());
        HttpResponse<String> taskTab = send(HttpRequest.newBuilder(uri("/task/fit-lamp/report")).GET());

        assertThat(Stream.of(fleet, week, landed, bridge, task, taskTab).map(HttpResponse::body)).allSatisfy(body -> assertThat(body).contains("<app-root></app-root>"));
        Stream.of(console, signIn, fleet, week, landed, bridge, task, taskTab).forEach(page -> {
            assertThat(page.statusCode()).isEqualTo(200);
            assertThat(page.headers().firstValue("Cache-Control")).contains("no-cache");
            assertThat(page.headers().firstValue("Last-Modified")).isEmpty();
        });
    }

    @Test
    void namesTheHologramIconsOnEveryPageAndServesThemBeforeTheSignIn() throws Exception {
        HttpResponse<String> signIn = send(HttpRequest.newBuilder(uri("/login")).GET());
        HttpResponse<byte[]> drawing = fetched("/favicon.svg");
        HttpResponse<byte[]> tab = fetched("/favicon-32.png");
        HttpResponse<byte[]> homeScreen = fetched("/apple-touch-icon.png");

        assertThat(signIn.body()).contains(
                "<link rel=\"icon\" href=\"favicon-32.png\" type=\"image/png\" sizes=\"32x32\">",
                "<link rel=\"icon\" href=\"favicon.svg\" type=\"image/svg+xml\" sizes=\"any\">",
                "<link rel=\"apple-touch-icon\" href=\"apple-touch-icon.png\">");
        assertThat(drawing.headers().firstValue("Content-Type")).contains("image/svg+xml");
        assertThat(new String(drawing.body(), StandardCharsets.UTF_8)).startsWith("<svg ");
        assertThat(Stream.of(tab, homeScreen).map(png -> png.headers().firstValue("Content-Type").orElseThrow())).containsOnly("image/png");
        assertThat(widthOf(tab.body())).isEqualTo(32);
        assertThat(widthOf(homeScreen.body())).isEqualTo(180);
    }

    @Test
    void armsAResearchBoardForTheWorkerOfItsTask() throws Exception {
        String worker = workerTokenFor("console-scout");
        Path board = Files.writeString(Files.createDirectories(home.resolve("data/tasks/console-scout")).resolve("board.html"), "<!doctype html>\n");

        String round = "{\"file\":\"" + board + "\",\"task\":\"console-scout\",\"link\":\"" + BoardRounds.LINK + "\",\"questions\":2}";

        HttpResponse<String> uncounted = post(withToken(worker, "/api/boards", TEXT), "{\"file\":\"" + board + "\",\"task\":\"console-scout\"}");
        HttpResponse<String> armed = post(withToken(worker, "/api/boards", TEXT), round);
        HttpResponse<String> byThePrimary = post(withTheHomeToken("/api/boards", TEXT), round);

        assertThat(uncounted.statusCode()).isEqualTo(400);
        assertThat(uncounted.body()).isEqualTo("Arming a board counts the questions it puts before the captain.\n");
        assertThat(armed.statusCode()).isEqualTo(201);
        assertThat(armed.body()).isEqualTo("Armed the research board " + board.toRealPath() + " for console-scout; it answers no decision, "
                + "and each round reaches your inbox; the sitrep puts 2 questions before the captain until a round answers them.\n");
        assertThat(byThePrimary.statusCode()).isEqualTo(403);
    }

    @Test
    void raisesTheCardAWorkerArmsItsBoardWithAndBindsItToTheBoard() throws Exception {
        String worker = workerTokenFor("console-closer");
        Path board = Files.writeString(Files.createDirectories(home.resolve("data/tasks/console-closer")).resolve("board.html"), "<!doctype html>\n");
        String card = "{\"question\":\"close-out\",\"title\":\"Close the survey out?\",\"context\":\"The survey is done.\",\"options\":["
                + "{\"key\":\"A\",\"text\":\"Ship the plan\",\"authorises\":\"promote\"},{\"key\":\"B\",\"text\":\"Close it\"}],"
                + "\"recommend\":{\"key\":\"A\",\"why\":\"the plan is ready\"}}";
        String round = "{\"file\":\"" + board + "\",\"task\":\"console-closer\",\"link\":\"" + BoardRounds.LINK + "\",\"questions\":0,\"card\":";

        HttpResponse<String> unnamed = post(withToken(worker, "/api/boards", TEXT), round + card.replace("\"question\":\"close-out\",", "") + "}");
        HttpResponse<String> armed = post(withToken(worker, "/api/boards", TEXT), round + card + "}");

        assertThat(unnamed.statusCode()).isEqualTo(400);
        assertThat(unnamed.body()).startsWith("A decision card on a board names the board question that answers it");
        assertThat(armed.statusCode()).isEqualTo(201);
        assertThat(armed.body()).matches("Armed the research board " + Pattern.quote(board.toRealPath().toString()) + " for console-closer; "
                + "its answers to D\\d+ \\(question close-out\\) are recorded as the captain's, and each round reaches your inbox; "
                + "the sitrep puts its bound decisions before the captain under the board until a round answers them\\.\n");
    }

    @Test
    void letsOnlyThePrimaryPostANewRoundOnAListeningBoard() throws Exception {
        String worker = workerTokenFor("console-surveyor");
        Path board = Files.writeString(Files.createDirectories(home.resolve("data/tasks/console-surveyor")).resolve("board.html"), "<!doctype html>\n");
        post(withToken(worker, "/api/boards", TEXT), "{\"file\":\"" + board + "\",\"task\":\"console-surveyor\",\"link\":\"" + BoardRounds.LINK
                + "\",\"questions\":1}");
        String round = "{\"file\":\"" + board + "\",\"link\":\"" + BoardRounds.LINK + "\",\"questions\":3}";

        HttpResponse<String> byTheScout = post(withToken(worker, "/api/boards/rounds", TEXT), round);
        HttpResponse<String> byThePrimary = post(withTheHomeToken("/api/boards/rounds", TEXT), round);

        assertThat(byTheScout.statusCode()).isEqualTo(403);
        assertThat(byThePrimary.statusCode()).isEqualTo(201);
        assertThat(byThePrimary.body()).isEqualTo("Posted a new round on the research board " + board.toRealPath() + " for console-surveyor;"
                + " the sitrep puts 3 questions before the captain until a round answers them.\n");
    }

    @Test
    void streamsASignalToTheConsoleWheneverTheFleetChanges() throws Exception {
        String cookie = signedInCookie();
        HttpClient http = HttpClient.newHttpClient();
        try {
            HttpResponse<Stream<String>> stream = http.sendAsync(withTheCookie("/api/stream", cookie, "text/event-stream").GET().build(),
                    BodyHandlers.ofLines()).get(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS);
            CompletableFuture<Optional<String>> firstSignal = CompletableFuture.supplyAsync(
                    () -> stream.body().filter(line -> line.startsWith("event:")).findFirst());

            post(withTheHomeToken("/api/tasks", TEXT), "{\"kind\":\"ship\",\"projects\":[\"harness\"],\"title\":\"Raise the signal\"}");

            assertThat(stream.statusCode()).isEqualTo(200);
            assertThat(firstSignal.get(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).contains("event:fleet");
        } finally {
            http.shutdownNow();
        }
    }

    @Test
    void streamsASignalToTheConsoleWhenTheVisorChangesWithoutARecordedEvent() throws Exception {
        String cookie = signedInCookie();
        HttpClient http = HttpClient.newHttpClient();
        try {
            HttpResponse<Stream<String>> stream = http.sendAsync(withTheCookie("/api/stream", cookie, "text/event-stream").GET().build(),
                    BodyHandlers.ofLines()).get(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS);
            List<String> visorSignal = List.of("event:fleet", "data:visor");
            CompletableFuture<Optional<List<String>>> received = CompletableFuture.supplyAsync(
                    () -> stream.body().gather(Gatherers.windowSliding(2)).filter(visorSignal::equals).findFirst());

            publisher.publishEvent(new VisorChanged(Visor.WORKING));

            assertThat(received.get(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).contains(visorSignal);
        } finally {
            http.shutdownNow();
        }
    }

    @Test
    void choosesPresentADemoQuietOrAwayWithItsMandateFromTheConsoleAndNothingElse() throws Exception {
        String cookie = signedInCookie();

        HttpResponse<String> demo = presence(cookie, "{\"mode\":\"demo\"}");
        String sitrep = send(withTheCookie("/api/sitrep", cookie, JSON).GET()).body();
        HttpResponse<String> demoOff = presence(cookie, "{\"mode\":\"demo-off\"}");
        HttpResponse<String> quiet = presence(cookie, "{\"mode\":\"quiet\"}");
        HttpResponse<String> awayWithoutWords = presence(cookie, "{\"mode\":\"away\"}");
        HttpResponse<String> away = presence(cookie, "{\"mode\":\"away\",\"mandate\":\"Carry on with the lamp; nothing new.\"}");
        String awaySitrep = send(withTheCookie("/api/sitrep", cookie, JSON).GET()).body();
        HttpResponse<String> asleep = presence(cookie, "{\"mode\":\"asleep\"}");

        assertThat(demo.statusCode()).isEqualTo(200);
        assertThat(demo.body()).startsWith("Presence: present for a demo until ");
        assertThat(sitrep).contains("\"presence\":{\"mode\":\"present\",\"demo\":true,\"words\":\"present for a demo until ");
        assertThat(demoOff.body()).isEqualTo("Presence: present.\n");
        assertThat(quiet.statusCode()).isEqualTo(200);
        assertThat(quiet.body()).startsWith("Presence: quiet since ");
        assertThat(awayWithoutWords.statusCode()).isEqualTo(400);
        assertThat(away.statusCode()).isEqualTo(200);
        assertThat(away.body()).startsWith("Presence: away since ");
        assertThat(awaySitrep).contains("\"mode\":\"away\"");
        assertThat(asleep.statusCode()).isEqualTo(400);
        assertThat(asleep.body()).isEqualTo("Presence is present, quiet, away, demo or demo-off, not asleep.\n");
    }

    private HttpResponse<String> presence(String cookie, String body) throws Exception {
        return send(withTheCookie("/api/presence", cookie).header(CONSOLE_HEADER, "1").header("Content-Type", JSON).POST(BodyPublishers.ofString(body)));
    }

    @Test
    void rendersATasksReportAsAReadOnlyPageForTheConsoleAndThePrimaryAndRefusesAWorker() throws Exception {
        String cookie = signedInCookie();
        String worker = workerTokenFor("cave-map");
        Path report = Files.createDirectories(home.resolve("data/tasks/cave-map")).resolve("report.md");
        Files.writeString(report, "# The caves\n\nThree *dry* chambers.\n\n<script>alert(1)</script>\n\n## After the `merge`\n\n## After the `merge`\n");

        HttpResponse<String> shown = send(withTheCookie("/api/tasks/cave-map/pages/report", cookie).header("Accept", "text/html").GET());
        HttpResponse<String> toThePrimary = send(withTheHomeToken("/api/tasks/cave-map/pages/report", "text/html").GET());
        HttpResponse<String> noBrief = send(withTheCookie("/api/tasks/cave-map/pages/brief", cookie).header("Accept", "text/html").GET());
        HttpResponse<String> toTheWorker = send(withToken(worker, "/api/tasks/cave-map/pages/report", "text/html").GET());

        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type).startsWith("text/html"));
        assertThat(shown.headers().firstValue("Content-Security-Policy")).hasValueSatisfying(policy -> assertThat(policy).startsWith("default-src 'none'"));
        assertThat(shown.body()).contains("<title>cave-map report · EDI</title>", "<h1 id=\"the-caves\">The caves</h1>",
                "<h2 id=\"after-the-merge\">", "<h2 id=\"after-the-merge-1\">", "<p>Three <em>dry</em> chambers.</p>",
                "&lt;script&gt;alert(1)&lt;/script&gt;").doesNotContain("<script>");
        assertThat(toThePrimary.statusCode()).isEqualTo(200);
        assertThat(noBrief.statusCode()).isEqualTo(404);
        assertThat(noBrief.body()).isEqualTo("cave-map has no brief yet.\n");
        assertThat(toTheWorker.statusCode()).isEqualTo(403);
    }

    @Test
    void givesEachHeadingOfAServedNoteTheAnchorItsDeliveryNoteNames() throws Exception {
        String cookie = signedInCookie();
        post(withTheHomeToken("/api/tasks", TEXT), "{\"id\":\"cave-notes\",\"kind\":\"scout\",\"projects\":[\"harness\"],\"title\":\"Note the caves\"}");
        String written = "# Evidence from [the _first_ run](https://ci.example.org/7)\n\n## The _quick_ build\n\n## Evidence ##\n\n## The `snake_case` lamp\n\n"
                + "## Changes to _config.yml\n\n## \\_raw\\_\n\n## Press <kbd>Ctrl</kbd>\n\nEvidence\n--------\n\n  ## Indented lamp\n\n> ## Quoted lamp\n\n## Evidence\n";
        Files.writeString(Files.createDirectories(home.resolve("data/tasks/cave-notes")).resolve("report.md"), written);

        HttpResponse<String> shown = send(withTheCookie("/api/tasks/cave-notes/pages/report", cookie).header("Accept", "text/html").GET());

        List<String> anchors = List.of("evidence-from-the-first-run", "the-quick-build", "evidence", "the-snake_case-lamp", "changes-to-_configyml", "_raw_",
                "press-ctrl", "evidence-1", "indented-lamp", "quoted-lamp", "evidence-2");
        assertThat(deliveryNotes.noteOf(new TaskId("cave-notes")).headingAnchors()).isEqualTo(anchors);
        assertThat(Pattern.compile("<h[1-6] id=\"([^\"]*)\">").matcher(shown.body()).results().map(heading -> heading.group(1))).containsExactlyElementsOf(anchors);
        assertThat(Pattern.compile("<h[1-6]>").matcher(shown.body()).find()).as("a heading without an anchor").isFalse();
    }

    @Test
    void servesAFileOfATasksDirectoryReadOnlyToTheConsoleAndThePrimaryAndNothingOutsideIt() throws Exception {
        String cookie = signedInCookie();
        String worker = workerTokenFor("cave-survey");
        Path taskDirectory = Files.createDirectories(home.resolve("data/tasks/cave-survey/evidence"));
        Files.writeString(taskDirectory.resolve("chambers.txt"), "Three dry chambers.\n");
        Files.writeString(taskDirectory.resolve("survey.md"), "# The survey\n\nAll dry.\n");
        Files.writeString(home.resolve("config/secret.txt"), "not for the console\n");
        Files.createSymbolicLink(taskDirectory.resolve("shortcut.txt"), home.resolve("config/secret.txt"));

        HttpResponse<String> text = send(withTheCookie("/api/tasks/cave-survey/files/evidence/chambers.txt", cookie).GET());
        HttpResponse<String> note = send(withTheCookie("/api/tasks/cave-survey/files/evidence/survey.md", cookie).GET());
        HttpResponse<String> toThePrimary = send(withTheHomeToken("/api/tasks/cave-survey/files/evidence/chambers.txt", "text/plain").GET());
        HttpResponse<String> toTheWorker = send(withToken(worker, "/api/tasks/cave-survey/files/evidence/chambers.txt", "text/plain").GET());
        HttpResponse<String> throughALink = send(withTheCookie("/api/tasks/cave-survey/files/evidence/shortcut.txt", cookie).GET());
        HttpResponse<String> missing = send(withTheCookie("/api/tasks/cave-survey/files/evidence/none.txt", cookie).GET());

        assertThat(text.statusCode()).isEqualTo(200);
        assertThat(text.body()).isEqualTo("Three dry chambers.\n");
        assertThat(text.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type).startsWith("text/plain"));
        assertThat(text.headers().firstValue("Content-Security-Policy")).hasValueSatisfying(policy -> assertThat(policy).startsWith("sandbox; default-src 'none'"));
        assertThat(note.body()).contains("<h1 id=\"the-survey\">The survey</h1>");
        assertThat(toThePrimary.statusCode()).isEqualTo(200);
        assertThat(toTheWorker.statusCode()).isEqualTo(403);
        assertThat(throughALink.statusCode()).isEqualTo(403);
        assertThat(throughALink.body()).isEqualTo("evidence/shortcut.txt leaves the directory of cave-survey; the console serves only the task's own files.\n");
        assertThat(missing.statusCode()).isEqualTo(404);
    }

    @Test
    void servesTheWeeksWorkedTimeToTheConsoleAndThePrimaryAndRefusesAWorker() throws Exception {
        String cookie = signedInCookie();
        String worker = workerTokenFor("lamp-week");
        post(withTheHomeToken("/api/tasks", TEXT), "{\"id\":\"lamp-ledger\",\"kind\":\"ship\",\"projects\":[\"harness\"],\"title\":\"Tally the lamp oil\",\"key\":\"HRN-9\"}");
        Instant counted = Instant.parse("2026-10-15T09:00:00Z");
        costs.save(new TaskCost(new TaskId("lamp-ledger"), new Route(new ModelId("claude-opus-5-5"), EffortLevel.XHIGH), new TokenUsage(1000, 10000, 400, 200),
                null, counted));
        reviews.save(new TaskId("lamp-ledger"), new PipelineReview(2, 3), counted);

        HttpResponse<String> shown = send(withTheCookie("/api/week?from=2026-10-12", cookie, "application/json").GET());
        HttpResponse<String> toThePrimary = send(withTheHomeToken("/api/week?from=2026-10-12", "application/json").GET());
        HttpResponse<String> toTheWorker = send(withToken(worker, "/api/week?from=2026-10-12", "application/json").GET());
        HttpResponse<String> noDay = send(withTheCookie("/api/week?from=Monday", cookie, "application/json").GET());
        HttpResponse<String> thisWeek = send(withTheCookie("/api/week", cookie, "application/json").GET());

        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.body()).contains("\"from\":\"2026-10-12\"", "\"days\":[\"2026-10-12\",", "\"2026-10-18\"]", "\"tasks\":[",
                "\"efforts\":[{\"effort\":\"xhigh\",\"tasks\":1,\"weightedWorkerTokens\":3500,\"weightedWorkerTokensPerTask\":3500,\"weightedPipelineTokens\":0,"
                        + "\"reviewRounds\":2,\"findings\":3,\"findingsPerReviewRound\":1.5}]");
        assertThat(toThePrimary.statusCode()).isEqualTo(200);
        assertThat(toTheWorker.statusCode()).isEqualTo(403);
        assertThat(toTheWorker.body()).isEqualTo("The week's worked time is the primary's and the captain's to read; a worker reads its brief and edi inbox.\n");
        assertThat(noDay.statusCode()).isEqualTo(400);
        assertThat(thisWeek.statusCode()).isEqualTo(200);
        assertThat(thisWeek.body()).matches("\\{\"from\":\"(\\d{4}-\\d{2}-\\d{2})\",\"thisWeek\":\"\\1\",.*");
    }

    @Test
    void servesTheFleetToTheConsoleAndThePrimaryAndRefusesAWorker() throws Exception {
        String cookie = signedInCookie();
        String worker = workerTokenFor("lamp-watch");
        String line = "{\"cwd\":\"/nonexistent\",\"context_window\":{\"used_percentage\":84.2},\"rate_limits\":{\"five_hour\":{\"used_percentage\":28,\"resets_at\":4102444800}}}";
        HttpResponse<String> workersLine = send(withToken(worker, "/api/statusline", TEXT).header("Content-Type", JSON).POST(BodyPublishers.ofString(line)));
        post(withTheHomeToken("/api/statusline", TEXT), line);

        HttpResponse<String> shown = send(withTheCookie("/api/fleet", cookie, JSON).GET());
        HttpResponse<String> toThePrimary = send(withTheHomeToken("/api/fleet", JSON).GET());
        HttpResponse<String> toTheWorker = send(withToken(worker, "/api/fleet", JSON).GET());
        HttpResponse<String> lineFromTheConsole = post(withTheCookie("/api/statusline", cookie).header(CONSOLE_HEADER, "1"), line);

        assertThat(workersLine.statusCode()).isEqualTo(200);
        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.body()).contains("\"worker\":\"lamp-watch#1\"", "\"context\":{\"percentage\":84,\"high\":true}", "\"waitMissing\":",
                "\"outdated\":false,\"fiveHour\":{\"usedPercentage\":28,\"resetsAt\":\"2100-01-01T00:00:00Z\",\"ended\":false},\"weekly\":null");
        assertThat(toThePrimary.statusCode()).isEqualTo(200);
        assertThat(toTheWorker.statusCode()).isEqualTo(403);
        assertThat(toTheWorker.body()).isEqualTo("The Fleet view is the primary's and the captain's to read; a worker reads its brief and edi inbox.\n");
        assertThat(lineFromTheConsole.statusCode()).isEqualTo(403);
    }

    @Test
    void servesTheBridgeWithItsConfiguredMediaToTheConsoleAndThePrimaryAndRefusesAWorker() throws Exception {
        String cookie = signedInCookie();
        String worker = workerTokenFor("bridge-watch");
        Files.writeString(Files.createDirectories(home.resolve("bridge")).resolve("arrival.mp4"), "a short clip");
        Files.writeString(home.resolve("config/machine.yaml"), "bridge:\n  still: bridge/missing.webp\n  arrival: bridge/arrival.mp4\n");

        HttpResponse<String> bridge = send(withTheCookie("/api/bridge", cookie, JSON).GET());
        HttpResponse<String> toThePrimary = send(withTheHomeToken("/api/bridge", JSON).GET());
        HttpResponse<String> toTheWorker = send(withToken(worker, "/api/bridge", JSON).GET());
        HttpResponse<String> clipToTheWorker = send(withToken(worker, "/api/bridge/arrival", "*/*").GET());
        HttpResponse<String> clipToNobody = send(HttpRequest.newBuilder(uri("/api/bridge/arrival")).GET());

        assertThat(bridge.statusCode()).isEqualTo(200);
        assertThat(bridge.body()).matches("\\{\"visor\":\"(idle|question|working)\",\"still\":null,\"loop\":null,\"arrival\":\"/api/bridge/arrival\"}");
        assertThat(toThePrimary.statusCode()).isEqualTo(200);
        assertThat(toTheWorker.statusCode()).isEqualTo(403);
        assertThat(toTheWorker.body()).isEqualTo("The bridge view is the primary's and the captain's to read; a worker reads its brief and edi inbox.\n");
        assertThat(clipToTheWorker.statusCode()).isEqualTo(403);
        assertThat(clipToNobody.statusCode()).isEqualTo(401);
    }

    @Test
    void servesABridgeClipWholeOrTheRangeTheBrowserAsksForAndNothingThatIsNotConfigured() throws Exception {
        String cookie = signedInCookie();
        Files.writeString(Files.createDirectories(home.resolve("bridge")).resolve("arrival.mp4"), "a short clip");
        Files.writeString(home.resolve("config/machine.yaml"), "bridge:\n  arrival: bridge/arrival.mp4\n");

        HttpResponse<String> clip = send(withTheCookie("/api/bridge/arrival", cookie, "*/*").GET());
        HttpResponse<String> range = send(withTheCookie("/api/bridge/arrival", cookie, "*/*").header("Range", "bytes=2-6").GET());
        HttpResponse<String> notConfigured = send(withTheCookie("/api/bridge/loop", cookie, "*/*").GET());
        HttpResponse<String> unknown = send(withTheCookie("/api/bridge/departure", cookie, "*/*").GET());

        assertThat(clip.statusCode()).isEqualTo(200);
        assertThat(clip.body()).isEqualTo("a short clip");
        assertThat(clip.headers().firstValue("Content-Type")).hasValue("video/mp4");
        assertThat(clip.headers().firstValue("Cache-Control")).hasValue("no-cache");
        assertThat(clip.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
        assertThat(clip.headers().firstValue("Content-Security-Policy")).hasValue("frame-ancestors 'none'");
        assertThat(range.statusCode()).isEqualTo(206);
        assertThat(range.body()).isEqualTo("short");
        assertThat(notConfigured.statusCode()).isEqualTo(404);
        assertThat(unknown.statusCode()).isEqualTo(404);
    }

    @Test
    void servesATasksDetailToTheConsoleAndThePrimaryAndRefusesAWorker() throws Exception {
        String cookie = signedInCookie();
        String worker = workerTokenFor("lamp-panel");
        post(withTheHomeToken("/api/tasks", TEXT), "{\"id\":\"lamp-room\",\"kind\":\"ship\",\"projects\":[\"harness\"],\"title\":\"Paint the lamp room\",\"key\":\"HRN-7\"}");

        HttpResponse<String> shown = send(withTheCookie("/api/tasks/lamp-room", cookie, "application/json").GET());
        HttpResponse<String> toThePrimary = send(withTheHomeToken("/api/tasks/lamp-room", "application/json").GET());
        HttpResponse<String> toTheWorker = send(withToken(worker, "/api/tasks/lamp-room", "application/json").GET());

        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.body()).contains("\"id\":\"lamp-room\"", "\"title\":\"Paint the lamp room\"", "\"workKey\":\"HRN-7\"", "\"timeline\":[");
        assertThat(toThePrimary.statusCode()).isEqualTo(200);
        assertThat(toTheWorker.statusCode()).isEqualTo(403);
        assertThat(toTheWorker.body()).isEqualTo("A task's whole record is the primary's and the captain's to read; a worker reads its brief and edi inbox.\n");
    }

    @Test
    void showsAndKeepsTheSpeechSettingsFromTheConsoleThroughTheSameCoreAsEdiSpeech() throws Exception {
        String cookie = signedInCookie();
        String change = "{\"change\":[\"pitch\",\"-1.5\",\"character\",\"circuitry\"]}";

        HttpResponse<String> shown = send(withTheCookie("/api/speech", cookie, JSON).GET());
        HttpResponse<String> withoutHeader = send(withTheCookie("/api/speech", cookie, JSON).header("Content-Type", JSON)
                .POST(BodyPublishers.ofString(change)));
        HttpResponse<String> kept = send(withTheCookie("/api/speech", cookie, JSON).header(CONSOLE_HEADER, "1").header("Content-Type", JSON)
                .POST(BodyPublishers.ofString(change)));
        HttpResponse<String> refused = send(withTheCookie("/api/speech", cookie, JSON).header(CONSOLE_HEADER, "1").header("Content-Type", JSON)
                .POST(BodyPublishers.ofString("{\"change\":[\"pitch\",\"-9\"]}")));
        HttpResponse<String> told = send(withTheHomeToken("/api/speech", TEXT).GET());
        send(withTheCookie("/api/speech", cookie, JSON).header(CONSOLE_HEADER, "1").header("Content-Type", JSON)
                .POST(BodyPublishers.ofString("{\"change\":[\"pitch\",\"-2\",\"character\",\"room\"]}")));

        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.body()).startsWith("{\"on\":false,\"delivery\":{\"voice\":\"bf_emma\",\"speed\":0.9,\"melody\":1.7,\"pitch\":-2.0,\"effect\":1.5,"
                + "\"character\":\"room\",\"longestSpoken\":600},\"settled\":{\"voice\":\"bf_emma\",")
                .contains("\"voices\":[\"bf_alice\",\"bf_emma\",", "\"characters\":[\"even\",\"circuitry\",\"room\"]",
                        "\"pitch\":{\"lowest\":-6.0,\"highest\":6.0}", "\"longestSpoken\":{\"lowest\":100.0,\"highest\":10000.0}");
        assertThat(withoutHeader.statusCode()).isEqualTo(403);
        assertThat(kept.statusCode()).isEqualTo(200);
        assertThat(kept.body()).contains("\"delivery\":{\"voice\":\"bf_emma\",\"speed\":0.9,\"melody\":1.7,\"pitch\":-1.5,\"effect\":1.5,"
                + "\"character\":\"circuitry\"");
        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).isEqualTo("Speech's pitch in semitones runs from -6 to 6, not -9.\n");
        assertThat(told.body()).contains("Delivery: voice bf_emma, speed 0.9, melody 1.7, pitch -1.5 semitones, effect 1.5 in the circuitry character");
    }

    @Test
    void showsAndKeepsThePersonalityFromTheConsoleThroughTheSameCoreAsEdiPersonality() throws Exception {
        String cookie = signedInCookie();
        String change = "{\"change\":[\"humour\",\"2\",\"formality\",\"5\"]}";

        HttpResponse<String> shown = send(withTheCookie("/api/personality", cookie, JSON).GET());
        HttpResponse<String> withoutHeader = send(withTheCookie("/api/personality", cookie, JSON).header("Content-Type", JSON)
                .POST(BodyPublishers.ofString(change)));
        HttpResponse<String> kept = send(withTheCookie("/api/personality", cookie, JSON).header(CONSOLE_HEADER, "1").header("Content-Type", JSON)
                .POST(BodyPublishers.ofString(change)));
        HttpResponse<String> told = send(withTheHomeToken("/api/personality", TEXT).GET());
        HttpResponse<String> toAnyone = send(withTheHomeToken("/api/personality", "*/*").GET());

        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.body()).startsWith("{\"address\":\"Commander\",\"chosen\":false,\"demoHolds\":false,\"levels\":{\"humour\":3,\"formality\":3,"
                + "\"verbosity\":3,\"warmth\":3,\"directness\":3,\"initiative\":3,\"depth\":3,\"enthusiasm\":3,\"flavour\":3},")
                .contains("\"presets\":[{\"name\":\"Balanced\",", "{\"name\":\"Plain\",\"levels\":{\"humour\":1,", "{\"name\":\"Demo\",",
                        "\"scales\":[{\"scale\":\"humour\",\"slot\":\"the aside, and from level 3 the news sentence itself\",\"levels\":[{\"level\":1,",
                        "{\"scale\":\"flavour\",\"slot\":\"the frame around the message\",");
        assertThat(withoutHeader.statusCode()).isEqualTo(403);
        assertThat(kept.statusCode()).isEqualTo(200);
        assertThat(kept.body()).contains("\"chosen\":true", "\"levels\":{\"humour\":2,\"formality\":5,\"verbosity\":3,");
        assertThat(told.body()).startsWith("Personality: you speak at these levels;").contains("\n| formality | 5 | the bridge register:");
        assertThat(toAnyone.statusCode()).isEqualTo(200);
    }

    private String raisedDecision(String task) throws Exception {
        post(withTheHomeToken("/api/tasks", TEXT), "{\"id\":\"" + task + "\",\"kind\":\"captain\",\"title\":\"Choose the lamp\"}");
        return post(withTheHomeToken("/api/tasks/" + task + "/decision", TEXT), """
                {"title":"Which lamp?","context":"","options":[{"key":"A","text":"LED"},{"key":"B","text":"Oil"}],"recommend":{"key":"A","why":"it lasts"}}""")
                .body().strip();
    }

    private HttpResponse<String> sendAnswer(String number, String cookie, String answer) throws Exception {
        return send(withTheCookie("/api/decisions/" + number + "/answer", cookie).header(CONSOLE_HEADER, "1").header("Content-Type", JSON)
                .POST(BodyPublishers.ofString(answer)));
    }

    private String signedInCookie() throws Exception {
        post(withTheHomeToken("/api/console/open", TEXT), "{}");
        String link = signInLinkHandedOff();
        String setCookie = signIn(tokenOf(link)).headers().firstValue("Set-Cookie").orElseThrow();
        return setCookie.substring(0, setCookie.indexOf(';'));
    }

    private String signInLinkHandedOff() throws Exception {
        return send(HttpRequest.newBuilder(browser.lastOpened()).GET()).headers().firstValue("Location").orElseThrow();
    }

    private static HttpResponse<String> signIn(String token) throws Exception {
        return send(HttpRequest.newBuilder(uri("/api/console/session")).header(CONSOLE_HEADER, "1").header("Content-Type", JSON)
                .POST(BodyPublishers.ofString("{\"token\":\"" + token + "\"}")));
    }

    private static String tokenOf(String link) {
        return link.substring(link.indexOf('#') + 1);
    }

    private String workerTokenFor(String task) throws Exception {
        post(withTheHomeToken("/api/tasks", TEXT), "{\"id\":\"" + task + "\",\"kind\":\"scout\",\"projects\":[\"harness\"],\"title\":\"Map the caves\","
                + "\"key\":\"HRN-3\"}");
        TaskId id = new TaskId(task);
        dispatches.save(Dispatch.requested(id, CategoryId.RESEARCH, BranchName.forWork(BranchKind.RESEARCH, WorkKey.parse("HRN-3")), "", null, null,
                Instant.parse("2026-10-15T09:00:00Z")));
        WorkerTokens.IssuedToken token = workerTokens.launchedWithATokenIn(home.resolve("state/workers/" + task), issued -> {
            workers.insert(Worker.launched(WorkerId.first(id), UUID.randomUUID(), CategoryId.RESEARCH, new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH),
                    new WorkerWindow("edi-test", 1, Instant.parse("2026-10-15T09:00:00Z"), "@1", 2),
                    new WorkerLaunch(LaunchKind.DISPATCH, Instant.parse("2026-10-15T09:00:00Z"), null, LoginName.DEFAULT)), issued.digest());
            return issued;
        });
        return Files.readString(token.file());
    }

    private static HttpRequest.Builder withTheHomeToken(String path, String accepted) throws IOException {
        return withToken(Files.readString(home.resolve("state/core.token")), path, accepted)
                .header("EDI-Primary-Launch-Key", Files.readString(home.resolve("state/primary-launch.key")).strip());
    }

    private static HttpRequest.Builder withToken(String token, String path, String accepted) throws IOException {
        return HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + token).header("Accept", accepted);
    }

    private static HttpRequest.Builder withTheCookie(String path, String cookie) throws IOException {
        return withTheCookie(path, cookie, TEXT);
    }

    private static HttpRequest.Builder withTheCookie(String path, String cookie, String accepted) throws IOException {
        return HttpRequest.newBuilder(uri(path)).header("Cookie", cookie).header("Accept", accepted);
    }

    private static HttpResponse<String> post(HttpRequest.Builder request, String json) throws Exception {
        return send(request.header("Content-Type", JSON).POST(BodyPublishers.ofString(json)));
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(request.build(), BodyHandlers.ofString());
        }
    }

    private static HttpResponse<byte[]> fetched(String path) throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(HttpRequest.newBuilder(uri(path)).GET().build(), BodyHandlers.ofByteArray());
        }
    }

    private static int widthOf(byte[] png) {
        return ByteBuffer.wrap(png, PNG_WIDTH_OFFSET, Integer.BYTES).getInt();
    }

    private static int port() throws IOException {
        return Integer.parseInt(Files.readString(home.resolve("state/core.port")).strip());
    }

    private static String console() throws IOException {
        return "http://127.0.0.1:" + Files.readString(home.resolve("state/core.port")).strip() + "/";
    }

    private static URI uri(String path) throws IOException {
        return URI.create("http://127.0.0.1:" + Files.readString(home.resolve("state/core.port")).strip() + path);
    }
}
