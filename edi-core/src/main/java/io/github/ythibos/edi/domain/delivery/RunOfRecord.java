package io.github.ythibos.edi.domain.delivery;

import java.util.Optional;

public interface RunOfRecord {

    boolean isRunning();

    boolean isAtWork();

    boolean stillChanges(Delivery request);

    String whatStillChanges(Delivery request);

    Optional<String> whatHoldsTheDone();

    Optional<String> stepAtWork();

    Optional<String> activityInTheSitrep();

    String inTheHandover();

    String inTheTaskDetail();

    String inTheWorkerDetail();
}
