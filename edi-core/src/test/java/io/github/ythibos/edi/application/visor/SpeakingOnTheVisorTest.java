package io.github.ythibos.edi.application.visor;

import static io.github.ythibos.edi.testing.Cards.card;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.visor.Expression;
import io.github.ythibos.edi.domain.visor.Visor;
import io.github.ythibos.edi.testing.ObservedVisorFile;
import io.github.ythibos.edi.testing.RecordingSpeech;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class SpeakingOnTheVisorTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final String PICTURE = "visor/speaking.png";
    private static final String PICTURED = "visor:\n  pictures:\n    speaking: " + PICTURE + "\n";

    @TempDir
    private Path directory;

    private final RecordingSpeech speech = new RecordingSpeech(TestHome.START);
    private final List<Object> told = new ArrayList<>();
    private TestHome home;
    private ShowTheVisor visor;

    @BeforeEach
    void openAHomeWithAPictureForSpeaking() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory).speakingThrough(speech).writing("config/machine.yaml", PICTURED)
                .writing(PICTURE, "a plain placeholder");
        visor = home.showTheVisorTelling(told::add);
    }

    @AfterEach
    void closeTheVisor() {
        visor.close();
    }

    @ParameterizedTest
    @EnumSource(mode = Mode.EXCLUDE, names = "SPEAKING")
    void namesSpeakingWhileEdiSpeaksAndTheStateThatHoldsHoweverTheSpeechEnds(SpeechCondition ended) throws IOException {
        String whileSpeaking = shownOnce(SpeechCondition.SPEAKING);
        aWorkerStarts();

        assertThat(whileSpeaking).isEqualTo("speaking");
        assertThat(shownOnce(ended)).isEqualTo("working");
    }

    @ParameterizedTest
    @EnumSource(mode = Mode.EXCLUDE, names = "SPEAKING")
    void followsEachChangeOfTheSpeechByItself(SpeechCondition ended) throws InterruptedException {
        ObservedVisorFile file = new ObservedVisorFile(home.home());
        try (ShowTheVisor following = home.showTheVisorWriting(file)) {
            speech.enters(SpeechCondition.SPEAKING);
            following.speechChanged(new SpeechChanged(SpeechCondition.SPEAKING));
            file.await(Visor.SPEAKING);

            speech.enters(ended);
            following.speechChanged(new SpeechChanged(ended));
            file.await(Visor.IDLE);
        }
    }

    @Test
    void showsTheQuestionAgainAsSoonAsTheSpeechEnds() throws IOException {
        aQuestionWaits();
        String before = shownNow();

        assertThat(before).isEqualTo("question");
        assertThat(shownOnce(SpeechCondition.SPEAKING)).isEqualTo("speaking");
        assertThat(shownOnce(SpeechCondition.IDLE)).isEqualTo("question");
    }

    @Test
    void showsAQuestionRaisedDuringTheSpeechOnceItEndsAndNoneThatWasAnsweredMeanwhile() throws IOException {
        shownOnce(SpeechCondition.SPEAKING);
        aQuestionWaits();
        String raisedMeanwhile = shownNow();
        String afterTheSpeech = shownOnce(SpeechCondition.IDLE);
        shownOnce(SpeechCondition.SPEAKING);
        theQuestionIsAnswered();

        assertThat(List.of(raisedMeanwhile, afterTheSpeech)).containsExactly("speaking", "question");
        assertThat(shownOnce(SpeechCondition.IDLE)).isEqualTo("idle");
    }

    @ParameterizedTest
    @ValueSource(strings = { "machine: laptop\n", "visor:\n  pictures:\n    speaking: visor/missing.png\n", "visor:\n  pictures:\n    grin: visor/grin.png\n" })
    void keepsTheStateOfTodayWithoutAPictureForSpeaking(String profile) throws IOException {
        home.writing("config/machine.yaml", profile);
        String whileQuiet = shownOnce(SpeechCondition.SPEAKING);
        aWorkerStarts();
        String whileWorking = shownNow();
        aQuestionWaits();

        assertThat(List.of(whileQuiet, whileWorking, shownNow())).containsExactly("idle", "working", "question");
    }

    @Test
    void showsNoExpressionWhileEdiSpeaksNorTheOneBeforeItAfterwards() throws IOException {
        home.withAPlaceholderForEveryExpression("").writing("config/machine.yaml", PICTURED + "    smile: visor/smile.png\n");
        visor.messageRead(Optional.of(Expression.SMILE));
        String before = shown();
        String whileSpeaking = shownOnce(SpeechCondition.SPEAKING);
        visor.messageRead(Optional.of(Expression.SMILE));
        String onAMessage = shown();

        assertThat(List.of(before, whileSpeaking, onAMessage)).containsExactly("smile", "speaking", "speaking");
        assertThat(shownOnce(SpeechCondition.IDLE)).isEqualTo("idle");
    }

    @Test
    void namesSpeakingWithTheExpressionsSwitchedOff() throws IOException {
        home.writing("config/machine.yaml", PICTURED + "  expressions: false\n");

        assertThat(shownOnce(SpeechCondition.SPEAKING)).isEqualTo("speaking");
    }

    @Test
    void tellsTheOtherScreensOnlyOfTheStateBeneath() throws IOException {
        shownOnce(SpeechCondition.SPEAKING);
        List<Object> toldOfTheSpeech = List.copyOf(told);
        aWorkerStarts();
        shownNow();

        assertThat(toldOfTheSpeech).isEmpty();
        assertThat(told).containsExactly(new VisorChanged(Visor.WORKING));
        assertThat(visor.shown()).isEqualTo(Visor.WORKING);
    }

    @Test
    void showsIdleWhenTheCoreStopsWhileEdiSpeaks() throws IOException {
        shownOnce(SpeechCondition.SPEAKING);

        visor.coreStopping();
        visor.show();

        assertThat(shown()).isEqualTo("idle");
    }

    private void aWorkerStarts() {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip(LAMP.value(), "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
    }

    private void aQuestionWaits() {
        TaskId choice = new TaskId("choose-lamp");
        home.storing(List.of(WorkerFixtures.queuedShip(choice.value(), "harness", "HRN-4")));
        home.raiseDecision().raise(new TaskReference.ById(choice), card("Which lamp?"), Actor.PRIMARY);
    }

    private void theQuestionIsAnswered() {
        home.answerDecision().answer(new TaskReference.ById(new TaskId("choose-lamp")), new GivenAnswer("D1 A", new OptionKey('A'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);
    }

    private String shownOnce(SpeechCondition condition) throws IOException {
        speech.enters(condition);
        return shownNow();
    }

    private String shownNow() throws IOException {
        visor.show();
        return shown();
    }

    private String shown() throws IOException {
        return Files.readString(home.home().visorState()).strip();
    }
}
