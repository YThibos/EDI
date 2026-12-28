package io.github.ythibos.edi.speech.character;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.speech.InstalledSpeech;
import io.github.ythibos.edi.speech.ParityFixtures;
import io.github.ythibos.edi.speech.SettledSpeech;
import io.github.ythibos.edi.speech.SpeechEngine;
import io.github.ythibos.edi.speech.SpokenSentence;
import io.github.ythibos.edi.speech.world.World;

class SettledCharacterTest {

    private static final int SAMPLE_RATE = 24_000;
    private static final double TOLERANCE = 1e-7;

    @Test
    void shapesTheRecordedKokoroOutputAsTheResearchCodeDid() {
        double[] expected = ParityFixtures.inDoublePrecision(ParityFixtures.floats("levelled.f32"));

        try (SpeechEngine settled = SettledSpeech.inCharacter(new RecordedEngine(), World.load(InstalledSpeech.libraries().world()))) {
            SpokenSentence spoken = settled.speak("Yes, the build is green.");

            assertThat(spoken.sampleRate()).isEqualTo(SAMPLE_RATE);
            assertThat(spoken.samples()).hasSameSizeAs(expected).containsExactly(expected, within(TOLERANCE));
        }
    }

    private static final class RecordedEngine implements SpeechEngine {

        @Override
        public SpokenSentence speak(String sentence) {
            return new SpokenSentence(ParityFixtures.inDoublePrecision(ParityFixtures.floats("kokoro-created.f32")), SAMPLE_RATE);
        }

        @Override
        public void close() {
        }
    }
}
