package io.github.ythibos.edi.application.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.ItemReading;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.Stages;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

class RecordItemReadingTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void storeTwoQueuedShipsAndAScout() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), WorkerFixtures.queuedShip("paint-pier", "harness", "HRN-4"),
                WorkerFixtures.queued("survey-doors", TaskKind.SCOUT, "harness", "HRN-5")));
    }

    @Test
    void recordsThatTheReadingFoundNothingOpen() {
        record("fit-lamp", new ItemReading(List.of()));

        assertThat(readingsOf(LAMP)).containsExactly("{\"asked\":[]}");
    }

    @Test
    void recordsTheQuestionsTheReadingAskedOnceTheyAreAnswered() {
        DecisionNumber defaults = asked("fit-lamp", "Which lamp is the default?");
        DecisionNumber wording = asked("fit-lamp", "What does the sign say?");
        answer(defaults);
        answer(wording);

        record("fit-lamp", new ItemReading(List.of(defaults, wording)));

        assertThat(readingsOf(LAMP)).containsExactly("{\"asked\":[\"" + defaults + "\",\"" + wording + "\"]}");
    }

    @Test
    void refusesAQuestionThatIsStillOpen() {
        DecisionNumber answered = asked("fit-lamp", "Which lamp is the default?");
        DecisionNumber open = asked("fit-lamp", "What does the sign say?");
        answer(answered);

        assertThatThrownBy(() -> record("fit-lamp", new ItemReading(List.of(answered, open))))
                .isInstanceOf(Refusal.class)
                .hasMessage("Among the answered decisions of fit-lamp there is no " + open + "; the reading is recorded once each question it asked is"
                        + " answered and its answer is written into the item.");
        assertThat(readingsOf(LAMP)).isEmpty();
    }

    @Test
    void refusesAQuestionAskedOnAnotherTask() {
        DecisionNumber elsewhere = asked("paint-pier", "Which colour?");
        answer(elsewhere);

        assertThatThrownBy(() -> record("fit-lamp", new ItemReading(List.of(elsewhere)))).isInstanceOf(Refusal.class)
                .hasMessageStartingWith("Among the answered decisions of fit-lamp there is no " + elsewhere);
    }

    @Test
    void refusesMoreThanFiveQuestionsInOneRound() {
        List<DecisionNumber> six = IntStream.rangeClosed(1, 6).mapToObj(DecisionNumber::new).toList();

        assertThat(new ItemReading(six.subList(0, 5)).asked()).hasSize(5);
        assertThatThrownBy(() -> new ItemReading(six)).isInstanceOf(Refusal.class)
                .hasMessage("The reading of an item puts at most 5 questions to the captain in one round, not 6.");
    }

    @Test
    void refusesTheReadingOfAScoutAndOfAShipAlreadyAtWork() {
        home.tasks().update(Stages.working(home.tasks().get(LAMP)));

        assertThatThrownBy(() -> record("survey-doors", new ItemReading(List.of()))).isInstanceOf(Refusal.class)
                .hasMessage("survey-doors is a scout; only a ship's item is read before its build.");
        assertThatThrownBy(() -> record("fit-lamp", new ItemReading(List.of()))).isInstanceOf(Refusal.class)
                .hasMessage("fit-lamp is working, and an item is read before its ship is dispatched.");
    }

    private void record(String task, ItemReading reading) {
        home.recordItemReading().record(TaskReference.parse(task), reading, Actor.PRIMARY);
    }

    private DecisionNumber asked(String task, String question) {
        return home.raiseDecision().raise(TaskReference.parse(task), Cards.card(question), Actor.PRIMARY);
    }

    private void answer(DecisionNumber question) {
        home.answerDecision().answer(new TaskReference.ByDecision(question), new GivenAnswer("A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);
    }

    private List<String> readingsOf(TaskId task) {
        return home.events().ofTask(task).stream().filter(event -> event.type().equals("ItemRead")).map(event -> event.payload().toString()).toList();
    }
}
