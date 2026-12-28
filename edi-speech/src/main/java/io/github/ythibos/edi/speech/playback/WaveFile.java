package io.github.ythibos.edi.speech.playback;

import static java.nio.charset.StandardCharsets.US_ASCII;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class WaveFile {

    private static final int HEADER = 44;

    private WaveFile() {
    }

    static byte[] of(double[] samples, int sampleRate) {
        byte[] pcm = Pcm16.littleEndian(samples);
        ByteBuffer wave = ByteBuffer.allocate(HEADER + pcm.length).order(ByteOrder.LITTLE_ENDIAN);
        writeHeader(wave, pcm.length, sampleRate);
        return wave.put(pcm).array();
    }

    private static void writeHeader(ByteBuffer wave, int dataBytes, int sampleRate) {
        wave.put("RIFF".getBytes(US_ASCII)).putInt(HEADER - 8 + dataBytes)
                .put("WAVEfmt ".getBytes(US_ASCII)).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(sampleRate).putInt(sampleRate * Pcm16.BYTES_PER_SAMPLE)
                .putShort((short) Pcm16.BYTES_PER_SAMPLE).putShort((short) 16)
                .put("data".getBytes(US_ASCII)).putInt(dataBytes);
    }
}
