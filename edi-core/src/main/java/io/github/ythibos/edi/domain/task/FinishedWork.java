package io.github.ythibos.edi.domain.task;

import java.util.Optional;

import io.github.ythibos.edi.domain.project.DeliveryMode;

public record FinishedWork(TaskKind kind, TaskStage stage, DeliveryMode delivery, boolean reportFiled, boolean promoted, boolean promotionAuthorised,
        boolean somethingOpen, boolean deliveryConfirmed) {

    public Optional<ReasonToRetire> reasonToRetire() {
        if (stage != TaskStage.DELIVERED || somethingOpen) {
            return Optional.empty();
        }
        return switch (kind) {
            case SCOUT -> reasonToRetireAScout();
            case SHIP -> reasonToRetireAShip();
            case CAPTAIN -> Optional.empty();
        };
    }

    private Optional<ReasonToRetire> reasonToRetireAScout() {
        if (!reportFiled) {
            return Optional.empty();
        }
        if (promoted) {
            return Optional.of(ReasonToRetire.because("its report is filed and the scout was promoted to a ship"));
        }
        return promotionAuthorised
                ? Optional.of(ReasonToRetire.owingItsPromotion("its report is filed and the captain's answer authorised its promotion"))
                : Optional.empty();
    }

    private Optional<ReasonToRetire> reasonToRetireAShip() {
        return switch (delivery) {
            case DRAFT_REVIEW -> Optional.empty();
            case LOCAL_BRANCH -> deliveryConfirmed ? Optional.of(ReasonToRetire.because("its branch is delivered to the captain's checkout")) : Optional.empty();
            case LOCAL_APPLY -> deliveryConfirmed ? Optional.of(ReasonToRetire.because("its change is applied to the captain's checkout")) : Optional.empty();
            case REPORT -> Optional.of(ReasonToRetire.because("its report delivery is accepted"));
        };
    }
}
