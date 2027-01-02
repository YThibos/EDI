package io.github.ythibos.edi.web.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.dispatch.IsolatedCopies;
import io.github.ythibos.edi.application.worker.WorkerTokens;
import io.github.ythibos.edi.domain.branch.BranchKind;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.domain.worker.WorkerLaunch;
import io.github.ythibos.edi.domain.worker.WorkerWindow;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.ForgeStandIns;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.StandInGitServer;
import io.github.ythibos.edi.testing.SyntheticSecrets;

@Tag("adapter")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
class WorkerPublishesThroughTheCoreTest {

    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final Instant LAUNCHED = Instant.parse("2026-10-15T09:00:00Z");
    private static final long ABOVE_THE_HIGHEST_LINUX_PID = 4_194_304L;
    private static final String REQUEST = "https://localhost/example-owner/harness/pull/7";

    @TempDir
    private static Path directory;

    private static FixtureRepository upstream;
    private static StandInGitServer server;
    private static ForgeStandIns forge;

    @Autowired
    private ProjectRegistry registry;

    @Autowired
    private IsolatedCopies copies;

    @Autowired
    private WorkersRoot workersRoot;

    @Autowired
    private DispatchStore dispatches;

    @Autowired
    private WorkerStore workers;

    @Autowired
    private WorkerTokens tokens;

    @BeforeAll
    static void serveAProjectFromAStandInForge() throws IOException {
        assumeTrue(StandInGitServer.canServe(), "git http-backend is not installed, so no forge can be stood in for a push");
        assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
        upstream = FixtureRepository.initialise(Files.createDirectories(directory.resolve("upstream"))).write("README.md", "A harbour.\n").commit("Start")
                .configure("http.receivepack", "true");
        server = StandInGitServer.serving(upstream.root(), "example-owner/harness");
        forge = ForgeStandIns.in(directory.resolve("tools"));
        upstream.clonedInto(home().resolve("projects/harness")).run("remote", "set-url", "origin", server.url());
        Files.createDirectories(home().resolve("config"));
        Files.writeString(home().resolve("config/projects.yaml"), """
                projects:
                  - name: harness
                    validation: edi
                    tracker: { kind: edi, projectKey: HRN }
                    forge: { kind: github, host: localhost, path: example-owner/harness, account: example-owner }
                    base: main
                """);
    }

    @AfterAll
    static void stopTheForge() {
        if (server != null) {
            server.close();
        }
    }

    @DynamicPropertySource
    static void useTheTemporaryHome(DynamicPropertyRegistry properties) {
        properties.add("edi.home", () -> home().toString());
        properties.add("edi.workers.directory", () -> directory.resolve("work").toString());
        properties.add("edi.checkout", () -> directory.resolve("checkout").toString());
        properties.add("edi.workers.socket", () -> "edi-test-" + UUID.randomUUID());
        properties.add("edi.supervision.round", () -> "PT1H");
        properties.add("edi.forge.gh", () -> forge.gh());
        properties.add("edi.forge.glab", () -> forge.glab());
    }

    @Test
    void pushesAWorkersBranchOnItsWordAndThePrimaryOpensTheDraftFromIt() throws Exception {
        String worker = workerTokenFor("fit-lamp", "HRN-3");
        String head = copyOf("fit-lamp").write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp").head();
        forge.listingOnceOpened("""
                {"number":7,"url":"%s","state":"OPEN","isDraft":true,"headRefName":"feature/HRN-3","baseRefName":"main","headRefOid":"%s"}"""
                .formatted(REQUEST, head));

        HttpResponse<String> pushed = send(as(worker, "/api/pushes").POST(BodyPublishers.ofString("{}")));
        HttpResponse<String> delivered = send(asThePrimary("/api/tasks/fit-lamp/deliver").POST(BodyPublishers.ofString("{}")));

        assertThat(pushed.body()).isEqualTo("Pushed feature/HRN-3 at " + head + " to https://localhost/example-owner/harness; the publish check passed.\n");
        assertThat(upstream.run("rev-parse", "refs/heads/feature/HRN-3").strip()).isEqualTo(head);
        assertThat(delivered.statusCode()).as(delivered.body()).isEqualTo(200);
        assertThat(delivered.body()).contains(REQUEST);
        assertThat(forge.calls()).filteredOn(call -> call.startsWith("pr create")).singleElement().asString().contains("--draft", "--head feature/HRN-3");
    }

    @Test
    void sendsNothingOfABranchWithASecretAndNamesOnlyWhereItIs() throws Exception {
        String worker = workerTokenFor("fit-horn", "HRN-4");
        String secret = SyntheticSecrets.githubToken();
        copyOf("fit-horn").write("notes.txt", "forge.token=" + secret + "\n").commit("HRN-4 Note the login");

        HttpResponse<String> refused = send(as(worker, "/api/pushes").POST(BodyPublishers.ofString("{}")));

        assertThat(refused.statusCode()).isEqualTo(409);
        assertThat(refused.body()).contains("notes.txt:1").doesNotContain(secret);
        assertThat(upstream.run("branch", "--list")).doesNotContain("feature/HRN-4");
    }

    @Test
    void readsTheForgeForAWorkerOnTheBoundAccountsToken() throws Exception {
        String worker = workerTokenFor("fit-bell", "HRN-5");
        String request = """
                {"number":7,"url":"%s","state":"OPEN","isDraft":true,"headRefName":"feature/HRN-5","baseRefName":"main","headRefOid":"1111111",
                 "title":"HRN-5 Fit the bell","body":"Bronze.","author":{"login":"rigger"},"statusCheckRollup":[{"name":"build","conclusion":"FAILURE",
                 "detailsUrl":"https://localhost/example-owner/harness/actions/runs/11/job/12"}]}""".formatted(REQUEST);
        forge.answering("issue-view", "{\"number\":3,\"title\":\"HRN-5 Fit the bell\",\"state\":\"OPEN\"}").answering("pr-view", request)
                .answering("pr-list", "[" + request + "]").answering("run-view", "build\tTest\tThe bell does not ring.\n").answering("api---method", "[]");

        assertThat(send(as(worker, "/api/forge/issues/3").GET()).body()).startsWith("HRN-5 Fit the bell\n").contains("State: open");
        assertThat(send(as(worker, "/api/forge/requests/7").GET()).body()).contains(REQUEST, "State: open, a draft, opened by rigger", "failure  build");
        assertThat(send(as(worker, "/api/forge/failed-log").GET()).body()).startsWith("Failed checks on " + REQUEST + " at 1111111 (1)\n")
                .contains("The bell does not ring.");
        assertThat(forge.tokens()).contains(ForgeStandIns.TOKEN);
    }

    @Test
    void keepsThePushAndTheReadsToAWorkersToken() throws Exception {
        HttpResponse<String> push = send(asThePrimary("/api/pushes").POST(BodyPublishers.ofString("{}")));
        HttpResponse<String> read = send(asThePrimary("/api/forge/issues/3").GET());

        assertThat(List.of(push.statusCode(), read.statusCode())).containsOnly(403);
        assertThat(push.body()).isEqualTo("edi push is a worker's command: it runs under the token a worker gets at launch.\n");
        assertThat(read.body()).isEqualTo("edi forge issue is a worker's command: it runs under the token a worker gets at launch.\n");
    }

    private String workerTokenFor(String task, String key) throws Exception {
        send(asThePrimary("/api/tasks").POST(BodyPublishers.ofString(
                "{\"id\":\"" + task + "\",\"kind\":\"ship\",\"projects\":[\"harness\"],\"title\":\"Work on " + task + "\",\"key\":\"" + key + "\"}")));
        TaskId id = new TaskId(task);
        BranchName branch = BranchName.forWork(BranchKind.FEATURE, WorkKey.parse(key));
        dispatches.save(Dispatch.requested(id, CategoryId.IMPLEMENTATION, branch, "", null, null, LAUNCHED));
        copies.prepare(registry.entryOf(HARNESS), id, branch, new BaseBranch("main"));
        WorkerWindow noProcess = new WorkerWindow("edi-test", ABOVE_THE_HIGHEST_LINUX_PID + 1, LAUNCHED, "@1", ABOVE_THE_HIGHEST_LINUX_PID + 2);
        WorkerTokens.IssuedToken token = tokens.launchedWithATokenIn(home().resolve("state/workers/" + task), issued -> {
            workers.insert(Worker.launched(WorkerId.first(id), UUID.randomUUID(), CategoryId.IMPLEMENTATION,
                    new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH), noProcess,
                    new WorkerLaunch(LaunchKind.DISPATCH, LAUNCHED, null, LoginName.DEFAULT)), issued.digest());
            return issued;
        });
        return Files.readString(token.file());
    }

    private FixtureRepository copyOf(String task) {
        return FixtureRepository.at(workersRoot.copyOf(HARNESS, new TaskId(task)));
    }

    private static Path home() {
        return directory.resolve("home");
    }

    private static HttpRequest.Builder asThePrimary(String path) throws IOException {
        return as(Files.readString(home().resolve("state/core.token")), path)
                .header("EDI-Primary-Launch-Key", Files.readString(home().resolve("state/primary-launch.key")).strip());
    }

    private static HttpRequest.Builder as(String token, String path) throws IOException {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + Files.readString(home().resolve("state/core.port")).strip() + path))
                .header("Authorization", "Bearer " + token).header("Accept", "text/plain").header("Content-Type", "application/json");
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(request.build(), BodyHandlers.ofString());
        }
    }
}
