package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.CheckOnTheHead;
import io.github.ythibos.edi.domain.delivery.FailedCheckLog;
import io.github.ythibos.edi.domain.delivery.FailedChecks;
import io.github.ythibos.edi.domain.delivery.Issue;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ReadTheForgeTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final BaseBranch MAIN = new BaseBranch("main");
    private static final FailedCheckLog FAILED_BUILD = new FailedCheckLog(
            new CheckOnTheHead("CI / build", "failure", "https://github.com/example-owner/harness/actions/runs/11/job/12"), "The lamp does not light.");

    @TempDir
    private Path directory;

    private TestHome home;
    private RegisteredForge harness;

    @BeforeEach
    void dispatchAShip() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        harness = home.registry().entryOf(new ProjectName("harness")).requireForge();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
    }

    @Test
    void readsAnIssueOfTheTasksProject() {
        Issue issue = new Issue(3, "https://github.com/example-owner/harness/issues/3", "open", "keeper", List.of("backlog"), "HRN-3 Fit the lamp",
                "Brass.", List.of());
        home.forge().shows(issue);

        assertThat(home.readTheForge().issueFor(LAMP, 3)).isEqualTo(issue);
    }

    @Test
    void readsAMergeRequestOfTheTasksProject() {
        MergeRequestView horn = home.forge().opensADraft(harness, BranchName.parse("feature/HRN-4"), MAIN, "1111");
        home.forge().describes(horn.address(), new RequestText("HRN-4 Fit the horn", "Brass as well."));

        assertThat(home.readTheForge().mergeRequestFor(LAMP, horn.address().number())).satisfies(reading -> {
            assertThat(reading.request()).isEqualTo(horn);
            assertThat(reading.text().title()).isEqualTo("HRN-4 Fit the horn");
        });
    }

    @Test
    void readsTheFailedLogOfTheTasksOwnRequestAndOfNoOther() {
        MergeRequestView horn = home.forge().opensADraft(harness, BranchName.parse("feature/HRN-4"), MAIN, "1111");
        home.forge().failsOn(horn.address(), FAILED_BUILD);
        MergeRequestView lamp = home.forge().opensADraft(harness, BranchName.parse("feature/HRN-3"), MAIN, "2222");

        assertThat(home.readTheForge().failedChecksOnTheRequestOf(LAMP)).isEqualTo(new FailedChecks(lamp.address(), "2222", List.of()));

        home.forge().failsOn(lamp.address(), FAILED_BUILD);
        assertThat(home.readTheForge().failedChecksOnTheRequestOf(LAMP)).isEqualTo(new FailedChecks(lamp.address(), "2222", List.of(FAILED_BUILD)));
    }

    @Test
    void refusesTheFailedLogOfATaskWithoutAnOpenRequest() {
        assertThatThrownBy(() -> home.readTheForge().failedChecksOnTheRequestOf(LAMP)).isInstanceOf(Refusal.class)
                .hasMessage("fit-lamp has no open merge request from feature/HRN-3, so there is no failed log to read.");
    }

    @Test
    void refusesEveryReadOfAProjectThatRegistersNoForge() throws IOException {
        WorkerFixtures.harnessWithoutAForge(home);

        assertThatThrownBy(() -> home.readTheForge().issueFor(LAMP, 3)).isInstanceOf(Refusal.class)
                .hasMessageStartingWith("harness registers no forge");
    }
}
