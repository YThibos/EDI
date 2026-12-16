package io.github.ythibos.edi.web.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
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
    private static final String WINKING_MESSAGE = "{\"session_id\":\"" + SESSION + "\",\"prompt\":\"That lamp is a marvel ;)\"}";

    @TempDir
    private Path directory;

    private TestHome home;
    private RecordingNote note;
    private HookController controller;

    @BeforeEach
    void openAFleet() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        WorkerFixtures.harnessWith(home, "validation: edi").queueingValidationsByHand();
        note = new RecordingNote();
        controller = new HookController(home.workerHooks(), home.reportReview(), home.primaryHooks(), home.guardToolCall(), new MessageNotes(List.of(note)),
                null, home.sessionStartDigest(), PresenterFixtures.sessionStartDigestText(), home.undeliveredAnswers(), new JsonMapper());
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

    private ResponseEntity<String> promptOf(Caller caller) throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/hooks/user-prompt-submit");
        return controller.hook("user-prompt-submit", new JsonMapper().readTree(WINKING_MESSAGE), caller, null, null, null, request);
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
