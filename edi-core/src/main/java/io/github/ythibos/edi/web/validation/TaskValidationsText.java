package io.github.ythibos.edi.web.validation;

import java.time.Duration;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.validation.TaskValidations;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.web.text.Moments;
import io.github.ythibos.edi.web.text.Table;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.Words;

@Component
class TaskValidationsText implements TextPresenter<TaskValidations> {

    private static final String INDENT = "    ";
    private static final long SECONDS_IN_A_MINUTE = 60;

    private final Moments moments;

    TaskValidationsText(Moments moments) {
        this.moments = moments;
    }

    @Override
    public Class<TaskValidations> presents() {
        return TaskValidations.class;
    }

    @Override
    public String text(TaskValidations validations) {
        Table table = new Table(INDENT).line(validations.task() + ": " + Words.quantity(validations.validations().size(), "validation"));
        validations.validations().forEach(validation -> validationOf(validation, table));
        return table.text();
    }

    private void validationOf(Validation validation, Table table) {
        table.line("")
                .line("Validation " + validation.id().value() + " at " + validation.head() + ", " + validation.role().words() + ": "
                        + validation.outcome().words())
                .line("  Against " + validation.target() + " from " + validation.baseCommit() + ", started " + moments.minute(validation.started()));
        validation.stages().forEach(stage -> stageOf(stage, table));
    }

    private static void stageOf(ValidationStage stage, Table table) {
        table.line("  " + stage.name().word() + ": " + stage.state().word());
        stage.evidence().forEach(evidence -> table.row(evidence.command().check().words(), evidence.command().commandLine(), stateOf(evidence, stage),
                durationOf(evidence), evidence.log()));
        stage.findings().forEach(finding -> table.line(INDENT + findingOf(finding)));
    }

    private static String stateOf(CommandEvidence evidence, ValidationStage stage) {
        if (evidence.isRecorded()) {
            return "exit " + evidence.exit();
        }
        if (evidence.started() == null) {
            return "not run";
        }
        return stage.isRunning() ? "running" : "did not finish";
    }

    private static String durationOf(CommandEvidence evidence) {
        Duration duration = evidence.duration();
        if (duration == null) {
            return "";
        }
        long seconds = duration.toSeconds();
        return seconds < SECONDS_IN_A_MINUTE ? seconds + "s" : seconds / SECONDS_IN_A_MINUTE + "m " + seconds % SECONDS_IN_A_MINUTE + "s";
    }

    private static String findingOf(Finding finding) {
        return finding.severity().word() + ", " + finding.action().word() + ": " + finding.place().map(place -> place + " ").orElse("")
                + finding.description();
    }
}
