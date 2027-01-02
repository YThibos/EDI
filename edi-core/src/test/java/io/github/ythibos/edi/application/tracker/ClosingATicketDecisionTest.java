package io.github.ythibos.edi.application.tracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.tracker.TrackerUnavailable;
import io.github.ythibos.edi.application.decision.AnsweredDecision;
import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.DecisionOption;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.Recommendation;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.project.ProjectKey;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.tracker.ProjectTicket;
import io.github.ythibos.edi.domain.tracker.Ticket;
import io.github.ythibos.edi.domain.tracker.TicketDetails;
import io.github.ythibos.edi.domain.tracker.TicketProposal;
import io.github.ythibos.edi.domain.tracker.TicketSettlement;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.TrackerFixtures;

class ClosingATicketDecisionTest {

    private static final TaskId LAMPS = new TaskId("fix-lamps");
    private static final TaskReference THE_LAMPS = new TaskReference.ById(LAMPS);
    private static final String BOOK_ON_SVC_40 = "Book it on SVC-40: Harbour lamps (To Do)";
    private static final String CREATE_A_STORY = "Create a Story \"Fix the harbour lamps\" in SVC";
    private static final String DROP_THIS_TASK = "Drop this task, with no ticket";

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void proposeATicket() throws IOException {
        home = TrackerFixtures.laptopHome(directory);
        home.addTask().add(TrackerFixtures.ship("fix-lamps", "service", "Fix the harbour lamps", null, TicketDetails.NONE), Actor.PRIMARY);
    }

    @Test
    void theDropOptionBooksNoTicketAndAuthorisesTheDrop() {
        CallingSession session = session("C, drop it");

        AnsweredDecision answered = home.answerDecision().answer(THE_LAMPS, new GivenAnswer("C, drop it", new OptionKey('C'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);

        assertThat(answered.ticket()).isEqualTo(new TicketSettlement.DropChosen());
        assertThat(home.ticketProposalStore().of(LAMPS).orElseThrow().isSettled()).isTrue();
        assertThat(home.dropTask().drop(THE_LAMPS, false, session, Actor.PRIMARY).task().state()).isEqualTo(TaskState.DROPPED);
        assertThat(home.jira().created()).isEmpty();
    }

    @Test
    void theCaptainsDropWordDropsATaskWhoseTicketDecisionIsOpenAndClosesTheDecision() {
        CallingSession session = session("Drop the lamps.");
        home.captainsWord().record(session, new Citation.Verbatim("Drop the lamps."), THE_LAMPS, null, null, Actor.PRIMARY);

        Task dropped = home.dropTask().drop(THE_LAMPS, false, session, Actor.PRIMARY).task();

        assertThat(dropped.state()).isEqualTo(TaskState.DROPPED);
        Decision closed = home.decisions().ofTask(LAMPS).orElseThrow();
        assertThat(closed.isOpen()).isFalse();
        assertThat(closed.answer().verbatim()).isEqualTo("Drop the lamps.");
        assertThat(home.decisions().open()).isEmpty();
        assertThat(home.ticketProposalStore().of(LAMPS).orElseThrow().isSettled()).isTrue();
        assertThat(home.eventTypesOf(LAMPS)).endsWith("DecisionAnswered", "StageChanged", "TaskDropped");
    }

    @Test
    void aDropSettlesATicketStillPendingSoNoTicketIsCreatedForTheDroppedTask() {
        home.jira().failsNextWith(new TrackerUnavailable("JIRA at tracker.example.org cannot be reached for the new ticket: ConnectException."));
        CallingSession session = session("B, create it");
        home.answerDecision().answer(THE_LAMPS, new GivenAnswer("B, create it", new OptionKey('B'), "", AnswerChannel.CHAT), Actor.PRIMARY);
        home.primaryHooks().promptSubmitted(session.id(), null, PromptId.UNNAMED, "Drop the lamps after all.", null);
        home.captainsWord().record(session, new Citation.Verbatim("Drop the lamps after all."), THE_LAMPS, null, null, Actor.PRIMARY);

        home.dropTask().drop(THE_LAMPS, false, session, Actor.PRIMARY);
        home.ticketProposals().settleEveryAnswered();

        assertThat(home.jira().created()).isEmpty();
        assertThat(home.tasks().get(LAMPS).intake().workKey()).isNull();
    }

    @Test
    void keyingATaskAfterIntakeBooksItOnTheKeyAndClosesItsTicketDecision() {
        CallingSession session = session("It books on SVC-2.");

        KeyedTask keyed = home.keyTask().key(THE_LAMPS, WorkKey.parse("SVC-2"), new Citation.Verbatim("It books on SVC-2."), session, Actor.PRIMARY);

        assertThat(keyed.task().intake().workKey()).isEqualTo(WorkKey.parse("SVC-2"));
        assertThat(keyed.task().isHeld()).isFalse();
        assertThat(keyed.closedDecision()).isEqualTo(home.decisions().ofTask(LAMPS).orElseThrow().number());
        assertThat(home.decisions().ofTask(LAMPS).orElseThrow().answer().verbatim()).isEqualTo("It books on SVC-2.");
        assertThat(home.ticketProposalStore().of(LAMPS).orElseThrow().settledKey()).isEqualTo(WorkKey.parse("SVC-2"));
        assertThat(home.eventTypesOf(LAMPS)).endsWith("DecisionAnswered", "TaskKeyed");
    }

    @Test
    void keyingATaskWhoseTicketDecisionIsOpenTakesTheCaptainsWords() {
        CallingSession session = session("Hello.");

        assertThatThrownBy(() -> home.keyTask().key(THE_LAMPS, WorkKey.parse("SVC-2"), null, session, Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessageContaining("so its key answers that decision: cite the captain's words");
        assertThat(home.decisions().ofTask(LAMPS).orElseThrow().isOpen()).isTrue();
        assertThat(home.tasks().get(LAMPS).intake().workKey()).isNull();
    }

    @Test
    void keysATaskOnlyOnATicketItsTrackerHolds() {
        CallingSession session = session("It books on SVC-77.");

        assertThatThrownBy(() -> home.keyTask().key(THE_LAMPS, WorkKey.parse("SVC-77"), new Citation.Verbatim("It books on SVC-77."), session,
                Actor.PRIMARY)).isInstanceOf(Refusal.class);
        assertThatThrownBy(() -> home.keyTask().key(THE_LAMPS, WorkKey.parse("HRN-1"), new Citation.Verbatim("It books on SVC-77."), session,
                Actor.PRIMARY)).isInstanceOf(Refusal.class);
        assertThat(home.decisions().ofTask(LAMPS).orElseThrow().isOpen()).isTrue();
    }

    @Test
    void keysAnUnkeyedTaskThatAwaitsNoDecisionWithoutTheCaptainsWords() {
        home.addTask().add(TrackerFixtures.ship("weed-beds", "garden", "Weed the beds", null), Actor.PRIMARY);
        CallingSession session = session("Hello.");

        KeyedTask keyed = home.keyTask().key(TaskReference.parse("weed-beds"), WorkKey.parse("GDN-3"), null, session, Actor.PRIMARY);

        assertThat(keyed.task().intake().workKey()).isEqualTo(WorkKey.parse("GDN-3"));
        assertThat(keyed.closedDecision()).isNull();
    }

    @Test
    void keyingATaskSettlesTheWakeAnotherAnswerRaisedAboutItsTicketDecision() {
        DecisionNumber ticketDecision = home.decisions().ofTask(LAMPS).orElseThrow().number();
        home.addTask().add(TrackerFixtures.ship("weed-beds", "garden", "Weed the beds", null), Actor.PRIMARY);
        DecisionNumber naming = home.raiseDecision().raise(TaskReference.parse("weed-beds"), Cards.card("Does this settle " + ticketDecision + "?"),
                Actor.PRIMARY);
        home.answerDecision().answer(new TaskReference.ByDecision(naming), new GivenAnswer(naming + " A", new OptionKey('A'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);
        int beforeTheKey = maybeOvertakenWakes();
        CallingSession session = session("It books on SVC-2.");

        home.keyTask().key(THE_LAMPS, WorkKey.parse("SVC-2"), new Citation.Verbatim("It books on SVC-2."), session, Actor.PRIMARY);

        assertThat(beforeTheKey).isEqualTo(1);
        assertThat(maybeOvertakenWakes()).isZero();
    }

    @Test
    void wakesThePrimaryToKeyDropOrKeepATicketDecisionAnotherAnswerNamesAndNeverToCloseItAsOvertaken() {
        DecisionNumber ticketDecision = home.decisions().ofTask(LAMPS).orElseThrow().number();
        DecisionNumber naming = answeredDecisionNaming(ticketDecision);

        assertThat(home.wakes().unacknowledged()).filteredOn(queued -> queued.wake().kind() == WakeKind.MAYBE_OVERTAKEN)
                .singleElement().extracting(queued -> queued.wake().detail()).asString()
                .contains("edi task key fix-lamps <KEY>", "edi task drop fix-lamps", "edi decision keep " + ticketDecision + " --despite " + naming)
                .doesNotContain("--overtaken-by");
    }

    @Test
    void refusesToCloseATicketDecisionAsOvertakenAndNamesTheWaysThatCloseIt() {
        DecisionNumber ticketDecision = home.decisions().ofTask(LAMPS).orElseThrow().number();
        DecisionNumber naming = answeredDecisionNaming(ticketDecision);

        assertThatThrownBy(() -> home.answerDecision().answer(new TaskReference.ByDecision(ticketDecision),
                new GivenAnswer("That settles the lamps' ticket.", null, "", AnswerChannel.CHAT, naming), Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessage(ticketDecision + " chooses the ticket of fix-lamps, so it is never closed as overtaken: it closes only by one of its options, by "
                        + "edi task key fix-lamps <KEY> or by edi task drop fix-lamps on the captain's drop word; otherwise edi decision keep "
                        + ticketDecision + " --despite " + naming + " keeps it open.");
        assertThat(home.decisions().ofTask(LAMPS).orElseThrow().isOpen()).isTrue();
        assertThat(home.ticketProposalStore().of(LAMPS).orElseThrow().isSettled()).isFalse();
    }

    private DecisionNumber answeredDecisionNaming(DecisionNumber ticketDecision) {
        home.addTask().add(TrackerFixtures.ship("weed-beds", "garden", "Weed the beds", null), Actor.PRIMARY);
        DecisionNumber naming = home.raiseDecision().raise(TaskReference.parse("weed-beds"), Cards.card("Does this settle " + ticketDecision + "?"),
                Actor.PRIMARY);
        home.answerDecision().answer(new TaskReference.ByDecision(naming), new GivenAnswer(naming + " A", new OptionKey('A'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);
        return naming;
    }

    private int maybeOvertakenWakes() {
        return (int) home.wakes().unacknowledged().stream().filter(queued -> queued.wake().kind() == WakeKind.MAYBE_OVERTAKEN).count();
    }

    @Test
    void carriesOutTheTicketChoiceOnlyFromTheAnswerToTheTicketDecision() {
        DecisionNumber ticket = home.decisions().ofTask(LAMPS).orElseThrow().number();
        DecisionNumber bulb = home.raiseDecision().raise(THE_LAMPS, Cards.card("Which bulb?"), Actor.PRIMARY);

        AnsweredDecision bulbAnswered = home.answerDecision().answer(new TaskReference.ByDecision(bulb),
                new GivenAnswer("A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);
        AnsweredDecision ticketAnswered = home.answerDecision().answer(new TaskReference.ByDecision(ticket),
                new GivenAnswer("C, drop it", new OptionKey('C'), "", AnswerChannel.CHAT), Actor.PRIMARY);

        assertThat(bulbAnswered.ticket()).isEqualTo(TicketSettlement.none());
        assertThat(bulbAnswered.task().holds().openDecisions()).containsExactly(ticket);
        assertThat(ticketAnswered.ticket()).isEqualTo(new TicketSettlement.DropChosen());
        assertThat(home.tasks().get(LAMPS).intake().workKey()).isNull();
    }

    @Test
    void refusesTheDropWhileAnotherDecisionWaitsBesideTheTicketDecision() {
        CallingSession session = session("Drop the lamps.");
        home.captainsWord().record(session, new Citation.Verbatim("Drop the lamps."), THE_LAMPS, null, null, Actor.PRIMARY);
        DecisionNumber ticket = home.decisions().ofTask(LAMPS).orElseThrow().number();
        DecisionNumber bulb = home.raiseDecision().raise(THE_LAMPS, Cards.card("Which bulb?"), Actor.PRIMARY);

        assertThatThrownBy(() -> home.dropTask().drop(THE_LAMPS, false, session, Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessage("fix-lamps waits on " + ticket + " and " + bulb + "; it is dropped once those decisions are answered.");
        assertThat(home.decisions().open()).extracting(Decision::number).containsExactly(ticket, bulb);
        assertThat(home.tasks().get(LAMPS).state()).isEqualTo(TaskState.QUEUED);
    }

    @Test
    void keyingClosesTheTicketDecisionAndLeavesALaterQuestionOpen() {
        CallingSession session = session("It books on SVC-2.");
        DecisionNumber ticket = home.decisions().ofTask(LAMPS).orElseThrow().number();
        DecisionNumber bulb = home.raiseDecision().raise(THE_LAMPS, Cards.card("Which bulb?"), Actor.PRIMARY);

        KeyedTask keyed = home.keyTask().key(THE_LAMPS, WorkKey.parse("SVC-2"), new Citation.Verbatim("It books on SVC-2."), session, Actor.PRIMARY);

        assertThat(keyed.closedDecision()).isEqualTo(ticket);
        assertThat(keyed.task().holds().openDecisions()).containsExactly(bulb);
        assertThat(home.decisions().open()).extracting(Decision::number).containsExactly(bulb);
    }

    @Test
    void aTicketDecisionRaisedAgainKeepsItsNumberAndGainsTheDropOption() {
        DecisionNumber ticket = home.decisions().ofTask(LAMPS).orElseThrow().number();
        TicketProposal proposal = proposalOfTheLamps();
        raisedBeforeTheDropOption(proposal);
        assertThat(home.decisions().ofTask(LAMPS).orElseThrow().card().authorises(new OptionKey('C'), CaptainWordAct.DROP)).isFalse();

        DecisionNumber raisedAgain = home.raiseDecision().raise(THE_LAMPS, proposal.card(), Actor.PRIMARY);

        assertThat(raisedAgain).isEqualTo(ticket);
        assertThat(home.decisions().open()).extracting(Decision::number).containsExactly(ticket);
        assertThat(home.decisions().ofTask(LAMPS).orElseThrow().card().authorises(new OptionKey('C'), CaptainWordAct.DROP)).isTrue();
    }

    @Test
    void aTicketDecisionRaisedAgainIsClosedByTheDropOptionItGained() {
        TicketProposal proposal = proposalOfTheLamps();
        raisedBeforeTheDropOption(proposal);
        home.raiseDecision().raise(THE_LAMPS, proposal.card(), Actor.PRIMARY);
        CallingSession session = session("C, drop it");

        AnsweredDecision answered = home.answerDecision().answer(THE_LAMPS, new GivenAnswer("C, drop it", new OptionKey('C'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);

        assertThat(answered.ticket()).isEqualTo(new TicketSettlement.DropChosen());
        assertThat(home.dropTask().drop(THE_LAMPS, false, session, Actor.PRIMARY).task().state()).isEqualTo(TaskState.DROPPED);
        assertThat(home.decisions().open()).isEmpty();
    }

    @Test
    void refusesAHandWrittenTicketCardWithAnotherNumberOfOptions() {
        DecisionCard handWritten = handWritten(option('A', CREATE_A_STORY), option('B', DROP_THIS_TASK, CaptainWordAct.DROP));

        assertRefusedLeavingTheTicketDecisionAsItWas(THE_LAMPS, handWritten,
                "The ticket decision for fix-lamps offers its proposal's own options, and this card differs: it offers 2 options, not 3.");
    }

    @Test
    void refusesAHandWrittenTicketCardWithItsKeysInAnotherOrder() {
        DecisionCard handWritten = handWritten(option('B', BOOK_ON_SVC_40), option('A', CREATE_A_STORY), option('C', DROP_THIS_TASK, CaptainWordAct.DROP));

        assertRefusedLeavingTheTicketDecisionAsItWas(THE_LAMPS, handWritten, "The ticket decision for fix-lamps offers its proposal's own options,"
                + " and this card differs: its option 1 is B \"" + BOOK_ON_SVC_40 + "\", not A \"" + BOOK_ON_SVC_40 + "\".");
    }

    @Test
    void refusesAHandWrittenTicketCardWhoseOptionAuthorisesAnotherAct() {
        DecisionCard handWritten = handWritten(option('A', BOOK_ON_SVC_40), option('B', CREATE_A_STORY, CaptainWordAct.DROP), option('C', DROP_THIS_TASK));

        assertRefusedLeavingTheTicketDecisionAsItWas(THE_LAMPS, handWritten, "The ticket decision for fix-lamps offers its proposal's own options,"
                + " and this card differs: its option 2 is B \"" + CREATE_A_STORY + "\" authorising drop, not B \"" + CREATE_A_STORY + "\".");
    }

    @Test
    void refusesAHandWrittenTicketCardThatSwapsTheBookingAndTheCreation() {
        DecisionCard handWritten = handWritten(option('A', CREATE_A_STORY), option('B', BOOK_ON_SVC_40), option('C', DROP_THIS_TASK, CaptainWordAct.DROP));

        assertRefusedLeavingTheTicketDecisionAsItWas(THE_LAMPS, handWritten, "The ticket decision for fix-lamps offers its proposal's own options,"
                + " and this card differs: its option 1 is A \"" + CREATE_A_STORY + "\", not A \"" + BOOK_ON_SVC_40 + "\".");
    }

    @Test
    void refusesAHandWrittenTicketCardThatBooksOnAnotherTicket() {
        String bookOnSvc41 = "Book it on SVC-41: Harbour lamps (To Do)";
        DecisionCard handWritten = handWritten(option('A', bookOnSvc41), option('B', CREATE_A_STORY), option('C', DROP_THIS_TASK, CaptainWordAct.DROP));

        assertRefusedLeavingTheTicketDecisionAsItWas(THE_LAMPS, handWritten, "The ticket decision for fix-lamps offers its proposal's own options,"
                + " and this card differs: its option 1 is A \"" + bookOnSvc41 + "\", not A \"" + BOOK_ON_SVC_40 + "\".");
    }

    @Test
    void refusesToRaiseTheTicketDecisionAgainByItsNumberUnderAnotherTitle() {
        DecisionNumber ticket = home.decisions().ofTask(LAMPS).orElseThrow().number();
        DecisionCard retitled = new DecisionCard("Which ticket for the lamps?", "Which ticket do the lamps book on?",
                List.of(option('A', DROP_THIS_TASK, CaptainWordAct.DROP), option('B', CREATE_A_STORY)), new Recommendation(new OptionKey('A'), "it is cheapest"));

        assertRefusedLeavingTheTicketDecisionAsItWas(new TaskReference.ByDecision(ticket), retitled,
                "The ticket decision for fix-lamps is raised again only under its proposal's title: Ticket for \"Fix the harbour lamps\".");
    }

    @Test
    void raisesAHandWrittenTicketCardCarryingTheProposalsOwnOptionsUnderItsNumber() {
        DecisionNumber ticket = home.decisions().ofTask(LAMPS).orElseThrow().number();
        DecisionCard handWritten = handWritten(option('A', BOOK_ON_SVC_40), option('B', CREATE_A_STORY), option('C', DROP_THIS_TASK, CaptainWordAct.DROP));

        DecisionNumber raisedAgain = home.raiseDecision().raise(THE_LAMPS, handWritten, Actor.PRIMARY);

        assertThat(raisedAgain).isEqualTo(ticket);
        assertThat(home.decisions().ofTask(LAMPS).orElseThrow().card()).isEqualTo(handWritten);
    }

    @Test
    void raisesTheProposalsOwnCardAtIntake() {
        assertThat(home.decisions().ofTask(LAMPS).orElseThrow().card()).isEqualTo(proposalOfTheLamps().card());
    }

    @Test
    void raisesTheProposalsOwnCardAgainAfterARefusedChoiceAndItsDropStillDrops() {
        home.jira().failsNextWith(new Refusal(Rule.TRACKER_ANSWERED, "JIRA found nothing for the ticket SVC-40 (HTTP 404)."));
        AnsweredDecision refused = home.answerDecision().answer(THE_LAMPS, new GivenAnswer("A", new OptionKey('A'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);
        Decision raisedAgain = home.decisions().open().getFirst();

        AnsweredDecision dropped = home.answerDecision().answer(new TaskReference.ByDecision(raisedAgain.number()),
                new GivenAnswer("C, drop it", new OptionKey('C'), "", AnswerChannel.CHAT), Actor.PRIMARY);

        assertThat(refused.ticket()).isEqualTo(new TicketSettlement.AskedAgain("JIRA found nothing for the ticket SVC-40 (HTTP 404)."));
        assertThat(raisedAgain.card().options()).isEqualTo(proposalOfTheLamps().card().options());
        assertThat(dropped.ticket()).isEqualTo(new TicketSettlement.DropChosen());
        assertThat(home.jira().created()).isEmpty();
    }

    @Test
    void theBookingOptionKeysTheTaskOnTheTicketItNames() {
        assertThat(home.decisions().ofTask(LAMPS).orElseThrow().card().optionOf(new OptionKey('A')).text()).isEqualTo(BOOK_ON_SVC_40);

        home.answerDecision().answer(THE_LAMPS, new GivenAnswer("A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);

        assertThat(home.tasks().get(LAMPS).intake().workKey()).isEqualTo(WorkKey.parse("SVC-40"));
        assertThat(home.jira().created()).isEmpty();
    }

    @Test
    void theCreateOptionCreatesTheDraftedTicket() {
        assertThat(home.decisions().ofTask(LAMPS).orElseThrow().card().optionOf(new OptionKey('B')).text()).isEqualTo(CREATE_A_STORY);

        home.answerDecision().answer(THE_LAMPS, new GivenAnswer("B, create it", new OptionKey('B'), "", AnswerChannel.CHAT), Actor.PRIMARY);

        assertThat(home.jira().created()).singleElement().satisfies(draft -> assertThat(draft.summary()).isEqualTo("Fix the harbour lamps"));
        assertThat(home.tasks().get(LAMPS).intake().workKey()).isEqualTo(keyJiraIssuedFor("Fix the harbour lamps"));
    }

    private WorkKey keyJiraIssuedFor(String summary) {
        return home.jira().ticketsOf(new ProjectKey("SVC")).stream()
                .map(ProjectTicket::ticket)
                .filter(ticket -> ticket.summary().equals(summary))
                .map(Ticket::key)
                .findFirst()
                .orElseThrow();
    }

    private TicketProposal proposalOfTheLamps() {
        return home.ticketProposalStore().of(LAMPS).orElseThrow().proposal();
    }

    private void raisedBeforeTheDropOption(TicketProposal proposal) {
        Decision open = home.decisions().ofTask(LAMPS).orElseThrow();
        home.decisions().save(open.reraised(withoutTheDrop(proposal.card()), home.clock().now()));
    }

    private DecisionCard handWritten(DecisionOption... options) {
        return new DecisionCard(proposalOfTheLamps().card().title(), "Which ticket do the lamps book on?", List.of(options),
                new Recommendation(new OptionKey('A'), "it matches the work"));
    }

    private static DecisionOption option(char key, String text) {
        return new DecisionOption(new OptionKey(key), text);
    }

    private static DecisionOption option(char key, String text, CaptainWordAct authorises) {
        return new DecisionOption(new OptionKey(key), text, authorises);
    }

    private void assertRefusedLeavingTheTicketDecisionAsItWas(TaskReference reference, DecisionCard handWritten, String reason) {
        Decision before = home.decisions().ofTask(LAMPS).orElseThrow();
        Task heldBefore = home.tasks().get(LAMPS);

        assertThatThrownBy(() -> home.raiseDecision().raise(reference, handWritten, Actor.PRIMARY)).isInstanceOfSatisfying(Refusal.class,
                refusal -> assertThat(refusal.rule()).isEqualTo(Rule.TICKET_CHOICE)).hasMessage(reason);
        assertThat(home.decisions().open()).containsExactly(before);
        assertThat(home.tasks().get(LAMPS).holds()).isEqualTo(heldBefore.holds());
    }

    private static DecisionCard withoutTheDrop(DecisionCard card) {
        return new DecisionCard(card.title(), card.context(), card.options().stream().filter(option -> !option.authorises(CaptainWordAct.DROP)).toList(),
                card.recommendation());
    }

    private CallingSession session(String typed) {
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, typed, null);
        return new CallingSession(session);
    }
}
