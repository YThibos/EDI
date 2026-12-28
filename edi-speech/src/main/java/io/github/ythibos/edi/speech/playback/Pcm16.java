package io.github.ythibos.edi.speech.playback;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class Pcm16 {

    static final int BYTES_PER_SAMPLE = 2;

    private Pcm16() {
    }

    static byte[] littleEndian(double[] samples) {
        ByteBuffer pcm = ByteBuffer.allocate(samples.length * BYTES_PER_SAMPLE).order(ByteOrder.LITTLE_ENDIAN);
        for (double sample : samples) {
            pcm.putShort(sampleOf(sample));
        }
        return pcm.array();
    }

    private static short sampleOf(double sample) {
        return (short) Math.rint(Math.clamp(sample, -1.0, 1.0) * Short.MAX_VALUE);
    }
}
