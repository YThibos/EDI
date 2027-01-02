package io.github.ythibos.edi.behaviour.played;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;

import io.cucumber.java.Before;

public class PlayedScenarios {

    private static final AtomicInteger PLAYED = new AtomicInteger();

    @Before
    public void aScenarioIsPlayed() {
        PLAYED.incrementAndGet();
    }

    public static void startCounting() {
        PLAYED.set(0);
    }

    public static void requireAtLeastOne() {
        assertThat(PLAYED).as("scenarios played; a name that matches no scenario plays none").hasPositiveValue();
    }
}
