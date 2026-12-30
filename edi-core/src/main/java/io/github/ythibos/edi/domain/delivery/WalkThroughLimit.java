package io.github.ythibos.edi.domain.delivery;

public record WalkThroughLimit(int stops) {

    public static final WalkThroughLimit STANDARD = new WalkThroughLimit(10);

    public WalkThroughLimit {
        if (stops < 1) {
            throw new IllegalArgumentException("walkThrough.mostStops is " + stops + ", while a ticket's walk-through holds one stop or more.");
        }
    }
}
