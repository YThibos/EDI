package io.github.ythibos.edi.web.text;

import java.time.Duration;
import java.time.Instant;

import io.github.ythibos.edi.application.fleet.WaitsOn;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskKind;

public final class BoardWords {

    public static final String NEEDS_YOUR_DECISION = "Needs your decision";
    public static final String AT_WORK = "At work";
    public static final String WAITING_ON_OTHERS = "Waiting on others";
    public static final String STANDING_STILL = "Standing still";
    public static final String CHARTED_NEXT = "Charted next";
    public static final String RESEARCH_DONE = "Research done";
    public static final String RESEARCH_NEXT_STEP = "promote its plan, or retire it";
    public static final String RESEARCH_WAITING_FOR_YOUR_ANSWERS = "Research waiting for your answers";
    public static final String STALE = "stale";

    private static final String RESEARCH_DELIVERED = "research delivered";
    private static final String LANDED = "landed";
    private static final long HOURS_IN_A_DAY = 24;
    private static final long HOURS_IN_TWO_DAYS = 2 * HOURS_IN_A_DAY;

    private BoardWords() {
    }

    public static String who(WaitsOn waitsOn) {
        return switch (waitsOn.party()) {
            case CAPTAIN -> "you";
            case WORKER -> "a worker";
            case OUTSIDE -> waitsOn.name();
            case NOBODY -> "nobody";
        };
    }

    public static String waitsOn(WaitsOn waitsOn, Instant now) {
        String waiting = "waits on " + who(waitsOn) + " for " + forHowLong(Duration.between(waitsOn.since(), now));
        return waitsOn.isStaleAt(now) ? waiting + ", " + STALE : waiting;
    }

    public static String outcomeOf(Task landed) {
        return landed.intake().kind() == TaskKind.SCOUT ? RESEARCH_DELIVERED : LANDED;
    }

    private static String forHowLong(Duration waited) {
        long hours = Math.max(0, waited.toHours());
        if (hours == 0) {
            return "under an hour";
        }
        return hours < HOURS_IN_TWO_DAYS ? Words.quantity((int) hours, "hour") : Words.quantity((int) (hours / HOURS_IN_A_DAY), "day");
    }
}
