package io.github.ythibos.edi.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.branch.BranchKind;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.mechanical.ExpectedChange;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskSize;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.domain.worker.WorkerLaunch;
import io.github.ythibos.edi.domain.worker.WorkerWindow;

public final class WorkerFixtures {

    public static final String CRAFT_RULES = """
            Craftsmanship rules this change must meet; review it against them as acceptance criteria:
            - Methods are short and do one thing at one level of abstraction.
            """;
    private static final String GITHUB_HARNESS = "forge: { kind: github, path: example-owner/harness, account: example-owner }";
    private static final String GITLAB_HARNESS = "forge: { kind: gitlab, host: forge.example.org, path: example-owner/harness, account: example-owner }";
    private static final String REGISTRY = """
            projects:
              - name: harness
                validation: edi
                tracker: { kind: edi, projectKey: HRN }
                forge: { kind: github, path: example-owner/harness, account: example-owner }
                base: main
                craftRules: true
                aiScaffolding: committed
                verify: "true"
              - name: EDI
                validation: edi
                tracker: { kind: edi, projectKey: EDI }
                forge: { kind: github, path: example-owner/EDI, account: example-owner }
                base: main
                craftRules: true
            """;

    private WorkerFixtures() {
    }

    public static TestHome homeWithProjects(Path directory) throws IOException {
        TestHome home = TestHome.in(directory.resolve("home"));
        cloneOf(directory, home, "harness");
        cloneOf(directory, home, "EDI");
        return home.registering(REGISTRY)
                .writing("config/dispatch-rules.json", ExampleHome.file("config/dispatch-rules.json"))
                .writing("memory/craft-rules.md", CRAFT_RULES);
    }

    public static TestHome harnessWithoutCi(TestHome home) throws IOException {
        return harnessWith(home, "ciRuns: false");
    }

    public static TestHome harnessWith(TestHome home, String... settings) throws IOException {
        return home.registering(withHarnessSettings(REGISTRY, settings));
    }

    public static TestHome harnessWithoutAForge(TestHome home, String... settings) throws IOException {
        return home.registering(withHarnessSettings(REGISTRY.replace("    " + GITHUB_HARNESS + "\n", ""), settings));
    }

    public static TestHome harnessTrackedInJira(TestHome home) throws IOException {
        return home.registering(REGISTRY.replace("tracker: { kind: edi, projectKey: HRN }", "tracker: { kind: jira, projectKey: HRN }"));
    }

    public static TestHome harnessOnTheForgeAt(TestHome home, String host, String... settings) throws IOException {
        String onTheHost = GITHUB_HARNESS.replace("kind: github,", "kind: github, host: " + host + ",");
        return home.registering(withHarnessSettings(REGISTRY.replace(GITHUB_HARNESS, onTheHost), settings));
    }

    public static TestHome harnessOnTheForgeAt(TestHome home, ForgeKind kind, String host, String... settings) throws IOException {
        String onTheHost = "forge: { kind: " + kind.word() + ", host: " + host + ", path: example-owner/harness, account: example-owner }";
        return home.registering(withHarnessSettings(REGISTRY.replace(GITHUB_HARNESS, onTheHost), settings));
    }

    private static String withHarnessSettings(String registry, String... settings) {
        return registry.replace("    verify: \"true\"\n", "    verify: \"true\"\n    " + String.join("\n    ", settings) + "\n");
    }

    public static TestHome homeWithHarnessOnTheLogin(Path directory, String login, Path configDirectory) throws IOException {
        return harnessMovedToTheLogin(homeWithProjects(directory).withTheClaudeLogin(login, configDirectory), login);
    }

    public static TestHome projectsOnTheLogins(TestHome home, String harnessLogin, String ediLogin) throws IOException {
        return home.registering(REGISTRY.replace("    verify: \"true\"\n", "    verify: \"true\"\n    login: " + harnessLogin + "\n")
                .replace("projectKey: EDI }\n", "projectKey: EDI }\n    login: " + ediLogin + "\n"));
    }

    public static TestHome harnessMovedToTheLogin(TestHome home, String login) throws IOException {
        return home.registering(REGISTRY.replace("    verify: \"true\"\n", "    verify: \"true\"\n    login: " + login + "\n"));
    }

    public static TestHome homeWithProjectsOn(Path directory, ForgeKind kind) throws IOException {
        TestHome home = homeWithProjects(directory);
        return kind == ForgeKind.GITLAB ? home.registering(REGISTRY.replace(GITHUB_HARNESS, GITLAB_HARNESS)) : home;
    }

    public static void cloneOf(Path directory, TestHome home, String project) throws IOException {
        Path upstream = Files.createDirectories(directory.resolve("upstream").resolve(project));
        FixtureRepository.initialise(upstream)
                .write("README.md", project + "\n")
                .commit("Start " + project)
                .clonedInto(home.home().root().resolve("projects").resolve(project));
    }

    public static Task queuedShip(String id, String project, String key) {
        return queued(id, TaskKind.SHIP, project, key);
    }

    public static Task queuedShip(String id, String project, String key, DeliveryMode delivery) {
        Intake intake = new Intake(TaskKind.SHIP, "Work on " + id, List.of(new ProjectName(project)), WorkKey.parse(key), null, List.of(), delivery, null);
        return Task.queued(new TaskId(id), intake, "Do the work on " + id + ".", TestHome.START);
    }

    public static Task sizedShip(String id, String project, String key, TaskSize size) {
        Intake intake = new Intake(TaskKind.SHIP, "Work on " + id, List.of(new ProjectName(project)), WorkKey.parse(key), null, List.of(), null, size);
        return Task.queued(new TaskId(id), intake, "Do the work on " + id + ".", TestHome.START);
    }

    public static Task queued(String id, TaskKind kind, String project, String key) {
        Intake intake = new Intake(kind, "Work on " + id, List.of(new ProjectName(project)), key == null ? null : WorkKey.parse(key), null, List.of(), null, null);
        return Task.queued(new TaskId(id), intake, "Do the work on " + id + ".", TestHome.START);
    }

    public static Worker dispatchedShip(TestHome home, String id, String key) {
        return dispatched(home, queuedShip(id, "harness", key));
    }

    public static Worker dispatched(TestHome home, Task task) {
        home.storingWithTheirItemsRead(List.of(task));
        return home.dispatchTask()
                .dispatch(new TaskReference.ById(task.id()), new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), null),
                        CallingSession.UNNAMED, Actor.PRIMARY)
                .launched()
                .worker();
    }

    public static Worker servingWorkerOn(TestHome home, Task task, CategoryId category) {
        return servingWorkerIn(home.runtime().openWindow(), home, task, category);
    }

    public static Worker servingWorkerIn(WorkerWindow window, TestHome home, Task task, CategoryId category) {
        home.storing(List.of(task));
        home.putInFlight(task.id());
        ExpectedChange expected = category.isMechanical() ? new ExpectedChange("Rename lamp to lantern.", List.of("src/Lamp.java")) : null;
        home.dispatches().save(Dispatch.requested(task.id(), category, BranchName.forWork(BranchKind.FEATURE, task.intake().workKey()), "",
                expected, null, TestHome.START));
        Worker worker = Worker.launched(WorkerId.first(task.id()), UUID.randomUUID(), category,
                new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH), window,
                new WorkerLaunch(LaunchKind.DISPATCH, TestHome.START, home.machineBoot().current(), LoginName.DEFAULT));
        home.workers().insert(worker, "digest-of-" + task.id());
        return worker;
    }

    public static MergeRequestView opensTheDraftOf(TestHome home, Worker worker) throws IOException {
        TaskId task = worker.id().task();
        ProjectEntry project = home.registry().entryOf(home.tasks().get(task).intake().projects().getFirst());
        BranchName branch = home.dispatches().of(task).orElseThrow().branch();
        String head = FixtureRepository.at(home.workersRoot().copyOf(project.project().name(), task)).head();
        RegisteredForge forge = project.requireForge();
        home.validations().save(ValidationFixtures.passed(task, home.validations().nextId().value(), head));
        return home.forge(forge.repository().kind()).opensADraft(forge, branch, project.requireBase(), head);
    }
}
