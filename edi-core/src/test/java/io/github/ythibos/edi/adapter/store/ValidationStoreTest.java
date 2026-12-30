package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.FindingSeverity;
import io.github.ythibos.edi.domain.validation.Publication;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.validation.ReviewScope;
import io.github.ythibos.edi.domain.validation.ValidationRole;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.validation.VerifyCheck;
import io.github.ythibos.edi.domain.validation.VerifyCommand;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

class ValidationStoreTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final CommandEvidence QUICK_CHECKS =
            CommandEvidence.planned(new VerifyCommand(VerifyCheck.QUICK_CHECKS, "./mvnw -B -ntp test -Pfast"), "/logs/1/quick-checks.log");
    private static final CommandEvidence PUBLISH_CHECK =
            CommandEvidence.planned(new VerifyCommand(VerifyCheck.PUBLISH_CHECK, "edi publish-check --range 1111..2222"), "/logs/1/publish-check.log");

    @TempDir
    private Path directory;

    private TestHome home;
    private ValidationStore validations;

    @BeforeEach
    void storeATask() throws IOException {
        home = TestHome.in(directory);
        home.storing(List.of(WorkerFixtures.queuedShip(LAMP.value(), "harness", "HRN-3")));
        validations = home.validations();
    }

    @Test
    void keepsAValidationWithItsStagesEvidenceAndFindings() {
        Validation started = started(new ValidationId(1), "2222", ValidationRole.SHADOW);
        Validation concluded = started.withStage(new ValidationStage(StageName.VERIFY, StageState.FAILED,
                List.of(QUICK_CHECKS.startedAt(TestHome.START).exitedWith(1, TestHome.START.plusSeconds(190)), PUBLISH_CHECK.startedAt(TestHome.START)),
                List.of(Finding.raised(FindingSeverity.ERROR, null, null, "the quick checks exited 1", FindingAction.FIX),
                        Finding.raised(FindingSeverity.WARNING, "src/Lamp.java", 12, "A long method.", FindingAction.NOTE))))
                .afterAStageFinished();

        home.inOneTransaction(() -> {
            validations.save(started);
            validations.save(concluded);
        });

        Validation kept = home.transaction().execute(_ -> validations.get(new ValidationId(1)));
        assertThat(kept).isEqualTo(concluded);
    }

    @Test
    void keepsThatAValidationsVerifyEndsWithItsEndToEndSession() {
        Validation started = started(new ValidationId(1), "2222", ValidationRole.RECORD)
                .withStage(ValidationStage.verifying(List.of(QUICK_CHECKS.startedAt(TestHome.START).exitedWith(0, TestHome.START)), true));

        home.inOneTransaction(() -> validations.save(started));

        Validation kept = home.transaction().execute(_ -> validations.get(started.id()));
        assertThat(kept).isEqualTo(started);
        assertThat(kept.verify().awaitsItsEndToEndSession()).isTrue();
    }

    @Test
    void numbersTheValidationsAndFindsTheLatestAndTheRunningOnes() {
        home.inOneTransaction(() -> {
            validations.save(started(validations.nextId(), "2222", ValidationRole.SHADOW).superseded());
            validations.save(started(validations.nextId(), "3333", ValidationRole.SHADOW));
        });

        Optional<Validation> latest = home.transaction().execute(_ -> validations.latestOf(LAMP));
        List<Validation> every = home.transaction().execute(_ -> validations.of(LAMP));
        List<ValidationId> running = home.transaction().execute(_ -> validations.verifying());
        assertThat(latest).map(Validation::head).contains("3333");
        assertThat(every).extracting(Validation::outcome).containsExactly(ValidationOutcome.SUPERSEDED, ValidationOutcome.RUNNING);
        assertThat(running).containsExactly(new ValidationId(2));
    }

    @Test
    void keepsWhatAValidationPublishedAndGivesTheTaskThePublishedHeadOnlyOfItsLatestPassedValidationOfRecord() {
        RequestText composed = new RequestText("HRN-3 Fit the lamp", "## Verification\n\nVerify ran these checks on 2222:");
        RequestText posted = new RequestText("HRN-3 Fit the lamp", "No-mistakes wrote this.");
        Validation passed = started(new ValidationId(1), "2222", ValidationRole.RECORD).withStage(ValidationStage.verifying(List.of(), false).finished())
                .afterAStageFinished().withStage(ValidationStage.publishing().published()).afterAStageFinished();
        home.inOneTransaction(() -> {
            validations.save(passed);
            validations.savePublication(passed.id(), Publication.composed(composed, Optional.of("release::patch")).besideThePosted(Optional.of(posted)).pushedAt("2222"));
        });

        Optional<Publication> kept = home.transaction().execute(_ -> validations.publicationOf(passed.id()));
        Optional<String> delivered = home.transaction().execute(_ -> validations.publishedHeadOf(LAMP));
        assertThat(kept).contains(new Publication(composed, "2222", posted, Optional.of("release::patch")));
        assertThat(delivered).contains("2222");

        home.inOneTransaction(() -> validations.save(started(validations.nextId(), "3333", ValidationRole.RECORD)));

        Optional<String> deliveredOnceANewerValidationRuns = home.transaction().execute(_ -> validations.publishedHeadOf(LAMP));
        assertThat(deliveredOnceANewerValidationRuns).isEmpty();
    }

    private static Validation started(ValidationId id, String head, ValidationRole role) {
        return new Validation(id, LAMP, head, new BaseBranch("main"), "1111", new PipelineIntent("## Captain's intent\n\nFit the lamp."),
                role, true, Validation.FIRST_ROUND, ReviewScope.WHOLE_CHANGE, List.of(ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK), false)), ValidationOutcome.RUNNING,
                TestHome.START);
    }
}
