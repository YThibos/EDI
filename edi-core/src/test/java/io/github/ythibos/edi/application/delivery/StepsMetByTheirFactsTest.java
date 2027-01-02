package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.application.delivery.FollowMerges.MergedWork;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.AnswerToAnAsk;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepFactReadable;
import io.github.ythibos.edi.domain.event.DomainEvent.StepFactUnreadable;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.event.DomainEvent.StoryPushed;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep;
import io.github.ythibos.edi.web.console.ConsoleSitrep.StepCheckShown;

@Tag("adapter")
class StepsMetByTheirFactsTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final CallKey.OfAStep FIRST = new CallKey.OfAStep(LAMP, 1);
    private static final String ASK = "Word (another team): Ask the harbour team for the tide table.";
    private static final String WHERE_AND_UNDO = "\n   - Where: the harbour office\n   - Undo: withdraw the request\n";
    private static final String TWELVE_STOPS = "setting machine.yaml walkThrough.mostStops = 12";
    private static final String TWELVE_STOPS_HELD = "machine.yaml in the config directory holds walkThrough.mostStops = 12";

    @TempDir
    private Path directory;

    private TestHome home;
    private Worker worker;
    private FixtureRepository upstream;
    private FixtureRepository copy;

    @BeforeEach
    void openTheDraftOfTheLamp() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory).requiringDeliveryNotes();
        upstream = FixtureRepository.at(directory.resolve("upstream/harness"));
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        copy = DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        worker = dispatched.launched().worker();
        WorkerFixtures.opensTheDraftOf(home, worker);
    }

    @Test
    void refusesADoneWithAStepThatIsAlreadyMetSayingWhatShowsIt() throws IOException {
        walkThroughHolds(12);
        note(ASK + metOnce(TWELVE_STOPS));

        assertThat(done()).isInstanceOf(Refusal.class)
                .hasMessageContaining("step 1 after the merge is already met, since " + TWELVE_STOPS_HELD + ", so drop it");
    }

    @Test
    void refusesADoneWithALookThatNamesAFact() throws IOException {
        note("Look (looks): See the lamp hang above the quay." + metOnce(TWELVE_STOPS));

        assertThat(done()).isInstanceOf(Refusal.class).hasMessageContaining("step 1 after the merge names a fact on a `Look`, which only the captain's own tick closes");
    }

    @Test
    void neverTicksALookOnAFactThatHolds() {
        home.events().record(new StepsAfterLandingListed(LAMP, List.of(new WrittenStep(StepKind.LOOK, "looks", "See the lamp glow.", "story fit-lamp", List.of())),
                List.of(), List.of()), Actor.CORE, home.clock().now());
        theStoryIsPushed();

        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(open()).hasSize(1);
        assertThat(checkedForYou()).isEmpty();
    }

    @Test
    void acceptsADoneWhoseStepNamesAFactThatDoesNotHoldYetOrCannotBeRead() throws IOException {
        note(ASK + metOnce(TWELVE_STOPS), "Word (server): Restart the gateway on the test server." + metOnce("installed fit-lamp"));

        assertThat(done()).isNull();
    }

    @Test
    void ticksAStepInTheDeliveryRoundOnceItsFactHoldsWithTheFactAsItsEvidence() throws IOException {
        mergedWith(ASK + metOnce(TWELVE_STOPS));
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();
        assertThat(open()).hasSize(1);

        walkThroughHolds(12);
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(open()).isEmpty();
        assertThat(stepsOnTheList()).isEmpty();
        assertThat(checkedForYou()).singleElement().satisfies(checked -> {
            assertThat(checked.step().check()).isEqualTo(new StepCheckShown("met", null, null, TWELVE_STOPS_HELD, home.clock().now()));
            assertThat(checked.step().pieces()).extracting(ConsoleSitrep.Piece::text).contains(TWELVE_STOPS);
        });
    }

    @Test
    void ticksAStepThatIsMetAtTheMergeBeforeItEverShows() throws IOException {
        note(ASK + metOnce(TWELVE_STOPS));
        assertThat(done()).isNull();
        walkThroughHolds(12);

        MergedWork merged = theCaptainMerges();

        assertThat(merged.stepsAfterLanding()).isEmpty();
        assertThat(checkedForYou()).hasSize(1);
        assertThat(home.eventTypesOf(LAMP)).containsSubsequence("StepsAfterLandingListed", "StepAfterLandingMet");
    }

    @Test
    void wakesThePrimaryOnlyForTheChecksWhoseFactDoesNotHoldAtTheMergeYet() throws IOException {
        note("Check: `lamp status` -> it burns." + metOnce(TWELVE_STOPS), "Check: `horn status` -> it blows.");
        assertThat(done()).isNull();
        walkThroughHolds(12);

        theForgeMerges();
        home.followMerges().watchTheOpenDrafts();

        assertThat(home.wakes().unacknowledged()).extracting(QueuedWake::wake).filteredOn(wake -> wake.kind() == WakeKind.CHECKS_TO_RUN)
                .extracting(Wake::detail).containsExactly("step:fit-lamp:2 the worker's words: \"`horn status` -> it blows.\"");
    }

    @Test
    void leavesAStepTheCaptainPutBackWithHimWhateverItsFactSays() throws IOException {
        mergedWith(ASK + metOnce(TWELVE_STOPS));
        walkThroughHolds(12);
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        home.checkSteps().putBack(FIRST, Actor.CAPTAIN);
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(stepsOnTheList()).singleElement().satisfies(step -> {
            assertThat(step.check()).isEqualTo(new StepCheckShown("put-back", null, null, TWELVE_STOPS_HELD, home.clock().now()));
            assertThat(step.waitsSince()).isNotNull();
        });
        assertThat(checkedForYou()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource
    void ticksAnAskOnceItsFactHoldsWhateverTheCaptainAnswered(AnswerToAnAsk answer) throws IOException {
        mergedWith(ASK + metOnce(TWELVE_STOPS));
        home.answerAnAsk().answer(FIRST, answer, Actor.CAPTAIN);

        walkThroughHolds(12);
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(open()).isEmpty();
        assertThat(checkedForYou()).singleElement().extracting(checked -> checked.step().check().because()).isEqualTo(TWELVE_STOPS_HELD);
    }

    @ParameterizedTest
    @EnumSource
    void neverTicksAnAskHePutBackOnItsFactWhateverHeAnswersNext(AnswerToAnAsk answer) throws IOException {
        mergedWith(ASK + metOnce(TWELVE_STOPS));
        walkThroughHolds(12);
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();
        home.checkSteps().putBack(FIRST, Actor.CAPTAIN);

        home.answerAnAsk().answer(FIRST, answer, Actor.CAPTAIN);
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(open()).hasSize(1);
        assertThat(checkedForYou()).isEmpty();
    }

    @Test
    void leavesAStepWhoseFactItCannotReadOnTheListAndSaysSoOnceUntilItCanReadItAgain() throws IOException {
        MergeRequestView tides = tidesRequest();
        mergedWith(ASK + metOnce("merged " + tides.address().url()));
        assertThat(stepsOnTheList()).extracting(ConsoleSitrep.Step::factUnreadable).containsOnlyNulls();

        home.forge().cannotShow(tides.address());
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(stepsOnTheList()).singleElement().satisfies(step -> {
            assertThat(step.done()).isFalse();
            assertThat(step.factUnreadable()).contains("the repository is unreachable");
            assertThat(step.waitsSince()).isNotNull();
        });
        assertThat(home.events().stepEventsAfterMerges()).filteredOn(StepFactUnreadable.class::isInstance).hasSize(1);

        home.forge().showsAgain(tides.address());
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(stepsOnTheList()).extracting(ConsoleSitrep.Step::factUnreadable).containsOnlyNulls();
        assertThat(home.events().stepEventsAfterMerges()).filteredOn(StepFactReadable.class::isInstance).hasSize(1);
    }

    @Test
    void readsARequestOfARegisteredProjectAsMergedOnlyOnceItIsInItsBase() throws IOException {
        MergeRequestView tides = tidesRequest();
        mergedWith(ASK + metOnce("merged " + tides.address().url()));
        assertThat(open()).hasSize(1);

        home.forge().merges(tides.address(), "c".repeat(40));
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(checkedForYou()).singleElement().extracting(checked -> checked.step().check().because())
                .isEqualTo("the forge shows " + tides.address().url() + " merged into its base");
    }

    @Test
    void readsNoRequestOfAProjectTheRegistryDoesNotHold() throws IOException {
        mergedWith(ASK + metOnce("merged https://forge.example.org/harbour/tides/pull/12"));

        assertThat(stepsOnTheList()).singleElement().extracting(ConsoleSitrep.Step::factUnreadable)
                .isEqualTo("https://forge.example.org/harbour/tides/pull/12 is a request of no registered project.");
    }

    @Test
    void ticksAStepOnceTheStoryOfTheTaskItNamesIsPushed() throws IOException {
        mergedWith(ASK + metOnce("story fit-lamp"));
        assertThat(open()).hasSize(1);

        theStoryIsPushed();
        home.judgeStepsByTheirFacts().judgeEveryOpenStep();

        assertThat(checkedForYou()).singleElement().extracting(checked -> checked.step().check().because())
                .isEqualTo("the story of HRN-3 was pushed to the tracker from stories/HRN-3.md");
    }

    @Test
    void saysOfAFactAboutATaskItDoesNotKnowThatItCannotBeRead() throws IOException {
        mergedWith(ASK + metOnce("story paint-moon"));

        assertThat(stepsOnTheList()).singleElement().extracting(ConsoleSitrep.Step::factUnreadable).asString().contains("paint-moon");
    }

    @Test
    void saysHowLongAStepNoFactCanJudgeHasWaitedAndNotOneThatAFactJudges() throws IOException {
        Instant merged = home.clock().now();
        mergedWith(ASK, "Word (server): Raise the limit of the walk-through." + metOnce(TWELVE_STOPS));
        home.clock().advance(Duration.ofDays(3));

        assertThat(stepsOnTheList()).extracting(ConsoleSitrep.Step::waitsSince).containsExactly(merged, null);
    }

    @Test
    void saysInTheDigestOfThePrimaryThatTheFactOfACheckCannotBeRead() throws IOException {
        mergedWith("Check: `lamp status` -> it burns." + metOnce("installed fit-lamp"));

        assertThat(PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root())))
                .contains("its fact cannot be read: fit-lamp changes another project than EDI, so no installed build holds it.");
    }

    @Test
    void saysInTheDigestOfThePrimaryThatTheFactOfAnActHeSaidDoItToCannotBeRead() throws IOException {
        mergedWith(ASK + metOnce("installed fit-lamp"));

        home.answerAnAsk().answer(FIRST, AnswerToAnAsk.DO_IT, Actor.CAPTAIN);

        assertThat(stepsOnTheList()).isEmpty();
        assertThat(PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root())))
                .contains("its fact cannot be read: fit-lamp changes another project than EDI, so no installed build holds it.");
    }

    private static String metOnce(String fact) {
        return " Met once: `" + fact + "`.";
    }

    private void theStoryIsPushed() {
        home.events().record(new StoryPushed(LAMP, WorkKey.parse("HRN-3"), "stories/HRN-3.md"), Actor.CORE, home.clock().now());
    }

    private MergeRequestView tidesRequest() {
        return home.forge().opensAReadyMergeRequest(home.registry().entryOf(home.tasks().get(LAMP).intake().projects().getFirst()).requireForge(),
                BranchName.parse("feature/HRN-9"), new BaseBranch("main"), "b".repeat(40));
    }

    private void walkThroughHolds(int stops) throws IOException {
        Path profile = home.home().machineProfile();
        String before = Files.exists(profile) ? Files.readString(profile) : "";
        Files.writeString(profile, before + "\nwalkThrough:\n  mostStops: " + stops + "\n");
    }

    private void note(String... steps) throws IOException {
        StringBuilder written = new StringBuilder("## After the merge\n\n");
        List.of(steps).forEach(step -> written.append("1. ").append(step).append(step.startsWith("Word") ? WHERE_AND_UNDO : "\n"));
        Path directoryOfTheTask = Files.createDirectories(home.workersRoot().taskDirectory(LAMP));
        Files.writeString(directoryOfTheTask.resolve("report.md"),
                written + "\n## Proven before the merge\n\n- The lamp burns - `LampTest`\n\n## Added beyond the item\n\nNothing.\n");
    }

    private Throwable done() {
        return catchThrowable(() -> home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered."));
    }

    private void mergedWith(String... steps) throws IOException {
        note(steps);
        assertThat(done()).isNull();
        theCaptainMerges();
    }

    private MergedWork theCaptainMerges() throws IOException {
        theForgeMerges();
        return home.followMerges().mergedSaysTheCaptain("fit-lamp", Actor.PRIMARY);
    }

    private void theForgeMerges() throws IOException {
        Delivery delivery = home.deliveries().of(LAMP).orElseThrow();
        upstream.run("fetch", "--quiet", copy.root().toString(), "HEAD");
        upstream.run("merge", "--quiet", "--squash", "FETCH_HEAD");
        home.forge().merges(delivery.address(), upstream.commit("Fit the lamp, squashed").head());
    }

    private List<StepAfterLanding> open() {
        return home.stepsAfterLanding().openOf(LAMP);
    }

    private List<ConsoleSitrep.Step> stepsOnTheList() {
        ConsoleSitrep page = page();
        return Stream.concat(page.asks().stream().map(ConsoleSitrep.Ask::step), page.mergedDeliveries().stream().flatMap(delivery -> delivery.steps().stream())).toList();
    }

    private List<ConsoleSitrep.CheckedStep> checkedForYou() {
        return PresenterFixtures.sitrepConsolePresenter().checkedForYou(home.checkedForTheCaptain().latestFirst(), _ -> Map.of());
    }

    private ConsoleSitrep page() {
        return PresenterFixtures.sitrepConsolePresenter().present(home.fleetSnapshot().snapshot(), home.clock().now(), ManualClock.UTC, "laptop",
                CaptainAddress.DEFAULT, Presence.presentSince(TestHome.START), SpeechState.off(TestHome.START), _ -> Map.of(), _ -> Map.of());
    }
}
