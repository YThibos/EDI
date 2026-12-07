package io.github.ythibos.edi.domain.delivery;

public interface RunOfRecord {

    boolean isRunning();

    boolean isAtWork();

    boolean stillChanges(Delivery request);

    String whatStillChanges(Delivery request);
}
