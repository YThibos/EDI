package io.github.ythibos.edi.speech;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.speech.playback.SpeechPlayer;

class ProgramSettingsTest {

    @Test
    void readsEverySettingTheCoreGives() {
        ProgramSettings settings = ProgramSettings.parsed(new String[] {"--home", "/srv/edi", "--device", "cuda", "--threads", "2",
            "--stale-after", "PT10S", "--player", "windows", "--libraries", "/opt/speech/lib"});

        assertThat(settings).isEqualTo(new ProgramSettings(Path.of("/srv/edi"), SpeechDevice.CUDA, 2, Duration.ofSeconds(10), SpeechPlayer.WINDOWS,
                Optional.of(Path.of("/opt/speech/lib"))));
        assertThat(settings.socket()).isEqualTo(Path.of("/srv/edi/state/speech.socket"));
    }

    @Test
    void takesTheLibrariesBesideTheProgramUnlessNamed() {
        ProgramSettings settings = ProgramSettings.parsed(new String[] {"--home", "/srv/edi", "--device", "cpu", "--threads", "4",
            "--stale-after", "PT10S", "--player", "pulse"});

        assertThat(settings.libraries()).isEmpty();
        assertThat(settings.player()).isEqualTo(SpeechPlayer.PULSE);
    }

    @Test
    void refusesAMissingSetting() {
        assertThatIllegalArgumentException().isThrownBy(() -> ProgramSettings.parsed(new String[] {"--home", "/srv/edi", "--device", "cpu"}))
                .withMessage(ProgramSettings.USAGE);
    }

    @Test
    void refusesAnUnknownOptionOrAMissingValue() {
        assertThatIllegalArgumentException().isThrownBy(() -> ProgramSettings.parsed(new String[] {"--home", "/srv/edi", "--device", "cpu",
            "--threads", "4", "--stale-after", "PT10S", "--player", "pulse", "--to"}));
        assertThatIllegalArgumentException().isThrownBy(() -> ProgramSettings.parsed(new String[] {"--home", "/srv/edi", "--device", "cpu",
            "--threads", "4", "--stale-after", "PT10S", "--player", "pulse", "--to", "spoken.wav"}));
    }

    @Test
    void refusesNoThreadsANonPositiveLimitAndAnUnknownPlayer() {
        assertThatIllegalArgumentException().isThrownBy(() -> ProgramSettings.parsed(new String[] {"--home", "/srv/edi", "--device", "cpu",
            "--threads", "0", "--stale-after", "PT10S", "--player", "pulse"}));
        assertThatIllegalArgumentException().isThrownBy(() -> ProgramSettings.parsed(new String[] {"--home", "/srv/edi", "--device", "cpu",
            "--threads", "4", "--stale-after", "PT0S", "--player", "pulse"}));
        assertThatIllegalArgumentException().isThrownBy(() -> ProgramSettings.parsed(new String[] {"--home", "/srv/edi", "--device", "cpu",
            "--threads", "4", "--stale-after", "PT10S", "--player", "speakers"}));
    }
}
