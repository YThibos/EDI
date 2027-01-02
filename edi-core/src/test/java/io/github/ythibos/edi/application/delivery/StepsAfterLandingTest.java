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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.application.delivery.FollowMerges.MergedWork;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.application.fleet.StepAfterLandingWaiting;
import io.github.ythibos.edi.application.fleet.WaitingOnTheCaptain;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskKeyed;
import io.github.ythibos.edi.domain.plan.Plan;
import io.github.ythibos.edi.domain.plan.PlanGo;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.plan.Slice;
import io.github.ythibos.edi.domain.plan.SliceWait;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.MachineFixture;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.Stages;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep;
import io.github.ythibos.edi.web.report.CaptainReport;
import io.github.ythibos.edi.web.report.ReportWidth;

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
    private static final String STEPS_NOTE_OF_THREE = """
            ## After the merge

            1. Run the simulator script on the test server.
            2. Restart the gateway.
            3. Tell the crew the lamp is lit.
            """;
    private static final String MARKED_NOTE = """
            ## After the merge

            1. Do: Restart the gateway on the test server.
            2. Test: Look at the lamp from the quay after dark.
               - the beam turns once a minute
               - the fog light stays off

            ## Good to know after the merge

            - The old bulb is kept in the store room.
            """;
    private static final String NOTE_WITH_A_CHECK = """
            ## After the merge

            1. Check: `lamp status` -> it burns
            2. Look (own device): See the beam sweep the quay after dark.
            """;
    private static final String NOTHING_NOTE = "## After the merge\n\nNothing.\n\n## Added beyond the item\n\nNothing.\n";
    private static final String NOTES_ONLY_NOTE = "## After the merge\n\nNothing.\n\n## Good to know after the merge\n\n- The old bulb is kept in the store room.\n";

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

        assertThat(openStepsWaitingAfterARestart()).hasSize(2);

        home.stepsAfterLanding().close(LAMP, 1, "I ran the script", Actor.PRIMARY);

        assertThat(waitingSteps()).extracting(waiting -> waiting.step().number()).containsExactly(2);
        assertThat(openStepsWaitingAfterARestart()).hasSize(1);
        assertThat(home.events().stepEventsAfterMerges()).filteredOn(StepAfterLandingClosed.class::isInstance).singleElement()
                .isInstanceOfSatisfying(StepAfterLandingClosed.class, closed -> assertThat(closed.verbatim()).isEqualTo("I ran the script"));
    }

    @Test
    void showsTheOpenStepsOnEverySurfaceTheCaptainDecidesFromUntilHeTicksThem() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();
        FleetSnapshot fleet = home.fleetSnapshot().snapshot();
        String title = home.tasks().get(LAMP).intake().title();

        String boxed = PresenterFixtures.captainReportPresenter().text(new CaptainReport(fleet, ReportWidth.standard(),
                Presence.presentSince(TestHome.START), null, null, null, null));
        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));
        ConsoleSitrep console = PresenterFixtures.sitrepConsolePresenter().present(fleet, TestHome.START, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT,
                Presence.presentSince(TestHome.START), SpeechState.off(TestHome.START), _ -> Map.of(), _ -> Map.of());

        assertThat(boxed).contains("Yours after the merge: " + title + " - 2 steps open (steps:fit-lamp)\n").doesNotContain("step:fit-lamp:1", "step:fit-lamp:2");
        assertThat(digest).contains("Waiting on the captain (1)\n", "  steps  " + title + "  2 steps open  steps:fit-lamp\n")
                .doesNotContain("step:fit-lamp:1", "step:fit-lamp:2");
        assertThat(console.mergedDeliveries()).singleElement().satisfies(merged -> {
            assertThat(merged.call()).isEqualTo("steps:fit-lamp");
            assertThat(merged.title()).isEqualTo(title);
            assertThat(merged.steps()).extracting(ConsoleSitrep.Step::call, ConsoleSitrep.Step::number, ConsoleSitrep.Step::done)
                    .containsExactly(tuple("step:fit-lamp:1", 1, false), tuple("step:fit-lamp:2", 2, false));
        });
    }

    @Test
    void showsAStepTheCaptainTickedStruckThroughInItsDeliveryWhileAnotherIsOpen() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();

        home.tickACall().tick(CallKey.parse("step:fit-lamp:1"), Actor.CAPTAIN, "");

        assertThat(consoleSitrep().mergedDeliveries()).flatExtracting(ConsoleSitrep.MergedDelivery::steps)
                .extracting(ConsoleSitrep.Step::number, ConsoleSitrep.Step::done).containsExactly(tuple(1, true), tuple(2, false));
    }

    @Test
    void closesEveryOpenStepOfTheDeliveryWithTheCaptainsOneMessage() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE_OF_THREE);
        theCaptainMerges();
        home.tickACall().tick(CallKey.parse("step:fit-lamp:2"), Actor.CAPTAIN, "");

        home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.PRIMARY, "I did them all");

        assertThat(closings()).extracting(StepAfterLandingClosed::step, StepAfterLandingClosed::verbatim)
                .containsExactly(tuple(2, ""), tuple(1, "I did them all"), tuple(3, "I did them all"));
        assertThat(waitingSteps()).isEmpty();
        assertThat(consoleSitrep().mergedDeliveries()).isEmpty();
    }

    @Test
    void leavesTheListOnceTheCaptainTicksTheLastOpenStepOfItsDelivery() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();

        home.tickACall().tick(CallKey.parse("step:fit-lamp:2"), Actor.CAPTAIN, "");
        home.tickACall().tick(CallKey.parse("step:fit-lamp:1"), Actor.CAPTAIN, "");

        assertThat(consoleSitrep().mergedDeliveries()).isEmpty();
    }

    @Test
    void refusesToTickTheStepsOfADeliveryWithNoStepOpen() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();
        home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.CAPTAIN, "");

        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.CAPTAIN, ""))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEPS_AFTER_LANDING))
                .hasMessage("fit-lamp has no step after the merge waiting on the captain.");
        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("steps:paint-buoy"), Actor.CAPTAIN, ""))
                .isInstanceOf(Refusal.class).hasMessage("paint-buoy has no step after the merge waiting on the captain.");
        assertThat(closings()).hasSize(2);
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
        String entry = "The steps after the merge in the delivery note could not be read as a numbered list;"
                + " read [the note's steps](#steps-that-remain-after-the-merge) for [the request](" + request + ").";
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
        assertThat(openStepsWaitingAfterARestart()).hasSize(2);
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
    void wakesThePrimaryWithTheChecksOfAMergeItSawItselfAndKeepsThemOffTheCaptainsList() throws IOException {
        writeTheDeliveryNote(NOTE_WITH_A_CHECK);
        home.forge().merges(home.deliveries().of(LAMP).orElseThrow().address(), squashedOntoMain());

        home.followMerges().watchTheOpenDrafts();

        assertThat(home.wakes().unacknowledged()).extracting(QueuedWake::wake).filteredOn(wake -> wake.kind() == WakeKind.CHECKS_TO_RUN).singleElement()
                .extracting(Wake::detail).isEqualTo("step:fit-lamp:1 the worker's words: \"`lamp status` -> it burns\"");
        assertThat(consoleSitrep().mergedDeliveries()).flatExtracting(ConsoleSitrep.MergedDelivery::steps)
                .extracting(ConsoleSitrep.Step::number, ConsoleSitrep.Step::kind, ConsoleSitrep.Step::reason).containsExactly(tuple(2, "look", "own device"));
        assertThat(sitrepText()).contains("1 step open (steps:fit-lamp)").doesNotContain("lamp status");
    }

    @Test
    void handsTheChecksOfAMergeApartAndLetsNoTickOfTheCaptainsListCloseOne() throws IOException {
        writeTheDeliveryNote(NOTE_WITH_A_CHECK);

        MergedWork merged = theCaptainMerges();

        assertThat(merged.stepsAfterLanding()).extracting(StepAfterLanding::number).containsExactly(2);
        assertThat(merged.checksOfThePrimary()).extracting(StepAfterLanding::number).containsExactly(1);
        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("step:fit-lamp:1"), Actor.CAPTAIN, "")).isInstanceOf(Refusal.class)
                .hasMessage("step:fit-lamp:1 is a check of the primary's, so only edi step checked step:fit-lamp:1 with its evidence ticks it.");

        home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.CAPTAIN, "");

        assertThat(waitingSteps()).isEmpty();
        assertThat(home.restarted().stepsAfterLanding().openOf(LAMP)).extracting(StepAfterLanding::number).containsExactly(1);
    }

    @Test
    void listsAnOpenOrFailedCheckInEverySessionStartDigestUntilItIsTickedAndNeverOnTheCaptainsList() throws IOException {
        assertThat(digestText()).doesNotContain("Yours to check after a merge");
        writeTheDeliveryNote(NOTE_WITH_A_CHECK);
        theCaptainMerges();
        CallKey.OfAStep check = new CallKey.OfAStep(LAMP, 1);

        assertThat(digestText()).contains("Yours to check after a merge (1)\n  step:fit-lamp:1  not run yet  the worker's words: \"`lamp status` -> it burns\"\n"
                + "None is on the captain's list; read each command before you run it, and record what it answered with edi step checked <call>.\n");

        home.checkSteps().checked(check, "lamp status", "it is dark", "failed", Actor.PRIMARY);

        assertThat(digestText()).containsPattern("Yours to check after a merge \\(1\\)\n  step:fit-lamp:1  failed at [^\n]+  the worker's words: ");
        assertThat(waitingSteps()).extracting(waiting -> waiting.step().number()).containsExactly(2);

        home.checkSteps().checked(check, "lamp status", "it burns", "passed", Actor.PRIMARY);

        assertThat(digestText()).doesNotContain("Yours to check after a merge");
    }

    @Test
    void ticksAListingWrittenWithTestAndDoAsItDidBeforeAStepSaidWhomItNeeds() throws IOException {
        home.jdbc().sql("insert into event (at, actor, type, task_id, payload) values (:at, 'core', 'StepsAfterLandingListed', 'fit-lamp', :payload)")
                .param("at", "2026-12-20T10:00:00Z")
                .param("payload", "{\"steps\":[{\"kind\":\"do\",\"text\":\"Restart the gateway.\",\"checklist\":[]},"
                        + "{\"kind\":\"test\",\"text\":\"Look at the lamp.\",\"checklist\":[\"the beam\"]}],\"goodToKnow\":[]}")
                .update();

        assertThat(home.stepsAfterLanding().openOf(LAMP)).extracting(StepAfterLanding::written).containsExactly(
                new WrittenStep(StepKind.DO, "Restart the gateway.", List.of()), new WrittenStep(StepKind.TEST, "Look at the lamp.", List.of("the beam")));

        home.tickACall().tick(CallKey.parse("step:fit-lamp:1"), Actor.CAPTAIN, "");

        assertThat(home.restarted().stepsAfterLanding().openOf(LAMP)).extracting(StepAfterLanding::number).containsExactly(2);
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
    void closesTheOpenStepsOfAListingOfTheShapeBeforeKindsWithTheTickOfItsDelivery() throws IOException {
        home.jdbc().sql("insert into event (at, actor, type, task_id, payload) values (:at, 'core', 'StepsAfterLandingListed', 'fit-lamp', :payload)")
                .param("at", "2026-12-03T10:00:00Z")
                .param("payload", "{\"steps\":[\"Run the simulator script.\",\"Restart the gateway.\"]}")
                .update();

        assertThat(consoleSitrep().mergedDeliveries()).flatExtracting(ConsoleSitrep.MergedDelivery::steps).extracting(ConsoleSitrep.Step::text)
                .containsExactly("Run the simulator script.", "Restart the gateway.");

        home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.CAPTAIN, "");

        assertThat(home.restarted().stepsAfterLanding().openOf(LAMP)).isEmpty();
    }

    @Test
    void gathersTheMergedDeliveryIntoOneTicketBoxWithItsTestsFirstWhileAnotherTaskOnItsKeyIsStillToMerge() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3")));
        writeTheDeliveryNote(MARKED_NOTE);
        theCaptainMerges();

        ConsoleSitrep console = consoleSitrep();

        assertThat(console.mergedDeliveries()).isEmpty();
        assertThat(console.quietTickets()).isEmpty();
        assertThat(console.tickets()).singleElement().satisfies(ticket -> {
            assertThat(ticket.call()).isEqualTo("ticket:HRN-3");
            assertThat(ticket.slices()).extracting(ConsoleSitrep.Slice::task, ConsoleSitrep.Slice::stillToBeMerged, ConsoleSitrep.Slice::notes)
                    .containsExactly(tuple("fit-lamp", false, List.of("The old bulb is kept in the store room.")), tuple("hang-lamp", true, List.of()));
            assertThat(ticket.steps()).extracting(ConsoleSitrep.Step::call, ConsoleSitrep.Step::kind, ConsoleSitrep.Step::text, ConsoleSitrep.Step::checklist)
                    .containsExactly(tuple("step:fit-lamp:2", "test", "Look at the lamp from the quay after dark.",
                                    List.of("the beam turns once a minute", "the fog light stays off")),
                            tuple("step:fit-lamp:1", "do", "Restart the gateway on the test server.", List.of()));
        });
        assertThat(waitingSteps()).hasSize(2);
    }

    @Test
    void listsATicketBoxAsOneLineWithItsCallInTheDigestAndTheSitrepWhoseCountsTakeItAsOneEntry() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3")));
        writeTheDeliveryNote(MARKED_NOTE);
        theCaptainMerges();

        String boxed = sitrepText();
        String digest = digestText();

        assertThat(boxed).contains("NEEDS YOUR DECISION ══ 1 open", "Yours after the merge: HRN-3 - 2 steps open (ticket:HRN-3)\n")
                .doesNotContain("step:fit-lamp", "review:fit-lamp", "DEALT WITH");
        assertThat(digest).contains("Waiting on the captain (1)\n  steps  HRN-3  2 steps open  ticket:HRN-3\n").doesNotContain("step:fit-lamp");
        assertThat(home.fleetSnapshot().snapshot().waiting().count()).isEqualTo(1);
    }

    @Test
    void showsAQuietTicketLineAsNothingWaitingInTheDigestAndTheSitrep() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3")));
        writeTheDeliveryNote(MARKED_NOTE);
        theCaptainMerges();
        home.tickACall().tick(CallKey.parse("ticket:HRN-3"), Actor.CAPTAIN, "");

        assertThat(consoleSitrep().quietTickets()).hasSize(1);
        assertThat(digestText()).contains("Waiting on the captain (0)\n").doesNotContain("  steps  HRN-3", "ticket:HRN-3");
        assertThat(sitrepText()).contains("NEEDS YOUR DECISION ══ nothing open", "Nothing waiting on you").doesNotContain("Yours after the merge");
    }

    @Test
    void handsTheTotalOfTheTicketOfAMergedDeliveryToTheAnswerOfTheMerge() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3")));
        writeTheDeliveryNote(MARKED_NOTE);

        MergedWork merged = theCaptainMerges();

        assertThat(merged.stepsAfterLanding()).hasSize(2);
        assertThat(merged.ticketWaiting()).hasValueSatisfying(ticket -> {
            assertThat(ticket.call().toString()).isEqualTo("ticket:HRN-3");
            assertThat(ticket.open()).hasSize(2);
        });
    }

    @Test
    void handsNoTicketToTheAnswerOfTheMergeOfADeliveryAloneOnItsKey() throws IOException {
        writeTheDeliveryNote(MARKED_NOTE);

        assertThat(theCaptainMerges().ticketWaiting()).isEmpty();
    }

    @Test
    void closesEveryOpenStepOfTheTicketWithOneMessageAndLeavesAQuietLineWhileASliceIsStillToMerge() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3")));
        writeTheDeliveryNote(MARKED_NOTE);
        theCaptainMerges();
        home.tickACall().tick(CallKey.parse("step:fit-lamp:1"), Actor.CAPTAIN, "");

        home.tickACall().tick(CallKey.parse("ticket:HRN-3"), Actor.PRIMARY, "I did all of HRN-3");

        assertThat(closings()).extracting(StepAfterLandingClosed::step, StepAfterLandingClosed::verbatim)
                .containsExactly(tuple(1, ""), tuple(2, "I did all of HRN-3"));
        assertThat(waitingSteps()).isEmpty();
        ConsoleSitrep console = consoleSitrep();
        assertThat(console.tickets()).isEmpty();
        assertThat(console.quietTickets()).singleElement().satisfies(quiet -> assertThat(quiet.slices()).filteredOn(ConsoleSitrep.Slice::stillToBeMerged)
                .extracting(ConsoleSitrep.Slice::task).containsExactly("hang-lamp"));
        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("ticket:HRN-3"), Actor.CAPTAIN, ""))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEPS_AFTER_LANDING))
                .hasMessage("HRN-3 has no step after the merge waiting on the captain in its entry; an ask for his word is ticked on its own.");
    }

    @ParameterizedTest
    @ValueSource(strings = { "ticket:HRN-3", "step:hang-lamp:1" })
    void leavesAQuietLineOnceTheTicketOfASliceWhoseListingCarriesOnlyNotesHasNothingOpen(String tick) throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3")));
        writeTheDeliveryNote(NOTES_ONLY_NOTE);
        theCaptainMerges();
        listed("hang-lamp", "Restart the gateway on the test server.");

        home.tickACall().tick(CallKey.parse(tick), Actor.CAPTAIN, "");

        assertThat(consoleSitrep().quietTickets()).singleElement().extracting(ConsoleSitrep.Ticket::call).isEqualTo("ticket:HRN-3");
    }

    @Test
    void leavesTheListOnceTheTicketIsCompleteAndItsLastStepTicked() throws IOException {
        home.storing(List.of(Stages.retired(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3"), TestHome.START)));
        writeTheDeliveryNote(MARKED_NOTE);
        theCaptainMerges();

        home.tickACall().tick(CallKey.parse("ticket:HRN-3"), Actor.CAPTAIN, "");

        assertThat(consoleSitrep().tickets()).isEmpty();
        assertThat(consoleSitrep().quietTickets()).isEmpty();
    }

    @Test
    void showsTheNextMergeOnAKeyWhoseEarlierSlicesAreAllMergedAndTickedAsADeliveryBoxWithNoTicket() throws IOException {
        home.storing(List.of(Stages.retired(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3"), TestHome.START)));
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();
        home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.CAPTAIN, "");
        home.clock().advance(Duration.ofDays(30));
        Task filedLater = WorkerFixtures.queuedShip("paint-lamp", "harness", "HRN-3");
        home.storing(List.of(Stages.retired(Task.queued(filedLater.id(), filedLater.intake(), filedLater.notes(), home.clock().now()), home.clock().now())));
        listed("paint-lamp", "Look at the paint on the lamp from the quay.");

        ConsoleSitrep console = consoleSitrep();

        assertThat(console.mergedDeliveries()).extracting(ConsoleSitrep.MergedDelivery::call).containsExactly("steps:paint-lamp");
        assertThat(console.tickets()).isEmpty();
        assertThat(console.quietTickets()).isEmpty();
    }

    @Test
    void bringsAStepPutBackAfterItsRoundEndedToTheBoxOfItsOwnDeliveryAndLeavesTheNextRoundAsItIs() throws IOException {
        home.storing(List.of(Stages.retired(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3"), TestHome.START)));
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();
        CallKey.OfAStep restart = new CallKey.OfAStep(LAMP, 2);
        home.stepsAfterLanding().close(LAMP, 1, "I ran the script", Actor.CAPTAIN);
        home.checkSteps().checked(restart, "gateway health", "it runs", "passed", Actor.PRIMARY);
        home.clock().advance(Duration.ofDays(30));
        Task filedLater = WorkerFixtures.queuedShip("paint-lamp", "harness", "HRN-3");
        home.storing(List.of(Stages.retired(Task.queued(filedLater.id(), filedLater.intake(), filedLater.notes(), home.clock().now()), home.clock().now())));
        listed("paint-lamp", "Look at the paint on the lamp from the quay.");
        home.clock().advance(Duration.ofDays(1));

        home.checkSteps().putBack(restart, Actor.CAPTAIN);

        assertThat(consoleSitrep().mergedDeliveries()).extracting(ConsoleSitrep.MergedDelivery::call)
                .containsExactlyInAnyOrder("steps:fit-lamp", "steps:paint-lamp");
        assertThat(consoleSitrep().tickets()).isEmpty();
        assertThat(home.stepsAfterLanding().openBesideTheWalkThroughOf(filedLater.id())).extracting(StepAfterLanding::call).containsExactly(restart);

        home.tickACall().tick(restart, Actor.CAPTAIN, "");

        assertThat(consoleSitrep().mergedDeliveries()).extracting(ConsoleSitrep.MergedDelivery::call).containsExactly("steps:paint-lamp");
        assertThat(consoleSitrep().tickets()).isEmpty();
    }

    @Test
    void startsTheNextRoundWithAnOlderTaskKeyedOntoAKeyWhoseSlicesAreAllMergedAndTicked() throws IOException {
        home.storing(List.of(Stages.retired(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3"), TestHome.START)));
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();
        home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.CAPTAIN, "");
        home.clock().advance(Duration.ofDays(30));
        Task filedEarlier = WorkerFixtures.queuedShip("paint-lamp", "harness", "HRN-3");
        home.storing(List.of(Task.queued(filedEarlier.id(), filedEarlier.intake(), filedEarlier.notes(), TestHome.START.minus(Duration.ofDays(1)))));
        home.events().record(new TaskKeyed(filedEarlier.id(), WorkKey.parse("HRN-3")), Actor.PRIMARY, home.clock().now());

        assertThat(consoleSitrep().quietTickets()).isEmpty();

        home.markDone(filedEarlier.id());
        listed("paint-lamp", "Look at the paint on the lamp from the quay.");

        assertThat(consoleSitrep().mergedDeliveries()).extracting(ConsoleSitrep.MergedDelivery::call).containsExactly("steps:paint-lamp");
        assertThat(consoleSitrep().tickets()).isEmpty();
    }

    @Test
    void keepsTheDeliveriesOnAnEvergreenKeyAsDeliveryBoxesAndRefusesToTickTheKeyAsATicket() throws IOException {
        home.on(MachineFixture.LAPTOP);
        home.storing(List.of(Stages.retired(WorkerFixtures.queuedShip("bump-deps", "harness", "SVC-2"), TestHome.START),
                WorkerFixtures.queuedShip("bump-plugins", "harness", "SVC-2")));
        listed("bump-deps", "Start the gateway on the new libraries.");

        assertThat(consoleSitrep().mergedDeliveries()).extracting(ConsoleSitrep.MergedDelivery::call).containsExactly("steps:bump-deps");
        assertThat(consoleSitrep().tickets()).isEmpty();
        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("ticket:SVC-2"), Actor.CAPTAIN, ""))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEPS_AFTER_LANDING))
                .hasMessage("SVC-2 is an evergreen key, so its deliveries form no ticket; tick them one by one with steps:<task>.");

        home.tickACall().tick(CallKey.parse("steps:bump-deps"), Actor.CAPTAIN, "");

        assertThat(consoleSitrep().mergedDeliveries()).isEmpty();
        assertThat(consoleSitrep().quietTickets()).isEmpty();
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

        assertThat(home.stepsAfterLanding().openBesideTheWalkThroughOf(LAMP)).extracting(StepAfterLanding::call).extracting(Object::toString)
                .containsExactlyInAnyOrder("step:hang-lamp:1", "step:paint-lamp:1");
    }

    @Test
    void gathersTheTasksOnThePlansOwnKeyWithItsSlicesWhicheverTaskTheGatheringStartsFrom() {
        home.storing(List.of(WorkerFixtures.queuedShip("paint-lamp", "harness", "HRN-4"), WorkerFixtures.queuedShip("light-harbour", "harness", "HRN-40")));
        home.plans().insert(new Plan(new PlanHeading(WorkKey.parse("HRN-40"), "Light the harbour", new ProjectName("harness"), "docs/plan.md",
                PlanGo.named("D44"), 2, null), List.of(new Slice(1, LAMP, CategoryId.IMPLEMENTATION, new SliceWait.None()),
                        new Slice(2, new TaskId("paint-lamp"), CategoryId.IMPLEMENTATION, new SliceWait.None()))), TestHome.START);
        listed("fit-lamp", "Run the script on the test server.");
        listed("paint-lamp", "Check the paint on the lamp.");
        listed("light-harbour", "Look at the harbour from the quay after dark.");

        assertThat(home.stepsAfterLanding().openBesideTheWalkThroughOf(LAMP)).extracting(StepAfterLanding::call).extracting(Object::toString)
                .containsExactlyInAnyOrder("step:paint-lamp:1", "step:light-harbour:1");
        assertThat(home.stepsAfterLanding().openBesideTheWalkThroughOf(new TaskId("light-harbour"))).extracting(StepAfterLanding::call).extracting(Object::toString)
                .containsExactlyInAnyOrder("step:fit-lamp:1", "step:paint-lamp:1");
        home.stepsAfterLanding().closeEveryOpenStepOfTheTicket(WorkKey.parse("HRN-40"), "I did all of HRN-40", Actor.CAPTAIN);
        assertThat(home.stepsAfterLanding().open()).isEmpty();
    }

    @Test
    void showsTheOpenStepsOfItsWorkKeyInTheBriefOfTheNextTaskOnIt() throws IOException {
        writeTheDeliveryNote(STEPS_NOTE);
        theCaptainMerges();
        home.stepsAfterLanding().close(LAMP, 1, "I ran the script", Actor.PRIMARY);

        DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3"));

        assertThat(Files.readString(home.workersRoot().taskDirectory(new TaskId("hang-lamp")).resolve("brief.md"))).contains(
                "These steps of other tasks on `HRN-3` or in its plan are already open, and EDI refuses a step equal to one of them,"
                        + " so never repeat one:\n- `step:fit-lamp:2` Restart the gateway.\n")
                .doesNotContain("step:fit-lamp:1");
    }

    private void writeTheDeliveryNote(String note) throws IOException {
        Path directoryOfTheTask = home.workersRoot().taskDirectory(LAMP);
        Files.createDirectories(directoryOfTheTask);
        Files.writeString(directoryOfTheTask.resolve("report.md"), note);
    }

    private MergedWork theCaptainMerges() throws IOException {
        Delivery delivery = home.deliveries().of(LAMP).orElseThrow();
        home.forge().merges(delivery.address(), squashedOntoMain());
        return home.followMerges().mergedSaysTheCaptain("fit-lamp", Actor.PRIMARY);
    }

    private void listed(String task, String step) {
        home.events().record(new StepsAfterLandingListed(new TaskId(task), List.of(WrittenStep.unmarked(step)), List.of(), List.of()), Actor.CORE, home.clock().now());
    }

    private StepsAfterLandingListed listing() {
        return home.events().stepEventsAfterMerges().stream().filter(StepsAfterLandingListed.class::isInstance).map(StepsAfterLandingListed.class::cast)
                .reduce((first, second) -> second).orElseThrow();
    }

    private List<StepAfterLandingClosed> closings() {
        return home.events().stepEventsAfterMerges().stream().filter(StepAfterLandingClosed.class::isInstance).map(StepAfterLandingClosed.class::cast).toList();
    }

    private String sitrepText() {
        return PresenterFixtures.captainReportPresenter().text(new CaptainReport(home.fleetSnapshot().snapshot(), ReportWidth.standard(),
                Presence.presentSince(TestHome.START), null, null, null, null));
    }

    private String digestText() {
        return PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));
    }

    private ConsoleSitrep consoleSitrep() {
        return PresenterFixtures.sitrepConsolePresenter().present(home.fleetSnapshot().snapshot(), TestHome.START, ManualClock.UTC, "laptop",
                CaptainAddress.DEFAULT, Presence.presentSince(TestHome.START), SpeechState.off(TestHome.START), _ -> Map.of(), _ -> Map.of());
    }

    private List<StepAfterLandingWaiting> waitingSteps() {
        return stepsOf(home.fleetSnapshot().snapshot().waiting());
    }

    private List<StepAfterLandingWaiting> openStepsWaitingAfterARestart() throws IOException {
        return stepsOf(home.restarted().fleetSnapshot().snapshot().waiting());
    }

    private static List<StepAfterLandingWaiting> stepsOf(WaitingOnTheCaptain waiting) {
        return waiting.boxesOfSteps().stream().flatMap(box -> box.openSteps().stream()).toList();
    }

    private String squashedOntoMain() throws IOException {
        upstream.run("fetch", "--quiet", copy.root().toString(), "HEAD");
        upstream.run("merge", "--quiet", "--squash", "FETCH_HEAD");
        return upstream.commit("Fit the lamp, squashed").head();
    }
}
