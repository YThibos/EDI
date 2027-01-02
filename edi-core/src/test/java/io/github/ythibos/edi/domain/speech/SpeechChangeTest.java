package io.github.ythibos.edi.domain.speech;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class SpeechChangeTest {

    private static final SpeechSettings OFF = new SpeechSettings(false, SpokenKinds.TYPED_ALONE, Delivery.SETTLED);

    @Test
    void changesTheSettingsItNamesAndKeepsTheRest() {
        SpeechChange change = SpeechChange.parse(Optional.of(true), List.of("voice", "bf_isabella", "melody", "2.25", "effect", "0"));

        assertThat(change.appliedTo(OFF)).isEqualTo(new SpeechSettings(true, SpokenKinds.TYPED_ALONE,
                new Delivery(SpeechVoice.BF_ISABELLA, 0.9, 2.25, -2, 0, EffectCharacter.ROOM, LongestSpoken.BY_DEFAULT)));
        assertThat(change.changes(SpeechSetting.MELODY)).isTrue();
        assertThat(change.changes(SpeechSetting.SPEED)).isFalse();
    }

    @Test
    void acceptsEachEndOfEveryRange() {
        SpeechChange lowest = SpeechChange.parse(Optional.empty(), List.of("speed", "0.5", "melody", "0", "pitch", "-6", "effect", "0", "longestSpoken", "100"));
        SpeechChange highest = SpeechChange.parse(Optional.empty(), List.of("speed", "2", "melody", "3", "pitch", "6", "effect", "2", "longestSpoken", "10000"));

        assertThat(lowest.appliedTo(Delivery.SETTLED)).isEqualTo(new Delivery(SpeechVoice.BF_EMMA, 0.5, 0, -6, 0, EffectCharacter.ROOM, new LongestSpoken(100)));
        assertThat(highest.appliedTo(Delivery.SETTLED)).isEqualTo(new Delivery(SpeechVoice.BF_EMMA, 2, 3, 6, 2, EffectCharacter.ROOM, new LongestSpoken(10_000)));
    }

    @Test
    void refusesAValueOutsideItsRangeWithWordsThatNameTheRange() {
        assertThatIllegalArgumentException().isThrownBy(() -> changed("speed", "0.4")).withMessage("Speech's speed runs from 0.5 to 2, not 0.4.");
        assertThatIllegalArgumentException().isThrownBy(() -> changed("melody", "3.5")).withMessage("Speech's melody runs from 0 to 3, not 3.5.");
        assertThatIllegalArgumentException().isThrownBy(() -> changed("pitch", "-7")).withMessage("Speech's pitch in semitones runs from -6 to 6, not -7.");
        assertThatIllegalArgumentException().isThrownBy(() -> changed("effect", "NaN")).withMessage("Speech's effect strength runs from 0 to 2, not NaN.");
        assertThatIllegalArgumentException().isThrownBy(() -> changed("longestSpoken", "50"))
                .withMessage("Speech's longest spoken length runs from 100 to 10000, not 50.");
        assertThatIllegalArgumentException().isThrownBy(() -> changed("longestSpoken", "10001"))
                .withMessage("Speech's longest spoken length runs from 100 to 10000, not 10001.");
        assertThatIllegalArgumentException().isThrownBy(() -> changed("longestSpoken", "600.5"))
                .withMessage("Speech's longest spoken length runs from 100 to 10000 in whole characters, not \"600.5\".");
        assertThatIllegalArgumentException().isThrownBy(() -> changed("speed", "brisk")).withMessage("Speech's speed runs from 0.5 to 2, not \"brisk\".");
        assertThatIllegalArgumentException().isThrownBy(() -> changed("character", "cathedral"))
                .withMessage("The effect's character is even, circuitry, room, not \"cathedral\".");
    }

    @Test
    void refusesAChangeThatNamesNoSettingOrOneTwice() {
        assertThatIllegalArgumentException().isThrownBy(() -> SpeechChange.parse(Optional.empty(), List.of())).withMessage(SpeechChange.HOW_TO_CHANGE);
        assertThatIllegalArgumentException().isThrownBy(() -> SpeechChange.parse(Optional.empty(), List.of("speed"))).withMessage(SpeechChange.HOW_TO_CHANGE);
        assertThatIllegalArgumentException().isThrownBy(() -> SpeechChange.parse(Optional.empty(), List.of("volume", "11")))
                .withMessage("volume is not a speech setting; the settings are voice, speed, melody, pitch, effect, character, longestSpoken.");
        assertThatIllegalArgumentException().isThrownBy(() -> SpeechChange.parse(Optional.empty(), List.of("speed", "1", "speed", "1.1")))
                .withMessage("The change names speed twice; name each setting once.");
    }

    private static Delivery changed(String setting, String value) {
        return SpeechChange.parse(Optional.empty(), List.of(setting, value)).appliedTo(Delivery.SETTLED);
    }
}
