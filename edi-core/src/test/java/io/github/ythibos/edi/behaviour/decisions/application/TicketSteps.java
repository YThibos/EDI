package io.github.ythibos.edi.behaviour.decisions.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.ythibos.edi.adapter.tracker.TrackerUnavailable;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionOption;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.TrackerFixtures;

public class TicketSteps {

    private static final String PROJECT_WITH_A_TRACKER = "service";

    private final EdiAtTheApplicationLayer edi;

    public TicketSteps(EdiAtTheApplicationLayer edi) {
        this.edi = edi;
    }

    @Given("EDI asks which ticket the task {string} books on")
    public void ediAsksWhichTicket(String task) {
        edi.home().addTask().add(TrackerFixtures.ship(task, PROJECT_WITH_A_TRACKER, "Work on " + task, null), Actor.PRIMARY);
    }

    @Given("the tracker cannot be reached for the next ticket")
    public void theTrackerCannotBeReached() {
        edi.home().jira().failsNextWith(new TrackerUnavailable("JIRA at tracker.example.org cannot be reached."));
    }

    @When("the captain answers that {string} gets a new ticket")
    public void theCaptainAsksForANewTicket(String task) {
        OptionKey newTicket = optionOfANewTicket(edi.home().decisions().ofTask(new TaskId(task)).orElseThrow());
        edi.isAnswered(task, newTicket, newTicket.toString());
    }

    @When("EDI turns to the answered tickets again")
    public void ediTurnsToTheAnsweredTicketsAgain() {
        edi.home().ticketProposals().settleEveryAnswered();
    }

    @Then("{string} has no ticket")
    public void hasNoTicket(String task) {
        assertThat(ticketOf(task)).isNull();
    }

    @Then("{string} has a ticket")
    public void hasATicket(String task) {
        assertThat(edi.home().jira().found(ticketOf(task))).hasValueSatisfying(ticket -> assertThat(ticket.summary()).isEqualTo("Work on " + task));
    }

    private static OptionKey optionOfANewTicket(Decision question) {
        return question.card().options().stream()
                .filter(option -> option.text().startsWith("Create "))
                .map(DecisionOption::key)
                .findFirst()
                .orElseThrow();
    }

    private WorkKey ticketOf(String task) {
        return edi.home().tasks().get(new TaskId(task)).intake().workKey();
    }
}
