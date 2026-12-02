package io.github.ythibos.edi.application.decision;

import static io.github.ythibos.edi.testing.Intakes.ship;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.CaptainAnswer;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.DecisionOption;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.Recommendation;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.decision.UnknownDecision;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.TestHome;

@Tag("adapter")
class OvertakenDecisionsTest {

    private static final TaskId LAMP_RESEARCH = new TaskId("lamp-research");
    private static final TaskId LAMP_FOLLOW_UP = new TaskId("lamp-follow-up");
    private static final TaskId LAMP_FITTING = new TaskId("lamp-fitting");
    private static final String OVERTAKING_WORDS = "D1 is settled by my D2 answer, close it";
    private static final UUID PRIMARY_SESSION = UUID.fromString("5a0e7c1e-0000-4000-8000-000000000001");

    @TempDir
    private Path directory;

    private TestHome home;
    private DecisionNumber first;
    private DecisionNumber second;

    @BeforeEach
    void raiseTwoDecisionsOnTwoTasks() throws IOException {
        home = TestHome.in(directory).registering(Intakes.REGISTRY);
        home.addTask().add(ship(LAMP_RESEARCH.value(), "Research the lamp"), Actor.PRIMARY);
        home.addTask().add(ship(LAMP_FOLLOW_UP.value(), "Follow the lamp research up"), Actor.PRIMARY);
        home.addTask().add(ship(LAMP_FITTING.value(), "Fit the lamp"), Actor.PRIMARY);
        first = home.raiseDecision().raise(new TaskReference.ById(LAMP_RESEARCH), Cards.card("Which lamp?"), Actor.PRIMARY);
        second = home.raiseDecision().raise(new TaskReference.ById(LAMP_FOLLOW_UP), namingIn("A follow-up of the lamp research.", "Take over option A of D1"),
                Actor.PRIMARY);
    }

    @Test
    void wakesThePrimaryNamingBothDecisionsWhenTheChosenOptionNamesAnotherOpenDecision() {
        answerTheSecond('B');

        assertThat(maybeOvertakenWakes()).singleElement().satisfies(wake -> {
            assertThat(wake.task()).isEqualTo(LAMP_RESEARCH);
            assertThat(wake.detail()).isEqualTo("D1 is still open, and the answer to D2 names it: if that answer settled it, edi decision answer D1 "
                    + "--overtaken-by D2 closes it on the captain's words; otherwise edi decision keep D1 --despite D2 keeps it open");
        });
        assertThat(home.eventTypesOf(LAMP_RESEARCH)).endsWith("DecisionMaybeOvertaken");
    }

    @Test
    void wakesThePrimaryWhenTheCardNamesAnotherOpenDecisionWhateverOptionIsChosen() {
        DecisionNumber third = raiseOnTheFitting(namingIn("This builds on D1.", "Go on"));

        answer(third, 'A');

        assertThat(maybeOvertakenWakes()).extracting(Wake::detail).singleElement().asString().startsWith("D1 is still open, and the answer to D3");
    }

    @Test
    void raisesNoWakeForAnOptionTheCaptainDidNotChooseOrADecisionThatIsNoLongerOpen() {
        answerTheSecond('A');
        DecisionNumber third = raiseOnTheFitting(namingIn("This follows D2.", "Go on"));

        answer(third, 'A');

        assertThat(maybeOvertakenWakes()).isEmpty();
    }

    @Test
    void raisesTheWakeAgainAtEverySessionStartOfThePrimaryUntilTheNamedDecisionIsClosed() {
        answerTheSecond('B');
        long raisedByTheAnswer = maybeOvertakenWakeNumbers().getFirst();

        startThePrimarySession(SessionSource.LAUNCH);
        startThePrimarySession(SessionSource.RESTART);
        List<Long> afterTheRestart = maybeOvertakenWakeNumbers();
        closeTheFirstAsOvertaken();
        startThePrimarySession(SessionSource.RESTART);

        assertThat(afterTheRestart).singleElement().satisfies(raisedAgain -> assertThat(raisedAgain).isGreaterThan(raisedByTheAnswer));
        assertThat(maybeOvertakenWakes()).isEmpty();
    }

    @Test
    void raisesOneWakeForEachAnswerThatNamesTheStillOpenDecision() {
        answerTheSecond('B');
        answer(raiseOnTheFitting(namingIn("This builds on D1.", "Go on")), 'A');

        startThePrimarySession(SessionSource.LAUNCH);

        assertThat(maybeOvertakenWakes()).extracting(Wake::detail).map(detail -> detail.substring(0, detail.indexOf(" names it")))
                .containsExactlyInAnyOrder("D1 is still open, and the answer to D2", "D1 is still open, and the answer to D3");
    }

    @Test
    void raisesTheWakeNoMoreOnceTheNamedDecisionIsKeptOpenDespiteThatAnswer() {
        answerTheSecond('B');
        startThePrimarySession(SessionSource.LAUNCH);

        Decision kept = home.overtakenDecisions().keepOpen(first, second, Actor.PRIMARY);
        int afterTheKeep = maybeOvertakenWakes().size();
        startThePrimarySession(SessionSource.RESTART);

        assertThat(kept.isOpen()).isTrue();
        assertThat(home.decisions().open()).extracting(Decision::number).containsExactly(first);
        assertThat(afterTheKeep).isZero();
        assertThat(maybeOvertakenWakes()).isEmpty();
        assertThat(home.eventTypesOf(LAMP_RESEARCH)).endsWith("DecisionKeptOpen");
    }

    @Test
    void settlesTheWakeOnceTheNamedDecisionIsAnsweredBeforeItWasDelivered() {
        answerTheSecond('B');

        answer(first, 'A');

        assertThat(maybeOvertakenWakes()).isEmpty();
    }

    @Test
    void keepsTheWakeOfAnotherOpenDecisionOfTheSameTaskWhenOneOfItsDecisionsIsAnswered() {
        DecisionNumber shade = home.raiseDecision().raise(new TaskReference.ById(LAMP_RESEARCH), Cards.card("Which shade?"), Actor.PRIMARY);
        DecisionNumber naming = raiseOnTheFitting(namingIn("This settles " + first + " and " + shade + ".", "Go on"));
        answer(naming, 'A');

        answer(shade, 'A');

        assertThat(maybeOvertakenWakes()).extracting(Wake::detail).singleElement().asString()
                .startsWith(first + " is still open, and the answer to " + naming);
    }

    @Test
    void raisesOneWakeWhenTheAnswerNamesAnOpenDecisionOfItsOwnTask() {
        DecisionNumber naming = home.raiseDecision().raise(new TaskReference.ById(LAMP_RESEARCH), namingIn("This settles " + first + ".", "Go on"),
                Actor.PRIMARY);

        answer(naming, 'A');

        assertThat(maybeOvertakenWakes()).extracting(Wake::detail).singleElement().asString()
                .startsWith(first + " is still open, and the answer to " + naming);
    }

    @Test
    void leavesTheQueuedWakeAloneWhenAnUnnamedDecisionOfTheSameTaskIsAnswered() {
        answerTheSecond('B');
        List<Long> raisedByTheAnswer = maybeOvertakenWakeNumbers();
        DecisionNumber shade = home.raiseDecision().raise(new TaskReference.ById(LAMP_RESEARCH), Cards.card("Which shade?"), Actor.PRIMARY);

        answer(shade, 'A');

        assertThat(maybeOvertakenWakeNumbers()).hasSize(1).isEqualTo(raisedByTheAnswer);
    }

    @Test
    void closesADecisionAsOvertakenOnTheCaptainsWordsWithNoOptionAndReleasesItsTask() {
        answerTheSecond('B');

        AnsweredDecision closed = closeTheFirstAsOvertaken();

        CaptainAnswer answer = home.decisions().get(first).answer();
        assertThat(answer.verbatim()).isEqualTo(OVERTAKING_WORDS);
        assertThat(answer.choosesAnOption()).isFalse();
        assertThat(answer.overtakenBy()).isEqualTo(second);
        assertThat(closed.task().isHeld()).isFalse();
        assertThat(home.decisions().open()).isEmpty();
        assertThat(home.fleetSnapshot().snapshot().waiting().decisions()).isEmpty();
        assertThat(home.decisions().get(first).answerForItsWorker()).contains("Closed as overtaken by D2", OVERTAKING_WORDS);
    }

    @Test
    void refusesToCloseADecisionAsOvertakenByItselfOrByADecisionThatDoesNotExist() {
        assertThatThrownBy(() -> closeAsOvertakenBy(first)).isInstanceOf(Refusal.class)
                .hasMessage("D1 cannot be overtaken by itself; name the decision whose answer settled it.");
        assertThatThrownBy(() -> closeAsOvertakenBy(new DecisionNumber(99))).isInstanceOf(UnknownDecision.class)
                .hasMessage("No decision is numbered D99.");
        assertThat(home.decisions().get(first).isOpen()).isTrue();
    }

    @Test
    void refusesAnOvertakenCloseThatAlsoChoosesAnOption() {
        GivenAnswer withAnOption = new GivenAnswer(OVERTAKING_WORDS, new OptionKey('A'), "", AnswerChannel.CHAT, second);

        assertThatThrownBy(() -> home.answerDecision().answer(new TaskReference.ByDecision(first), withAnOption, Actor.PRIMARY))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A decision closed as overtaken by D2 chooses none of its options.");
    }

    private void answerTheSecond(char option) {
        answer(second, option);
    }

    private void answer(DecisionNumber number, char option) {
        home.answerDecision().answer(new TaskReference.ByDecision(number), new GivenAnswer(number + " " + option, new OptionKey(option), "", AnswerChannel.CHAT),
                Actor.PRIMARY);
    }

    private DecisionNumber raiseOnTheFitting(DecisionCard card) {
        return home.raiseDecision().raise(new TaskReference.ById(LAMP_FITTING), card, Actor.PRIMARY);
    }

    private AnsweredDecision closeTheFirstAsOvertaken() {
        return closeAsOvertakenBy(second);
    }

    private AnsweredDecision closeAsOvertakenBy(DecisionNumber overtaker) {
        return home.answerDecision().answer(new TaskReference.ByDecision(first), new GivenAnswer(OVERTAKING_WORDS, null, "", AnswerChannel.CHAT, overtaker),
                Actor.PRIMARY);
    }

    private void startThePrimarySession(SessionSource source) {
        home.primaryHooks().sessionStarted(PRIMARY_SESSION, null, source);
    }

    private List<Wake> maybeOvertakenWakes() {
        return maybeOvertakenQueue().map(QueuedWake::wake).toList();
    }

    private List<Long> maybeOvertakenWakeNumbers() {
        return maybeOvertakenQueue().map(QueuedWake::number).toList();
    }

    private Stream<QueuedWake> maybeOvertakenQueue() {
        return home.wakes().unacknowledged().stream().filter(queued -> queued.wake().kind() == WakeKind.MAYBE_OVERTAKEN);
    }

    private static DecisionCard namingIn(String context, String secondOption) {
        return new DecisionCard("Which bulb?", context,
                List.of(new DecisionOption(new OptionKey('A'), "Keep the bulb"), new DecisionOption(new OptionKey('B'), secondOption)),
                new Recommendation(new OptionKey('A'), "it is enough"));
    }
}
