package io.github.ythibos.edi.web.validation;

import java.util.List;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.validation.TaskValidations;
import io.github.ythibos.edi.application.validation.TaskValidations.Reading;
import io.github.ythibos.edi.domain.delivery.PipelineFinding;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.KeyedFinding;
import io.github.ythibos.edi.domain.validation.Publication;
import io.github.ythibos.edi.domain.validation.ReviewScope;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.web.text.Moments;
import io.github.ythibos.edi.web.text.Table;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.Words;

@Component
class TaskValidationsText implements TextPresenter<TaskValidations> {

    private static final String INDENT = "    ";
    private static final String DID_NOT_FINISH = "did not finish";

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
        validations.validations().forEach(reading -> readingOf(reading, table));
        return table.text();
    }

    private void readingOf(Reading reading, Table table) {
        validationOf(reading.validation(), table);
        reading.reviewer().ifPresent(reviewer -> table.line("  " + reviewerOf(reviewer)));
        reading.endToEnd().ifPresent(session -> table.line("  " + endToEndSessionOf(session)));
        reading.pipelineFindings().ifPresent(findings -> pipelineReviewOf(findings, table));
        reading.publication().ifPresent(publication -> publicationOf(publication, table));
    }

    private void validationOf(Validation validation, Table table) {
        table.line("")
                .line("Validation " + validation.id().value() + " at " + validation.head() + ", " + validation.role().words() + ": "
                        + validation.outcome().words())
                .line("  Against " + validation.target() + " from " + validation.baseCommit() + ", started " + moments.minute(validation.started()));
        validation.stage(StageName.REVIEW).ifPresent(_ -> roundOf(validation, table));
        validation.stages().forEach(stage -> stageOf(validation, stage, table));
    }

    private static void roundOf(Validation validation, Table table) {
        table.line("  Review round " + validation.round() + ", reading " + scopeOf(validation.scope()));
    }

    private static String scopeOf(ReviewScope scope) {
        return switch (scope.kind()) {
            case WHOLE_CHANGE -> "the whole change";
            case DELTA -> "the delta since " + scope.from();
            case CONFLICT_FIX -> "the conflict fix of " + scope.mergingCommit() + " since " + scope.from();
        };
    }

    private static void stageOf(Validation validation, ValidationStage stage, Table table) {
        boolean stillRunning = isStillRunning(validation, stage);
        table.line("  " + stage.name().word() + ": " + stateOf(stage, stillRunning));
        stage.evidence().forEach(evidence -> table.row(evidence.command().check().words(), evidence.command().commandLine(),
                stateOf(evidence, stillRunning), evidence.durationInWords(), evidence.log()));
        stage.keyedFindingsOf(validation.id()).forEach(keyed -> table.line(INDENT + findingOf(keyed)));
    }

    private static boolean isStillRunning(Validation validation, ValidationStage stage) {
        return validation.isRunning() && stage.isRunning();
    }

    private static String stateOf(ValidationStage stage, boolean stillRunning) {
        return stage.isRunning() && !stillRunning ? DID_NOT_FINISH : stage.state().word();
    }

    private static String stateOf(CommandEvidence evidence, boolean stillRunning) {
        if (evidence.isRecorded()) {
            return "exit " + evidence.exit();
        }
        if (evidence.started() == null) {
            return "not run";
        }
        return stillRunning ? "running" : DID_NOT_FINISH;
    }

    private String reviewerOf(Reviewer reviewer) {
        return "Reviewer, round " + reviewer.round() + ": " + progressOf(reviewer) + ", against the review rules at " + rulesOf(reviewer)
                + parkOf(reviewer);
    }

    private String endToEndSessionOf(Reviewer session) {
        return "End-to-end session, round " + session.round() + ": " + progressOf(session) + parkOf(session);
    }

    private static String progressOf(Reviewer reviewer) {
        if (reviewer.isReviewing()) {
            return reviewer.kind().runsTheChange() ? "running" : "reviewing";
        }
        return (reviewer.reported() ? "reported" : "ended without a report") + ", " + reviewer.tokens().total() + " tokens";
    }

    private static String rulesOf(Reviewer reviewer) {
        return reviewer.rulesCommit() == null ? "no commit" : reviewer.rulesCommit();
    }

    private String parkOf(Reviewer reviewer) {
        if (!reviewer.isParked()) {
            return "";
        }
        return ", parked on its " + reviewer.limitPark().limit().name() + " until " + moments.minute(reviewer.limitPark().limit().resetsAt());
    }

    private static void pipelineReviewOf(List<PipelineFinding> findings, Table table) {
        table.line("  No-mistakes' review at this head: " + Words.quantity(findings.size(), "finding"));
        findings.forEach(finding -> table.line(INDENT + pipelineFindingOf(finding)));
    }

    private static String pipelineFindingOf(PipelineFinding finding) {
        return finding.severity() + ", " + finding.action() + ": " + finding.place().map(place -> place + " ").orElse("") + finding.description();
    }

    private static void publicationOf(Publication publication, Table table) {
        publication.head().ifPresent(head -> table.line("  Published " + head));
        requestTextOf("Request text composed", publication.composed(), table);
        publication.postedBeside().ifPresent(posted -> requestTextOf("Request text no-mistakes posted", posted, table));
    }

    private static void requestTextOf(String heading, RequestText text, Table table) {
        table.line("  " + heading + ": " + text.title());
        text.description().lines().forEach(line -> table.line(line.isBlank() ? "" : INDENT + line));
    }

    private static String findingOf(KeyedFinding keyed) {
        Finding finding = keyed.finding();
        return keyed.key().number() + ". " + finding.severity().word() + ", " + finding.action().word() + ": "
                + finding.place().map(place -> place + " ").orElse("") + finding.description() + raisedAgainOf(finding) + answerOf(finding);
    }

    private static String raisedAgainOf(Finding finding) {
        return finding.raisedAgainAfter() == null ? "" : " (raised again after " + finding.raisedAgainAfter().text() + " was dismissed)";
    }

    private static String answerOf(Finding finding) {
        return finding.answer() == null ? "" : " - " + finding.answer().words();
    }
}
