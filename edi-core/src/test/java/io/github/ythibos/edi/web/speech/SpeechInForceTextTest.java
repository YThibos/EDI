package io.github.ythibos.edi.web.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.speech.SpeechInForce;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.EffectCharacter;
import io.github.ythibos.edi.domain.speech.HeardReply;
import io.github.ythibos.edi.domain.speech.Hearing;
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
        assertThat(text.text(inForce(new SpeechSettings(false, SpokenTurns.TYPED_TURNS, Delivery.SETTLED), SpeechState.off(PresenterFixtures.AT))))
                .isEqualTo("Speech: off.\n" + SETTLED);
    }

    @Test
    void namesTheTurnsSpokenAndTheStateSinceWhenItHolds() {
        SpeechState speaking = new SpeechState(SpeechCondition.SPEAKING, PresenterFixtures.AT, "");
        SpeechState starting = new SpeechState(SpeechCondition.STARTING, PresenterFixtures.AT, "");

        assertThat(text.text(inForce(TYPED_TURNS, speaking)))
                .isEqualTo("Speech: on, for the primary's replies to what the captain typed while the captain is present; speaking since 2026-10-15 09:30"
                        + " UTC.\n" + SETTLED);
        assertThat(text.text(inForce(new SpeechSettings(true, SpokenTurns.EVERY_TURN, Delivery.SETTLED), starting)))
                .isEqualTo("Speech: on, for every reply the primary finishes while the captain is present; idle since 2026-10-15 09:30 UTC"
                        + " - the speech program is starting.\n" + SETTLED);
    }

    @Test
    void namesTheDeliveryKept() {
        Delivery kept = new Delivery(SpeechVoice.BM_LEWIS, 1.25, 0, 3.5, 0.75, EffectCharacter.EVEN, new LongestSpoken(1200));

        assertThat(text.text(inForce(new SpeechSettings(false, SpokenTurns.TYPED_TURNS, kept), SpeechState.off(PresenterFixtures.AT))))
                .endsWith("Delivery: voice bm_lewis, speed 1.25, melody 0, pitch 3.5 semitones, effect 0.75 in the even character, at most 1200"
                        + " characters of a reply.\n");
    }

    @Test
    void givesAnErrorWithItsCause() {
        SpeechState failed = new SpeechState(SpeechCondition.ERROR, PresenterFixtures.AT,
                "the speech program ended unasked with exit code 3, so it is started again within a minute");

        assertThat(text.text(inForce(TYPED_TURNS, failed))).endsWith("; error since 2026-10-15 09:30 UTC - the speech program ended unasked"
                + " with exit code 3, so it is started again within a minute.\n" + SETTLED);
    }

    @Test
    void namesWhatBecameOfTheLastReplyToWhatTheCaptainTypedAndOfTheLastOtherReply() {
        SpeechState idle = new SpeechState(SpeechCondition.IDLE, PresenterFixtures.AT, "");
        HeardReply quiet = new HeardReply(PresenterFixtures.AT.plusSeconds(60), Hearing.CAPTAIN_QUIET);
        HeardReply untyped = new HeardReply(PresenterFixtures.AT.plusSeconds(120), Hearing.TURN_NOT_TYPED);

        assertThat(text.text(new SpeechInForce(TYPED_TURNS, idle, Optional.of(quiet), Optional.of(untyped)))).isEqualTo(
                "Speech: on, for the primary's replies to what the captain typed while the captain is present; idle since 2026-10-15 09:30 UTC.\n"
                        + "Last reply to what the captain typed: 2026-10-15 09:31 UTC - not read aloud, the captain was quiet.\n"
                        + "Last other reply: 2026-10-15 09:32 UTC - not read aloud, the turn was not one the captain typed.\n" + SETTLED);
    }

    @Test
    void namesEveryReasonAReplyIsNotReadAloudAndSaysWhenItWasHandedToSpeech() {
        assertThat(Arrays.stream(Hearing.values()).map(SpeechWords::hearingOf).toList()).containsExactly(
                "handed to speech", "not read aloud, speech was off", "not read aloud, the turn was not one the captain typed",
                "not read aloud, the captain was quiet", "not read aloud, the captain was away", "not read aloud, a demo held",
                "not read aloud, the reply had no words to read");
    }

    @Test
    void namesNoReplyWhileSpeechIsOff() {
        HeardReply off = new HeardReply(PresenterFixtures.AT, Hearing.SPEECH_OFF);

        assertThat(text.text(new SpeechInForce(new SpeechSettings(false, SpokenTurns.TYPED_TURNS, Delivery.SETTLED), SpeechState.off(PresenterFixtures.AT),
                Optional.of(off), Optional.empty()))).isEqualTo("Speech: off.\n" + SETTLED);
    }

    private static SpeechInForce inForce(SpeechSettings settings, SpeechState state) {
        return new SpeechInForce(settings, state, Optional.empty(), Optional.empty());
    }
}
