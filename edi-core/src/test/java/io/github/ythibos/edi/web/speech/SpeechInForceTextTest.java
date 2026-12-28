package io.github.ythibos.edi.web.speech;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.speech.SpeechInForce;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpokenTurns;
import io.github.ythibos.edi.web.PresenterFixtures;

class SpeechInForceTextTest {

    private static final SpeechSettings TYPED_TURNS = new SpeechSettings(true, SpokenTurns.TYPED_TURNS);

    private final SpeechInForceText text = new SpeechInForceText(PresenterFixtures.moments());

    @Test
    void saysSpeechIsOffAndNothingMoreWhileItIsOff() {
        assertThat(text.text(new SpeechInForce(new SpeechSettings(false, SpokenTurns.TYPED_TURNS), SpeechState.off(PresenterFixtures.AT))))
                .isEqualTo("Speech: off.\n");
    }

    @Test
    void namesTheTurnsSpokenAndTheStateSinceWhenItHolds() {
        SpeechState speaking = new SpeechState(SpeechCondition.SPEAKING, PresenterFixtures.AT, "");
        SpeechState starting = new SpeechState(SpeechCondition.STARTING, PresenterFixtures.AT, "");

        assertThat(text.text(new SpeechInForce(TYPED_TURNS, speaking)))
                .isEqualTo("Speech: on, for the primary's replies to what the captain typed while the captain is present; speaking since 2026-10-15 09:30"
                        + " UTC.\n");
        assertThat(text.text(new SpeechInForce(new SpeechSettings(true, SpokenTurns.EVERY_TURN), starting)))
                .isEqualTo("Speech: on, for every reply the primary finishes while the captain is present; idle since 2026-10-15 09:30 UTC"
                        + " - the speech program is starting.\n");
    }

    @Test
    void givesAnErrorWithItsCause() {
        SpeechState failed = new SpeechState(SpeechCondition.ERROR, PresenterFixtures.AT,
                "the speech program ended unasked with exit code 3, so it is started again within a minute");

        assertThat(text.text(new SpeechInForce(TYPED_TURNS, failed))).endsWith("; error since 2026-10-15 09:30 UTC - the speech program ended unasked"
                + " with exit code 3, so it is started again within a minute.\n");
    }
}
