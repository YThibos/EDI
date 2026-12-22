package io.github.ythibos.edi.web.console;

import java.time.Instant;
import java.util.List;

public record ConsoleFleet(Instant generated, String zone, List<Tile> workers, PrimaryShown primary, UsageShown usage) {

    public ConsoleFleet {
        workers = List.copyOf(workers);
    }

    public record Tile(String worker, String task, String key, String title, StateShown state, String model, String effort, ContextShown context,
            List<String> lastLines) {

        public Tile {
            lastLines = List.copyOf(lastLines);
        }
    }

    public record StateShown(String word, String relation, Instant at, String why) {

        public static final String SINCE = "since";
        public static final String UNTIL = "until";
        public static final String AT = "at";

        static StateShown since(String word, Instant at) {
            return new StateShown(word, SINCE, at, null);
        }

        static StateShown until(String word, Instant at) {
            return at == null ? timeless(word, null) : new StateShown(word, UNTIL, at, null);
        }

        static StateShown at(String word, Instant at) {
            return new StateShown(word, AT, at, null);
        }

        static StateShown timeless(String word, String why) {
            return new StateShown(word, null, null, why);
        }

        StateShown because(String reason) {
            return new StateShown(word, relation, at, reason);
        }
    }

    public record ContextShown(int percentage, boolean high) {
    }

    public record PrimaryShown(boolean live, String ediWait, Instant waitingSince, int tasksInFlight, boolean waitMissing) {
    }

    public record UsageShown(Instant readAt, boolean outdated, Meter fiveHour, Meter weekly) {
    }

    public record Meter(int usedPercentage, Instant resetsAt, boolean ended) {
    }
}
