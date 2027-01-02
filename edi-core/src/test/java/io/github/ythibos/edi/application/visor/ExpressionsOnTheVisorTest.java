package io.github.ythibos.edi.application.visor;

import static io.github.ythibos.edi.testing.Cards.card;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.adapter.speech.SpeechChanged;
import io.github.ythibos.edi.adapter.store.EventRecorded;
import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftMerged;
import io.github.ythibos.edi.domain.event.DomainEvent.StatusReported;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.visor.Expression;
import io.github.ythibos.edi.domain.visor.Visor;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.testing.ObservedVisorFile;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkEvents;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ExpressionsOnTheVisorTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    private final List<Object> told = new ArrayList<>();
    private TestHome home;
    private ShowTheVisor visor;

    @BeforeEach
    void openAHomeWithAPictureForEveryExpression() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory).withAPlaceholderForEveryExpression("");
        visor = home.showTheVisorTelling(told::add);
    }

    @AfterEach
    void closeTheVisor() {
        visor.close();
    }

    @ParameterizedTest
    @EnumSource(names = { "SMILE", "SMIRK", "SERIOUS" })
    void readsAMessageForTwoSecondsThenAnswersItForTenAndShowsTheStateAgain(Expression expression) throws IOException {
        visor.messageRead(Optional.of(expression));
        String answer = expression.word();

        assertThat(List.of(shownNow(), shownAfter("PT1.9S"), shownAfter("PT0.1S"), shownAfter("PT9.9S"), shownAfter("PT0.1S")))
                .containsExactly("reading", "reading", answer, answer, "idle");
    }

    @Test
    void readsAMessageWithoutAMoodForTwoSecondsAndShowsTheStateThatHoldsThen() throws IOException {
        visor.messageRead(Optional.empty());
        String whileRead = shownNow();
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);

        assertThat(whileRead).isEqualTo("reading");
        assertThat(shownAfter("PT2S")).isEqualTo("working");
    }

    @Test
    void isPleasedWithAMergeSeriousAboutAFailureAndGlancesAtOtherNews() throws IOException {
        assertThat(shownOnce(merged())).isEqualTo("pleased");
        assertThat(shownAfter("PT10S")).isEqualTo("idle");
        assertThat(shownOnce(news(StatusState.FAILED))).isEqualTo("serious");
        assertThat(shownAfter("PT10S")).isEqualTo("idle");
        assertThat(shownOnce(news(StatusState.WORKING))).isEqualTo("glance");
        assertThat(shownAfter("PT10S")).isEqualTo("idle");
    }

    @Test
    void glancesOnceWhenMoreNewsArrivesMeanwhile() throws IOException {
        shownOnce(news(StatusState.WORKING));
        String halfway = shownAfter("PT5S");
        shownOnce(news(StatusState.DONE));

        assertThat(halfway).isEqualTo("glance");
        assertThat(shownAfter("PT5S")).isEqualTo("idle");
    }

    @Test
    void showsAnExpressionForTheTimeTheMachineGives() throws IOException {
        home.withAPlaceholderForEveryExpression("shownFor: PT3S");

        assertThat(shownOnce(merged())).isEqualTo("pleased");
        assertThat(shownAfter("PT2.9S")).isEqualTo("pleased");
        assertThat(shownAfter("PT0.1S")).isEqualTo("idle");
    }

    @Test
    void showsSeriousBeforeTheOthersThatAreDueWithIt() throws IOException {
        shownOnce(merged());

        assertThat(shownOnce(news(StatusState.FAILED))).isEqualTo("serious");
        assertThat(shownAfter("PT10S")).isEqualTo("pleased");
        assertThat(shownAfter("PT10S")).isEqualTo("idle");
    }

    @Test
    void answersANewMessageAndNoLongerTheOneBeforeIt() throws IOException {
        visor.messageRead(Optional.of(Expression.SERIOUS));
        String answerToTheFirst = shownAfter("PT3S");
        visor.messageRead(Optional.of(Expression.SMILE));

        assertThat(answerToTheFirst).isEqualTo("serious");
        assertThat(List.of(shownNow(), shownAfter("PT2S"), shownAfter("PT10S"))).containsExactly("reading", "smile", "idle");
    }

    @Test
    void namesAGlanceOnceWhenAMessageArrivesMeanwhile() throws IOException {
        String atTheNews = shownOnce(news(StatusState.WORKING));
        home.clock().advance(Duration.ofSeconds(3));
        visor.messageRead(Optional.of(Expression.SMILE));

        assertThat(atTheNews).isEqualTo("glance");
        assertThat(List.of(shownNow(), shownAfter("PT2S"), shownAfter("PT10S"))).containsExactly("reading", "smile", "idle");
    }

    @Test
    void showsAQuestionAtOnceAndEndsTheExpression() throws IOException {
        raiseAQuestionAfterwards(() -> visor.messageRead(Optional.of(Expression.SMILE)));

        assertThat(shownNow()).isEqualTo("question");
        answerTheQuestion();
        assertThat(shownNow()).isEqualTo("idle");
    }

    @Test
    void namesNoExpressionWhileAQuestionWaits() throws IOException {
        raiseAQuestionAfterwards(() -> { });

        visor.messageRead(Optional.of(Expression.SERIOUS));
        String onAMessage = shown();

        assertThat(onAMessage).isEqualTo("question");
        assertThat(shownOnce(news(StatusState.WORKING))).isEqualTo("question");
        assertThat(shownOnce(merged())).isEqualTo("question");
    }

    @Test
    void endsTheExpressionWhenASpeechStarts() throws IOException {
        shownOnce(merged());

        visor.speechChanged(new SpeechChanged(SpeechCondition.SPEAKING));
        visor.close();

        assertThat(shown()).isEqualTo("idle");
    }

    @ParameterizedTest
    @EnumSource(mode = Mode.EXCLUDE, names = "SPEAKING")
    void keepsTheExpressionWhateverElseHappensToSpeech(SpeechCondition condition) throws IOException {
        shownOnce(merged());

        visor.speechChanged(new SpeechChanged(condition));
        visor.close();

        assertThat(shown()).isEqualTo("pleased");
    }

    @Test
    void keepsTheStateForAnExpressionWithoutAPictureAndGoesOnToTheNext() throws IOException {
        Files.delete(home.home().root().resolve("visor/reading.png"));
        Files.delete(home.home().root().resolve("visor/glance.png"));

        assertThat(shownOnce(news(StatusState.WORKING))).isEqualTo("idle");
        visor.messageRead(Optional.of(Expression.SMIRK));
        assertThat(shown()).isEqualTo("smirk");
    }

    @ParameterizedTest
    @ValueSource(strings = { "machine: laptop\n", "visor:\n  expressions: false\n  pictures:\n    smile: visor/smile.png\n    reading: visor/reading.png\n" })
    void showsTheStatesAloneWithoutPicturesOrWithExpressionsSwitchedOff(String profile) throws IOException {
        home.writing("config/machine.yaml", profile);

        visor.messageRead(Optional.of(Expression.SMILE));
        String onAMessage = shown();

        assertThat(onAMessage).isEqualTo("idle");
        assertThat(shownOnce(merged())).isEqualTo("idle");
        assertThat(shownOnce(news(StatusState.FAILED))).isEqualTo("idle");
    }

    @Test
    void stillShowsTheStateWhenTheVisorSettingsCannotBeFollowed() throws IOException {
        home.writing("config/machine.yaml", "visor:\n  shownFor: soon\n");

        assertThat(shownOnce(merged())).isEqualTo("idle");
    }

    @Test
    void tellsTheOtherScreensOfNoExpression() {
        visor.show();

        visor.messageRead(Optional.of(Expression.SMILE));

        assertThat(told).isEmpty();
        assertThat(visor.shown()).isEqualTo(Visor.IDLE);
    }

    @Test
    void endsAnExpressionByItselfWhenItsTimeHasPassed() throws Exception {
        home.withAPlaceholderForEveryExpression("shownFor: PT0.2S");
        ObservedVisorFile file = new ObservedVisorFile(home.home());
        try (ShowTheVisor onTheRealClock = home.showTheVisorOnTheRealClock(file)) {
            onTheRealClock.fleetChanged(new EventRecorded(1, merged()));

            file.await(Expression.PLEASED);
            file.await(Visor.IDLE);
        }
    }

    @Test
    void writesTheWordOfTheExpressionAndNothingElse() throws IOException {
        visor.messageRead(Optional.of(Expression.SMILE));

        assertThat(Files.readString(home.home().visorState())).isEqualTo("reading\n");
        assertThat(home.home().visorState().getParent()).isDirectoryNotContaining("glob:**visor?*");
    }

    private void raiseAQuestionAfterwards(Runnable first) {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        first.run();
        home.raiseDecision().raise(new TaskReference.ById(LAMP), card("Which lamp?"), Actor.PRIMARY);
        visor.show();
    }

    private void answerTheQuestion() {
        home.answerDecision().answer(new TaskReference.ById(LAMP), new GivenAnswer("D1 A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);
    }

    private String shownOnce(DomainEvent event) throws IOException {
        visor.follow(event);
        return shown();
    }

    private String shownAfter(String time) throws IOException {
        home.clock().advance(Duration.parse(time));
        return shownNow();
    }

    private String shownNow() throws IOException {
        visor.show();
        return shown();
    }

    private String shown() throws IOException {
        return Files.readString(home.home().visorState()).strip();
    }

    private static DraftMerged merged() {
        return new DraftMerged(LAMP, WorkEvents.DRAFT, "3333");
    }

    private static StatusReported news(StatusState state) {
        return new StatusReported(LAMP, WorkerId.first(LAMP), new StatusReport(state, null, null, "The lamp."));
    }
}
