package io.github.ythibos.edi.speech;

import io.github.ythibos.edi.speech.character.EffectChain;
import io.github.ythibos.edi.speech.character.EffectCharacter;
import io.github.ythibos.edi.speech.character.LoudnessLevelling;
import io.github.ythibos.edi.speech.character.Melody;
import io.github.ythibos.edi.speech.character.PitchAndMelody;
import io.github.ythibos.edi.speech.character.SpeechCharacter;
import io.github.ythibos.edi.speech.kokoro.KokoroEngine;
import io.github.ythibos.edi.speech.world.World;

public final class SettledSpeech {

    private static final String VOICE = "bf_emma";
    private static final float SPEED = 0.9f;
    private static final Melody MELODY = new Melody(1.7, -1.0, 0.9);
    private static final double SEMITONES_DOWN = 2.0;
    private static final double EFFECT_STRENGTH = 1.5;
    private static final double LOW_CUT_HZ = 60;
    private static final double ACTIVE_SPEECH_DB = -20;
    private static final double PEAK_CEILING_DB = -1;

    private SettledSpeech() {
    }

    public static SpeechEngine load(SpeechFiles files, SpeechLibraries libraries, SpeechDevice device, int threads) {
        return inCharacter(KokoroEngine.load(files, device, threads, VOICE, SPEED), World.load(libraries.world()));
    }

    public static SpeechEngine inCharacter(SpeechEngine engine, World world) {
        return new SpeechCharacter(engine,
                new PitchAndMelody(world, MELODY, SEMITONES_DOWN),
                new EffectChain(EFFECT_STRENGTH, LOW_CUT_HZ, EffectCharacter.ROOM),
                new LoudnessLevelling(ACTIVE_SPEECH_DB, PEAK_CEILING_DB));
    }
}
