package io.github.ythibos.edi.application.update;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.FileSystemUtils;

import io.github.ythibos.edi.application.fleet.AskWaiting;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.MetFact;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.update.UpdateWorth;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep;

@Tag("adapter")
class UpdateWorthTest {

    private static final TaskId LANTERN = new TaskId("fit-lantern");
    private static final TaskId BUOY = new TaskId("paint-buoy");
    private static final TaskId HANG_BELL = new TaskId("hang-bell");
    private static final TaskId RING_BELL = new TaskId("ring-bell");
    private static final TaskId GARDEN = new TaskId("water-garden");
    private static final String HEADLINE = "An update is worth it: 2 changes wait";

    @TempDir
    private Path directory;

    private TestHome home;
    private FixtureRepository checkout;
    private String base;
    private String lantern;
    private String buoy;

    @BeforeEach
    void mergeThreeChangesOnTheCheckout() throws IOException {
        home = TestHome.in(directory);
        checkout = FixtureRepository.initialise(Files.createDirectories(home.checkout()));
        base = commit("base.txt", "EDI-1 The base");
        lantern = commit("lantern.txt", "EDI-2 Fit the lantern");
        buoy = commit("buoy.txt", "EDI-3 Paint the buoy");
        String garden = commit("garden.txt", "GRD-1 Water the garden");
        merged(LANTERN, "EDI", "Fit the lantern", lantern, 1);
        merged(BUOY, "EDI", "Paint the buoy", buoy, 2);
        merged(GARDEN, "garden", "Water the garden", garden, 3);
    }

    @Test
    void countsTheMergedChangesOfEdiTheInstalledBuildLacks() throws IOException {
        install(base);

        UpdateWorth update = home.updateWorthQuery().update();

        assertThat(update.isWorthIt()).isTrue();
        assertThat(update.titles()).containsExactly("Fit the lantern", "Paint the buoy");
    }

    @Test
    void listsOnlyTheChangesAfterTheInstalledBuild() throws IOException {
        install(lantern);

        assertThat(home.updateWorthQuery().update().titles()).containsExactly("Paint the buoy");
    }

    @Test
    void goesOnceTheInstalledBuildHoldsEveryChange() throws IOException {
        install(buoy);

        assertThat(home.updateWorthQuery().update().isWorthIt()).isFalse();
    }

    @Test
    void countsAChangeTheCheckoutHasNotFetchedYet() throws IOException {
        install(buoy);
        merged(new TaskId("tune-horn"), "EDI", "Tune the horn", "f".repeat(40), 4);

        assertThat(home.updateWorthQuery().update().titles()).containsExactly("Tune the horn");
    }

    @Test
    void saysNothingWhenNoBuildIsRecorded() {
        assertThat(home.updateWorthQuery().update()).isEqualTo(UpdateWorth.nothing());
    }

    @Test
    void saysNothingWhenTheCheckoutDoesNotKnowTheRecordedBuild() throws IOException {
        install("a".repeat(40));

        assertThat(home.updateWorthQuery().update()).isEqualTo(UpdateWorth.nothing());
    }

    @Test
    void keepsTheUpdateOutOfTheCountOfWhatWaitsOnTheCaptain() throws IOException {
        install(base);

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.update().count()).isEqualTo(2);
        assertThat(fleet.waiting().count()).isZero();
        assertThat(fleet.isQuiet()).isTrue();
    }

    @Test
    void holdsBackTheLooksAtEdiUntilTheInstalledBuildHoldsTheChange() throws IOException {
        listed(LANTERN, StepKind.LOOK, "signed in", "Open the lantern page and see its lamp.");
        listed(BUOY, StepKind.LOOK, "looks", "See the buoy shine in the harbour.");
        listed(GARDEN, StepKind.LOOK, "looks", "See the garden bloom.");
        install(lantern);

        FleetSnapshot beforeTheUpdate = home.fleetSnapshot().snapshot();
        install(buoy);
        FleetSnapshot afterTheUpdate = home.fleetSnapshot().snapshot();

        assertThat(beforeTheUpdate.waiting().mergedDeliveries()).extracting(waiting -> waiting.task().id()).containsExactly(LANTERN, GARDEN);
        assertThat(afterTheUpdate.waiting().mergedDeliveries()).extracting(waiting -> waiting.task().id()).containsExactly(LANTERN, BUOY, GARDEN);
        assertThat(afterTheUpdate.update().isWorthIt()).isFalse();
    }

    @Test
    void showsAWordAtEdiBeforeTheBuildHoldsItsChange() throws IOException {
        listed(BUOY, StepKind.WORD, "server", "Make the folder for the tide files on the test server.");
        install(lantern);

        assertThat(asksOnTheList()).extracting(asking -> asking.task().id()).containsExactly(BUOY);
    }

    @Test
    void holdsBackOnlyTheLooksOfADeliveryThatAlsoAsksForTheCaptainsWord() throws IOException {
        listed(BUOY, step(StepKind.LOOK, "looks", "See the buoy shine in the harbour."),
                step(StepKind.WORD, "server", "Make the folder for the tide files on the test server."));
        install(lantern);

        assertThat(home.fleetSnapshot().snapshot().waiting().mergedDeliveries()).isEmpty();
        assertThat(asksOnTheList()).extracting(asking -> asking.ask().step().number()).containsExactly(2);
    }

    @Test
    void neverClosesAHeldBackLookWithTheTickOfItsBoxAndShowsItOnceTheBuildHoldsTheChange() throws IOException {
        listed(BUOY, step(StepKind.LOOK, "looks", "See the buoy shine in the harbour."),
                step(StepKind.DO, null, "Make the folder for the tide files on the test server."));
        install(lantern);

        home.stepsAfterLanding().closeEveryOpenStep(BUOY, "I made the folder", Actor.CAPTAIN);
        install(buoy);

        assertThat(home.stepsAfterLanding().openForTheCaptainOf(BUOY)).extracting(open -> open.written().kind()).containsExactly(StepKind.LOOK);
    }

    @Test
    void leavesAHeldBackLookOutOfWhatTheMergeTellsThePrimaryToPutBeforeTheCaptain() throws IOException {
        listed(BUOY, StepKind.LOOK, "looks", "See the buoy shine in the harbour.");
        install(lantern);

        assertThat(home.stepsAfterLanding().openForTheCaptainOf(BUOY)).isEmpty();
    }

    @Test
    void stillCountsAHeldBackLookTowardTheLooksOfItsTicketAtAWorkersDone() throws IOException {
        mergedForProjects(HANG_BELL, List.of(ProjectName.EDI), "EDI-12", "Hang the bell", buoy, 5);
        mergedForProjects(RING_BELL, List.of(ProjectName.EDI), "EDI-12", "Ring the bell", lantern, 6);
        listed(HANG_BELL, StepKind.LOOK, "looks", "See the bell hang in the harbour.");
        install(lantern);

        assertThat(home.stepsAfterLanding().openForTheCaptainOf(HANG_BELL)).isEmpty();
        assertThat(home.stepsAfterLanding().openStopsBeside(RING_BELL)).extracting(StepAfterLanding::task)
                .containsExactly(HANG_BELL);
    }

    @Test
    void holdsBackWhatWasJudgedAndShowsNoLineWhenGitFailsOnALaterChange() throws IOException {
        listed(BUOY, StepKind.LOOK, "looks", "See the buoy shine in the harbour.");
        install(lantern);
        assertThat(home.fleetSnapshot().snapshot().waiting().mergedDeliveries()).isEmpty();
        merged(new TaskId("tune-horn"), "EDI", "Tune the horn", "f".repeat(40), 4);
        listed(new TaskId("tune-horn"), StepKind.LOOK, "looks", "Hear the horn sound in the harbour.");
        FileSystemUtils.deleteRecursively(home.checkout());

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.update()).isEqualTo(UpdateWorth.nothing());
        assertThat(fleet.waiting().mergedDeliveries()).extracting(waiting -> waiting.task().id()).containsExactly(new TaskId("tune-horn"));
        assertThat(home.stepsAfterLanding().openForTheCaptainOf(BUOY)).isEmpty();
    }

    @Test
    void ticksOnlyTheShownWordOfABoxWhileTheInstalledBuildCannotBeReadAfterItWasJudged() throws IOException {
        listed(BUOY, step(StepKind.LOOK, "looks", "See the buoy shine in the harbour."),
                step(StepKind.DO, null, "Make the folder for the tide files on the test server."));
        install(lantern);
        assertThat(home.fleetSnapshot().snapshot().waiting().mergedDeliveries()).hasSize(1);
        FileSystemUtils.deleteRecursively(home.checkout());

        home.stepsAfterLanding().closeEveryOpenStep(BUOY, "Done", Actor.CAPTAIN);

        assertThat(home.stepsAfterLanding().open()).extracting(open -> open.written().kind()).containsExactly(StepKind.LOOK);
    }

    @Test
    void refusesTheTickOfATicketBoxWhileNothingWasJudgedAndTheInstalledBuildCannotBeRead() throws IOException {
        aTicketOfTwoBellsWhoseLookIsNotInstalled();
        FileSystemUtils.deleteRecursively(home.checkout());

        assertThatThrownBy(() -> home.stepsAfterLanding().closeEveryOpenStepOfTheTicket(WorkKey.parse("EDI-12"), "Done", Actor.CAPTAIN))
                .isInstanceOf(Refusal.class).hasMessageContaining("cannot be read");
        assertThat(home.stepsAfterLanding().open()).hasSize(2);
    }

    @Test
    void ticksABoxOfAnotherProjectWhileTheInstalledBuildCannotBeRead() throws IOException {
        listed(GARDEN, StepKind.LOOK, "looks", "See the garden bloom.");
        install(lantern);
        FileSystemUtils.deleteRecursively(home.checkout());

        home.stepsAfterLanding().closeEveryOpenStep(GARDEN, "Done", Actor.CAPTAIN);

        assertThat(home.stepsAfterLanding().open()).isEmpty();
    }

    @Test
    void neverClosesAHeldBackLookWithTheTickOfItsTicket() throws IOException {
        aTicketOfTwoBellsWhoseLookIsNotInstalled();

        home.stepsAfterLanding().closeEveryOpenStepOfTheTicket(WorkKey.parse("EDI-12"), "I made the folder", Actor.CAPTAIN);
        install(buoy);

        assertThat(home.stepsAfterLanding().openForTheCaptainOf(HANG_BELL)).extracting(open -> open.written().kind()).containsExactly(StepKind.LOOK);
        assertThat(home.stepsAfterLanding().openForTheCaptainOf(RING_BELL)).isEmpty();
    }

    @Test
    void leavesAHeldBackLookOutOfTheTicketWaitingOnTheCaptain() throws IOException {
        aTicketOfTwoBellsWhoseLookIsNotInstalled();

        assertThat(home.stepsAfterLanding().ticketWaitingOnTheCaptainWith(RING_BELL)).hasValueSatisfying(steps -> assertThat(steps.open())
                .extracting(open -> open.written().kind()).containsExactly(StepKind.DO));
    }

    @Test
    void countsNoChangeOfAnotherProjectThatOnlyNamesEdi() throws IOException {
        install(base);
        mergedForProjects(new TaskId("tune-horn"), List.of(new ProjectName("garden"), ProjectName.EDI), "EDI-14", "Tune the horn", lantern, 4);

        assertThat(home.updateWorthQuery().update().titles()).doesNotContain("Tune the horn");
    }

    @Test
    void saysNothingAndBreaksNothingWhenGitCannotRunInTheCheckout() throws IOException {
        install(base);
        FileSystemUtils.deleteRecursively(home.checkout());

        assertThat(home.fleetSnapshot().snapshot().update()).isEqualTo(UpdateWorth.nothing());
    }

    @Test
    void carriesTheSameLineOnTheConsoleAndInTheSessionStartDigest() throws IOException {
        install(base);
        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        ConsoleSitrep console = PresenterFixtures.sitrepConsolePresenter().present(fleet, TestHome.START, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT,
                Presence.presentSince(TestHome.START), SpeechState.off(TestHome.START), _ -> Map.of(), _ -> Map.of());
        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));

        assertThat(console.update().headline()).isEqualTo(HEADLINE);
        assertThat(console.update().titles()).containsExactly("Fit the lantern", "Paint the buoy");
        assertThat(digest).contains(HEADLINE + "\n  Fit the lantern\n  Paint the buoy\n");
    }

    @Test
    void leavesTheLineOutOfTheConsoleAndTheDigestOnceTheBuildHoldsEveryChange() throws IOException {
        install(buoy);
        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        ConsoleSitrep console = PresenterFixtures.sitrepConsolePresenter().present(fleet, TestHome.START, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT,
                Presence.presentSince(TestHome.START), SpeechState.off(TestHome.START), _ -> Map.of(), _ -> Map.of());
        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));

        assertThat(console.update()).isNull();
        assertThat(digest).doesNotContain("An update is worth it");
    }

    @Test
    void wordsASingleChangeInTheSingular() throws IOException {
        install(lantern);

        assertThat(PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root())))
                .contains("An update is worth it: 1 change waits\n  Paint the buoy\n");
    }

    private List<AskWaiting> asksOnTheList() {
        return home.fleetSnapshot().snapshot().waiting().asksOnTheList();
    }

    private void aTicketOfTwoBellsWhoseLookIsNotInstalled() throws IOException {
        mergedForProjects(HANG_BELL, List.of(ProjectName.EDI), "EDI-12", "Hang the bell", buoy, 5);
        mergedForProjects(RING_BELL, List.of(ProjectName.EDI), "EDI-12", "Ring the bell", lantern, 6);
        listed(HANG_BELL, StepKind.LOOK, "looks", "See the bell hang in the harbour.");
        listed(RING_BELL, StepKind.DO, null, "Make the folder for the tide files on the test server.");
        install(lantern);
    }

    @Test
    void ticksAStepThatNamesAChangeOfEdiOnceTheInstalledBuildHoldsIt() throws IOException {
        install(base);
        listed(LANTERN, new WrittenStep(StepKind.WORD, "server", "Turn the lantern on for the night crew.", "installed fit-lantern", List.of()));
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();
        assertThat(home.stepsAfterLanding().openOf(LANTERN)).hasSize(1);

        install(lantern);
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(home.checkedForTheCaptain().latestFirst()).singleElement().extracting(checked -> checked.checked().evidence())
                .isEqualTo(new MetFact("installed fit-lantern", "the installed build holds " + lantern + ", the commit fit-lantern landed as", home.clock().now()));
    }

    @Test
    void saysThatTheInstalledBuildCannotBeReadWhenNoneIsRecorded() {
        listed(LANTERN, new WrittenStep(StepKind.WORD, "server", "Make the folder for the tide files.", "installed fit-lantern", List.of()));

        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(home.stepsAfterLanding().landings()).singleElement().satisfies(landing -> assertThat(landing.unreadableFactOf(landing.steps().getFirst()))
                .contains("the installed build is not recorded or the checkout of EDI cannot say what it holds"));
    }

    private String commit(String file, String message) throws IOException {
        return checkout.write(file, message + "\n").commit(message).head();
    }

    private void install(String commit) throws IOException {
        Path record = home.home().installedBuildRecord();
        Files.createDirectories(record.getParent());
        Files.writeString(record, commit + "\n");
    }

    private void merged(TaskId id, String project, String title, String landedCommit, int number) {
        mergedForProjects(id, List.of(new ProjectName(project)), "EDI-" + (10 + number), title, landedCommit, number);
    }

    private void mergedForProjects(TaskId id, List<ProjectName> projects, String key, String title, String landedCommit, int number) {
        String project = projects.getFirst().value();
        Task task = withProjects(titled(WorkerFixtures.queuedShip(id.value(), project, key), title), projects);
        home.storing(List.of(task));
        MergeRequestAddress request = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, "github.com", "team/" + project), number);
        MergeRequestView view = new MergeRequestView(request, MergeRequestState.MERGED, false, "feature/" + key, "main", "2222", HeadChecks.PASSED,
                Mergeability.UNDECIDED, landedCommit, TestHome.START, List.of());
        home.deliveries().save(Delivery.of(id, view, new BaseBranch("main"), TestHome.START));
    }

    private static Task withProjects(Task task, List<ProjectName> projects) {
        Intake intake = task.intake();
        Intake retargeted = new Intake(intake.kind(), intake.title(), projects, intake.workKey(), intake.base(), intake.blockedBy(), intake.delivery(), intake.size());
        return new Task(task.id(), retargeted, task.stage(), task.notes(), task.holds(), task.created(), task.closed());
    }

    private static Task titled(Task task, String title) {
        Intake intake = task.intake();
        Intake retitled = new Intake(intake.kind(), title, intake.projects(), intake.workKey(), intake.base(), intake.blockedBy(), intake.delivery(), intake.size());
        return new Task(task.id(), retitled, task.stage(), task.notes(), task.holds(), task.created(), task.closed());
    }

    private void listed(TaskId task, StepKind kind, String reason, String text) {
        listed(task, step(kind, reason, text));
    }

    private void listed(TaskId task, WrittenStep... steps) {
        home.events().record(new StepsAfterLandingListed(task, List.of(steps), List.of(), List.of()), Actor.PRIMARY, TestHome.START);
    }

    private static WrittenStep step(StepKind kind, String reason, String text) {
        return new WrittenStep(kind, reason, text, List.of());
    }
}
