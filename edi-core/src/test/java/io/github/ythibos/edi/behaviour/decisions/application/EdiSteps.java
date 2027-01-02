package io.github.ythibos.edi.behaviour.decisions.application;

import java.io.IOException;
import java.util.UUID;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import io.github.ythibos.edi.behaviour.decisions.steps.Scene;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;

public class EdiSteps {

    private final Scene scene;
    private final EdiAtTheApplicationLayer edi;
    private EarlierEdi earlier;

    public EdiSteps(Scene scene, EdiAtTheApplicationLayer edi) {
        this.scene = scene;
        this.edi = edi;
    }

    @Before
    public void ediStarts() throws IOException {
        edi.starts();
        scene.isPlayedBy(edi);
    }

    @After
    public void ediLeavesNothingBehind() throws IOException {
        edi.leavesNothingBehind();
    }

    @Given("a version of EDI that kept one question per task asked {string} about {string}")
    public void anEarlierVersionAsked(String question, String task) throws IOException {
        earlier = EarlierEdi.keepingOneQuestionPerTaskIn(edi.directory().resolve("earlier"));
        scene.asked(question, earlier.asked(question, task));
    }

    @When("EDI is updated")
    public void ediIsUpdated() throws IOException {
        edi.startsOnTheStoreIn(earlier.home());
    }

    @When("EDI restarts")
    public void ediRestarts() throws IOException {
        edi.restarts();
    }

    @When("EDI tries to drop {string} on the captain's words {string}")
    public void ediTriesToDrop(String task, String words) {
        CallingSession calling = heard(words, task);
        scene.tries(() -> edi.home().dropTask().drop(TaskReference.parse(task), false, calling, Actor.PRIMARY));
    }

    private CallingSession heard(String words, String task) {
        UUID session = UUID.randomUUID();
        edi.home().primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        edi.home().primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, words, null);
        CallingSession calling = new CallingSession(session);
        edi.home().captainsWord().record(calling, new Citation.Verbatim(words), TaskReference.parse(task), null, null, Actor.PRIMARY);
        return calling;
    }
}
