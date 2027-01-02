package io.github.ythibos.edi.behaviour.decisions.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.testing.WorkerFixtures;

public class WorkerSteps {

    private static final int FIRST_MESSAGE = 1;

    private final EdiAtTheApplicationLayer edi;
    private WorkerId worker;

    public WorkerSteps(EdiAtTheApplicationLayer edi) {
        this.edi = edi;
    }

    @Given("a worker on the task {string}")
    public void aWorkerOn(String task) {
        worker = WorkerFixtures.servingWorkerOn(edi.home(), WorkerFixtures.queuedShip(task, "harness", "HRN-3"), CategoryId.IMPLEMENTATION).id();
    }

    @Given("the worker asks {string} under the key {string}")
    public void theWorkerAsks(String question, String key) {
        edi.home().clock().advance(Duration.ofMinutes(1));
        edi.home().recordStatus().report(worker, StatusState.NEEDS_DECISION, new StatusKey(key), null, question);
    }

    @Then("the worker is told:")
    public void theWorkerIsTold(String message) {
        assertThat(edi.home().inbox().allOf(worker.task())).extracting(InboxMessage::body).containsExactly(message);
    }

    @Then("the worker no longer waits on a question once it has read its message")
    public void theWorkerNoLongerWaits() {
        assertThat(onceItHasReadItsMessage().waitsOnThePrimary()).isFalse();
    }

    @Then("the worker still waits on {string} once it has read its message")
    public void theWorkerStillWaitsOn(String key) {
        Worker waiting = onceItHasReadItsMessage();

        assertThat(waiting.waitsOnThePrimary()).isTrue();
        assertThat(waiting.lastStatus().report().key()).isEqualTo(new StatusKey(key));
    }

    private Worker onceItHasReadItsMessage() {
        edi.home().workerInbox().acknowledge(worker, FIRST_MESSAGE);
        return edi.home().workers().get(worker).orElseThrow();
    }
}
