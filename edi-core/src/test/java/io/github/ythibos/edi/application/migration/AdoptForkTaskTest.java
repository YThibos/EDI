package io.github.ythibos.edi.application.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.application.port.WorkerRuntime.Launch;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.RecordedEvent;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.testing.ExampleHome;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.OnAnotherFileSystem;
import io.github.ythibos.edi.testing.TestHome;

@Tag("adapter")
class AdoptForkTaskTest {

    private static final Path OLD_HOME_FIXTURE = Path.of("src/test/resources/fork-home");
    private static final String REGISTRY = """
            projects:
              - name: lighthouse
                validation: edi
                tracker: { kind: edi, projectKey: LHT }
                base: main
            """;

    private static final TaskId LANTERN = new TaskId("lantern-rework");
    private static final BranchName LANTERN_BRANCH = BranchName.parse("feature/LHT-3");
    private static final String UNCOMMITTED = " M lamps/tall.txt\n?? alone.txt\n";

    @TempDir
    private Path directory;

    @Test
    void takesOverOnlyOpenWorkOnTheProjectsEdiKeeps() throws IOException {
        Path oldHome = copyOfTheOldHome();
        AdoptForkTask adoption = TestHome.in(directory.resolve("edi-home")).registering(REGISTRY).adoptForkTask();
        Path copy = directory.resolve("pool/1/lighthouse");

        assertThatThrownBy(() -> adoption.adopt(new TaskId("flag-pole"), oldHome, BranchName.parse("feature/LHT-1"), copy, null, Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessage("flag-pole is done in the old home, and only open work is taken over.");
        assertThatThrownBy(() -> adoption.adopt(new TaskId("old-harness-polish"), oldHome, BranchName.parse("feature/LHT-2"), copy, null,
                Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining("improves the old harness itself");
        assertThatThrownBy(() -> adoption.adopt(new TaskId("ferry-timetable"), oldHome, BranchName.parse("feature/EDI-8"), copy, null, Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessage("ferry-timetable books its work on EDI-7, but feature/EDI-8 carries EDI-8.");
        assertThatThrownBy(() -> adoption.adopt(new TaskId("relay-mast"), oldHome, BranchName.parse("feature/LHT-3"), copy, null, Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining("is not a task I import from " + oldHome + ": it is not imported");
        assertThatThrownBy(() -> adoption.adopt(new TaskId("harbour-wall"), oldHome, BranchName.parse("chore/LHT-4"), copy, null, Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessage("harbour is not a registered project; add it to the project registry first.");
    }

    @Test
    void refusesASessionWithoutATranscriptAndStartsAFreshSessionWithoutOne() throws IOException {
        Path oldHome = copyOfTheOldHome();
        TestHome home = TestHome.in(directory.resolve("edi-home")).registering(REGISTRY)
                .writing("config/dispatch-rules.json", ExampleHome.file("config/dispatch-rules.json"));
        FixtureRepository upstream = FixtureRepository.initialise(Files.createDirectories(directory.resolve("upstream/lighthouse")))
                .write("README.md", "lamp\n").commit("Start");
        upstream.clonedInto(home.home().root().resolve("projects/lighthouse"));
        Path oldCopy = directory.resolve("pool/1/lighthouse");
        upstream.clonedInto(oldHome.resolve("projects/lighthouse")).run("worktree", "add", "--quiet", "-b", "feature/LHT-3", oldCopy.toString());
        TaskId lantern = new TaskId("lantern-rework");
        BranchName branch = BranchName.parse("feature/LHT-3");

        assertThatThrownBy(() -> home.adoptForkTask().adopt(lantern, oldHome, branch, oldCopy, UUID.randomUUID(), Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining("adopt without --session to start the next worker afresh");
        assertThat(home.tasks().ids()).isEmpty();

        assertThat(home.adoptForkTask().adopt(lantern, oldHome, branch, oldCopy, null, Actor.PRIMARY).resumesASession()).isFalse();
        home.dispatchTask().dispatch(new TaskReference.ById(lantern), new DispatchRequest(CategoryId.IMPLEMENTATION, "Carry on.", List.of(), null,
                false), CallingSession.UNNAMED, Actor.PRIMARY);

        Launch launch = home.runtime().launches().getLast();
        assertThat(launch.kind()).isEqualTo(LaunchKind.DISPATCH);
        assertThat(launch.worktree()).isEqualTo(home.workersRoot().copyOf(home.tasks().get(lantern).intake().projects().getFirst(), lantern));
    }

    @Test
    void keysATaskTheMigrationImportedUnkeyedOnTheAdoptedBranch() throws IOException {
        Path oldHome = copyOfTheOldHome();
        TestHome home = TestHome.in(directory.resolve("edi-home")).registering(REGISTRY)
                .writing("config/dispatch-rules.json", ExampleHome.file("config/dispatch-rules.json"));
        FixtureRepository upstream = FixtureRepository.initialise(Files.createDirectories(directory.resolve("upstream/lighthouse")))
                .write("README.md", "lamp\n").commit("Start");
        upstream.clonedInto(home.home().root().resolve("projects/lighthouse"));
        Path oldCopy = directory.resolve("pool/1/lighthouse");
        upstream.clonedInto(oldHome.resolve("projects/lighthouse")).run("worktree", "add", "--quiet", "-b", "feature/LHT-3", oldCopy.toString());
        TaskId lantern = new TaskId("lantern-rework");
        home.migrateFirstofficer().run(oldHome, true, Actor.PRIMARY);
        assertThat(home.tasks().get(lantern).intake().workKey()).isNull();

        assertThatThrownBy(() -> home.adoptForkTask().adopt(lantern, oldHome, BranchName.parse("feature/LHT-9"), oldCopy, null, Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining("has feature/LHT-3 checked out, not feature/LHT-9");
        home.adoptForkTask().adopt(lantern, oldHome, BranchName.parse("feature/LHT-3"), oldCopy, null, Actor.PRIMARY);

        assertThat(home.tasks().get(lantern).intake().workKey()).isEqualTo(WorkKey.parse("LHT-3"));
        assertThat(home.events().timelineOf(lantern)).extracting(RecordedEvent::type).containsExactly("TaskImported", "TaskKeyed", "TaskAdopted");
        assertThatThrownBy(() -> home.adoptForkTask().adopt(lantern, oldHome, BranchName.parse("feature/LHT-9"), oldCopy, null, Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessage("lantern-rework books its work on LHT-3, but feature/LHT-9 carries LHT-9.");
    }

    @Test
    void takesOverACopyOnAnotherFileSystemWholeOrLeavesItAsItWas(@TempDir(factory = OnAnotherFileSystem.class) Path elsewhere) throws IOException {
        assumeTrue(OnAnotherFileSystem.holds(elsewhere, directory), "this machine offers the tests no second file system");

        takesOverWholeOrNotAtAll(elsewhere.resolve("lighthouse"), "lamps", "---------");
    }

    @Test
    void takesOverACopyOnTheSameFileSystemWholeOrLeavesItAsItWas() throws IOException {
        takesOverWholeOrNotAtAll(directory.resolve("pool/lighthouse"), "lamps", "r-xr-xr-x");
    }

    @Test
    void takesOverACopyWhoseOldPlaceItCannotDeleteAndSaysSo() throws IOException {
        Path oldHome = copyOfTheOldHome();
        TestHome home = TestHome.in(directory.resolve("edi-home")).registering(REGISTRY);
        Path oldCopy = directory.resolve("pool/lighthouse");
        oldCopyWithUncommittedWork(home, oldHome, oldCopy);
        Files.setPosixFilePermissions(oldCopy.getParent(), PosixFilePermissions.fromString("r-xr-xr-x"));

        AdoptedTask adopted = home.adoptForkTask().adopt(LANTERN, oldHome, LANTERN_BRANCH, oldCopy, null, Actor.PRIMARY);
        Files.setPosixFilePermissions(oldCopy.getParent(), PosixFilePermissions.fromString("rwxr-xr-x"));

        assertThat(adopted.leavesTheOldCopy()).isTrue();
        assertThat(adopted.copy().resolve("lamps/tall.txt")).hasContent("taller");

        Files.delete(oldCopy);
        assertThat(home.adoptForkTask().adopt(LANTERN, oldHome, LANTERN_BRANCH, oldCopy, null, Actor.PRIMARY).leavesTheOldCopy()).isFalse();
    }

    @Test
    void refusesAnotherDirectoryAsTheOldCopyOfATaskItAlreadyTookOver() throws IOException {
        Path oldHome = copyOfTheOldHome();
        TestHome home = TestHome.in(directory.resolve("edi-home")).registering(REGISTRY);
        Path oldCopy = directory.resolve("pool/lighthouse");
        oldCopyWithUncommittedWork(home, oldHome, oldCopy);
        home.adoptForkTask().adopt(LANTERN, oldHome, LANTERN_BRANCH, oldCopy, null, Actor.PRIMARY);

        assertThatThrownBy(() -> home.adoptForkTask().adopt(LANTERN, oldHome, LANTERN_BRANCH, oldCopy.getParent(), null, Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining(oldCopy.getParent() + " is not a git copy");
    }

    @Test
    void refusesADirectoryInsideTheOldCopyOrALinkToItAndLeavesTheCopyWhole() throws IOException {
        Path oldHome = copyOfTheOldHome();
        TestHome home = TestHome.in(directory.resolve("edi-home")).registering(REGISTRY);
        Path oldCopy = directory.resolve("pool/lighthouse");
        oldCopyWithUncommittedWork(home, oldHome, oldCopy);
        Path link = Files.createSymbolicLink(directory.resolve("link"), oldCopy);

        assertThat(List.of(oldCopy.resolve("lamps"), link)).allSatisfy(named ->
                assertThatThrownBy(() -> home.adoptForkTask().adopt(LANTERN, oldHome, LANTERN_BRANCH, named, null, Actor.PRIMARY))
                        .isInstanceOf(Refusal.class).hasMessage(named + " is not the copy's own path; name " + oldCopy + " instead."));

        assertThat(FixtureRepository.at(oldCopy).run("status", "--porcelain")).isEqualTo(UNCOMMITTED);
    }

    @Test
    void canTryAgainAfterAnOldCopyItCouldNotList() throws IOException {
        takesOverWholeOrNotAtAll(directory.resolve("pool/lighthouse"), "", "-wx--x--x");
    }

    private void takesOverWholeOrNotAtAll(Path oldCopy, String stopping, String permissions) throws IOException {
        Path oldHome = copyOfTheOldHome();
        TestHome home = TestHome.in(directory.resolve("edi-home")).registering(REGISTRY);
        oldCopyWithUncommittedWork(home, oldHome, oldCopy);
        Files.setPosixFilePermissions(oldCopy.resolve(stopping), PosixFilePermissions.fromString(permissions));

        assertThatThrownBy(() -> home.adoptForkTask().adopt(LANTERN, oldHome, LANTERN_BRANCH, oldCopy, null, Actor.PRIMARY))
                .isInstanceOf(UncheckedIOException.class);
        Files.setPosixFilePermissions(oldCopy.resolve(stopping), PosixFilePermissions.fromString("rwxr-xr-x"));
        assertThat(FixtureRepository.at(oldCopy).run("status", "--porcelain")).isEqualTo(UNCOMMITTED);

        AdoptedTask adopted = home.adoptForkTask().adopt(LANTERN, oldHome, LANTERN_BRANCH, oldCopy, null, Actor.PRIMARY);

        assertThat(adopted.leavesTheOldCopy()).isFalse();
        assertThat(oldCopy).doesNotExist();
        assertThat(FixtureRepository.at(adopted.copy()).run("status", "--porcelain")).isEqualTo(UNCOMMITTED);
    }

    private void oldCopyWithUncommittedWork(TestHome home, Path oldHome, Path oldCopy) throws IOException {
        FixtureRepository upstream = FixtureRepository.initialise(Files.createDirectories(directory.resolve("upstream/lighthouse")))
                .write("README.md", "lamp\n").write("lamps/tall.txt", "tall\n").write("zones/north.txt", "north\n").commit("Start");
        upstream.clonedInto(home.home().root().resolve("projects/lighthouse"));
        upstream.clonedInto(oldHome.resolve("projects/lighthouse")).run("worktree", "add", "--quiet", "-b", LANTERN_BRANCH.toString(), oldCopy.toString());
        FixtureRepository.at(oldCopy).write("lamps/tall.txt", "taller\n").write("alone.txt", "unsaved\n");
    }

    private Path copyOfTheOldHome() throws IOException {
        Path copy = directory.resolve("old-home");
        try (Stream<Path> files = Files.walk(OLD_HOME_FIXTURE)) {
            for (Path file : files.toList()) {
                Path target = copy.resolve(OLD_HOME_FIXTURE.relativize(file).toString());
                if (Files.isDirectory(file)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(file, target);
                }
            }
        }
        return copy;
    }
}
