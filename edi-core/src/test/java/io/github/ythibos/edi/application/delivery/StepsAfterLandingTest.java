package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.delivery.FollowMerges.MergedWork;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.application.fleet.StepAfterLandingWaiting;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.plan.Plan;
import io.github.ythibos.edi.domain.plan.PlanGo;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.plan.Slice;
import io.github.ythibos.edi.domain.plan.SliceWait;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.report.Turn;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep;
import io.github.ythibos.edi.web.report.CaptainReport;
import io.github.ythibos.edi.web.report.ReportWidth;
import io.github.ythibos.edi.web.report.TurnReport;

@Tag("adapter")
class StepsAfterLandingTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final String STEPS_NOTE = """
            # Delivery note

            ## After the merge

            1. Run the simulator script on the test server.
            2. Restart the gateway.

            worked: 2026-12-03T09:00 -> 2026-12-03T09:30 = 0h30m
            """;
    private static final String NOTHING_NOTE = "## After the merge\n\nNothing.\n";

    @TempDir
    private Path directory;

    private TestHome home;
    private FixtureRepository upstream;
    private FixtureRepository copy;

    @BeforeEach
    void deliverTheLampAsADraft() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory).requiringDeliveryNotes();
        upstream = FixtureRepository.at(directory.resolve("upstream/harness"));
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        copy = DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        writeTheDeliveryNote(NOTHING_NOTE);
        DeliveryFixtures.deliveredAsADraft(home, dispatched);
    }

    @Test
    void listsTheStepsOfTheDeliveryNoteInTheOutcomeOfTheMergeAndInTheWaitingList() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE);

        MergedWork merged = theCaptainMerges();

        assertThat(merged.stepsAfterLanding()).extracting(StepAfterLanding::number, StepAfterLanding::wording)
                .containsExactly(tuple(1, "Run the simulator script on the test server."),
                        tuple(2, "Restart the gateway."));
        assertThat(waitingSteps()).extracting(waiting -> waiting.step().number()).containsExactly(1, 2);
        assertThat(waitingSteps()).extracting(waiting -> waiting.task().intake().title()).containsOnly(home.tasks().get(LAMP).intake().title());
    }

    @Test
    void keepsTheStepsOnTheListAfterTheTaskIsCleanedUpAndAcrossARestartUntilTheCaptainSaysHeDidThem() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();
        home.clock().advance(Duration.ofDays(30));

        assertThat(home.restarted().fleetSnapshot().snapshot().waiting().stepsAfterLanding()).hasSize(2);

        home.stepsAfterLanding().close(LAMP, 1, "I ran the script", Actor.PRIMARY);

        assertThat(waitingSteps()).extracting(waiting -> waiting.step().number()).containsExactly(2);
        assertThat(home.restarted().fleetSnapshot().snapshot().waiting().stepsAfterLanding()).hasSize(1);
        assertThat(home.events().stepEventsAfterMerges()).filteredOn(StepAfterLandingClosed.class::isInstance).singleElement()
                .isInstanceOfSatisfying(StepAfterLandingClosed.class, closed -> assertThat(closed.verbatim()).isEqualTo("I ran the script"));
    }

    @Test
    void showsTheOpenStepsOnEverySurfaceTheCaptainDecidesFromUntilHeTicksThem() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();
        FleetSnapshot fleet = home.fleetSnapshot().snapshot();
        String title = home.tasks().get(LAMP).intake().title();

        String boxed = PresenterFixtures.captainReportPresenter().text(new CaptainReport(fleet, Turn.NONE, ReportWidth.standard(),
                Presence.presentSince(TestHome.START), null, null));
        String turn = PresenterFixtures.turnReportPresenter().text(new TurnReport(fleet.waiting(), Turn.NONE, ReportWidth.standard(), null, null, null));
        String brief = PresenterFixtures.returnBriefText().text(home.returnBriefs().since(Presence.presentSince(TestHome.START).quiet(TestHome.START)));
        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));
        ConsoleSitrep console = PresenterFixtures.sitrepConsolePresenter().present(fleet, TestHome.START, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT,
                Presence.presentSince(TestHome.START), _ -> Map.of(), _ -> Map.of());

        String first = "Yours after the merge: " + title + " - step 1: Run the simulator script on the test server. (step:fit-lamp:1)";
        assertThat(boxed).contains("Yours after the merge: " + title + " - step 1:", "(step:fit-lamp:1)\n", "(step:fit-lamp:2)\n");
        assertThat(turn).contains("(step:fit-lamp:1)\n", "(step:fit-lamp:2)\n");
        assertThat(brief).contains("Needs your decision (2)\n  " + first + "\n");
        assertThat(digest).contains("Waiting on the captain (2)\n", "  step  step:fit-lamp:1  Run the simulator script on the test server.\n",
                "  step  step:fit-lamp:2  Restart the gateway.\n");
        assertThat(console.steps()).extracting(ConsoleSitrep.Step::call, ConsoleSitrep.Step::title, ConsoleSitrep.Step::number)
                .containsExactly(tuple("step:fit-lamp:1", title, 1), tuple("step:fit-lamp:2", title, 2));
    }

    @Test
    void closesAStepOnlyOnceAndOnlyWhenItIsOpen() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();
        home.stepsAfterLanding().close(LAMP, 2, "Done", Actor.PRIMARY);

        assertThatThrownBy(() -> home.stepsAfterLanding().close(LAMP, 2, "Done again", Actor.PRIMARY))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEPS_AFTER_LANDING))
                .hasMessageContaining("its open steps are 1");
        assertThatThrownBy(() -> home.stepsAfterLanding().close(LAMP, 7, "Done", Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining("no open step 7");
    }

    @Test
    void listsNoStepForANoteThatSaysNothing() throws IOException {
        writeTheDeliveryNote(NOTHING_NOTE);

        MergedWork merged = theCaptainMerges();

        assertThat(merged.stepsAfterLanding()).isEmpty();
        assertThat(waitingSteps()).isEmpty();
        assertThat(home.eventTypesOf(LAMP)).doesNotContain("StepsAfterLandingListed");
    }

    @Test
    void listsOneEntryPointingAtTheNoteAndTheRequestWhenTheSectionOfAnOlderNoteIsNotANumberedList() throws IOException {
        writeTheDeliveryNote("## Steps that remain after the merge\n\n- Run `edi up`.\n- Restart the gateway.\n");

        MergedWork merged = theCaptainMerges();

        String request = home.deliveries().of(LAMP).orElseThrow().address().url();
        String entry = "The steps after the merge in the delivery note could not be read as a numbered list; read "
                + home.home().taskDirectory(LAMP).resolve("report.md") + " for the request " + request + ".";
        assertThat(merged.stepsAfterLanding()).extracting(StepAfterLanding::number, StepAfterLanding::wording).containsExactly(tuple(1, entry));
        assertThat(waitingSteps()).hasSize(1);

        home.stepsAfterLanding().close(LAMP, 1, "I read the note", Actor.PRIMARY);

        assertThat(waitingSteps()).isEmpty();
    }

    @Test
    void listsTheSameSingleEntryForASectionWithALeadInLine() throws IOException {
        writeTheDeliveryNote("## After the merge\n\nThese follow the merge:\n\n1. Restart the gateway.\n");

        assertThat(theCaptainMerges().stepsAfterLanding()).hasSize(1).first().extracting(StepAfterLanding::wording).asString()
                .startsWith("The steps after the merge in the delivery note could not be read as a numbered list");
    }

    @Test
    void listsNothingForANoteWithoutTheSection() throws IOException {
        writeTheDeliveryNote("# Delivery note\n\n## What changed\n\n- The lamp is fitted.\n");

        assertThat(theCaptainMerges().stepsAfterLanding()).isEmpty();
        assertThat(waitingSteps()).isEmpty();
    }

    @Test
    void refusesToCloseAStepOfATaskWithNoneWaiting() throws IOException {
        writeTheDeliveryNote(NOTHING_NOTE);
        theCaptainMerges();

        assertThatThrownBy(() -> home.stepsAfterLanding().close(LAMP, 1, "Done", Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining("fit-lamp has no step after the merge waiting on the captain");
    }

    @Test
    void listsEachStepWithItsKindItsTextAndItsChecklistAndTheNotesApart() throws IOException {
        writeTheDeliveryNote("""
                ## After the merge

                1. Test: Open each page and check that it follows the dark theme:
                   - the sitrep page;
                   - the board page.
                2. Do: Run `edi up` on the desktop so the core loads the new store.

                ## Good to know after the merge

                - The laptop needs nothing.
                """);

        MergedWork merged = theCaptainMerges();

        assertThat(merged.stepsAfterLanding()).extracting(StepAfterLanding::number, step -> step.written().kind(), step -> step.written().text(),
                step -> step.written().checklist()).containsExactly(
                        tuple(1, StepKind.TEST, "Open each page and check that it follows the dark theme:", List.of("the sitrep page;", "the board page.")),
                        tuple(2, StepKind.DO, "Run `edi up` on the desktop so the core loads the new store.", List.of()));
        assertThat(listing().goodToKnow()).containsExactly("The laptop needs nothing.");
        assertThat(home.restarted().fleetSnapshot().snapshot().waiting().stepsAfterLanding()).hasSize(2);
    }

    @Test
    void listsTheNotesOfANoteWithoutStepsAndCountsNoneOfThemAsAStep() throws IOException {
        writeTheDeliveryNote("## After the merge\n\nNothing.\n\n## Good to know after the merge\n\n- The laptop needs nothing.\n");

        assertThat(theCaptainMerges().stepsAfterLanding()).isEmpty();
        assertThat(listing().goodToKnow()).containsExactly("The laptop needs nothing.");
        assertThat(waitingSteps()).isEmpty();
    }

    @Test
    void listsANoteWrittenBeforeTheRuleAsItIsOnceItsDeliveryIsPastItsDone() throws IOException {
        writeTheDeliveryNote("## After the merge\n\n1. Run the steps above.\n2. `docs/notes.md`\n");

        MergedWork merged = theCaptainMerges();

        assertThat(merged.stepsAfterLanding()).extracting(StepAfterLanding::number, step -> step.written().kind(), StepAfterLanding::wording)
                .containsExactly(tuple(1, StepKind.UNMARKED, "Run the steps above."), tuple(2, StepKind.UNMARKED, "`docs/notes.md`"));
    }

    @Test
    void readsAListingEventOfTheShapeBeforeKindsAsUnmarkedStepsWithTheSameNumbers() throws IOException {
        home.jdbc().sql("insert into event (at, actor, type, task_id, payload) values (:at, 'core', 'StepsAfterLandingListed', 'fit-lamp', :payload)")
                .param("at", "2026-12-03T10:00:00Z")
                .param("payload", "{\"steps\":[\"Run the simulator script.\",\"Restart the gateway.\",\"Tell the crew.\"]}")
                .update();
        home.stepsAfterLanding().close(LAMP, 2, "I restarted it", Actor.PRIMARY);

        assertThat(home.restarted().stepsAfterLanding().openOf(LAMP)).extracting(StepAfterLanding::number, StepAfterLanding::written).containsExactly(
                tuple(1, WrittenStep.unmarked("Run the simulator script.")), tuple(3, WrittenStep.unmarked("Tell the crew.")));
    }

    @Test
    void findsTheOpenStepsOfTheOtherTasksOnTheWorkKeyAndInThePlanButNotItsOwnNorAnyOtherTasks() {
        home.storing(List.of(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3"), WorkerFixtures.queuedShip("paint-lamp", "harness", "HRN-4"),
                WorkerFixtures.queuedShip("oil-gate", "harness", "HRN-5")));
        home.plans().insert(new Plan(new PlanHeading(WorkKey.parse("HRN-40"), "Light the harbour", new ProjectName("harness"), "docs/plan.md",
                PlanGo.named("D44"), 2, null), List.of(new Slice(1, LAMP, CategoryId.IMPLEMENTATION, new SliceWait.None()),
                        new Slice(2, new TaskId("paint-lamp"), CategoryId.IMPLEMENTATION, new SliceWait.None()))), TestHome.START);
        listed("fit-lamp", "Run the script on the test server.");
        listed("hang-lamp", "Restart the gateway on the test server.");
        listed("paint-lamp", "Check the paint on the lamp.");
        listed("oil-gate", "Oil the gate before the rain.");

        assertThat(home.stepsAfterLanding().openBeside(LAMP)).extracting(StepAfterLanding::call).extracting(Object::toString)
                .containsExactlyInAnyOrder("step:hang-lamp:1", "step:paint-lamp:1");
    }

    @Test
    void showsTheOpenStepsOfItsWorkKeyInTheBriefOfTheNextTaskOnIt() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();
        home.stepsAfterLanding().close(LAMP, 1, "I ran the script", Actor.PRIMARY);

        DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3"));

        assertThat(Files.readString(home.home().taskDirectory(new TaskId("hang-lamp")).resolve("brief.md"))).contains(
                "The captain's list already holds these open steps of other tasks on `HRN-3` or in its plan, and EDI refuses a step equal to one of them,"
                        + " so never repeat one:\n- `step:fit-lamp:2` Restart the gateway.\n")
                .doesNotContain("step:fit-lamp:1");
    }

    private void writeTheDeliveryNote(String note) throws IOException {
        Path directoryOfTheTask = home.home().taskDirectory(LAMP);
        Files.createDirectories(directoryOfTheTask);
        Files.writeString(directoryOfTheTask.resolve("report.md"), note);
    }

    private MergedWork theCaptainMerges() throws IOException {
        Delivery delivery = home.deliveries().of(LAMP).orElseThrow();
        home.forge().merges(delivery.address(), squashedOntoMain());
        return home.followMerges().mergedSaysTheCaptain("fit-lamp", Actor.PRIMARY);
    }

    private void listed(String task, String step) {
        home.events().record(new StepsAfterLandingListed(new TaskId(task), List.of(WrittenStep.unmarked(step)), List.of()), Actor.CORE, home.clock().now());
    }

    private StepsAfterLandingListed listing() {
        return home.events().stepEventsAfterMerges().stream().filter(StepsAfterLandingListed.class::isInstance).map(StepsAfterLandingListed.class::cast)
                .reduce((first, second) -> second).orElseThrow();
    }

    private List<StepAfterLandingWaiting> waitingSteps() {
        return home.fleetSnapshot().snapshot().waiting().stepsAfterLanding();
    }

    private String squashedOntoMain() throws IOException {
        upstream.run("fetch", "--quiet", copy.root().toString(), "HEAD");
        upstream.run("merge", "--quiet", "--squash", "FETCH_HEAD");
        return upstream.commit("Fit the lamp, squashed").head();
    }
}
