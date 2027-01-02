package io.github.ythibos.edi.domain.delivery;

public sealed interface FactReading {

    record Met(String shownBy) implements FactReading {
    }

    record NotYet() implements FactReading {
    }

    record Unreadable(String because) implements FactReading {
    }
}
