package io.github.ythibos.edi.speech.kokoro;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.speech.ParityFixtures;

class SpokenBatchesTest {

    @Test
    void trimsAndPausesTheRecordedModelOutputAsKokoroOnnxDoes() {
        SpokenBatches spoken = new SpokenBatches(KokoroEngine.SAMPLE_RATE);
        String phonemes = ParityFixtures.json("recorded-sentence.json").path("phonemes").asString();

        spoken.add(phonemes, recordedModelOutput(), 0.0);

        float[] created = spoken.joined(new PunctuationPauses(KokoroEngine.SAMPLE_RATE, KokoroEngine.SENTENCE_PAUSE, KokoroEngine.CLAUSE_PAUSE));
        assertThat(created).containsExactly(ParityFixtures.floats("kokoro-created.f32"));
    }

    private static ModelOutput recordedModelOutput() {
        return new ModelOutput(ParityFixtures.floats("model-waveform.f32"), ParityFixtures.longs("model-durations.i64"));
    }
}
