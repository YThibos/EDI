package io.github.ythibos.edi.web.validation;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.validation.TaskValidations;
import io.github.ythibos.edi.application.validation.TaskValidations.Reading;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.KeyedFinding;
import io.github.ythibos.edi.domain.validation.Publication;
import io.github.ythibos.edi.domain.validation.ReviewScope;
import io.github.ythibos.edi.domain.validation.ReviewWait;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ShadowValidation;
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
        Table table = new Table(INDENT).line(validations.task() + ": "
                + Words.quantity(validations.inShadow().size() + validations.validations().size(), "validation"));
        validations.inShadow().forEach(shadow -> shadowOf(shadow, table));
        validations.validations().forEach(reading -> readingOf(reading, table));
        return table.text();
    }

    private static void shadowOf(ShadowValidation shadow, Table table) {
        table.line("").line("Validation " + shadow.id().value() + " at " + shadow.head() + ", in shadow: " + shadow.outcomeInWords());
    }

    private void readingOf(Reading reading, Table table) {
        validationOf(reading, table);
        reading.cutOffBefore().forEach(attempt -> table.line("  " + attemptOf(attempt)));
        reading.reviewer().ifPresent(reviewer -> table.line("  " + reviewerOf(reviewer)));
        reading.endToEnd().ifPresent(session -> table.line("  " + endToEndSessionOf(session)));
        reading.publication().ifPresent(publication -> publicationOf(publication, table));
    }

    private void validationOf(Reading reading, Table table) {
        Validation validation = reading.validation();
        table.line("")
                .line("Validation " + validation.id().value() + " at " + validation.head() + ": " + whereItStands(reading))
                .line("  Against " + validation.target() + " from " + validation.baseCommit() + ", started " + moments.minute(validation.started()));
        validation.stage(StageName.REVIEW).ifPresent(_ -> roundOf(validation, table));
        validation.stages().forEach(stage -> stageOf(reading, stage, table));
    }

    private static String whereItStands(Reading reading) {
        return reading.reviewWait().map(ReviewWait::kind)
                .filter(reading.validation()::hasOnlyTheStageOf)
                .map(kind -> "waiting for its " + kind.work())
                .orElse(reading.validation().outcome().words());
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

    private void stageOf(Reading reading, ValidationStage stage, Table table) {
        Validation validation = reading.validation();
        boolean stillRunning = isStillRunning(validation, stage);
        table.line("  " + stage.name().word() + ": " + reading.reviewWait().filter(wait -> wait.kind().stage() == stage.name())
                .map(this::waitOf).orElseGet(() -> stateOf(stage, stillRunning)));
        stage.evidence().forEach(evidence -> table.row(evidence.command().check().words(), evidence.command().commandLine(),
                stateOf(evidence, stillRunning), evidence.durationInWords(), evidence.log()));
        stage.keyedFindingsOf(validation.id()).forEach(keyed -> table.line(INDENT + findingOf(keyed)));
    }

    private String waitOf(ReviewWait wait) {
        return "waiting for its " + wait.kind().work() + " since " + moments.minute(wait.since()) + ", " + whatItWaitsBehind(wait);
    }

    private static String whatItWaitsBehind(ReviewWait wait) {
        if (!wait.ahead().isEmpty()) {
            return "behind " + Words.listed(wait.ahead().stream().map(ahead -> ahead.id() + " of " + ahead.task()).toList());
        }
        return wait.heldByAUsageLimit() ? "until the usage limit a worker stands on resets" : "next in turn";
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

    private String attemptOf(Reviewer attempt) {
        return attempt.kind().runsTheChange() ? endToEndSessionOf(attempt) : reviewerOf(attempt);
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
        if (reviewer.wasCutOff()) {
            return "cut off, as " + reviewer.cutOff().reason() + ", " + reviewer.tokens().total() + " tokens";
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

    private static void publicationOf(Publication publication, Table table) {
        publication.head().ifPresent(head -> table.line("  Published " + head));
        requestTextOf("Request text composed", publication.composed(), table);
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
