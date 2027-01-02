package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.AnswerToAnAsk;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Ask;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Piece;
import io.github.ythibos.edi.web.console.ConsoleSitrep.StepCheckShown;
import io.github.ythibos.edi.web.report.CaptainReport;
import io.github.ythibos.edi.web.report.ReportWidth;

@Tag("adapter")
class AnswerAnAskTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final CallKey.OfAStep LOOK = new CallKey.OfAStep(LAMP, 1);
    private static final CallKey.OfAStep FOLDER = new CallKey.OfAStep(LAMP, 2);
    private static final CallKey.OfAStep TOKEN = new CallKey.OfAStep(LAMP, 3);
    private static final String THE_ASK = "Word (server): Make the folder for the tide files. (Where: the data disk; Undo: remove the folder; keep it empty)";

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void listALookAndTwoAsksOfTheMergedLamp() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        home.events().record(new StepsAfterLandingListed(LAMP, List.of(
                new WrittenStep(StepKind.LOOK, "looks", "See the lamp from the quay.", List.of()),
                new WrittenStep(StepKind.WORD, "server", "Make the folder for the tide files.",
                        List.of("Where: the data disk", "Undo: remove the folder", "keep it empty")),
                new WrittenStep(StepKind.WORD, "credential", "Give the lamp a token of its own.", List.of())),
                List.of("The old bulb is kept."), List.of()), Actor.CORE, home.clock().now());
    }

    @Test
    void asksForEachWordInAnEntryOfItsOwnThatSaysWhatWhereAndHowToUndoIt() {
        ConsoleSitrep page = page();

        assertThat(home.fleetSnapshot().snapshot().waiting().count()).isEqualTo(3);
        assertThat(page.mergedDeliveries()).singleElement().satisfies(box -> assertThat(box.steps()).extracting(ConsoleSitrep.Step::number).containsExactly(1));
        assertThat(page.asks()).extracting(ask -> ask.step().call()).containsExactly("step:fit-lamp:2", "step:fit-lamp:3");
        assertThat(page.asks().getFirst()).satisfies(ask -> {
            assertThat(ask.title()).isEqualTo(home.tasks().get(LAMP).intake().title());
            assertThat(ask.step().text()).isEqualTo("Make the folder for the tide files.");
            assertThat(ask.step().reason()).isEqualTo("server");
            assertThat(ask.step().checklist()).containsExactly("keep it empty");
            assertThat(ask.where()).extracting(Piece::text).containsExactly("the data disk");
            assertThat(ask.undo()).extracting(Piece::text).containsExactly("remove the folder");
            assertThat(ask.answer()).isNull();
            assertThat(ask.notes()).containsExactly("The old bulb is kept.");
        });
    }

    @Test
    void leavesWhereAndUndoUnsaidForAnAskListedWithoutThem() {
        assertThat(page().asks().get(1)).satisfies(ask -> {
            assertThat(ask.where()).isEmpty();
            assertThat(ask.undo()).isEmpty();
        });
    }

    @Test
    void takesDoItAsTheWordForThatOneActAndWakesThePrimaryWithIt() {
        answer(FOLDER, AnswerToAnAsk.DO_IT);

        assertThat(wakes()).containsExactly(new Wake(WakeKind.WORD_GIVEN, LAMP, null, "step:fit-lamp:2 the worker's words: \"" + THE_ASK + "\"", null));
        assertThat(asksOnTheList()).containsExactly("step:fit-lamp:3");
        assertThat(page().asksPutOff()).isEmpty();
        assertThat(home.fleetSnapshot().snapshot().waiting().asks()).extracting(ask -> ask.ask().step().number()).containsExactly(3);
        assertThat(home.stepsAfterLanding().asksToCarryOut()).extracting(ask -> ask.step().number()).containsExactly(2);
        assertThat(digest()).contains("Yours to do on the captain's word (1)\n  step:fit-lamp:2  the worker's words: \"" + THE_ASK + "\"\n"
                + "He said do it to each, for that one act alone; do it, then record what shows it with edi step checked <call>.\n");
    }

    @Test
    void showsAnActDoneOnHisWordUnderCheckedForYouWithItsEvidence() {
        answer(FOLDER, AnswerToAnAsk.DO_IT);
        home.checkSteps().checked(FOLDER, "ls /data", "tides", "passed", Actor.PRIMARY);

        assertThat(home.stepsAfterLanding().asksToCarryOut()).isEmpty();
        assertThat(checkedForYou()).singleElement().satisfies(checked -> {
            assertThat(checked.step().call()).isEqualTo("step:fit-lamp:2");
            assertThat(checked.step().check()).isEqualTo(new StepCheckShown("passed", "ls /data", "tides", null, home.clock().now()));
        });
    }

    @Test
    void asksAgainWithWhatWasFoundWhenTheActFailedOrCouldNotBeDone() {
        answer(FOLDER, AnswerToAnAsk.DO_IT);
        home.checkSteps().checked(FOLDER, "ls /data", "no such folder", "failed", Actor.PRIMARY);
        answer(TOKEN, AnswerToAnAsk.DO_IT);
        home.checkSteps().notChecked(TOKEN, "The key store is closed.", Actor.PRIMARY);

        assertThat(page().asks()).extracting(ask -> ask.step().check().outcome()).containsExactly("failed", "not-checked");
        assertThat(page().asks()).extracting(Ask::answer).containsOnlyNulls();
    }

    @Test
    void asksAgainWhenHePutsADoneActBackAndTakesANewWordForIt() {
        answer(FOLDER, AnswerToAnAsk.DO_IT);
        home.checkSteps().checked(FOLDER, "ls /data", "tides", "passed", Actor.PRIMARY);
        home.checkSteps().putBack(FOLDER, Actor.CAPTAIN);

        assertThat(asksOnTheList()).containsExactly("step:fit-lamp:2", "step:fit-lamp:3");
        assertThatThrownBy(() -> home.checkSteps().checked(FOLDER, "ls /data", "tides", "passed", Actor.PRIMARY)).isInstanceOf(Refusal.class);

        answer(FOLDER, AnswerToAnAsk.DO_IT);
        home.checkSteps().checked(FOLDER, "ls /data", "tides", "passed", Actor.PRIMARY);

        assertThat(checkedForYou()).hasSize(1);
    }

    @Test
    void keepsAnActHeDoesHimselfOnHisListUntilHeTicksIt() {
        answer(FOLDER, AnswerToAnAsk.MYSELF);

        assertThat(wakes()).isEmpty();
        assertThat(page().asks()).extracting(Ask::answer).containsExactly("myself", null);

        home.tickACall().tick(FOLDER, Actor.CAPTAIN, "");

        assertThat(asksOnTheList()).containsExactly("step:fit-lamp:3");
        assertThat(checkedForYou()).isEmpty();
    }

    @Test
    void putsOffAnAskInNoCountUntilHeAnswersItAgain() {
        answer(FOLDER, AnswerToAnAsk.NOT_NOW);

        assertThat(wakes()).isEmpty();
        assertThat(home.fleetSnapshot().snapshot().waiting().count()).isEqualTo(2);
        assertThat(asksOnTheList()).containsExactly("step:fit-lamp:3");
        assertThat(page().asksPutOff()).extracting(ask -> ask.step().call()).containsExactly("step:fit-lamp:2");

        answer(FOLDER, AnswerToAnAsk.DO_IT);

        assertThat(page().asksPutOff()).isEmpty();
        assertThat(wakes()).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "MYSELF | The captain does step:fit-lamp:2 himself, so leave it until he ticks it or says do it.",
            "NOT_NOW | The captain said not now to step:fit-lamp:2, so leave it until he says do it."})
    void refusesACheckOfAnAskHeKeptForHimselfOrPutOff(AnswerToAnAsk given, String why) {
        answer(FOLDER, given);

        assertThatThrownBy(() -> home.checkSteps().checked(FOLDER, "ls /data", "tides", "passed", Actor.PRIMARY))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEP_EVIDENCE)).hasMessage(why);
    }

    @Test
    void refusesACheckOfAnAskHeNeverSaidDoItToAndOfASecondTryOnTheSameWord() {
        assertNoWordStandsFor(FOLDER);

        answer(FOLDER, AnswerToAnAsk.DO_IT);
        home.checkSteps().checked(FOLDER, "ls /data", "no such folder", "failed", Actor.PRIMARY);
        assertNoWordStandsFor(FOLDER);

        answer(TOKEN, AnswerToAnAsk.DO_IT);
        home.checkSteps().notChecked(TOKEN, "The key store is closed.", Actor.PRIMARY);
        assertNoWordStandsFor(TOKEN);
        assertThat(asksOnTheList()).containsExactly("step:fit-lamp:2", "step:fit-lamp:3");
    }

    @Test
    void keepsShowingWhatTheLastTryFoundWhenHePutsTheAskOffOrDoesItHimself() {
        answer(FOLDER, AnswerToAnAsk.DO_IT);
        home.checkSteps().checked(FOLDER, "ls /data", "no such folder", "failed", Actor.PRIMARY);
        StepCheckShown found = new StepCheckShown("failed", "ls /data", "no such folder", null, home.clock().now());

        answer(FOLDER, AnswerToAnAsk.NOT_NOW);
        assertThat(page().asksPutOff()).extracting(ask -> ask.step().check()).containsExactly(found);

        answer(FOLDER, AnswerToAnAsk.MYSELF);
        assertThat(page().asks().getFirst().step().check()).isEqualTo(found);
    }

    private enum HowItStands {
        NOT_ANSWERED, FAILED, NOT_CHECKED, PUT_BACK, DO_IT, MYSELF, NOT_NOW
    }

    @ParameterizedTest
    @EnumSource(HowItStands.class)
    void closesAnActHeAllowedOnlyWithItsEvidenceAndAnyOtherAskOnlyWithItsOwnTick(HowItStands standing) {
        home.tickACall().tick(LOOK, Actor.CAPTAIN, "");
        bring(FOLDER, standing);
        boolean allowed = standing == HowItStands.DO_IT;

        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.PRIMARY, "I saw it")).isInstanceOf(Refusal.class);
        assertThat(isRefused(() -> home.checkSteps().notChecked(FOLDER, "The disk is full.", Actor.PRIMARY))).isEqualTo(!allowed);
        bring(FOLDER, standing);
        assertThat(isRefused(() -> home.checkSteps().checked(FOLDER, "ls /data", "tides", "failed", Actor.PRIMARY))).isEqualTo(!allowed);
        bring(FOLDER, standing);
        assertThat(isRefused(() -> home.tickACall().tick(FOLDER, Actor.PRIMARY, "I made it"))).isEqualTo(allowed);
        assertThat(isRefused(() -> home.checkSteps().checked(FOLDER, "ls /data", "tides", "passed", Actor.PRIMARY))).isEqualTo(!allowed);
        assertThat(checkedForYou()).hasSize(allowed ? 1 : 0);
        assertThat(asksOnTheList()).containsExactly("step:fit-lamp:3");
    }

    private void bring(CallKey.OfAStep ask, HowItStands standing) {
        if (home.stepsAfterLanding().asksToCarryOut().isEmpty() && standing != HowItStands.NOT_ANSWERED) {
            answer(ask, AnswerToAnAsk.DO_IT);
        }
        switch (standing) {
            case NOT_ANSWERED, DO_IT -> { }
            case FAILED -> home.checkSteps().checked(ask, "ls /data", "no such folder", "failed", Actor.PRIMARY);
            case NOT_CHECKED -> home.checkSteps().notChecked(ask, "The disk is full.", Actor.PRIMARY);
            case PUT_BACK -> {
                home.checkSteps().checked(ask, "ls /data", "tides", "passed", Actor.PRIMARY);
                home.checkSteps().putBack(ask, Actor.CAPTAIN);
            }
            case MYSELF, NOT_NOW -> {
                home.checkSteps().notChecked(ask, "The disk is full.", Actor.PRIMARY);
                answer(ask, AnswerToAnAsk.valueOf(standing.name()));
            }
        }
    }

    private static boolean isRefused(Runnable act) {
        try {
            act.run();
            return false;
        } catch (Refusal refused) {
            return true;
        }
    }

    @Test
    void namesTheWayToCloseAnActHeAllowedWhenAPrimaryTicksIt() {
        answer(FOLDER, AnswerToAnAsk.DO_IT);

        assertThatThrownBy(() -> home.tickACall().tick(FOLDER, Actor.PRIMARY, "Do it"))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEPS_AFTER_LANDING))
                .hasMessage("The captain said do it to step:fit-lamp:2, so it is the primary's to do and no tick closes it: edi step checked step:fit-lamp:2 closes it"
                        + " with its evidence, and edi step not-checked step:fit-lamp:2 brings the ask back when the act could not be done.");
    }

    @Test
    void takesNoSecondAnswerOnceHeSaidDoItAndNoneForAStepThatAsksForNoWord() {
        answer(FOLDER, AnswerToAnAsk.DO_IT);

        assertThatThrownBy(() -> answer(FOLDER, AnswerToAnAsk.NOT_NOW)).isInstanceOf(Refusal.class)
                .hasMessage("The captain already said do it to step:fit-lamp:2, so it takes no other answer; it shows under \"Checked for you\" with its evidence"
                        + " once it is done.");
        assertThatThrownBy(() -> answer(LOOK, AnswerToAnAsk.DO_IT)).isInstanceOf(Refusal.class)
                .hasMessage("step:fit-lamp:1 does not ask for the captain's word, so it takes no answer.");
        assertThatThrownBy(() -> answer(new CallKey.OfAStep(LAMP, 9), AnswerToAnAsk.DO_IT)).isInstanceOf(Refusal.class)
                .hasMessage("fit-lamp has no open step 9; its open steps are 1, 2, 3.");
    }

    @Test
    void ticksNoAskWithTheTickOfItsDelivery() {
        home.stepsAfterLanding().closeEveryOpenStep(LAMP, "Seen", Actor.CAPTAIN);

        assertThat(asksOnTheList()).containsExactly("step:fit-lamp:2", "step:fit-lamp:3");
        assertThatThrownBy(() -> home.stepsAfterLanding().closeEveryOpenStep(LAMP, "Seen", Actor.CAPTAIN)).isInstanceOf(Refusal.class)
                .hasMessage("fit-lamp holds only asks for the captain's word, each answered on the sitrep page or ticked on its own: step:fit-lamp:2, step:fit-lamp:3.");
    }

    @Test
    void listsEachAskInTheReportAndTheDigest() {
        String title = home.tasks().get(LAMP).intake().title();

        assertThat(PresenterFixtures.captainReportPresenter().text(new CaptainReport(home.fleetSnapshot().snapshot(), new ReportWidth(200),
                Presence.presentSince(home.clock().now()), null, null, null, null)))
                .contains("Asks for your word after the merge: " + title + " - answer it on the sitrep page (step:fit-lamp:2)");
        assertThat(digest()).contains("  your word  " + title + "  step:fit-lamp:2\n");
    }

    private void assertNoWordStandsFor(CallKey.OfAStep ask) {
        assertThatThrownBy(() -> home.checkSteps().checked(ask, "ls /data", "tides", "passed", Actor.PRIMARY))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEP_EVIDENCE))
                .hasMessage(ask + " asks for the captain's word, and no do it of his stands for it, so leave it until he says do it on the sitrep page, once for"
                        + " each try; when he said it in the chat, ask him to press it there.");
        assertThatThrownBy(() -> home.checkSteps().notChecked(ask, "The key store is closed.", Actor.PRIMARY)).isInstanceOf(Refusal.class);
    }

    private void answer(CallKey.OfAStep step, AnswerToAnAsk answer) {
        home.answerAnAsk().answer(step, answer, Actor.CAPTAIN);
    }

    private List<Wake> wakes() {
        return home.wakes().unacknowledged().stream().map(QueuedWake::wake).toList();
    }

    private List<String> asksOnTheList() {
        return page().asks().stream().map(ask -> ask.step().call()).toList();
    }

    private List<ConsoleSitrep.CheckedStep> checkedForYou() {
        return PresenterFixtures.sitrepConsolePresenter().checkedForYou(home.checkedForTheCaptain().latestFirst(), _ -> Map.of());
    }

    private String digest() {
        return PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));
    }

    private ConsoleSitrep page() {
        Instant now = home.clock().now();
        return PresenterFixtures.sitrepConsolePresenter().present(home.fleetSnapshot().snapshot(), now, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT,
                Presence.presentSince(now), SpeechState.off(now), _ -> Map.of(), _ -> Map.of());
    }
}
