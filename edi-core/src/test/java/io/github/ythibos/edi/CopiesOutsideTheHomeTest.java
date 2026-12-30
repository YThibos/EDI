package io.github.ythibos.edi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.diagnostics.FailureAnalysis;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.testing.Stages;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class CopiesOutsideTheHomeTest {

    @TempDir
    private Path directory;

    private EdiHome home;
    private WorkersRoot workersRoot;

    @BeforeEach
    void keepTwoOpenTasksAndAClosedOne() throws IOException {
        TestHome testHome = TestHome.in(directory).storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"),
                WorkerFixtures.queuedShip("tune-horn", "harness", "HRN-4"),
                Stages.retired(WorkerFixtures.queuedShip("paint-hull", "harness", "HRN-5"), TestHome.START)));
        home = testHome.home();
        workersRoot = testHome.workersRoot();
    }

    @Test
    void refusesTheStartWhileAnOpenTaskHasACopyInTheHomeAndNamesEachOne() throws IOException {
        Path lamp = Files.createDirectories(home.keptWorktrees().resolve("harness/fit-lamp"));
        Path horn = Files.createDirectories(home.keptWorktrees().resolve("harness/tune-horn"));
        Files.createDirectories(home.keptWorktrees().resolve("harness/paint-hull"));

        assertThatThrownBy(this::start).isInstanceOf(Refusal.class)
                .hasMessage("This build keeps isolated copies in " + workersRoot.copies() + ", and these open tasks still have a copy in another place: fit-lamp in "
                        + lamp + "; tune-horn in " + horn
                        + ". Finish each task and clean it up, or drop it, with the build that made its copy, then update again.");
        assertThat(StartCheck.refusalOf(home, workersRoot.directory().toString())).hasValueSatisfying(refusal -> assertThat(refusal).contains("fit-lamp in " + lamp));
    }

    @Test
    void startsWhenOnlyClosedTasksLeftACopyInTheHome() throws IOException {
        Files.createDirectories(home.keptWorktrees().resolve("harness/paint-hull"));

        assertThatCode(this::start).doesNotThrowAnyException();
        assertThat(StartCheck.refusalOf(home, workersRoot.directory().toString())).isEmpty();
    }

    @Test
    void refusesTheStartWhenThePlaceMovedAndAnOpenTasksCopyStayedInTheFormerOne() throws IOException {
        start();
        Path lamp = Files.createDirectories(workersRoot.copies().resolve("harness/fit-lamp"));
        WorkersRoot elsewhere = new WorkersRoot(home, new MachineProfile(home), directory.resolve("elsewhere").toString());

        assertThatThrownBy(() -> new CopiesOutsideTheHome(home, elsewhere)).isInstanceOf(Refusal.class).hasMessageContaining("fit-lamp in " + lamp);
        assertThat(directory.resolve("elsewhere")).doesNotExist();
    }

    @Test
    void refusesAPlaceTheMachineProfileNamesThatIsNotThere() throws IOException {
        Path named = directory.resolve("var/edi-work");
        Files.writeString(Files.createDirectories(home.root().resolve("config")).resolve("machine.yaml"), "workers:\n  directory: " + named + "\n");
        String refusal = "The isolated copies and task directories belong in " + named + ", and no such directory exists;"
                + " run ops/install.sh in a terminal and confirm its root steps, or name another directory under workers.directory in the machine profile.";

        assertThat(StartCheck.refusalOf(home, "")).contains(refusal);
        assertThatThrownBy(() -> new CopiesOutsideTheHome(home, new WorkersRoot(home, new MachineProfile(home)))).isInstanceOf(Refusal.class).hasMessage(refusal);
    }

    @Test
    void checksTheStartWithoutMakingOrMovingAnything() throws IOException {
        EdiHome fresh = new EdiHome(directory.resolve("fresh"));
        Files.createDirectories(fresh.taskDirectories().resolve("fit-lamp"));

        assertThat(StartCheck.refusalOf(fresh, "")).isEmpty();

        assertThat(directory.resolve("fresh-work")).doesNotExist();
        assertThat(Files.isSymbolicLink(fresh.taskDirectories())).isFalse();
    }

    @Test
    void refusesTheUpdateWhileTheRegistryNamesAValidationOtherThanEdis() throws IOException {
        Files.createDirectories(home.projectRegistry().getParent());
        Files.writeString(home.projectRegistry(), "projects:\n  - name: harness\n    validation: shadow\n");

        assertThat(StartCheck.refusalOf(home, workersRoot.directory().toString())).contains(
                "harness names validation: shadow in the project registry, and every project is validated by edi validate; change that line to validation: edi.");
    }

    @Test
    void refusesTheUpdateWhileARegistryEntryNamesNoValidation() throws IOException {
        Files.createDirectories(home.projectRegistry().getParent());
        Files.writeString(home.projectRegistry(), "projects:\n  - name: harness\n");

        assertThat(StartCheck.refusalOf(home, workersRoot.directory().toString())).contains(
                "harness names no validation in the project registry, and every project is validated by edi validate; add the line validation: edi"
                        + " to its entry.");
    }

    @Test
    void leavesARegistryItCannotReadToTheCore() throws IOException {
        Files.createDirectories(home.projectRegistry().getParent());
        Files.writeString(home.projectRegistry(), "projects: [unclosed\n");

        assertThat(StartCheck.refusalOf(home, workersRoot.directory().toString())).isEmpty();
    }

    @Test
    void isAskedForByItsOneWord() {
        assertThat(StartCheck.isAskedForBy("check-start")).isTrue();
        assertThat(StartCheck.isAskedForBy()).isFalse();
        assertThat(StartCheck.isAskedForBy("--server.port=0")).isFalse();
    }

    @Test
    void tellsARefusedStartInOneSentenceOfItsOwn() {
        FailureAnalysis analysis = new RefusedStartAnalyzer().analyze(new IllegalStateException("bean", new Refusal(Rule.ISOLATED_COPY, "Two copies are left.")));

        assertThat(analysis.getDescription()).isEqualTo("EDI core does not start. Two copies are left.");
    }

    private void start() {
        new CopiesOutsideTheHome(home, workersRoot);
    }
}
