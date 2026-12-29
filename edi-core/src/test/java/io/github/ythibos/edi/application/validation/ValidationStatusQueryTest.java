package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.UnknownTask;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ValidationStatusQueryTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final TaskId BUOY = new TaskId("paint-buoy");
    private static final ProjectName HARNESS = new ProjectName("harness");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        WorkerFixtures.harnessWith(home, "validation: edi").queueingValidationsByHand();
    }

    @Test
    void findsATasksValidationsByItsIdAndTheSameOnesByTheNumberOfItsDecision() throws IOException {
        Validation lampsValidation = validated(LAMP, "HRN-3", "lamp.txt");
        validated(BUOY, "HRN-4", "buoy.txt");
        DecisionNumber decision = home.raiseDecision().raise(new TaskReference.ById(LAMP), Cards.card("Which lamp?"), Actor.PRIMARY);

        TaskValidations byId = home.validationStatus().of(TaskReference.parse("fit-lamp"));
        TaskValidations byDecision = home.validationStatus().of(TaskReference.parse(decision.toString()));

        assertThat(byId.task()).isEqualTo(LAMP);
        assertThat(byId.validations()).extracting(TaskValidations.Reading::validation).containsExactly(lampsValidation);
        assertThat(byDecision).isEqualTo(byId);
    }

    @Test
    void refusesATaskItDoesNotKnow() {
        assertThatThrownBy(() -> home.validationStatus().of(TaskReference.parse("hoist-sail")))
                .isInstanceOf(UnknownTask.class)
                .hasMessage("No task is called hoist-sail.");
    }

    private Validation validated(TaskId task, String key, String file) throws IOException {
        Worker worker = WorkerFixtures.dispatchedShip(home, task.value(), key);
        String subject = key + " Change " + file;
        FixtureRepository.at(home.workersRoot().copyOf(HARNESS, task)).write(file, subject + "\n").commit(subject);
        return home.startValidation().validateTheCopyOf(task, Actor.worker(worker.id()));
    }
}
