package io.github.ythibos.edi.behaviour.decisions.application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.springframework.util.FileSystemUtils;

import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.behaviour.decisions.steps.PlayedEdi;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.CaptainAnswer;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.TrackerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep;

public class EdiAtTheApplicationLayer implements PlayedEdi {

    private Path directory;
    private TestHome home;

    void starts() throws IOException {
        directory = Files.createTempDirectory("edi-behaviour-");
        home = TrackerFixtures.laptopHome(directory.resolve("home"));
    }

    void restarts() throws IOException {
        home = home.restarted();
    }

    public void startsOnTheStoreIn(Path earlierHome) throws IOException {
        home = TrackerFixtures.laptopHome(earlierHome);
    }

    void leavesNothingBehind() throws IOException {
        FileSystemUtils.deleteRecursively(directory);
    }

    public Path directory() {
        return directory;
    }

    public TestHome home() {
        return home;
    }

    @Override
    public void takesIn(String task) {
        home.addTask().add(Intakes.ship(task, "Work on " + task), Actor.PRIMARY);
    }

    @Override
    public DecisionNumber asks(String task, DecisionCard question) {
        return home.raiseDecision().raise(TaskReference.parse(task), question, Actor.PRIMARY);
    }

    @Override
    public void isAnswered(String questionOrTask, OptionKey option, String words) {
        home.answerDecision().answer(TaskReference.parse(questionOrTask), new GivenAnswer(words, option, "", AnswerChannel.CONSOLE), Actor.CAPTAIN);
    }

    @Override
    public List<String> questionsOnTheCaptainsList() {
        return sitrep().decisions().stream().map(ConsoleSitrep.Card::title).toList();
    }

    @Override
    public boolean waitsForAnAnswer(String task) {
        return !home.tasks().get(new TaskId(task)).holds().openDecisions().isEmpty();
    }

    @Override
    public GivenByTheCaptain answerTo(DecisionNumber question) {
        CaptainAnswer answer = home.decisions().get(question).answer();
        return new GivenByTheCaptain(answer.option(), answer.verbatim());
    }

    private ConsoleSitrep sitrep() {
        return PresenterFixtures.sitrepConsolePresenter().present(home.fleetSnapshot().snapshot(), TestHome.START, ManualClock.UTC, "laptop",
                CaptainAddress.DEFAULT, Presence.presentSince(TestHome.START), SpeechState.off(TestHome.START), _ -> Map.of(), _ -> Map.of());
    }
}
