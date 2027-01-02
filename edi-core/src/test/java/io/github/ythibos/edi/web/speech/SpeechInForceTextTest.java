package io.github.ythibos.edi.web.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.speech.SpeechInForce;
import io.github.ythibos.edi.domain.primary.TurnKind;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.EffectCharacter;
import io.github.ythibos.edi.domain.speech.HeardReply;
import io.github.ythibos.edi.domain.speech.Hearing;
import io.github.ythibos.edi.domain.speech.LongestSpoken;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpeechVoice;
import io.github.ythibos.edi.domain.speech.SpokenKinds;
import io.github.ythibos.edi.web.PresenterFixtures;

class SpeechInForceTextTest {

    private static final SpeechSettings TYPED_TURNS = new SpeechSettings(true, SpokenKinds.TYPED_ALONE, Delivery.SETTLED);

    private static final String SETTLED = "Delivery: voice bf_emma, speed 0.9, melody 1.7, pitch -2 semitones, effect 1.5 in the room character, at most 600 characters of a reply.\n";

    private static final String TYPED_ALONE = "what the captain typed.\nNot read aloud: a worker needs the captain, a worker is done, other news,"
            + " the primary's own follow-ups, upkeep.\n";

    private final SpeechInForceText text = new SpeechInForceText(PresenterFixtures.moments());

    @Test
    void saysSpeechIsOffAndHowItWouldSoundWhileItIsOff() {
        assertThat(text.text(inForce(new SpeechSettings(false, SpokenKinds.TYPED_ALONE, Delivery.SETTLED), SpeechState.off(PresenterFixtures.AT))))
                .isEqualTo("Speech: off.\nRead aloud once speech is on: " + TYPED_ALONE + SETTLED);
    }

    @Test
    void namesTheKindsReadAloudAndNotAndTheStateSinceWhenItHolds() {
        SpeechState speaking = new SpeechState(SpeechCondition.SPEAKING, PresenterFixtures.AT, "");
        SpeechState starting = new SpeechState(SpeechCondition.STARTING, PresenterFixtures.AT, "");

        assertThat(text.text(inForce(TYPED_TURNS, speaking)))
                .isEqualTo("Speech: on, while the captain is present; speaking since 2026-10-15 09:30 UTC.\nRead aloud: " + TYPED_ALONE + SETTLED);
        assertThat(text.text(inForce(new SpeechSettings(true, SpokenKinds.EVERY_KIND, Delivery.SETTLED), starting)))
                .isEqualTo("Speech: on, while the captain is present; idle since 2026-10-15 09:30 UTC - the speech program is starting.\n"
                        + "Read aloud: what the captain typed, a worker needs the captain, a worker is done, other news, the primary's own follow-ups, upkeep.\n"
                        + "Not read aloud: nothing.\n" + SETTLED);
    }

    @Test
    void namesTheDeliveryKept() {
        Delivery kept = new Delivery(SpeechVoice.BM_LEWIS, 1.25, 0, 3.5, 0.75, EffectCharacter.EVEN, new LongestSpoken(1200));

        assertThat(text.text(inForce(new SpeechSettings(false, SpokenKinds.TYPED_ALONE, kept), SpeechState.off(PresenterFixtures.AT))))
                .endsWith("Delivery: voice bm_lewis, speed 1.25, melody 0, pitch 3.5 semitones, effect 0.75 in the even character, at most 1200"
                        + " characters of a reply.\n");
    }

    @Test
    void givesAnErrorWithItsCause() {
        SpeechState failed = new SpeechState(SpeechCondition.ERROR, PresenterFixtures.AT,
                "the speech program ended unasked with exit code 3, so it is started again within a minute");

        assertThat(text.text(inForce(TYPED_TURNS, failed))).endsWith("; error since 2026-10-15 09:30 UTC - the speech program ended unasked"
                + " with exit code 3, so it is started again within a minute.\nRead aloud: " + TYPED_ALONE + SETTLED);
    }

    @Test
    void namesWhatBecameOfTheLastReplyToWhatTheCaptainTypedAndOfTheLastOtherReply() {
        SpeechState idle = new SpeechState(SpeechCondition.IDLE, PresenterFixtures.AT, "");
        HeardReply quiet = new HeardReply(PresenterFixtures.AT.plusSeconds(60), TurnKind.TYPED, Hearing.CAPTAIN_QUIET);
        HeardReply upkeep = new HeardReply(PresenterFixtures.AT.plusSeconds(120), TurnKind.UPKEEP, Hearing.KIND_NOT_CHOSEN);

        assertThat(text.text(new SpeechInForce(TYPED_TURNS, idle, Optional.of(quiet), Optional.of(upkeep)))).isEqualTo(
                "Speech: on, while the captain is present; idle since 2026-10-15 09:30 UTC.\nRead aloud: " + TYPED_ALONE
                        + "Last reply to what the captain typed: 2026-10-15 09:31 UTC - not read aloud, the captain was quiet.\n"
                        + "Last other reply: 2026-10-15 09:32 UTC, upkeep - not read aloud, that kind was switched off.\n" + SETTLED);
    }

    @Test
    void namesEveryReasonAReplyIsNotReadAloudAndSaysWhenItWasHandedToSpeech() {
        assertThat(Arrays.stream(Hearing.values()).map(SpeechWords::hearingOf).toList()).containsExactly(
                "handed to speech", "not read aloud, speech was off", "not read aloud, that kind was switched off",
                "not read aloud, the captain was quiet", "not read aloud, the captain was away", "not read aloud, a demo held",
                "not read aloud, the reply had no words to read", "not read aloud, another reply was being read");
    }

    @Test
    void namesNoReplyWhileSpeechIsOff() {
        HeardReply off = new HeardReply(PresenterFixtures.AT, TurnKind.TYPED, Hearing.SPEECH_OFF);

        assertThat(text.text(new SpeechInForce(new SpeechSettings(false, SpokenKinds.TYPED_ALONE, Delivery.SETTLED), SpeechState.off(PresenterFixtures.AT),
                Optional.of(off), Optional.empty()))).isEqualTo("Speech: off.\nRead aloud once speech is on: " + TYPED_ALONE + SETTLED);
    }

    private static SpeechInForce inForce(SpeechSettings settings, SpeechState state) {
        return new SpeechInForce(settings, state, Optional.empty(), Optional.empty());
    }
}
