package io.github.ythibos.edi.domain.task;

import java.util.Optional;

import io.github.ythibos.edi.domain.project.DeliveryMode;

public record FinishedWork(TaskKind kind, TaskStage stage, DeliveryMode delivery, boolean reportFiled, boolean promoted, boolean promotionAuthorised,
        boolean somethingOpen, boolean deliveryConfirmed) {

    private static final String PROMOTION_AUTHORISED = "its report is filed and the captain's answer authorised its promotion";

    public static boolean leavesItsPromotionOwed(String reasonToRetire) {
        return PROMOTION_AUTHORISED.equals(reasonToRetire);
    }

    public Optional<String> reasonToRetire() {
        if (stage != TaskStage.DELIVERED || somethingOpen) {
            return Optional.empty();
        }
        return switch (kind) {
            case SCOUT -> reasonToRetireAScout();
            case SHIP -> reasonToRetireAShip();
            case CAPTAIN -> Optional.empty();
        };
    }

    private Optional<String> reasonToRetireAScout() {
        if (!reportFiled) {
            return Optional.empty();
        }
        if (promoted) {
            return Optional.of("its report is filed and the scout was promoted to a ship");
        }
        return promotionAuthorised ? Optional.of(PROMOTION_AUTHORISED) : Optional.empty();
    }

    private Optional<String> reasonToRetireAShip() {
        return switch (delivery) {
            case DRAFT_REVIEW -> Optional.empty();
            case LOCAL_BRANCH -> deliveryConfirmed ? Optional.of("its branch is delivered to the captain's checkout") : Optional.empty();
            case LOCAL_APPLY -> deliveryConfirmed ? Optional.of("its change is applied to the captain's checkout") : Optional.empty();
            case REPORT -> Optional.of("its report delivery is accepted");
        };
    }
}
