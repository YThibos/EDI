package io.github.ythibos.edi.web.speech;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.speech.SpeechInForce;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.EffectCharacter;
import io.github.ythibos.edi.domain.speech.LongestSpoken;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpeechVoice;
import io.github.ythibos.edi.domain.speech.SpokenTurns;
import io.github.ythibos.edi.web.PresenterFixtures;

class SpeechInForceTextTest {

    private static final SpeechSettings TYPED_TURNS = new SpeechSettings(true, SpokenTurns.TYPED_TURNS, Delivery.SETTLED);

    private static final String SETTLED = "Delivery: voice bf_emma, speed 0.9, melody 1.7, pitch -2 semitones, effect 1.5 in the room character, at most 600 characters of a reply.\n";

    private final SpeechInForceText text = new SpeechInForceText(PresenterFixtures.moments());

    @Test
    void saysSpeechIsOffAndHowItWouldSoundWhileItIsOff() {
        assertThat(text.text(new SpeechInForce(new SpeechSettings(false, SpokenTurns.TYPED_TURNS, Delivery.SETTLED), SpeechState.off(PresenterFixtures.AT))))
                .isEqualTo("Speech: off.\n" + SETTLED);
    }

    @Test
    void namesTheTurnsSpokenAndTheStateSinceWhenItHolds() {
        SpeechState speaking = new SpeechState(SpeechCondition.SPEAKING, PresenterFixtures.AT, "");
        SpeechState starting = new SpeechState(SpeechCondition.STARTING, PresenterFixtures.AT, "");

        assertThat(text.text(new SpeechInForce(TYPED_TURNS, speaking)))
                .isEqualTo("Speech: on, for the primary's replies to what the captain typed while the captain is present; speaking since 2026-10-15 09:30"
                        + " UTC.\n" + SETTLED);
        assertThat(text.text(new SpeechInForce(new SpeechSettings(true, SpokenTurns.EVERY_TURN, Delivery.SETTLED), starting)))
                .isEqualTo("Speech: on, for every reply the primary finishes while the captain is present; idle since 2026-10-15 09:30 UTC"
                        + " - the speech program is starting.\n" + SETTLED);
    }

    @Test
    void namesTheDeliveryKept() {
        Delivery kept = new Delivery(SpeechVoice.BM_LEWIS, 1.25, 0, 3.5, 0.75, EffectCharacter.EVEN, new LongestSpoken(1200));

        assertThat(text.text(new SpeechInForce(new SpeechSettings(false, SpokenTurns.TYPED_TURNS, kept), SpeechState.off(PresenterFixtures.AT))))
                .endsWith("Delivery: voice bm_lewis, speed 1.25, melody 0, pitch 3.5 semitones, effect 0.75 in the even character, at most 1200"
                        + " characters of a reply.\n");
    }

    @Test
    void givesAnErrorWithItsCause() {
        SpeechState failed = new SpeechState(SpeechCondition.ERROR, PresenterFixtures.AT,
                "the speech program ended unasked with exit code 3, so it is started again within a minute");

        assertThat(text.text(new SpeechInForce(TYPED_TURNS, failed))).endsWith("; error since 2026-10-15 09:30 UTC - the speech program ended unasked"
                + " with exit code 3, so it is started again within a minute.\n" + SETTLED);
    }
}
