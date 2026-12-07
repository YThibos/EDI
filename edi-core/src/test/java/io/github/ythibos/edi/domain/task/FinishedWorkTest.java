package io.github.ythibos.edi.domain.task;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.project.DeliveryMode;

class FinishedWorkTest {

    @Test
    void retiresAPromotedScoutWithItsReport() {
        assertThat(scout(true, true, false, false).reasonToRetire()).contains(new ReasonToRetire("its report is filed and the scout was promoted to a ship", false));
    }

    @Test
    void retiresAScoutWhoseAnswerAuthorisedItsPromotionWithThatPromotionOwed() {
        assertThat(scout(true, false, true, false).reasonToRetire())
                .contains(new ReasonToRetire("its report is filed and the captain's answer authorised its promotion", true));
    }

    @Test
    void keepsAScoutWithAnOpenDecisionOrBoardQuestion() {
        assertThat(scout(true, true, true, true).reasonToRetire()).isEmpty();
    }

    @Test
    void keepsAnUnpromotedScoutThatRaisedNoDecision() {
        assertThat(scout(true, false, false, false).reasonToRetire()).isEmpty();
    }

    @Test
    void keepsAScoutWithoutItsReport() {
        assertThat(scout(false, true, true, false).reasonToRetire()).isEmpty();
    }

    @Test
    void retiresNothingThatIsNotDelivered() {
        assertThat(new FinishedWork(TaskKind.SCOUT, TaskStage.CHANGING, DeliveryMode.DRAFT_REVIEW, true, true, true, false, false).reasonToRetire()).isEmpty();
    }

    @Test
    void retiresAShipDeliveredToTheCaptainOnceTheDeliveryIsConfirmed() {
        assertThat(ship(DeliveryMode.LOCAL_BRANCH, true).reasonToRetire()).contains(new ReasonToRetire("its branch is delivered to the captain's checkout", false));
        assertThat(ship(DeliveryMode.LOCAL_APPLY, true).reasonToRetire()).contains(new ReasonToRetire("its change is applied to the captain's checkout", false));
        assertThat(ship(DeliveryMode.REPORT, false).reasonToRetire()).contains(new ReasonToRetire("its report delivery is accepted", false));
    }

    @Test
    void keepsAShipWhoseDeliveryIsNotConfirmed() {
        assertThat(ship(DeliveryMode.LOCAL_BRANCH, false).reasonToRetire()).isEmpty();
        assertThat(ship(DeliveryMode.LOCAL_APPLY, false).reasonToRetire()).isEmpty();
    }

    @Test
    void leavesAShipOnADraftToTheFollowOfItsMerge() {
        assertThat(ship(DeliveryMode.DRAFT_REVIEW, true).reasonToRetire()).isEmpty();
    }

    private static FinishedWork scout(boolean reportFiled, boolean promoted, boolean answered, boolean somethingOpen) {
        return new FinishedWork(TaskKind.SCOUT, TaskStage.DELIVERED, DeliveryMode.DRAFT_REVIEW, reportFiled, promoted, answered, somethingOpen, false);
    }

    private static FinishedWork ship(DeliveryMode delivery, boolean confirmed) {
        return new FinishedWork(TaskKind.SHIP, TaskStage.DELIVERED, delivery, false, false, false, false, confirmed);
    }
}
