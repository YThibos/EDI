package io.github.ythibos.edi.speech.kokoro;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.speech.Delivery;
import io.github.ythibos.edi.speech.InstalledSpeech;
import io.github.ythibos.edi.speech.NeedsGraphicsCard;
import io.github.ythibos.edi.speech.NeedsSpeechFiles;
import io.github.ythibos.edi.speech.ParityFixtures;
import io.github.ythibos.edi.speech.SettledSpeech;
import io.github.ythibos.edi.speech.SpeechDevice;
import io.github.ythibos.edi.speech.SpokenSentence;

class KokoroEngineTest {

    private static final String RECORDED = "Yes, the build is green.";
    private static final double LENGTH_SPREAD = 0.05;

    @Test
    @NeedsSpeechFiles
    void speaksTheRecordedSentenceOnTheProcessorAsLongAsKokoroOnnxDid() {
        assertSpokenAsLongAsTheRecording(SpeechDevice.CPU);
    }

    @Test
    @NeedsGraphicsCard
    void speaksTheRecordedSentenceOnTheGraphicsCardAsLongAsKokoroOnnxDid() {
        assertSpokenAsLongAsTheRecording(SpeechDevice.CUDA);
    }

    @Test
    @NeedsSpeechFiles
    void speaksInTheVoiceAndAtTheSpeedOfTheDeliveryItIsGiven() {
        Delivery settled = SettledSpeech.DELIVERY;
        Delivery anotherVoice = new Delivery("bf_lily", settled.speed(), settled.melody(), settled.pitch(), settled.effect(), settled.character());
        Delivery faster = new Delivery(settled.voice(), 1.5f, settled.melody(), settled.pitch(), settled.effect(), settled.character());

        try (KokoroEngine kokoro = KokoroEngine.load(InstalledSpeech.files(), SpeechDevice.CPU, 4)) {
            double[] inTheSettledVoice = kokoro.speak(RECORDED, settled).samples();
            double[] inAnotherVoice = kokoro.speak(RECORDED, anotherVoice).samples();
            double[] spokenFaster = kokoro.speak(RECORDED, faster).samples();

            assertThat(inAnotherVoice).isNotEqualTo(inTheSettledVoice);
            assertThat(spokenFaster.length).isLessThan((int) (inTheSettledVoice.length * 0.8));
        }
    }

    private static void assertSpokenAsLongAsTheRecording(SpeechDevice device) {
        int recorded = ParityFixtures.floats("kokoro-created.f32").length;

        try (KokoroEngine kokoro = KokoroEngine.load(InstalledSpeech.files(), device, 4)) {
            SpokenSentence spoken = kokoro.speak(RECORDED, SettledSpeech.DELIVERY);

            assertThat(spoken.sampleRate()).isEqualTo(KokoroEngine.SAMPLE_RATE);
            assertThat(spoken.samples().length).isBetween((int) (recorded * (1 - LENGTH_SPREAD)), (int) (recorded * (1 + LENGTH_SPREAD)));
        }
    }
}
