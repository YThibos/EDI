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
                tracker: { kind: edi, projectKey: LHT }
                base: main
            """;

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
        Path oldHome = copyOfTheOldHome();
        TestHome home = TestHome.in(directory.resolve("edi-home")).registering(REGISTRY);
        FixtureRepository upstream = FixtureRepository.initialise(Files.createDirectories(directory.resolve("upstream/lighthouse")))
                .write("README.md", "lamp\n").write("lamps/tall.txt", "tall\n").commit("Start");
        upstream.clonedInto(home.home().root().resolve("projects/lighthouse"));
        Path oldCopy = elsewhere.resolve("lighthouse");
        upstream.clonedInto(oldHome.resolve("projects/lighthouse")).run("worktree", "add", "--quiet", "-b", "feature/LHT-3", oldCopy.toString());
        Files.writeString(oldCopy.resolve("lamps/tall.txt"), "taller\n");
        Path unreadable = Files.writeString(oldCopy.resolve("lamps/unreadable.txt"), "unsaved\n");
        Files.setPosixFilePermissions(unreadable, PosixFilePermissions.fromString("---------"));
        TaskId lantern = new TaskId("lantern-rework");
        BranchName branch = BranchName.parse("feature/LHT-3");

        assertThatThrownBy(() -> home.adoptForkTask().adopt(lantern, oldHome, branch, oldCopy, null, Actor.PRIMARY)).isInstanceOf(UncheckedIOException.class);
        assertThat(oldCopy.resolve("README.md")).hasContent("lamp");
        assertThat(oldCopy.resolve("lamps/tall.txt")).hasContent("taller");

        Files.setPosixFilePermissions(unreadable, PosixFilePermissions.fromString("rw-------"));
        Path copy = home.adoptForkTask().adopt(lantern, oldHome, branch, oldCopy, null, Actor.PRIMARY).copy();

        assertThat(oldCopy).doesNotExist();
        assertThat(copy.resolve("lamps/tall.txt")).hasContent("taller");
        assertThat(FixtureRepository.at(copy).run("status", "--porcelain")).isEqualTo(" M lamps/tall.txt\n?? lamps/unreadable.txt\n");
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
