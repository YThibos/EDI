package io.github.ythibos.edi.speech.character;

public record EffectCharacter(double flanger, double comb, double ringModulation, double room) {

    public static final EffectCharacter ROOM = new EffectCharacter(1.6, 0.5, 0.5, 1.6);
}
