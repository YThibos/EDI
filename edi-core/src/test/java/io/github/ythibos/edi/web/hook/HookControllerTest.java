package io.github.ythibos.edi.web.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.application.wake.StreamPoll;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpokenReply;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.access.Caller;
import io.github.ythibos.edi.web.access.Caller.ReviewerCaller;
import io.github.ythibos.edi.web.access.Caller.WorkerCaller;
import tools.jackson.databind.json.JsonMapper;

@Tag("adapter")
class HookControllerTest {

    private static final UUID SESSION = UUID.fromString("7f5e8c0a-3b1d-4c52-9a6e-2d4f8b1c0e93");
    private static final String BRASS_REPLY = "{\"session_id\":\"" + SESSION + "\",\"last_assistant_message\":\"It is brass.\"}";
    private static final String WINKING_MESSAGE = "{\"session_id\":\"" + SESSION + "\",\"prompt\":\"That lamp is a marvel ;)\"}";

    @TempDir
    private Path directory;

    private TestHome home;
    private RecordingNote note;
    private AnswerWitness speech;
    private AfterTheAnswer afterTheAnswer;
    private HookController controller;

    @BeforeEach
    void openAFleet() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        WorkerFixtures.harnessWith(home, "validation: edi").queueingValidationsByHand();
        note = new RecordingNote();
        speech = new AnswerWitness();
        afterTheAnswer = new AfterTheAnswer();
        controller = new HookController(home.workerHooks(), home.reportReview(), home.primaryHooks(), home.guardToolCall(), new MessageNotes(List.of(note)),
                null, home.sessionStartDigest(), PresenterFixtures.sessionStartDigestText(), home.undeliveredAnswers(), home.speakFinishedReplies(speech),
                afterTheAnswer, new JsonMapper());
    }

    @AfterEach
    void endTheWorkAfterTheAnswers() {
        afterTheAnswer.close();
    }

    @Test
    void asksTheNotesForTheMessageOfThePrimaryAndTheStandbyAlone() throws IOException {
        ResponseEntity<String> primary = promptOf(new Caller.Primary(SESSION));
        ResponseEntity<String> standby = promptOf(new Caller.Standby(SESSION));

        assertThat(note.asked).containsExactly("That lamp is a marvel ;)", "That lamp is a marvel ;)");
        assertThat(primary.getBody()).contains("\"additionalContext\":\"The note speaks.\"");
        assertThat(standby.getBody()).contains("\"additionalContext\":\"The note speaks.\"");
    }

    @Test
    void asksTheNotesNothingOfAWorkersPrompt() throws IOException {
        Worker worker = WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");

        ResponseEntity<String> answered = promptOf(new WorkerCaller(worker.id()));

        assertThat(note.asked).isEmpty();
        assertThat(answered.getStatusCode().value()).isEqualTo(204);
    }

    @Test
    void asksTheNotesNothingOfAReviewersPrompt() throws IOException {
        Worker worker = WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");
        FixtureRepository.at(home.home().worktreeOf(new ProjectName("harness"), worker.id().task())).write("lamp.txt", "brass\n")
                .commit("HRN-3 Fit the lamp");
        home.startValidation().validateTheCopyOf(worker.id().task(), Actor.worker(worker.id()));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        ResponseEntity<String> answered = promptOf(new ReviewerCaller(reviewer.validation()));

        assertThat(note.asked).isEmpty();
        assertThat(answered.getStatusCode().value()).isEqualTo(204);
    }

    @Test
    void handsTheFinishedReplyToSpeechOnlyOnceTheStopHookIsAnswered() throws Exception {
        home.switchSpeech(speech).switchTo(true);
        home.primaryHooks().sessionStarted(SESSION, null, SessionSource.LAUNCH);
        promptOf(new Caller.Primary(SESSION));

        MockHttpServletRequest stop = stopRequest();
        ResponseEntity<String> answered = stopOf(new Caller.Primary(SESSION), stop);
        boolean heardBeforeTheAnswer = speech.heard.isDone();
        afterTheAnswer.afterCompletion(stop, speech.answer, controller, null);

        assertThat(answered.getStatusCode().value()).isEqualTo(204);
        assertThat(heardBeforeTheAnswer).isFalse();
        assertThat(speech.heard.get(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).isEqualTo(new Heard("It is brass.", true));
    }

    @Test
    void handsNothingToSpeechAfterTheStopOfAWorkerOrAReviewer() throws Exception {
        home.switchSpeech(speech).switchTo(true);
        Worker worker = WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");
        FixtureRepository.at(home.home().worktreeOf(new ProjectName("harness"), worker.id().task())).write("lamp.txt", "brass\n")
                .commit("HRN-3 Fit the lamp");
        home.startValidation().validateTheCopyOf(worker.id().task(), Actor.worker(worker.id()));
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.primaryHooks().sessionStarted(SESSION, null, SessionSource.LAUNCH);
        promptOf(new Caller.Primary(SESSION));
        home.waitForWakes().heard(SESSION, new StreamPoll(UUID.randomUUID(), home.processes().ownId(), true, List.of(), false));

        answerAndFollow(new WorkerCaller(worker.id()));
        answerAndFollow(new ReviewerCaller(reviewer.validation()));
        answerAndFollow(new Caller.Primary(SESSION));

        assertThat(speech.heard.get(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).isEqualTo(new Heard("It is brass.", true));
    }

    private void answerAndFollow(Caller caller) throws Exception {
        MockHttpServletRequest stop = stopRequest();
        stopOf(caller, stop);
        afterTheAnswer.afterCompletion(stop, speech.answer, controller, null);
    }

    private static MockHttpServletRequest stopRequest() {
        return new MockHttpServletRequest("POST", "/api/hooks/stop");
    }

    private ResponseEntity<String> stopOf(Caller caller, MockHttpServletRequest request) throws IOException {
        return controller.hook("stop", new JsonMapper().readTree(BRASS_REPLY), caller, null, null, null, request);
    }

    private ResponseEntity<String> promptOf(Caller caller) throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/hooks/user-prompt-submit");
        return controller.hook("user-prompt-submit", new JsonMapper().readTree(WINKING_MESSAGE), caller, null, null, null, request);
    }

    private record Heard(String words, boolean afterTheAnswer) {
    }

    private static final class AnswerWitness implements Speech {

        private final CompletableFuture<Heard> heard = new CompletableFuture<>();
        private final MockHttpServletResponse answer = new MockHttpServletResponse();

        @Override
        public void speak(SpokenReply reply) {
            heard.complete(new Heard(reply.words(), answer.isCommitted()));
        }

        @Override
        public void stop() {
        }

        @Override
        public SpeechState state() {
            return SpeechState.off(TestHome.START);
        }

        @Override
        public void keepToTheSwitch() {
        }
    }

    private static final class RecordingNote implements MessageNote {

        private final List<String> asked = new ArrayList<>();

        @Override
        public int place() {
            return MessageNotePlace.SPARK;
        }

        @Override
        public Optional<String> lineFor(UUID session, String message) {
            asked.add(message);
            return Optional.of("The note speaks.");
        }
    }
}
