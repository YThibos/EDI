package io.github.ythibos.edi.web.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.speech.SpeechReadiness;
import io.github.ythibos.edi.domain.speech.SpeechDevice;
import io.github.ythibos.edi.domain.speech.SpeechPart;
import io.github.ythibos.edi.domain.speech.SpeechPartState;

class SpeechReadinessTextTest {

    private static final Path FILES = Path.of("/home/alice/.edi/speech");
    private static final SpeechPartState KOKORO_READY = SpeechPartState.checked(SpeechPart.KOKORO, List.of(), List.of());
    private static final SpeechPartState ESPEAK_NG_READY = SpeechPartState.checked(SpeechPart.ESPEAK_NG, List.of(), List.of());

    private final SpeechReadinessText text = new SpeechReadinessText();

    @Test
    void saysSpeechHasEverythingItNeedsWhenEveryPartAndTheClientAreInPlace() {
        assertThat(text.text(new SpeechReadiness(FILES, SpeechDevice.CPU, List.of(KOKORO_READY, ESPEAK_NG_READY), true))).isEqualTo("""
                Speech files in /home/alice/.edi/speech, for device cpu:
                  Kokoro model and voices: ready.
                  espeak-ng library and data: ready.
                PulseAudio client pacat: installed.
                Speech has everything it needs.
                """);
    }

    @Test
    void namesEachDamagedAndMissingFileAndWhatInstallsThem() {
        SpeechPartState damaged = SpeechPartState.checked(SpeechPart.NVIDIA_LIBRARIES, List.of("cuda/libcurand.so.10"),
                List.of("cuda/libcudnn.so.9", "cuda/libcublas.so.13"));

        assertThat(text.text(new SpeechReadiness(FILES, SpeechDevice.CUDA, List.of(KOKORO_READY, SpeechPartState.notInstalled(SpeechPart.ESPEAK_NG), damaged),
                true))).isEqualTo("""
                Speech files in /home/alice/.edi/speech, for device cuda:
                  Kokoro model and voices: ready.
                  espeak-ng library and data: not installed.
                  NVIDIA libraries for the graphics card: damaged cuda/libcudnn.so.9, cuda/libcublas.so.13; missing cuda/libcurand.so.10.
                PulseAudio client pacat: installed.
                ops/speech/install.sh installs what is not installed, missing or damaged; for a machine without the network, ops/speech/bundle.sh gathers a bundle on another and ops/speech/install.sh --bundle installs from it.
                Speech is not ready yet.
                """);
    }

    @Test
    void namesThePackageOfAMissingClientWithoutTheInstallOfFilesThatAreReady() {
        assertThat(text.text(new SpeechReadiness(FILES, SpeechDevice.CPU, List.of(KOKORO_READY, ESPEAK_NG_READY), false))).isEqualTo("""
                Speech files in /home/alice/.edi/speech, for device cpu:
                  Kokoro model and voices: ready.
                  espeak-ng library and data: ready.
                PulseAudio client pacat: missing; install it yourself with sudo apt install pulseaudio-utils.
                Speech is not ready yet.
                """);
    }
}
