package io.github.ythibos.edi.application.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.branch.BranchKind;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.dispatch.ItemReading;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskSize;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ItemReadBeforeItsShipTest {

    private static final TaskId HORN = new TaskId("fit-horn");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void openAHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @Test
    void refusesAShipOfTheEdiProjectUntilItsItemIsReadAndNamesTheCommand() {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-horn", "EDI", "EDI-9")));

        assertThatThrownBy(() -> dispatch("fit-horn")).isInstanceOfSatisfying(Refusal.class, refused -> assertThat(refused.rule()).isEqualTo(Rule.ITEM_READ))
                .hasMessage("fit-horn comes from an item that no reading for open points is recorded of; read it, put at most 5 questions to the captain in"
                        + " one round, record the reading with edi task questions fit-horn --none, or with --asked and the numbers of the answered"
                        + " decisions, and dispatch it again.");
        assertThat(home.runtime().launches()).isEmpty();
        assertThat(home.dispatches().of(HORN)).isEmpty();

        home.itemReadOf(HORN);

        assertThat(dispatch("fit-horn").launched().branch()).hasToString("feature/EDI-9");
    }

    @Test
    void dispatchesAShipOnceTheRoundItsReadingAskedIsAnsweredAndRecorded() {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-horn", "EDI", "EDI-9")));
        DecisionNumber question = home.raiseDecision().raise(new TaskReference.ById(HORN), Cards.card("How loud is the horn?"), Actor.PRIMARY);
        assertThatThrownBy(() -> dispatch("fit-horn")).isInstanceOf(Refusal.class).hasMessageContaining("is held");
        home.answerDecision().answer(new TaskReference.ByDecision(question), new GivenAnswer("A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);
        assertThatThrownBy(() -> dispatch("fit-horn")).isInstanceOf(Refusal.class).hasMessageContaining("edi task questions fit-horn");

        home.recordItemReading().record(new TaskReference.ById(HORN), new ItemReading(List.of(question)), Actor.PRIMARY);

        assertThat(dispatch("fit-horn").wasDeferred()).isFalse();
    }

    @Test
    void refusesAShipOfAnotherProjectOnlyWhenItCarriesASize() {
        home.storing(List.of(WorkerFixtures.sizedShip("paint-pier", "harness", "HRN-3", TaskSize.S), WorkerFixtures.queuedShip("mend-pier", "harness", "HRN-4")));

        assertThatThrownBy(() -> dispatch("paint-pier")).isInstanceOf(Refusal.class).hasMessageContaining("edi task questions paint-pier");
        assertThat(dispatch("mend-pier").wasDeferred()).isFalse();
    }

    @Test
    void owesNoReadingForAVerySmallItemAMechanicalOneOrAScout() {
        Task large = WorkerFixtures.sizedShip("fit-horn", "EDI", "EDI-9", TaskSize.L);
        Task verySmall = WorkerFixtures.sizedShip("oil-horn", "EDI", "EDI-10", TaskSize.XS);
        Task scout = WorkerFixtures.queued("map-caves", TaskKind.SCOUT, "EDI", "EDI-11");

        assertThat(ItemReading.isOwedBefore(CategoryId.IMPLEMENTATION, large.intake())).isTrue();
        assertThat(ItemReading.isOwedBefore(CategoryId.MECHANICAL, large.intake())).isFalse();
        assertThat(ItemReading.isOwedBefore(CategoryId.IMPLEMENTATION, verySmall.intake())).isFalse();
        assertThat(ItemReading.isOwedBefore(CategoryId.RESEARCH, scout.intake())).isFalse();
    }

    @Test
    void neverRefusesAShipDispatchedBeforeTheReadingWasAsked() {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-horn", "EDI", "EDI-9")));
        home.dispatches().save(Dispatch.requested(HORN, CategoryId.IMPLEMENTATION, BranchName.forWork(BranchKind.FEATURE, WorkKey.parse("EDI-9")), "",
                null, null, TestHome.START));

        assertThat(dispatch("fit-horn").wasDeferred()).isFalse();
    }

    @Test
    void showsTheBriefOfAShipWhoseItemIsNotReadYet() {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-horn", "EDI", "EDI-9")));

        assertThat(home.dispatchTask().previewBrief(new TaskReference.ById(HORN), implementation(), CallingSession.UNNAMED)).contains("# Brief: fit-horn");
    }

    private DispatchOutcome dispatch(String task) {
        return home.dispatchTask().dispatch(TaskReference.parse(task), implementation(), CallingSession.UNNAMED, Actor.PRIMARY);
    }

    private static DispatchRequest implementation() {
        return new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), null);
    }
}
