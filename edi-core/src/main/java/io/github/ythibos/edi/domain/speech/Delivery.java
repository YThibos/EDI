package io.github.ythibos.edi.domain.speech;

import java.util.Objects;

public record Delivery(SpeechVoice voice, double speed, double melody, double pitch, double effect, EffectCharacter character, LongestSpoken longest) {

    public static final SpeechRange SPEED = new SpeechRange("speed", 0.5, 2);
    public static final SpeechRange MELODY = new SpeechRange("melody", 0, 3);
    public static final SpeechRange PITCH = new SpeechRange("pitch in semitones", -6, 6);
    public static final SpeechRange EFFECT = new SpeechRange("effect strength", 0, 2);
    public static final SpeechRange LONGEST_SPOKEN = new SpeechRange("longest spoken length", 100, 10_000);
    public static final Delivery SETTLED = new Delivery(SpeechVoice.BF_EMMA, 0.9, 1.7, -2, 1.5, EffectCharacter.ROOM, LongestSpoken.BY_DEFAULT);

    public Delivery {
        Objects.requireNonNull(voice, "A delivery has a voice.");
        Objects.requireNonNull(character, "A delivery has an effect character.");
        Objects.requireNonNull(longest, "A delivery has a longest spoken length.");
        SPEED.within(speed);
        MELODY.within(melody);
        PITCH.within(pitch);
        EFFECT.within(effect);
        LONGEST_SPOKEN.within(longest.characters());
    }

    public Delivery changed(SpeechSetting setting, String value) {
        return switch (setting) {
            case VOICE -> new Delivery(SpeechVoice.named(value), speed, melody, pitch, effect, character, longest);
            case SPEED -> new Delivery(voice, SPEED.parsed(value), melody, pitch, effect, character, longest);
            case MELODY -> new Delivery(voice, speed, MELODY.parsed(value), pitch, effect, character, longest);
            case PITCH -> new Delivery(voice, speed, melody, PITCH.parsed(value), effect, character, longest);
            case EFFECT -> new Delivery(voice, speed, melody, pitch, EFFECT.parsed(value), character, longest);
            case CHARACTER -> new Delivery(voice, speed, melody, pitch, effect, EffectCharacter.named(value), longest);
            case LONGEST_SPOKEN -> new Delivery(voice, speed, melody, pitch, effect, character, new LongestSpoken(LONGEST_SPOKEN.parsedWhole(value)));
        };
    }
}
