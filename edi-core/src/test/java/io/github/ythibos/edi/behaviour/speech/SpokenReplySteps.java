package io.github.ythibos.edi.behaviour.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.ythibos.edi.behaviour.decisions.application.EdiAtTheApplicationLayer;
import io.github.ythibos.edi.domain.authority.AnsweredQuestion;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.primary.TurnKind;
import io.github.ythibos.edi.domain.primary.TurnStop;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.speech.HeardReply;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.testing.RecordingSpeech;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WakeNotifications;
import io.github.ythibos.edi.web.speech.SpeechWords;

public class SpokenReplySteps {

    private final EdiAtTheApplicationLayer edi;
    private final RecordingSpeech speech = new RecordingSpeech(TestHome.START);
    private final UUID session = UUID.randomUUID();
    private EdiBeforeKinds earlier;
    private WakeNotifications wakes;
    private int turn = 1;

    public SpokenReplySteps(EdiAtTheApplicationLayer edi) {
        this.edi = edi;
    }

    @ParameterType("a worker needs the captain|a worker is done")
    public TurnKind news(String words) {
        return words.equals("a worker is done") ? TurnKind.WORKER_DONE : TurnKind.WORKER_NEEDS_YOU;
    }

    @Given("speech is on")
    public void speechIsOn() throws IOException {
        home().writing("config/personal.yaml", "speech:\n  enabled: true\n");
        home().primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
    }

    @Given("the captain chose to hear {string}")
    public void theCaptainChoseToHear(String kinds) throws IOException {
        home().writing("config/personal.yaml", "speech:\n  enabled: true\n  speaks: [" + kinds + "]\n");
    }

    @Given("the captain typed a message to a version of EDI that knew no kinds of reply")
    public void theCaptainTypedToAnEarlierVersion() throws IOException {
        earlier = EdiBeforeKinds.in(edi.directory().resolve("earlier"));
        earlier.tookATypedMessage(session, currentTurn());
    }

    @When("EDI is updated to one that does")
    public void ediIsUpdated() throws IOException {
        edi.startsOnTheStoreIn(earlier.home());
        home().writing("config/personal.yaml", "speech:\n  enabled: true\n");
    }

    @When("the captain types {string}")
    public void theCaptainTypes(String message) {
        submitted(message);
    }

    @When("news arrives that {news}")
    public void newsArrives(TurnKind kind) {
        if (wakes == null) {
            wakes = WakeNotifications.aboutANewTaskOn(home());
        }
        submitted(wakes.of(kind));
    }

    @When("the captain answers {string} to {string} in a dialog")
    public void theCaptainAnswersInADialog(String answer, String question) {
        home().primaryHooks().dialogAnswered(session, currentTurn(), List.of(new AnsweredQuestion(question, answer, "")));
    }

    @When("EDI replies {string}")
    public void ediReplies(String reply) {
        home().listenForWakesIn(session);
        TurnStop stop = home().primaryHooks().stopping(session, currentTurn(), new Reply(reply));
        home().speakFinishedReplies(speech).turnStopped(stop);
        turn++;
    }

    @When("EDI replies {string} while the last reply is still read")
    public void ediRepliesWhileTheLastReplyIsStillRead(String reply) {
        speech.enters(SpeechCondition.SPEAKING);
        ediReplies(reply);
    }

    @Then("the captain hears:")
    public void theCaptainHears(List<String> replies) {
        assertThat(speech.spoken()).isEqualTo(replies);
    }

    @Then("the reading stops")
    public void theReadingStops() {
        assertThat(speech.heard()).endsWith(RecordingSpeech.STOPPED);
    }

    @Then("EDI says the last other reply was {string}")
    public void ediSaysTheLastOtherReplyWas(String words) {
        HeardReply other = home().replyHearings().lastOther().orElseThrow();

        assertThat(SpeechWords.kindOf(other.kind()) + " - " + SpeechWords.hearingOf(other.hearing())).isEqualTo(words);
    }

    private void submitted(String text) {
        Prompt prompt = home().primaryHooks().promptSubmitted(session, null, currentTurn(), text, null);
        home().speakFinishedReplies(speech).messageArrived(prompt);
    }

    private PromptId currentTurn() {
        return new PromptId("turn-" + turn);
    }

    private TestHome home() {
        return edi.home();
    }
}
