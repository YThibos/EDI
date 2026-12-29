package io.github.ythibos.edi.speech;

import io.github.ythibos.edi.speech.character.EffectCharacter;
import io.github.ythibos.edi.speech.character.LoudnessLevelling;
import io.github.ythibos.edi.speech.character.SpeechCharacter;
import io.github.ythibos.edi.speech.kokoro.KokoroEngine;
import io.github.ythibos.edi.speech.world.World;

public final class SettledSpeech {

    public static final Delivery DELIVERY = new Delivery("bf_emma", 0.9f, 1.7, -2.0, 1.5, EffectCharacter.ROOM);

    private static final double LOW_CUT_HZ = 60;
    private static final double ACTIVE_SPEECH_DB = -20;
    private static final double PEAK_CEILING_DB = -1;

    private SettledSpeech() {
    }

    public static SpeechEngine load(SpeechFiles files, SpeechLibraries libraries, SpeechDevice device, int threads) {
        return inCharacter(KokoroEngine.load(files, device, threads), World.load(libraries.world()));
    }

    public static SpeechEngine inCharacter(SpeechEngine engine, World world) {
        return new SpeechCharacter(engine, world, LOW_CUT_HZ, new LoudnessLevelling(ACTIVE_SPEECH_DB, PEAK_CEILING_DB));
    }
}
