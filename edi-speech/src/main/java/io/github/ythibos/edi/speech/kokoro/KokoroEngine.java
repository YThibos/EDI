package io.github.ythibos.edi.speech.kokoro;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.ythibos.edi.speech.Delivery;
import io.github.ythibos.edi.speech.PythonText;
import io.github.ythibos.edi.speech.SpeechDevice;
import io.github.ythibos.edi.speech.SpeechEngine;
import io.github.ythibos.edi.speech.SpeechFailure;
import io.github.ythibos.edi.speech.SpeechFiles;
import io.github.ythibos.edi.speech.SpokenSentence;
import io.github.ythibos.edi.speech.espeak.EspeakPhonemiser;

public final class KokoroEngine implements SpeechEngine {

    static final int SAMPLE_RATE = 24_000;
    static final double SENTENCE_PAUSE = 0.25;
    static final double CLAUSE_PAUSE = 0.1;

    private final EspeakPhonemiser phonemiser;
    private final KokoroModel model;
    private final PhonemeVocabulary vocabulary;
    private final Path voiceFile;
    private final Map<String, VoiceStyle> voices = new HashMap<>();

    private KokoroEngine(EspeakPhonemiser phonemiser, KokoroModel model, Path voiceFile) {
        this.phonemiser = phonemiser;
        this.model = model;
        this.vocabulary = model.vocabulary();
        this.voiceFile = voiceFile;
    }

    public static KokoroEngine load(SpeechFiles files, SpeechDevice device, int threads) {
        EspeakPhonemiser phonemiser = EspeakPhonemiser.load(files.espeak());
        return new KokoroEngine(phonemiser, KokoroModel.load(files, device, threads), files.kokoroVoices());
    }

    @Override
    public synchronized SpokenSentence speak(String sentence, Delivery delivery) {
        List<PhonemeBatch> batches = PhonemeBatches.of(phonemesOf(sentence), SENTENCE_PAUSE, CLAUSE_PAUSE);
        if (batches.isEmpty()) {
            throw new SpeechFailure("nothing to speak in " + sentence);
        }
        VoiceStyle voice = voiceNamed(delivery.voice());
        SpokenBatches spoken = new SpokenBatches(SAMPLE_RATE);
        batches.forEach(batch -> spoken.add(batch.phonemes(), modelOutputFor(batch, voice, delivery.speed()), batch.pauseAfter()));
        return new SpokenSentence(inDoublePrecision(spoken.joined(new PunctuationPauses(SAMPLE_RATE, SENTENCE_PAUSE, CLAUSE_PAUSE))), SAMPLE_RATE);
    }

    @Override
    public void close() {
        model.close();
    }

    String phonemesOf(String sentence) {
        String known = PythonText.strip(vocabulary.known(phonemiser.phonemes(sentence)));
        return String.join(" ", PythonText.split(known));
    }

    List<long[]> tokensOf(String sentence) {
        return PhonemeBatches.of(phonemesOf(sentence), SENTENCE_PAUSE, CLAUSE_PAUSE).stream().map(batch -> vocabulary.tokens(batch.phonemes())).toList();
    }

    private VoiceStyle voiceNamed(String name) {
        return voices.computeIfAbsent(name, unread -> VoiceStyle.read(voiceFile, unread));
    }

    private ModelOutput modelOutputFor(PhonemeBatch batch, VoiceStyle voice, float speed) {
        long[] tokens = vocabulary.tokens(batch.phonemes());
        if (tokens.length == 0) {
            throw new SpeechFailure("no phoneme of " + batch.phonemes() + " is in Kokoro's vocabulary");
        }
        return model.spoken(tokens, voice.forTokens(tokens.length), speed);
    }

    private static double[] inDoublePrecision(float[] audio) {
        double[] samples = new double[audio.length];
        for (int at = 0; at < audio.length; at++) {
            samples[at] = audio[at];
        }
        return samples;
    }
}
