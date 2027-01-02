package io.github.ythibos.edi.application.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.OpenIssue;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.dispatch.CaptainOverride;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.SliceDispatched;
import io.github.ythibos.edi.domain.plan.PlanDraft;
import io.github.ythibos.edi.domain.plan.PlanGo;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.plan.SliceDraft;
import io.github.ythibos.edi.domain.plan.SliceWait;
import io.github.ythibos.edi.domain.presence.Mandate;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.AwaitedStage;
import io.github.ythibos.edi.domain.task.Hold;
import io.github.ythibos.edi.domain.task.HoldUntil;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class DispatchEligibleSlicesTest {

    private static final String URGENT_AT_XHIGH = "claude-opus-5-5 at xhigh, chosen by the rule for urgent work on implementation, with the effort word for the"
            + " plan HRN-40";
    private static final TaskId FIT_LAMP = new TaskId("fit-the-lamp");
    private static final TaskId PAINT_LAMP = new TaskId("paint-the-lamp");
    private static final TaskId OIL_GATE = new TaskId("oil-the-gate");
    private static final SliceWait NONE = new SliceWait.None();
    private static final Route SONNET_HIGH = new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH);
    private static final Route SONNET_XHIGH = new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.XHIGH);

    @TempDir
    private Path directory;

    @Test
    void dispatchesTwoOfThreeEligibleSlicesWithinACapacityOfTwoAndTheThirdOnceOneIsDelivered() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlices(2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);

        List<SliceDispatched> firstRound = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();
        List<SliceDispatched> whileBothWork = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();
        delivers(home, FIT_LAMP);
        List<SliceDispatched> onceOneIsDelivered = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(firstRound).extracting(SliceDispatched::task).containsExactly(FIT_LAMP, PAINT_LAMP);
        assertThat(whileBothWork).isEmpty();
        assertThat(home.tasks().get(FIT_LAMP).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(onceOneIsDelivered).extracting(SliceDispatched::task).containsExactly(OIL_GATE);
        assertThat(home.tasks().get(OIL_GATE).stage()).isEqualTo(TaskStage.WORKING);
        assertThat(wakesOf(home, WakeKind.SLICE_DISPATCHED)).extracting(Wake::task, Wake::detail).containsExactly(
                tuple(FIT_LAMP, "1 of the HRN-40 plan"),
                tuple(PAINT_LAMP, "2 of the HRN-40 plan"),
                tuple(OIL_GATE, "3 of the HRN-40 plan"));
    }

    @Test
    void dispatchesNeitherAHeldSliceNorOneWhoseWaitIsNotMet() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlices(2, promoteChosen(home), new SliceWait.After(1, AwaitedStage.MERGED), NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        home.tasks().update(home.tasks().get(OIL_GATE).held(new Hold.Approval("the gate needs a yes", HoldUntil.captainsWord(),
                TestHome.START)));

        List<SliceDispatched> dispatched = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(dispatched).extracting(SliceDispatched::task).containsExactly(FIT_LAMP);
        assertThat(home.tasks().get(PAINT_LAMP).stage()).isEqualTo(TaskStage.QUEUED);
        assertThat(home.tasks().get(OIL_GATE).stage()).isEqualTo(TaskStage.QUEUED);
        assertThat(home.dispatches().of(PAINT_LAMP)).isEmpty();
        assertThat(home.dispatches().of(OIL_GATE)).isEmpty();
    }

    @Test
    void dispatchesNothingWhileItsProjectRunsAsManyWorkersAsItsCapacity() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory).registering("""
                projects:
                  - name: harness
                    validation: edi
                    tracker: { kind: edi, projectKey: HRN }
                    forge: { kind: github, path: example-owner/harness, account: example-owner }
                    base: main
                    capacity: 1
                """);
        home.addPlan().add(threeSlices(1, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        WorkerFixtures.dispatchedShip(home, "fit-horn", "HRN-3");

        List<SliceDispatched> whileTheProjectIsFull = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(whileTheProjectIsFull).isEmpty();
        assertThat(home.dispatches().deferred()).isEmpty();
        assertThat(home.tasks().get(FIT_LAMP).stage()).isEqualTo(TaskStage.QUEUED);
        assertThat(wakesOf(home, WakeKind.SLICE_NOT_DISPATCHED)).isEmpty();
    }

    @Test
    void dispatchesNothingWhileTheCaptainIsAwayAndTheWorkersAreAtTheirCap() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlices(2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        home.presenceStore().save(Presence.presentSince(TestHome.START).away(new Mandate("Carry on with the lamp.", 0), TestHome.START));

        List<SliceDispatched> whileAway = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(whileAway).isEmpty();
        assertThat(home.dispatches().deferred()).isEmpty();
        assertThat(wakesOf(home, WakeKind.SLICE_NOT_DISPATCHED)).isEmpty();
    }

    @Test
    void tellsThePrimaryOnceOfASliceItCannotDispatchAndGivesItsPlaceToTheNextEligibleSlice() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlices(2, promoteChosen(home), NONE, NONE, new CategoryId("tidying")), Actor.PRIMARY);
        DispatchEligibleSlices eligibleSlices = home.dispatchEligibleSlices();

        List<SliceDispatched> firstRound = eligibleSlices.dispatchWhereThePlansHaveRoom();
        delivers(home, FIT_LAMP);
        List<SliceDispatched> secondRound = eligibleSlices.dispatchWhereThePlansHaveRoom();

        assertThat(firstRound).extracting(SliceDispatched::task).containsExactly(FIT_LAMP, OIL_GATE);
        assertThat(secondRound).isEmpty();
        assertThat(wakesOf(home, WakeKind.SLICE_NOT_DISPATCHED)).extracting(Wake::task).containsExactly(PAINT_LAMP);
    }

    @Test
    void tellsThePrimaryTheCommandWhenTheItemOfASliceIsNotReadAndDispatchesItOnceItIs() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        String item = "| Field | Value |\n|---|---|\n| Size | M |\n";
        home.addPlan().add(new PlanDraft(new PlanHeading(WorkKey.parse("HRN-40"), "Light the harbour", new ProjectName("harness"),
                "docs/research/HRN-40-plan.md", promoteChosen(home), 1, null), List.of(
                        new SliceDraft(1, "Fit the lamp", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-41"), item, NONE))), Actor.PRIMARY);
        DispatchEligibleSlices eligibleSlices = home.dispatchEligibleSlices();

        List<SliceDispatched> beforeTheReading = eligibleSlices.dispatchWhereThePlansHaveRoom();
        home.itemReadOf(FIT_LAMP);
        List<SliceDispatched> afterIt = eligibleSlices.dispatchWhereThePlansHaveRoom();

        assertThat(beforeTheReading).isEmpty();
        assertThat(wakesOf(home, WakeKind.SLICE_NOT_DISPATCHED)).singleElement().extracting(Wake::detail).asString()
                .contains("edi task questions fit-the-lamp --none");
        assertThat(afterIt).extracting(SliceDispatched::task).containsExactly(FIT_LAMP);
    }

    @Test
    void triesASliceWhoseLaunchFailedAgainTheNextRoundWithinACapacityOfOne() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        SliceWait afterTheLamp = new SliceWait.After(1, AwaitedStage.MERGED);
        home.addPlan().add(threeSlices(1, promoteChosen(home), afterTheLamp, afterTheLamp, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        DispatchEligibleSlices eligibleSlices = home.dispatchEligibleSlices();
        home.runtime().duringTheNextLaunch(() -> {
            throw new IllegalStateException("The terminal multiplexer is gone.");
        });

        List<SliceDispatched> whenTheLaunchFails = eligibleSlices.dispatchWhereThePlansHaveRoom();
        List<SliceDispatched> theNextRound = eligibleSlices.dispatchWhereThePlansHaveRoom();

        assertThat(whenTheLaunchFails).isEmpty();
        assertThat(wakesOf(home, WakeKind.SLICE_NOT_DISPATCHED)).extracting(Wake::task).containsExactly(FIT_LAMP);
        assertThat(theNextRound).extracting(SliceDispatched::task).containsExactly(FIT_LAMP);
        assertThat(home.tasks().get(FIT_LAMP).stage()).isEqualTo(TaskStage.WORKING);
    }

    @Test
    void dispatchesNothingUntilTheCaptainAnswersThePlansDecisionWithPromoteAndSaysWhyOnce() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        DecisionNumber go = raisedOnTheSurvey(home);
        home.addPlan().add(threeSlices(2, new PlanGo.AnsweredDecision(go), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        DispatchEligibleSlices eligibleSlices = home.dispatchEligibleSlices();

        List<SliceDispatched> beforeTheAnswer = eligibleSlices.dispatchWhereThePlansHaveRoom();
        List<SliceDispatched> stillBeforeIt = eligibleSlices.dispatchWhereThePlansHaveRoom();
        answersPromote(home, go);
        List<SliceDispatched> afterTheAnswer = eligibleSlices.dispatchWhereThePlansHaveRoom();

        assertThat(beforeTheAnswer).isEmpty();
        assertThat(stillBeforeIt).isEmpty();
        assertThat(wakesOf(home, WakeKind.SLICE_NOT_DISPATCHED)).extracting(Wake::task, Wake::detail).containsExactly(tuple(FIT_LAMP,
                "1 of the HRN-40 plan: The plan HRN-40 dispatches no slice by itself, as its go cites D1, which the captain has not answered with an option"
                        + " that authorises promote; a plan's go is a decision the captain answered with an option that authorises promote raised on a task"
                        + " keyed by the plan's umbrella key, or a message the captain typed, cited when the plan is entered."));
        assertThat(afterTheAnswer).extracting(SliceDispatched::task).containsExactly(FIT_LAMP, PAINT_LAMP);
    }

    @Test
    void dispatchesNothingUnderAPromoteAnswerToADecisionRaisedOnAnotherKey() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        DecisionNumber elsewhere = raisedOnAScoutKeyed(home, "survey-pier", "HRN-30");
        answersPromote(home, elsewhere);
        home.addPlan().add(threeSlices(2, new PlanGo.AnsweredDecision(elsewhere), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);

        List<SliceDispatched> dispatched = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(dispatched).isEmpty();
        assertThat(wakesOf(home, WakeKind.SLICE_NOT_DISPATCHED)).extracting(Wake::detail).singleElement().asString()
                .contains("its go cites D1, which was raised on survey-pier, not on a task keyed HRN-40");
    }

    @Test
    void dispatchesNothingForAPlanWhoseGoCitesNoStoredWordOfTheCaptain() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlices(2, PlanGo.named("Q13 A, in chat"), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);

        List<SliceDispatched> dispatched = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(dispatched).isEmpty();
        assertThat(home.dispatches().of(FIT_LAMP)).isEmpty();
        assertThat(wakesOf(home, WakeKind.SLICE_NOT_DISPATCHED)).extracting(Wake::detail).singleElement().asString()
                .contains("its go, \"Q13 A, in chat\", cites no stored word of the captain");
    }

    @Test
    void dispatchesAPlanWhoseGoIsAMessageTheCaptainTyped() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "Ship the harbour plan, every slice of it.", null);
        home.addPlan().add(threeSlices(2, PlanGo.named("the captain's go in chat"), NONE, NONE, CategoryId.IMPLEMENTATION), new Citation.WholeMessage(1),
                new CallingSession(session), Actor.PRIMARY);

        List<SliceDispatched> dispatched = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(home.plans().get(WorkKey.parse("HRN-40")).heading().go()).isEqualTo(new PlanGo.CitedMessage(session, 1, "the captain's go in chat"));
        assertThat(dispatched).extracting(SliceDispatched::task).containsExactly(FIT_LAMP, PAINT_LAMP);
    }

    @Test
    void dispatchesEverySliceAtThePlansEffortAfterOneWordOnThePlanAndKeepsItOnARelaunchInALaterSession() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlicesAt(EffortLevel.XHIGH, 2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        captainSaysForThePlan(home, "The harbour plan runs at xhigh.");

        List<SliceDispatched> dispatched = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(dispatched).extracting(SliceDispatched::task).containsExactly(FIT_LAMP, PAINT_LAMP);
        assertThat(routeOf(home, FIT_LAMP)).isEqualTo(SONNET_XHIGH);
        assertThat(routeOf(home, PAINT_LAMP)).isEqualTo(SONNET_XHIGH);
        assertThat(home.workers().latestOf(FIT_LAMP).orElseThrow().route()).isEqualTo(SONNET_XHIGH);
        home.runtime().closeEveryWindow();
        startsAPrimarySession(home);
        home.relaunchWorker().relaunch(TaskReference.parse(FIT_LAMP.value()), Actor.PRIMARY);
        assertThat(home.workers().latestOf(FIT_LAMP).orElseThrow().route()).isEqualTo(SONNET_XHIGH);
        assertThat(home.workers().latestOf(FIT_LAMP).orElseThrow().id().incarnation()).isEqualTo(2);
    }

    @Test
    void dispatchesASliceForTheFirstTimeInALaterSessionAtThePlansEffortOnTheWordOnThePlan() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlicesAt(EffortLevel.XHIGH, 2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        CallingSession heard = captainSaysForThePlan(home, "The harbour plan runs at xhigh.");
        home.primaryHooks().sessionEnded(heard.id(), null);
        startsAPrimarySession(home);

        List<SliceDispatched> dispatched = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(dispatched).extracting(SliceDispatched::task).containsExactly(FIT_LAMP, PAINT_LAMP);
        assertThat(routeOf(home, FIT_LAMP)).isEqualTo(SONNET_XHIGH);
        assertThat(home.workers().latestOf(PAINT_LAMP).orElseThrow().route()).isEqualTo(SONNET_XHIGH);
    }

    @Test
    void liftsAnUrgentSliceOnTheModelForUrgentWorkAndNamesThatRule() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlicesAt(EffortLevel.XHIGH, 2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        CallingSession session = captainSaysForThePlan(home, "The harbour plan runs at xhigh.");
        becomesUrgent(home);

        assertThat(previewedBrief(home, session)).contains("- Model: " + URGENT_AT_XHIGH + "\n");
        home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(routeOf(home, FIT_LAMP)).hasToString("claude-opus-5-5 at xhigh");
        assertThat(routeOf(home, PAINT_LAMP)).isEqualTo(SONNET_XHIGH);
    }

    @Test
    void relaunchesALiftedSliceThatBecameUrgentOnTheModelForUrgentWorkAtThePlansEffort() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlicesAt(EffortLevel.XHIGH, 2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        captainSaysForThePlan(home, "The harbour plan runs at xhigh.");
        home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();
        assertThat(routeOf(home, FIT_LAMP)).isEqualTo(SONNET_XHIGH);
        becomesUrgent(home);
        home.runtime().closeEveryWindow();

        assertThat(home.relaunchWorker().relaunch(TaskReference.parse(FIT_LAMP.value()), Actor.PRIMARY).route()).hasToString(URGENT_AT_XHIGH);
    }

    @Test
    void refusesAnOverrideAboveHighOnAHandDispatchOfASliceWithoutAWordOnItsOwnTask() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlicesAt(EffortLevel.XHIGH, 2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        CallingSession session = captainSaysForThePlan(home, "The harbour plan runs at xhigh.");
        CaptainOverride max = new CaptainOverride(new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.MAX), "the captain asked for max");

        assertThatThrownBy(() -> home.dispatchTask().dispatch(TaskReference.parse(FIT_LAMP.value()),
                new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), max), session, Actor.PRIMARY))
                .isInstanceOf(Refusal.class)
                .hasMessage("To run one task above high, the effort ceiling, you need the captain's word on fit-the-lamp in this session recorded for it:"
                        + " record it with edi captain said --task fit-the-lamp --for effort-above-high --message <n>,"
                        + " or have the captain choose a dialog option that opens with effort-above-high and names fit-the-lamp and no other task.");
        assertThat(home.dispatches().of(FIT_LAMP)).isEmpty();
    }

    @Test
    void refusesATaskOutsideThePlanAboveHighWhateverTheWordOnThePlan() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlicesAt(EffortLevel.XHIGH, 2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        home.storing(List.of(WorkerFixtures.queuedShip("fit-horn", "harness", "HRN-4")));
        CallingSession session = captainSaysForThePlan(home, "The harbour plan runs at xhigh.");
        CaptainOverride xhigh = new CaptainOverride(SONNET_XHIGH, "the captain asked for xhigh");

        assertThatThrownBy(() -> home.dispatchTask().dispatch(TaskReference.parse("fit-horn"),
                new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), xhigh), session, Actor.PRIMARY))
                .isInstanceOf(Refusal.class)
                .hasMessage("To run one task above high, the effort ceiling, you need the captain's word on fit-horn in this session recorded for it:"
                        + " record it with edi captain said --task fit-horn --for effort-above-high --message <n>,"
                        + " or have the captain choose a dialog option that opens with effort-above-high and names fit-horn and no other task.");
        assertThat(home.dispatches().of(new TaskId("fit-horn"))).isEmpty();
    }

    @Test
    void dispatchesNoSliceAboveHighWithoutTheWordOnThePlanAndSaysHowToRecordIt() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlicesAt(EffortLevel.XHIGH, 2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        startsAPrimarySession(home);

        List<SliceDispatched> dispatched = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(dispatched).isEmpty();
        assertThat(home.dispatches().of(FIT_LAMP)).isEmpty();
        assertThat(wakesOf(home, WakeKind.SLICE_NOT_DISPATCHED)).extracting(Wake::task).containsExactly(FIT_LAMP, PAINT_LAMP, OIL_GATE);
        assertThat(wakesOf(home, WakeKind.SLICE_NOT_DISPATCHED)).extracting(Wake::detail).allSatisfy(detail -> assertThat(detail)
                .contains("The plan HRN-40 names an effort above high, so its slices need the captain's word on the plan recorded for effort-above-high:"
                        + " record it with edi captain said --plan HRN-40 --for effort-above-high --message <n>."));
    }

    @Test
    void refusesToPreviewTheBriefOfASliceAboveHighWithoutTheWordOnThePlanAsItsDispatchIsRefused() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlicesAt(EffortLevel.XHIGH, 2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        CallingSession session = startsAPrimarySession(home);

        assertThatThrownBy(() -> previewedBrief(home, session))
                .isInstanceOf(Refusal.class)
                .hasMessage("The plan HRN-40 names an effort above high, so its slices need the captain's word on the plan recorded for effort-above-high:"
                        + " record it with edi captain said --plan HRN-40 --for effort-above-high --message <n>.");
        assertThat(home.dispatches().of(FIT_LAMP)).isEmpty();
    }

    @Test
    void previewsTheBriefOfASliceAtThePlansEffortOnTheWordOnThePlan() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlicesAt(EffortLevel.XHIGH, 2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        CallingSession session = captainSaysForThePlan(home, "The harbour plan runs at xhigh.");

        assertThat(previewedBrief(home, session))
                .contains("- Model: claude-sonnet-5-5 at xhigh, chosen by the captain's override: the effort word for the plan HRN-40\n");
    }

    @Test
    void dispatchesAPlanThatNamesNoEffortAtItsCategoryRouteWhateverWordIsOnThePlan() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.addPlan().add(threeSlices(2, promoteChosen(home), NONE, NONE, CategoryId.IMPLEMENTATION), Actor.PRIMARY);
        captainSaysForThePlan(home, "The harbour plan runs at xhigh.");

        List<SliceDispatched> dispatched = home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(dispatched).extracting(SliceDispatched::task).containsExactly(FIT_LAMP, PAINT_LAMP);
        assertThat(home.dispatches().of(FIT_LAMP).orElseThrow().captainsOverride()).isNull();
        assertThat(home.workers().latestOf(FIT_LAMP).orElseThrow().route()).isEqualTo(SONNET_HIGH);
    }

    @Test
    void asksASliceForTheCriteriaOfItsOwnIssueAndNeverForThoseOfThePlansUmbrella() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        home.forge().holdsTheIssueKeyed(WorkKey.parse("HRN-40"), "## Acceptance criteria\n\n1. The whole harbour is lit.\n");
        home.forge().holdsTheIssueKeyed(WorkKey.parse("HRN-41"), "## Acceptance criteria\n\n1. It lights.\n2. It dims.\n");
        PlanHeading heading = new PlanHeading(WorkKey.parse("HRN-40"), "Light the harbour", new ProjectName("harness"), "docs/research/HRN-40-plan.md",
                promoteChosen(home), 2, null);
        home.addPlan().add(new PlanDraft(heading, List.of(
                new SliceDraft(1, "Fit the lamp", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-41"), "", NONE),
                new SliceDraft(2, "Paint the lamp", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-40"), "", NONE))), Actor.PRIMARY);

        home.dispatchEligibleSlices().dispatchWhereThePlansHaveRoom();

        assertThat(Files.readString(home.workersRoot().taskDirectory(FIT_LAMP).resolve("brief.md"))).contains("numbers its acceptance criteria 1 to 2");
        assertThat(Files.readString(home.workersRoot().taskDirectory(PAINT_LAMP).resolve("brief.md"))).doesNotContain("numbers its acceptance criteria");
    }

    private static PlanDraft threeSlices(int capacity, PlanGo go, SliceWait paintWaits, SliceWait gateWaits, CategoryId paintCategory) {
        return threeSlicesAt(null, capacity, go, paintWaits, gateWaits, paintCategory);
    }

    private static PlanDraft threeSlicesAt(EffortLevel effort, int capacity, PlanGo go, SliceWait paintWaits, SliceWait gateWaits, CategoryId paintCategory) {
        PlanHeading heading = new PlanHeading(WorkKey.parse("HRN-40"), "Light the harbour", new ProjectName("harness"), "docs/research/HRN-40-plan.md",
                go, capacity, effort);
        return new PlanDraft(heading, List.of(
                new SliceDraft(1, "Fit the lamp", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-41"), "Use the brass fittings.", NONE),
                new SliceDraft(2, "Paint the lamp", paintCategory, WorkKey.parse("HRN-42"), "", paintWaits),
                new SliceDraft(3, "Oil the gate", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-43"), "", gateWaits)));
    }

    private static void becomesUrgent(TestHome home) {
        home.forge().holdsTheIssue(new RegisteredForge(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), "example-owner"),
                new OpenIssue("HRN-41 Fit the lamp", List.of("priority-1-urgent")));
    }

    private static CallingSession captainSaysForThePlan(TestHome home, String words) {
        CallingSession session = startsAPrimarySession(home);
        home.primaryHooks().promptSubmitted(session.id(), null, PromptId.UNNAMED, words, null);
        int typed = home.captainMessages().sentIn(session.id()).messages().getLast().number();
        home.captainsWord().record(session, new Citation.WholeMessage(typed), null, WorkKey.parse("HRN-40"), CaptainWordAct.EFFORT_ABOVE_HIGH, Actor.PRIMARY);
        return session;
    }

    private static CallingSession startsAPrimarySession(TestHome home) {
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        return new CallingSession(session);
    }

    private static Route routeOf(TestHome home, TaskId slice) {
        return home.dispatches().of(slice).orElseThrow().captainsOverride().route();
    }

    private static String previewedBrief(TestHome home, CallingSession session) {
        return home.dispatchTask().previewBrief(TaskReference.parse(FIT_LAMP.value()), new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), null),
                session);
    }

    private static PlanGo promoteChosen(TestHome home) {
        DecisionNumber go = raisedOnTheSurvey(home);
        answersPromote(home, go);
        return new PlanGo.AnsweredDecision(go);
    }

    private static DecisionNumber raisedOnTheSurvey(TestHome home) {
        return raisedOnAScoutKeyed(home, "survey-harbour", "HRN-40");
    }

    private static DecisionNumber raisedOnAScoutKeyed(TestHome home, String scout, String key) {
        home.storing(List.of(WorkerFixtures.queued(scout, TaskKind.SCOUT, "harness", key)));
        return home.raiseDecision().raise(TaskReference.parse(scout), Cards.authorising("Ship the plan?", CaptainWordAct.PROMOTE), Actor.PRIMARY);
    }

    private static void answersPromote(TestHome home, DecisionNumber go) {
        home.answerDecision().answer(new TaskReference.ByDecision(go), new GivenAnswer("A: ship the plan", new OptionKey('A'), "", AnswerChannel.CONSOLE),
                Actor.CAPTAIN);
    }

    private static void delivers(TestHome home, TaskId slice) throws IOException {
        Worker worker = home.workers().latestOf(slice).orElseThrow();
        WorkerFixtures.opensTheDraftOf(home, worker);
        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "The lamp is fitted.");
    }

    private static List<Wake> wakesOf(TestHome home, WakeKind kind) {
        return home.wakes().unacknowledged().stream().map(queued -> queued.wake()).filter(wake -> wake.kind() == kind).toList();
    }
}
