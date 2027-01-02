package io.github.ythibos.edi.invariant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.home.PrivateHome;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.application.worker.HookAnswer;
import io.github.ythibos.edi.application.worker.ToolCall;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.branch.BranchKind;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.landing.BranchCommit;
import io.github.ythibos.edi.domain.landing.LandedWork;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.statusline.ClaudeSessionStatus;
import io.github.ythibos.edi.domain.statusline.SessionTokens;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.DoneCheck;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.AnotherUser;
import io.github.ythibos.edi.testing.ExampleHome;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.OnAnotherFileSystem;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.PlantedCommand;
import io.github.ythibos.edi.testing.PrePushHook;
import io.github.ythibos.edi.testing.PrePushHook.HookRun;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.TestProcesses;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.testing.WorkersService;
import java.util.OptionalInt;
import java.util.Optional;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.PosixFilePermission;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("4.2 Work isolation and git hygiene")
class WorkIsolationAndGitHygieneTest {

    private static final MergeRequestAddress REQUEST =
            new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, "github.com", "example-owner/harness"), 1);

    private static final String WORKER_USER = "edi-worker";
    private static final String STAND_IN_FOR_THE_WORKER_USER = "nobody";
    private static final Set<PosixFilePermission> OPEN_TO_ALL = PosixFilePermissions.fromString("rwxr-xr-x");
    private static final Path WINDOWS_POWERSHELL = Path.of("/mnt/c/Windows/System32/WindowsPowerShell/v1.0/powershell.exe");
    private static final ClaudeSessionStatus STATUS_OF_A_SESSION =
            new ClaudeSessionStatus(Optional.empty(), Optional.empty(), OptionalInt.empty(), new SessionTokens(0, 0, 0), Optional.empty(), Optional.empty());

    @TempDir
    private Path directory;

    @Nested
    @DisplayName("I-07 Workers stay in their isolated copies")
    class WorkersStayInTheirWorktree {

        @Test
        @DisplayName("AT-07a a worker launch refuses a copy outside the workers' root or in the project's own clone")
        @Tag("adapter")
        void launchRefusesACopyOutsideTheWorkersRoot() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), WorkerFixtures.queuedShip("fit-horn", "EDI", "EDI-9")));
            Files.createDirectories(home.workersRoot().copies());
            Files.createSymbolicLink(home.workersRoot().copies().resolve("harness"), Files.createDirectories(directory.resolve("elsewhere")));
            Path clonePlacedAmongTheCopies = home.workersRoot().copies().resolve("EDI/fit-horn");
            FixtureRepository.at(home.home().root().resolve("projects/EDI")).clonedInto(clonePlacedAmongTheCopies);
            home.registering("""
                    projects:
                      - name: harness
                        validation: edi
                        tracker: { kind: edi, projectKey: HRN }
                        base: main
                      - name: EDI
                        validation: edi
                        clone: %s
                        tracker: { kind: edi, projectKey: EDI }
                        base: main
                    """.formatted(clonePlacedAmongTheCopies));

            assertThatThrownBy(() -> dispatch(home, "fit-lamp")).isInstanceOf(Refusal.class).hasMessageContaining("is outside " + home.workersRoot().copies());
            assertThatThrownBy(() -> dispatch(home, "fit-horn")).isInstanceOf(Refusal.class).hasMessageContaining("is the project's own clone, not an isolated copy");
            assertThat(directory.resolve("elsewhere")).isEmptyDirectory();
            assertThat(home.runtime().launches()).isEmpty();
        }

        @Test
        @DisplayName("AT-07c no program a copy's git configuration names runs while the core reads, checks, validates, lists and retires the copy")
        @Tag("adapter")
        void noProgramACopyNamesRunsAsTheOwner() throws IOException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            home.buildingWith(new RecordingProjectBuild(home.clock()));
            WorkerFixtures.harnessWith(home, "quickChecks: ./mvnw -B -ntp test -Pfast").queueingValidationsByHand();
            Worker worker = WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");
            TaskId lamp = worker.id().task();
            FixtureRepository copy = FixtureRepository.at(home.workersRoot().copyOf(new ProjectName("harness"), lamp));
            String head = copy.write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp").head();
            PlantedCommand planted = PlantedCommand.in(copy, directory.resolve("planted"));
            copy.run("status", "--porcelain");
            assertThat(planted.ran()).as("git status in the copy itself runs the planted program").isTrue();
            planted.forgetThatItRan();

            Workplace workplace = home.workerContext().of(lamp);
            assertThat(home.landedWork().of(workplace).findings()).anyMatch(finding -> finding.contains(".gitattributes"));
            assertThat(home.publishCheck().check(copy.root(), new RevisionRange("origin/main..HEAD")).allowsPush()).isTrue();
            assertThat(home.drawStatusLine().forAWorker(worker.id(), STATUS_OF_A_SESSION, copy.root()).branch()).isPresent();
            assertThat(home.startValidation().validateTheCopyOf(lamp, Actor.worker(worker.id())).head()).isEqualTo(head);
            assertThatThrownBy(() -> home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Fitted.")).isInstanceOf(Refusal.class);
            home.runtime().closeEveryWindow();
            home.outageList().list();
            home.copyRetirement().leftoversOf(workplace);
            home.workersCopies().delete(workplace.copy());
            home.workersCopies().forget(workplace.copy());

            assertThat(copy.root()).doesNotExist();
            assertThat(planted.ran()).as("a program the copy's configuration names ran as the owner").isFalse();
        }

        @Test
        @DisplayName("AT-07d the worker user can neither read the EDI home nor write the project's clone or the objects its copies borrow")
        @Tag("adapter")
        void theWorkerUserReachesNeitherTheHomeNorTheClone() throws IOException {
            AnotherUser workerUser = theWorkerUserOrItsStandIn();
            Files.setPosixFilePermissions(directory, OPEN_TO_ALL);
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");
            ProjectName harness = new ProjectName("harness");
            Path root = Files.setPosixFilePermissions(home.home().root(), OPEN_TO_ALL);
            assertThat(workerUser.mayRead(root)).as("the EDI home while it is open to all").isTrue();

            new PrivateHome(home.home());

            assertThat(workerUser.mayRead(root)).as("the EDI home").isFalse();
            assertThat(workerUser.mayRead(root.resolve("config/projects.yaml"))).as("a file of the EDI home").isFalse();
            assertWritesNothingIn(home.registry().entryOf(harness).projectClone(), workerUser);
            assertWritesNothingIn(home.workersRoot().objectsOf(harness), workerUser);
        }

        private static AnotherUser theWorkerUserOrItsStandIn() throws IOException {
            Optional<AnotherUser> workerUser = AnotherUser.named(WORKER_USER);
            Optional<AnotherUser> present = workerUser.isPresent() ? workerUser : AnotherUser.named(STAND_IN_FOR_THE_WORKER_USER);
            assumeTrue(present.isPresent(), "this machine has neither the worker user " + WORKER_USER + " nor its stand-in " + STAND_IN_FOR_THE_WORKER_USER);
            return present.get();
        }

        private static void assertWritesNothingIn(Path directory, AnotherUser user) throws IOException {
            assertThat(everythingIn(directory)).isNotEmpty().allSatisfy(path -> assertThat(user.mayWrite(path)).as(path.toString()).isFalse());
        }

        @Test
        @DisplayName("AT-07e the members of the workers' group read the objects their copies borrow and never write them")
        @Tag("adapter")
        void theWorkersGroupReadsTheObjectsWithoutWritingThem() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");

            assertThat(everythingIn(home.workersRoot().objectsOf(new ProjectName("harness")).resolve("objects"))).isNotEmpty()
                    .allSatisfy(path -> assertThat(Files.getPosixFilePermissions(path)).as(path.toString())
                            .contains(PosixFilePermission.GROUP_READ).doesNotContain(PosixFilePermission.GROUP_WRITE, PosixFilePermission.OTHERS_WRITE));
        }

        @Test
        @DisplayName("AT-07f the workers' service hides the interop sockets, the system bus, every mounted Windows drive, every other home and the shared /tmp")
        void theWorkersServiceIsConfined() throws IOException {
            assertThat(WorkersService.confinement()).containsExactlyInAnyOrder("InaccessiblePaths=-/run/WSL -/run/dbus -/usr/lib/wsl/drivers", "TemporaryFileSystem=/mnt:ro",
                    "BindReadOnlyPaths=-/mnt/wsl/resolv.conf", "ProtectHome=tmpfs", "BindPaths=/home/" + WORKER_USER, "PrivateTmp=yes", "NoNewPrivileges=yes");
        }

        @Test
        @DisplayName("AT-07g on WSL a command confined as the workers' service starts no Windows program, reads no Windows file and no owner's home, and still resolves names")
        @Tag("adapter")
        void theWorkersServiceReachesNoWindowsProgramAndNoWindowsFile() throws IOException, InterruptedException {
            assumeTheWorkersServiceCanBeTriedOnWsl();
            String startWindows = WINDOWS_POWERSHELL + " -NoProfile -Command exit";
            String ownersHome = System.getProperty("user.home");

            assertThat(WorkersService.unconfined(startWindows)).as("Windows answers outside the service").isTrue();
            assertThat(WorkersService.confined("test -d /home/" + WORKER_USER)).as("the worker's own home").isTrue();
            assertThat(WorkersService.confined("cat /etc/resolv.conf")).as("the name servers").isTrue();
            assertThat(WorkersService.confined(startWindows)).as("PowerShell").isFalse();
            for (String hidden : List.of("/mnt/c", "/mnt/wslg", "/run/WSL", "/usr/lib/wsl/drivers", ownersHome)) {
                assertThat(WorkersService.confined("ls " + hidden)).as(hidden).isFalse();
            }
        }

        @Test
        @DisplayName("AT-07g on WSL a Windows program a worker brought along starts only while the interop sockets are left open to the workers' service")
        @Tag("adapter")
        void theWorkersServiceStartsNoWindowsProgramAWorkerBroughtAlong(@TempDir(factory = OnAnotherFileSystem.class) Path outsideThePrivateTmp) throws IOException, InterruptedException {
            assumeTheWorkersServiceCanBeTriedOnWsl();
            Path brought = Files.copy(WINDOWS_POWERSHELL, outsideThePrivateTmp.resolve("brought.exe"));
            Files.setPosixFilePermissions(brought, PosixFilePermissions.fromString("rwxr-xr-x"));
            String startIt = brought + " -NoProfile -Command exit";

            assertThat(WorkersService.confinedWithout("InaccessiblePaths", startIt)).as("with the interop sockets left open").isTrue();
            assertThat(WorkersService.confined(startIt)).as("as the unit confines it").isFalse();
        }

        @Test
        @DisplayName("AT-07g a command confined as the workers' service cannot ask systemd-logind for a service manager of its own outside the confinement")
        @Tag("adapter")
        void theWorkersServiceAsksNoOtherServiceToStartAnything() throws IOException, InterruptedException {
            assumeTheWorkersServiceCanBeTriedHere();
            String askLogind = "loginctl list-sessions";
            assumeTrue(WorkersService.unconfined(askLogind), "systemd-logind does not answer on this machine");

            assertThat(WorkersService.confinedWithout("InaccessiblePaths", askLogind)).as("with the system bus left open").isTrue();
            assertThat(WorkersService.confined(askLogind)).as("as the unit confines it").isFalse();
        }

        private static void assumeTheWorkersServiceCanBeTriedOnWsl() throws IOException {
            assumeTrue(Files.isExecutable(WINDOWS_POWERSHELL), "this machine is not WSL with its Windows drive at /mnt/c");
            assumeTheWorkersServiceCanBeTriedHere();
        }

        private static void assumeTheWorkersServiceCanBeTriedHere() throws IOException {
            assumeTrue(AnotherUser.named(WORKER_USER).isPresent(), "this machine has no worker user " + WORKER_USER + "; ops/install.sh sets it up");
            assumeTrue(WorkersService.canBeTriedHere(), "this user has no systemd of its own to start a confined command with");
        }

        @Test
        @DisplayName("AT-07b delivery into a captain checkout is a ref-only fetch that leaves a dirty checkout byte-identical")
        @Tag("adapter")
        void deliveryLeavesTheCaptainsCheckoutUntouched() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository checkout = FixtureRepository.at(home.home().root().resolve("projects/harness")).clonedInto(directory.resolve("checkouts/harness"));
            checkout.write("README.md", "half-edited by the captain\n").write("notes.txt", "untracked\n");
            home.registering("""
                    projects:
                      - name: harness
                        validation: edi
                        tracker: { kind: edi, projectKey: HRN }
                        base: main
                        delivery: local-branch
                        captainCheckout: %s
                    """.formatted(checkout.root()));
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
            DispatchOutcome dispatched = dispatch(home, "fit-lamp");
            FixtureRepository.at(dispatched.launched().worktree()).write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
            Map<Path, String> filesBefore = filesOf(checkout.root());
            String headBefore = checkout.head();

            home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "The lamp is fitted.");

            assertThat(checkout.run("rev-parse", "refs/heads/feature/HRN-3").strip()).isEqualTo(FixtureRepository.at(dispatched.launched().worktree()).head());
            assertThat(filesOf(checkout.root())).isEqualTo(filesBefore);
            assertThat(checkout.head()).isEqualTo(headBefore);
            assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).endsWith("BranchDeliveredToCaptain");

            String captainsOwnCommit = checkout.run("commit-tree", "HEAD^{tree}", "-p", "HEAD", "-m", "The captain's own commit").strip();
            checkout.run("update-ref", "refs/heads/feature/HRN-3", captainsOwnCommit);
            Map<Path, String> filesBeforeRefusal = filesOf(checkout.root());

            home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "The lamp is fitted again.");

            assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).endsWith("BranchDeliveryFailed");
            assertThat(filesOf(checkout.root())).isEqualTo(filesBeforeRefusal);
            assertThat(checkout.run("rev-parse", "refs/heads/feature/HRN-3").strip()).isEqualTo(captainsOwnCommit);
        }
    }

    @Nested
    @DisplayName("I-08 Branch names carry the work key, never fm/ or edi/")
    class BranchNamesCarryTheWorkKey {

        @Test
        @DisplayName("AT-08 branch naming refuses a missing key and any fm/ or edi/ prefix for every project, including EDI itself")
        void branchNamingRefusesAMissingKeyAndForbiddenPrefixes() throws IOException {
            TestHome home = TestHome.in(directory).registering("""
                    projects:
                      - name: harness
                        validation: edi
                        tracker: { kind: edi, projectKey: HRN }
                        base: main
                      - name: EDI
                        validation: edi
                        tracker: { kind: edi, projectKey: EDI }
                        base: main
                    """).writing("config/dispatch-rules.json", ExampleHome.file("config/dispatch-rules.json"));

            for (ProjectEntry project : home.registry().entries()) {
                String key = project.project().workKeys().value();
                home.storing(List.of(WorkerFixtures.queuedShip("unkeyed-" + key.toLowerCase(Locale.ROOT), project.project().name().value(), null)));
                assertThatThrownBy(() -> dispatch(home, "unkeyed-" + key.toLowerCase(Locale.ROOT)))
                        .isInstanceOf(Refusal.class).hasMessageContaining("has no work key");
                for (BranchKind kind : BranchKind.values()) {
                    assertThat(BranchName.forWork(kind, WorkKey.parse(key + "-7")))
                            .hasToString(kind.word() + "/" + key + "-7");
                }
                for (String harnessBranch : List.of("fm/" + key + "-7", "edi/" + key + "-7", "fm/feature/" + key + "-7")) {
                    assertThatThrownBy(() -> BranchName.parse(harnessBranch)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("never starts with");
                }
                assertThatThrownBy(() -> BranchName.parse("feature/no-key")).isInstanceOf(IllegalArgumentException.class);
                assertThatThrownBy(() -> BranchName.forWork(BranchKind.FEATURE, null)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("carries its work key");
            }
            assertThat(home.runtime().launches()).isEmpty();
        }
    }

    @Nested
    @DisplayName("I-09 No co-author or agent trailer")
    class NoAgentTrailer {

        @Test
        @DisplayName("AT-09 the commit-msg hook rejects each forbidden trailer form, the guard refuses a commit that would skip it,"
                + " and launch settings carry the attribution block")
        @Tag("adapter")
        void theCommitHookRejectsAgentTrailers() throws IOException, InterruptedException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository.at(home.home().root().resolve("projects/harness"))
                    .configure("credential.https://forge.example.org.helper", "!f() { echo username=worker; echo password=scoped-secret; }; f");
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
            DispatchOutcome.Launched launched = dispatch(home, "fit-lamp").launched();
            FixtureRepository worktree = FixtureRepository.at(launched.worktree());

            for (String trailer : List.of(
                    "Co-authored-by: Claude <noreply@anthropic.com>",
                    "co-authored-by: A Person <person@example.org>",
                    "Signed-off-by: Claude Opus <noreply@anthropic.com>",
                    "Signed-off-by: Release Bot <bot@example.org>",
                    "\uD83E\uDD16 Generated with [Claude Code](https://claude.com/claude-code)",
                    "Generated with an AI assistant",
                    "Reviewed with help from noreply@anthropic.com")) {
                worktree.write("lamp.txt", trailer);
                assertThatThrownBy(() -> worktree.commit("HRN-3 Fit the lamp\n\nThe brass one.\n\n" + trailer))
                        .isInstanceOf(IOException.class).hasMessageContaining("EDI commit-msg hook");
            }
            worktree.write("lamp.txt", "accepted");
            worktree.commit("HRN-3 Fit the lamp\n\nFiles generated with protoc stay as they are.\n\nSigned-off-by: Fixture Author <fixture@example.org>");
            assertRefusedBeforeGitRuns(guarded(home, launched, "git commit --no-verify -m 'HRN-3 Fit the lamp\n\nCo-authored-by: Claude <noreply@anthropic.com>'"),
                    "trailer out (I-09)");

            JsonNode settings = new JsonMapper().readTree(resource("claude/worker/settings.json"));
            assertThat(settings.path("attribution").path("commit").asString()).isEmpty();
            assertThat(settings.path("attribution").path("pr").asString()).isEmpty();
            assertThat(settings.path("attribution").path("sessionUrl").asBoolean(true)).isFalse();
            assertThat(credentialAnsweredIn(worktree.root())).contains("password=scoped-secret");
        }
    }

    @Nested
    @DisplayName("I-10 Every commit carries its key")
    class EveryCommitCarriesItsKey {

        @Test
        @DisplayName("AT-10 the commit-msg hook rejects a subject without the task's key, and the guard refuses a commit that would skip it")
        @Tag("adapter")
        void theCommitHookRejectsASubjectWithoutTheKey() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
            DispatchOutcome.Launched launched = dispatch(home, "fit-lamp").launched();
            FixtureRepository worktree = FixtureRepository.at(launched.worktree());

            for (String subject : List.of("Fit the lamp", "HRN-4 Fit the lamp", "HRN-30 Fit the lamp", "fit-lamp HRN-3", "# HRN-3 commented out")) {
                worktree.write("lamp.txt", subject);
                assertThatThrownBy(() -> worktree.commit(subject)).isInstanceOf(IOException.class).hasMessageContaining("starts with the work key HRN-3");
            }
            for (String subject : List.of("HRN-3 Fit the lamp", "HRN-3: Fit the horn")) {
                worktree.write("lamp.txt", subject);
                worktree.commit(subject);
            }
            assertThat(worktree.run("log", "--format=%s", "-2")).isEqualTo("HRN-3: Fit the horn\nHRN-3 Fit the lamp\n");
            assertRefusedBeforeGitRuns(guarded(home, launched, "git commit -n -m 'Fit the lamp'"), "head of the subject (I-10)");
        }
    }

    @Nested
    @DisplayName("I-11 No SNAPSHOT in push-bound work")
    class NoSnapshotInPushBoundWork {

        @RegisterExtension
        private final TestProcesses processes = new TestProcesses();

        @Test
        @DisplayName("AT-11 a branch adding a SNAPSHOT dependency makes edi status done refuse with the file and line")
        @Tag("adapter")
        void doneRefusesASnapshotDependency() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository.at(directory.resolve("upstream/harness")).write("pom.xml", BUILD_FILE.formatted("")).commit("Add the build file");
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
            DispatchOutcome dispatched = dispatch(home, "fit-lamp");
            Worker worker = dispatched.launched().worker();
            FixtureRepository worktree = FixtureRepository.at(dispatched.launched().worktree())
                    .write("pom.xml", BUILD_FILE.formatted(LAMP_DEPENDENCY.formatted("1.2.0-SNAPSHOT")))
                    .write("module/pom.xml", "<project>\n  <version>2.0.0-SNAPSHOT</version>\n</project>\n")
                    .commit("HRN-3 Use the snapshot lamp");
            WorkerFixtures.opensTheDraftOf(home, worker);

            assertThatThrownBy(() -> home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "The lamp is fitted."))
                    .isInstanceOf(Refusal.class)
                    .hasMessageEndingWith("push-bound work carries no -SNAPSHOT version, and the branch adds one at module/pom.xml:2, pom.xml:6.");
            assertThat(home.workers().get(worker.id()).orElseThrow().lastStatus()).isNull();
            assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).endsWith("DeliveryRefused");

            worktree.write("pom.xml", BUILD_FILE.formatted(LAMP_DEPENDENCY.formatted("1.2.0")))
                    .write("module/pom.xml", "<project>\n  <version>2.0.0</version>\n</project>\n")
                    .commit("HRN-3 Use the released lamp");
            WorkerFixtures.opensTheDraftOf(home, worker);
            home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "The lamp is fitted.");

            assertThat(home.workers().get(worker.id()).orElseThrow().doneCheck()).isEqualTo(DoneCheck.ACCEPTED);
            assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).endsWith("StatusReported", "StageChanged", "DraftRecorded");
        }

        @Test
        @DisplayName("AT-11 a branch adding a module whose parent is its own reactor's SNAPSHOT version reports done, and its SNAPSHOT dependency does not")
        @Tag("adapter")
        void doneAdmitsANewModulesParentReferenceToItsOwnReactor() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository.at(directory.resolve("upstream/harness")).write("pom.xml", REACTOR).commit("Add the reactor");
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
            DispatchOutcome dispatched = dispatch(home, "fit-lamp");
            Worker worker = dispatched.launched().worker();
            FixtureRepository worktree = FixtureRepository.at(dispatched.launched().worktree())
                    .write("lamp/pom.xml", MODULE.formatted(LAMP_DEPENDENCY.formatted("1.2.0-SNAPSHOT")))
                    .commit("HRN-3 Add the lamp module");
            WorkerFixtures.opensTheDraftOf(home, worker);

            assertThatThrownBy(() -> home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "The lamp is fitted."))
                    .isInstanceOf(Refusal.class)
                    .hasMessageEndingWith("push-bound work carries no -SNAPSHOT version, and the branch adds one at lamp/pom.xml:11.");

            worktree.write("lamp/pom.xml", MODULE.formatted(LAMP_DEPENDENCY.formatted("1.2.0"))).commit("HRN-3 Use the released lamp");
            WorkerFixtures.opensTheDraftOf(home, worker);
            home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "The lamp is fitted.");

            assertThat(home.workers().get(worker.id()).orElseThrow().doneCheck()).isEqualTo(DoneCheck.ACCEPTED);
        }

        @Test
        @DisplayName("AT-11 a worker's push of a commit adding a SNAPSHOT version is refused with the file and line")
        @Tag("adapter")
        void pushRefusesASnapshotVersion() throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository.at(directory.resolve("upstream/harness")).write("pom.xml", BUILD_FILE.formatted("")).commit("Add the build file");
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
            FixtureRepository worktree = FixtureRepository.at(dispatch(home, "fit-lamp").launched().worktree())
                    .write("pom.xml", BUILD_FILE.formatted(LAMP_DEPENDENCY.formatted("1.2.0-SNAPSHOT")))
                    .commit("HRN-3 Use the snapshot lamp");

            HookRun refused = PrePushHook.pushes(worktree, home.home().root(), "feature/HRN-3", HARNESS_REMOTE, processes);

            assertThat(refused.refused()).isTrue();
            assertThat(refused.output()).contains("pom.xml:6 in commit " + worktree.head().substring(0, 7) + ": a -SNAPSHOT version")
                    .contains("Refused: the outgoing commits carry a secret, personal material, a -SNAPSHOT version, an overlong commit subject or internal vocabulary.");
        }

        @Test
        @DisplayName("AT-11 a worker's push of a merged base that gained a SNAPSHOT version judges only the branch's own new commits")
        @Tag("adapter")
        void pushOfAMergedBaseJudgesOnlyTheBranchsOwnCommits() throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository upstream = FixtureRepository.at(directory.resolve("upstream/harness"))
                    .write("pom.xml", BUILD_FILE.formatted("")).commit("Add the build file");
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
            FixtureRepository worktree = FixtureRepository.at(dispatch(home, "fit-lamp").launched().worktree())
                    .write("lamp.txt", "A brass lamp.\n").commit("HRN-3 Describe the lamp");
            String pushedHead = worktree.head();
            upstream.write("module/pom.xml", "<project>\n  <version>2.0.0-SNAPSHOT</version>\n</project>\n").commit("Start the module");
            worktree.run("fetch", "--quiet", "origin");
            worktree.run("merge", "--quiet", "-m", "HRN-3 Merge the base", "origin/main");

            HookRun push = PrePushHook.pushesOnto(pushedHead, worktree, home.home().root(), "feature/HRN-3", HARNESS_REMOTE, processes);

            assertThat(push.refused()).as(push.output()).isFalse();
            assertThat(push.output()).contains("Clear: no secret, no personal material, no -SNAPSHOT version, no overlong commit subject and no internal vocabulary in origin/main.."
                    + worktree.head() + " excluding " + pushedHead);
        }

        @Test
        @DisplayName("AT-11 a worker's push after the SNAPSHOT rule arrived leaves the branch's commits already pushed unjudged")
        @Tag("adapter")
        void pushAfterTheRuleArrivedLeavesPushedCommitsUnjudged() throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository.at(directory.resolve("upstream/harness")).write("pom.xml", BUILD_FILE.formatted("")).commit("Add the build file");
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
            FixtureRepository worktree = FixtureRepository.at(dispatch(home, "fit-lamp").launched().worktree())
                    .write("pom.xml", BUILD_FILE.formatted(LAMP_DEPENDENCY.formatted("1.2.0-SNAPSHOT")))
                    .commit("HRN-3 Use the snapshot lamp");
            String pushedHead = worktree.head();
            worktree.write("pom.xml", BUILD_FILE.formatted(LAMP_DEPENDENCY.formatted("1.2.0"))).commit("HRN-3 Use the released lamp");

            HookRun push = PrePushHook.pushesOnto(pushedHead, worktree, home.home().root(), "feature/HRN-3", HARNESS_REMOTE, processes);

            assertThat(push.refused()).as(push.output()).isFalse();
        }
    }

    @Nested
    @DisplayName("I-12 Never discard unlanded work without the captain's word")
    class NeverDiscardUnlandedWork {

        @Test
        @DisplayName("AT-12 the landed-work test tells uncommitted, unpushed and unmerged work from squash-merged or rebuilt work")
        @Tag("adapter")
        void theLandedWorkTestRecognisesLandedAndUnlandedWork() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository upstream = FixtureRepository.at(directory.resolve("upstream/harness"));
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), WorkerFixtures.queuedShip("tune-horn", "harness", "HRN-4")));
            FixtureRepository lamp = FixtureRepository.at(dispatch(home, "fit-lamp").launched().worktree());
            FixtureRepository horn = FixtureRepository.at(dispatch(home, "tune-horn").launched().worktree());
            Workplace lampPlace = home.workerContext().of(new TaskId("fit-lamp"));
            Workplace hornPlace = home.workerContext().of(new TaskId("tune-horn"));

            lamp.write("lamp.txt", "brass\n");
            assertThat(home.landedWork().of(lampPlace).findings()).containsExactly("lamp.txt is not committed");

            lamp.commit("HRN-3 Fit the lamp");
            String unpushed = "commit " + lamp.head().substring(0, 12) + " the worker's words: \"HRN-3 Fit the lamp\" is not in origin/main";
            assertThat(home.landedWork().of(lampPlace).findings()).containsExactly(unpushed);

            upstream.run("fetch", "--quiet", lamp.root().toString(), "feature/HRN-3:feature/HRN-3");
            assertThat(home.landedWork().of(lampPlace).findings()).as("pushed but unmerged").containsExactly(unpushed);

            upstream.run("merge", "--quiet", "--squash", "feature/HRN-3");
            upstream.commit("Fit the lamp, squashed");
            LandedWork squashed = home.landedWork().of(lampPlace);
            assertThat(squashed.isLanded()).isTrue();
            assertThat(squashed.contentInTheBase()).isTrue();

            horn.write("horn.txt", "loud\n").commit("HRN-4 Tune the horn");
            upstream.run("fetch", "--quiet", horn.root().toString(), "feature/HRN-4:feature/HRN-4");
            upstream.run("cherry-pick", "feature/HRN-4");
            upstream.write("horn.txt", "quiet\n").commit("Tone the horn down");
            LandedWork rebuilt = home.landedWork().of(hornPlace);
            assertThat(rebuilt.isLanded()).as("the pipeline rebuilt the commit on a newer base").isTrue();
            assertThat(rebuilt.contentInTheBase()).isFalse();
            assertThat(rebuilt.commitsBeyondTheBase()).singleElement().extracting(BranchCommit::sameChangeInTheBase).isEqualTo(true);
        }

        @Test
        @DisplayName("AT-12 a request merged into the base lands every commit up to its merged head however the base moved, and names a commit after it")
        @Tag("adapter")
        void aMergedRequestLandsEveryCommitUpToItsMergedHead() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository upstream = FixtureRepository.at(directory.resolve("upstream/harness"));
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
            FixtureRepository lamp = FixtureRepository.at(dispatch(home, "fit-lamp").launched().worktree());
            Workplace lampPlace = home.workerContext().of(new TaskId("fit-lamp"));
            String mergedHead = lamp.write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp")
                    .write("lamp.txt", "brass\nglass\n").commit("HRN-3 Glaze the lamp").head();
            upstream.run("fetch", "--quiet", lamp.root().toString(), "feature/HRN-3:feature/HRN-3");
            upstream.run("merge", "--quiet", "--squash", "feature/HRN-3");
            String squashed = upstream.commit("Fit the lamp, squashed").head();
            upstream.write("lamp.txt", "chrome\n").commit("Chrome the lamp");
            String late = lamp.write("cap.txt", "brass\n").commit("HRN-3 Fit the cap").head();
            assertThat(home.landedWork().of(lampPlace).unlandedCommits()).as("by patch and content alone").hasSize(3);

            home.deliveries().save(Delivery.of(new TaskId("fit-lamp"), new MergeRequestView(REQUEST, MergeRequestState.MERGED, false, "feature/HRN-3",
                    "main", mergedHead, HeadChecks.PASSED, Mergeability.UNDECIDED, squashed, TestHome.START, List.of()), new BaseBranch("main"), TestHome.START));

            assertThat(home.landedWork().of(lampPlace).findings())
                    .containsExactly("commit " + late.substring(0, 12) + " the worker's words: \"HRN-3 Fit the cap\" is not in origin/main");
        }
    }

    @Nested
    @DisplayName("I-13 Work starts from the fresh origin base")
    class BaseBranchesComeFromOrigin {

        @Test
        @DisplayName("AT-13 worktree creation fetches and starts at the origin ref so a stale local ref does not leak in")
        @Tag("adapter")
        void worktreesStartAtTheFreshOriginRef() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository clone = FixtureRepository.at(home.home().root().resolve("projects/harness"));
            String staleLocalCommit = clone.write("stale.txt", "only here\n").commit("A commit only the clone's local main holds").head();
            String freshOrigin = FixtureRepository.at(directory.resolve("upstream/harness")).write("lamp.txt", "brass\n").commit("Move main on").head();
            home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));

            FixtureRepository worktree = FixtureRepository.at(dispatch(home, "fit-lamp").launched().worktree());

            assertThat(worktree.head()).isEqualTo(freshOrigin);
            assertThat(clone.run("rev-parse", "refs/remotes/origin/main").strip()).isEqualTo(freshOrigin);
            assertThat(worktree.run("rev-list", "HEAD")).doesNotContain(staleLocalCommit);
            assertThat(worktree.root().resolve("stale.txt")).doesNotExist();
        }
    }

    private static final String HARNESS_REMOTE = "https://github.com/example-owner/harness.git";
    private static final String BUILD_FILE = """
            <project>
              <version>3.1.0-SNAPSHOT</version>
              <dependencies>
            %s  </dependencies>
            </project>
            """;
    private static final String REACTOR = """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <groupId>example.harness</groupId>
              <artifactId>harness</artifactId>
              <version>3.1.0-SNAPSHOT</version>
            </project>
            """;
    private static final String MODULE = """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <parent>
                <groupId>example.harness</groupId>
                <artifactId>harness</artifactId>
                <version>3.1.0-SNAPSHOT</version>
              </parent>
              <artifactId>lamp-module</artifactId>
              <dependencies>
            %s  </dependencies>
            </project>
            """;
    private static final String LAMP_DEPENDENCY = """
                <dependency>
                  <artifactId>lamp</artifactId>
                  <version>%s</version>
                </dependency>
            """;

    private static DispatchOutcome dispatch(TestHome home, String task) {
        return home.dispatchTask().dispatch(TaskReference.parse(task),
                new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), null), CallingSession.UNNAMED, Actor.PRIMARY);
    }

    private static List<Path> everythingIn(Path directory) throws IOException {
        try (Stream<Path> entries = Files.walk(directory)) {
            return entries.filter(entry -> !Files.isSymbolicLink(entry)).toList();
        }
    }

    private static Map<Path, String> filesOf(Path checkout) throws IOException {
        try (Stream<Path> files = Files.walk(checkout)) {
            Map<Path, String> contents = new TreeMap<>();
            for (Path file : files.filter(Files::isRegularFile).filter(file -> !checkout.relativize(file).startsWith(".git")).toList()) {
                contents.put(checkout.relativize(file), Files.readString(file));
            }
            contents.put(Path.of(".git/index"), HexFormat.of().formatHex(Files.readAllBytes(checkout.resolve(".git/index"))));
            return contents;
        }
    }

    private static HookAnswer guarded(TestHome home, DispatchOutcome.Launched launched, String command) {
        return home.guardToolCall().checkForWorker(launched.worker().id(), new ToolCall("Bash", command, null, launched.worktree()));
    }

    private static void assertRefusedBeforeGitRuns(HookAnswer answer, String reason) {
        assertThat(answer.verdict()).isEqualTo(HookAnswer.Verdict.DENY_THE_TOOL);
        assertThat(answer.reason()).contains("skips the commit-msg hook", reason);
    }

    private static String credentialAnsweredIn(Path worktree) throws IOException, InterruptedException {
        ProcessBuilder fill = new ProcessBuilder("git", "credential", "fill").directory(worktree.toFile()).redirectErrorStream(true);
        fill.environment().keySet().removeIf(variable -> variable.startsWith("GIT_CONFIG_"));
        Process credential = fill.start();
        credential.getOutputStream().write("protocol=https\nhost=forge.example.org\n\n".getBytes(StandardCharsets.UTF_8));
        credential.getOutputStream().close();
        String answer = new String(credential.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        credential.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS);
        return answer;
    }

    private static String resource(String name) throws IOException {
        try (InputStream content = WorkIsolationAndGitHygieneTest.class.getClassLoader().getResourceAsStream(name)) {
            return new String(content.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
