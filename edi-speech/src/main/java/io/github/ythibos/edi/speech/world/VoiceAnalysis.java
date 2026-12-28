package io.github.ythibos.edi.speech.world;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

public final class VoiceAnalysis implements AutoCloseable {

    private final Arena arena;
    private final double[] pitch;
    private final MemorySegment spectralEnvelope;
    private final MemorySegment aperiodicity;
    private final int fftSize;
    private final int sampleRate;

    VoiceAnalysis(Arena arena, double[] pitch, MemorySegment spectralEnvelope, MemorySegment aperiodicity, int fftSize, int sampleRate) {
        this.arena = arena;
        this.pitch = pitch;
        this.spectralEnvelope = spectralEnvelope;
        this.aperiodicity = aperiodicity;
        this.fftSize = fftSize;
        this.sampleRate = sampleRate;
    }

    public double[] pitch() {
        return pitch.clone();
    }

    MemorySegment spectralEnvelope() {
        return spectralEnvelope;
    }

    MemorySegment aperiodicity() {
        return aperiodicity;
    }

    int fftSize() {
        return fftSize;
    }

    int sampleRate() {
        return sampleRate;
    }

    Arena arena() {
        return arena;
    }

    @Override
    public void close() {
        arena.close();
    }
}
