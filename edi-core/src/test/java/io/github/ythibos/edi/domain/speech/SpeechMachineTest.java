package io.github.ythibos.edi.domain.speech;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class SpeechMachineTest {

    @Test
    void speaksFromTheGraphicsCardAtNormalPriorityAndFromTheProcessorAtTheLowest() {
        assertThat(SpeechMachine.usualOn(SpeechDevice.CUDA).priority()).isZero();
        assertThat(SpeechMachine.usualOn(SpeechDevice.CPU).priority()).isEqualTo(19);
    }

    @Test
    void dropsATextWhoseFirstAudioIsNotReadyInTenSecondsUnlessToldOtherwise() {
        assertThat(SpeechMachine.usualOn(SpeechDevice.CPU)).isEqualTo(new SpeechMachine(SpeechDevice.CPU, 4, 19, Duration.ofSeconds(10), SpeechPlayer.PULSE));
    }

    @Test
    void refusesSettingsSpeechCannotRunWith() {
        assertThatIllegalArgumentException().isThrownBy(() -> new SpeechMachine(SpeechDevice.CPU, 0, 19, Duration.ofSeconds(10), SpeechPlayer.PULSE))
                .withMessage("speech.threads holds 0, and speech needs at least one thread.");
        assertThatIllegalArgumentException().isThrownBy(() -> new SpeechMachine(SpeechDevice.CPU, 4, -5, Duration.ofSeconds(10), SpeechPlayer.PULSE))
                .withMessage("speech.priority holds -5, which is not a nice level from 0 to 19.");
        assertThatIllegalArgumentException().isThrownBy(() -> new SpeechMachine(SpeechDevice.CPU, 4, 20, Duration.ofSeconds(10), SpeechPlayer.PULSE))
                .withMessage("speech.priority holds 20, which is not a nice level from 0 to 19.");
        assertThatIllegalArgumentException().isThrownBy(() -> new SpeechMachine(SpeechDevice.CPU, 4, 19, Duration.ZERO, SpeechPlayer.PULSE))
                .withMessage("speech.staleAfter holds PT0S, and a text needs some time for its first audio.");
    }

    @Test
    void namesItsPlayersAsTheProfileWritesThem() {
        assertThat(SpeechPlayer.named("windows")).isEqualTo(SpeechPlayer.WINDOWS);
        assertThatIllegalArgumentException().isThrownBy(() -> SpeechPlayer.named("speakers"))
                .withMessage("speech.player holds \"speakers\", which is not a player speech plays through: pulse or windows.");
    }
}
