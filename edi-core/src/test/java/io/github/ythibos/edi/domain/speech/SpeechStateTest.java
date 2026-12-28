package io.github.ythibos.edi.domain.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class SpeechStateTest {

    private static final Instant SWITCHED_ON = Instant.parse("2026-12-28T09:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-28T09:05:00Z");

    @Test
    void keepsTheTimeItEnteredAConditionWhileItStaysThere() {
        SpeechState speaking = SpeechState.off(SWITCHED_ON).becoming(SpeechCondition.SPEAKING, "", SWITCHED_ON);

        assertThat(speaking.becoming(SpeechCondition.SPEAKING, "", LATER)).isSameAs(speaking);
    }

    @Test
    void takesTheTimeOfANewConditionOrOfNewWords() {
        SpeechState failing = SpeechState.off(SWITCHED_ON).becoming(SpeechCondition.ERROR, "the program ended", SWITCHED_ON);

        assertThat(failing.becoming(SpeechCondition.ERROR, "the program ended again", LATER))
                .isEqualTo(new SpeechState(SpeechCondition.ERROR, LATER, "the program ended again"));
        assertThat(failing.becoming(SpeechCondition.IDLE, "", LATER)).isEqualTo(new SpeechState(SpeechCondition.IDLE, LATER, ""));
    }
}
