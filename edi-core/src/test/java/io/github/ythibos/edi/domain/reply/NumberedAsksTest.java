package io.github.ythibos.edi.domain.reply;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.authority.TypedMessage;

class NumberedAsksTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "1. How is the lamp?\n2. Paint the wall.\n3. Who keeps the bell?",
            "Three things:\n  1) How is the lamp?\n  2) Paint the wall.\n  3) Who keeps the bell?",
            "1. how is the lamp 2. paint the wall 3. who keeps the bell",
            "2. Paint the wall.\n3. Who keeps the bell?\n5. Fit the horn."})
    void needsHeadingsForThreeAsksTheCaptainNumbered(String message) {
        assertThat(asksIn(message)).isEqualTo(new NumberedAsks(3));
        assertThat(asksIn(message).needHeadings()).isTrue();
    }

    @Test
    void countsTheAsksAfterANumberTheCaptainSkipped() {
        assertThat(asksIn("1. How is the lamp?\n2. Paint the wall.\n4. Ring the bell.\n5. Fit the horn.")).isEqualTo(new NumberedAsks(4));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "How is the lamp?",
            "1. How is the lamp?\n2. Paint the wall.",
            "Compare 1.2.3 with 2.0 and 3.5, and look at step 3. first.",
            "2. paint the wall 3. who keeps the bell 5. fit the horn",
            "The lamp, the wall and the bell."})
    void needsNoHeadingsForFewerNumberedAsks(String message) {
        assertThat(asksIn(message).needHeadings()).isFalse();
    }

    @Test
    void needsNoHeadingsForThreeAsksNumberedOutOfOrder() {
        assertThat(asksIn("3. Ring the bell.\n1. How is the lamp?\n2. Paint the wall.").needHeadings()).isFalse();
    }

    @Test
    void leavesOutTheNumbersOfPastedText() {
        assertThat(asksIn("""
                Is this list right?
                <pasted_content id="a1">
                1. Light the lamp.
                2. Paint the wall.
                3. Ring the bell.
                </pasted_content id="a1">""")).isEqualTo(new NumberedAsks(0));
    }

    private static NumberedAsks asksIn(String message) {
        return NumberedAsks.in(new TypedMessage(UUID.randomUUID(), 1, message, Instant.EPOCH));
    }
}
