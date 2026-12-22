package io.github.ythibos.edi.domain.delivery;

import java.util.Optional;

public interface RunOfRecord {

    boolean isRunning();

    boolean isUnderWay();

    boolean stillChanges(Delivery request);

    String whatStillChanges(Delivery request);

    default Optional<String> whatHoldsTheReview(Delivery request) {
        return stillChanges(request) ? Optional.of(whatStillChanges(request)) : Optional.empty();
    }

    Optional<String> whatHoldsTheDone();

    Optional<String> stepAtWork();

    Optional<String> activityInTheSitrep();

    String headingInTheHandover();

    String inTheHandover();

    String inTheTaskDetail();

    String inTheWorkerDetail();
}
