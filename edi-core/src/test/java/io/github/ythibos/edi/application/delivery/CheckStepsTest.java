package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep;
import io.github.ythibos.edi.web.console.ConsoleSitrep.StepCheckShown;

@Tag("adapter")
class CheckStepsTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final CallKey.OfAStep FIRST = new CallKey.OfAStep(LAMP, 1);
    private static final CallKey.OfAStep SECOND = new CallKey.OfAStep(LAMP, 2);

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void listTheStepsOfTheMergedLamp() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), WorkerFixtures.queuedShip("hang-bell", "harness", "HRN-4")));
        home.events().record(new StepsAfterLandingListed(LAMP, List.of(new WrittenStep(StepKind.DO, "Read the gateway's health.", List.of()),
                new WrittenStep(StepKind.TEST, "Look at the lamp from the quay.", List.of())), List.of(), List.of()), Actor.CORE, home.clock().now());
    }

    @Test
    void movesAStepThatPassedItsCheckFromTheCaptainsBoxToCheckedForYouWithItsEvidenceAndItsTime() {
        passed(FIRST);

        ConsoleSitrep page = page();

        assertThat(page.mergedDeliveries()).singleElement().satisfies(box -> assertThat(box.steps()).extracting(ConsoleSitrep.Step::number).containsExactly(2));
        assertThat(page.checkedForYouTotal()).isEqualTo(1);
        assertThat(checkedForYou()).singleElement().satisfies(checked -> {
            assertThat(checked.title()).isEqualTo(home.tasks().get(LAMP).intake().title());
            assertThat(checked.projects()).containsExactly("harness");
            assertThat(checked.step().text()).isEqualTo("Read the gateway's health.");
            assertThat(checked.step().check()).isEqualTo(new StepCheckShown("passed", "gateway health", "it runs", null, home.clock().now()));
        });
    }

    @Test
    void countsNothingForADeliveryWhoseStepsAllPassedTheirChecks() {
        passed(FIRST);
        passed(SECOND);

        assertThat(home.fleetSnapshot().snapshot().waiting().count()).isZero();
        assertThat(page().mergedDeliveries()).isEmpty();
        assertThat(checkedForYou()).hasSize(2);
    }

    @Test
    void ticksAStepListedAsAPlainTextBeforeKindsExistedTheSameWay() {
        home.jdbc().sql("insert into event (at, actor, type, task_id, payload) values (:at, 'core', 'StepsAfterLandingListed', 'hang-bell', :payload)")
                .param("at", home.clock().now().toString())
                .param("payload", "{\"steps\":[\"Ring the bell once.\"]}")
                .update();

        passed(new CallKey.OfAStep(new TaskId("hang-bell"), 1));

        assertThat(checkedForYou()).extracting(checked -> checked.step().text()).containsExactly("Ring the bell once.");
        assertThat(home.stepsAfterLanding().openOf(new TaskId("hang-bell"))).isEmpty();
    }

    @Test
    void keepsAStepThatFailedItsCheckOnTheCaptainsListWithTheEvidenceUntilALaterCheckPasses() {
        home.checkSteps().checked(FIRST, "gateway health", "it is down", "failed", Actor.PRIMARY);

        assertThat(stepsInTheBox()).extracting(ConsoleSitrep.Step::done).containsExactly(false, false);
        assertThat(stepsInTheBox().getFirst().check()).isEqualTo(new StepCheckShown("failed", "gateway health", "it is down", null, home.clock().now()));
        assertThat(checkedForYou()).isEmpty();

        passed(FIRST);

        assertThat(checkedForYou()).hasSize(1);
    }

    @Test
    void leavesAStepItCouldNotCheckWithTheCaptainAndGivesTheReason() {
        home.checkSteps().notChecked(SECOND, " The quay is behind his sign-in. ", Actor.PRIMARY);

        assertThat(openNumbers()).containsExactly(1, 2);
        assertThat(stepsInTheBox().get(1).check())
                .isEqualTo(new StepCheckShown("not-checked", null, null, "The quay is behind his sign-in.", home.clock().now()));
        assertThatThrownBy(() -> home.checkSteps().notChecked(SECOND, " ", Actor.PRIMARY))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEP_EVIDENCE))
                .hasMessage("Say why you could not check step:fit-lamp:2, since the captain reads the reason beside it.");
    }

    @Test
    void opensAStepTheCaptainPutsBackAsHisAloneSoOnlyHisTickClosesIt() {
        Instant checkedAt = home.clock().now();
        passed(FIRST);
        home.clock().advance(Duration.ofHours(1));

        home.checkSteps().putBack(FIRST, Actor.CAPTAIN);

        assertThat(openNumbers()).containsExactly(1, 2);
        assertThat(checkedForYou()).isEmpty();
        assertThat(stepsInTheBox().getFirst().check()).isEqualTo(new StepCheckShown("put-back", "gateway health", "it runs", null, checkedAt));
        assertThatThrownBy(() -> passed(FIRST))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEP_EVIDENCE))
                .hasMessage("The captain put step:fit-lamp:1 back on his list after your check, so leave it until he ticks it, or says do it to an ask for his word.");
        assertThatThrownBy(() -> home.checkSteps().notChecked(FIRST, "It is his.", Actor.PRIMARY)).isInstanceOf(Refusal.class);

        home.tickACall().tick(FIRST, Actor.CAPTAIN, "");

        assertThat(openNumbers()).containsExactly(2);
        assertThat(checkedForYou()).isEmpty();
    }

    @Test
    void putsBackOnlyAStepACheckTicked() {
        home.tickACall().tick(SECOND, Actor.CAPTAIN, "");

        assertThatThrownBy(() -> home.checkSteps().putBack(FIRST, Actor.CAPTAIN)).isInstanceOf(Refusal.class)
                .hasMessage("step:fit-lamp:1 was not ticked on a check, so there is nothing to put back.");
        assertThatThrownBy(() -> home.checkSteps().putBack(SECOND, Actor.CAPTAIN)).isInstanceOf(Refusal.class);
        assertThatThrownBy(() -> home.checkSteps().putBack(new CallKey.OfAStep(LAMP, 9), Actor.CAPTAIN))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEPS_AFTER_LANDING))
                .hasMessage("fit-lamp lists no step 9 after its merge.");
    }

    @Test
    void checksOnlyAStepThatIsOpen() {
        passed(FIRST);

        assertThatThrownBy(() -> passed(FIRST)).isInstanceOf(Refusal.class).hasMessage("fit-lamp has no open step 1; its open steps are 2.");
    }

    @Test
    void keepsShowingEveryStepTickedOnACheckTheLatestFirstHoweverLongAgo() {
        passed(FIRST);
        home.clock().advance(Duration.ofDays(10));
        passed(SECOND);
        home.clock().advance(Duration.ofDays(400));

        assertThat(checkedForYou()).extracting(checked -> checked.step().number()).containsExactly(2, 1);
        assertThat(openNumbers()).isEmpty();
    }

    private void passed(CallKey.OfAStep step) {
        home.checkSteps().checked(step, "gateway health", "it runs", "passed", Actor.PRIMARY);
    }

    private List<Integer> openNumbers() {
        return home.stepsAfterLanding().openOf(LAMP).stream().map(StepAfterLanding::number).toList();
    }

    private List<ConsoleSitrep.Step> stepsInTheBox() {
        return page().mergedDeliveries().getFirst().steps();
    }

    private List<ConsoleSitrep.CheckedStep> checkedForYou() {
        return PresenterFixtures.sitrepConsolePresenter().checkedForYou(home.checkedForTheCaptain().latestFirst(), _ -> Map.of());
    }

    private ConsoleSitrep page() {
        Instant now = home.clock().now();
        return PresenterFixtures.sitrepConsolePresenter().present(home.fleetSnapshot().snapshot(), now, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT,
                Presence.presentSince(now), SpeechState.off(now), _ -> Map.of(), _ -> Map.of());
    }
}
