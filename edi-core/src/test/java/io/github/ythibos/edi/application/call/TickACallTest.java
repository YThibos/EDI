package io.github.ythibos.edi.application.call;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.TestHome;

@Tag("adapter")
class TickACallTest {

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void openTheHome() throws IOException {
        home = TestHome.in(directory).registering(Intakes.REGISTRY);
    }

    @Test
    void refusesToTickAStepOfATaskWithNoStepWaitingOnTheCaptain() {
        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("step:fit-lamp:1"), Actor.CAPTAIN, "")).isInstanceOf(Refusal.class)
                .satisfies(refused -> assertThat(((Refusal) refused).rule()).isEqualTo(Rule.STEPS_AFTER_LANDING))
                .hasMessageContaining("fit-lamp has no step after the merge waiting on the captain");
    }

    @Test
    void refusesToTickTheStepsOfATaskWithNoStepWaitingOnTheCaptain() {
        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.CAPTAIN, "")).isInstanceOf(Refusal.class)
                .satisfies(refused -> assertThat(((Refusal) refused).rule()).isEqualTo(Rule.STEPS_AFTER_LANDING));
    }

    @Test
    void refusesToTickATicketWithNoStepWaitingOnTheCaptain() {
        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("ticket:HRN-40"), Actor.CAPTAIN, "")).isInstanceOf(Refusal.class)
                .satisfies(refused -> assertThat(((Refusal) refused).rule()).isEqualTo(Rule.STEPS_AFTER_LANDING));
    }
}
