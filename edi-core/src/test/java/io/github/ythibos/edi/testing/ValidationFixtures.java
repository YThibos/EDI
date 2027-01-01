package io.github.ythibos.edi.testing;

import java.util.List;
import java.util.UUID;

import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.ReviewRules;
import io.github.ythibos.edi.domain.validation.ReviewScope;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.worker.BootId;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.domain.worker.WorkerWindow;

public final class ValidationFixtures {

    private ValidationFixtures() {
    }

    public static Validation reviewing(TaskId task, long id, String head) {
        return begun(task, id, head).startingItsStage(ValidationStage.verifying(List.of(), false)).startingItsStage(ValidationStage.reviewing());
    }

    public static Reviewer readerOf(Validation validation) {
        return Reviewer.launched(validation, ReviewerKind.READER, UUID.randomUUID(), LoginName.DEFAULT, new WorkerWindow("edi", 1, TestHome.START, "@1", 2),
                TestHome.START, new BootId("boot"), ReviewRules.NONE);
    }

    public static Validation readingItsChecks(TaskId task, long id, String head) {
        return begun(task, id, head).startingItsStage(ValidationStage.readingTheChecks());
    }

    public static Validation passed(TaskId task, long id, String head) {
        return withOutcome(task, id, head, ValidationOutcome.PASSED);
    }

    public static Validation failedItsVerify(TaskId task, long id, String head) {
        return withOutcome(task, id, head, ValidationOutcome.FAILED).startingItsStage(ValidationStage.verifying(List.of(), false).couldNotRun("its build broke"));
    }

    public static void reviewedOfRecordSpending(TestHome home, TaskId task, TokenUsage spent) {
        Validation validation = reviewing(task, home.validations().nextId().value(), "1111");
        home.validations().save(validation);
        Reviewer launched = readerOf(validation);
        home.reviewers().insert(launched, "digest-of-" + task);
        home.reviewers().update(launched.reported(spent, TestHome.START));
    }

    private static Validation begun(TaskId task, long id, String head) {
        return withOutcome(task, id, head, ValidationOutcome.RUNNING);
    }

    private static Validation withOutcome(TaskId task, long id, String head, ValidationOutcome outcome) {
        return new Validation(new ValidationId(id), task, head, new BaseBranch("main"), "1111", new PipelineIntent("Fit the lamp."), false, Validation.FIRST_ROUND, ReviewScope.WHOLE_CHANGE, List.of(), outcome, TestHome.START);
    }
}
