package io.github.ythibos.edi.speech;

import static java.nio.charset.StandardCharsets.US_ASCII;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

final class WaveFile {

    private static final int HEADER = 44;
    private static final int BYTES_PER_SAMPLE = 2;

    private WaveFile() {
    }

    static void write(Path file, double[] samples, int sampleRate) throws IOException {
        ByteBuffer wave = ByteBuffer.allocate(HEADER + samples.length * BYTES_PER_SAMPLE).order(ByteOrder.LITTLE_ENDIAN);
        writeHeader(wave, samples.length * BYTES_PER_SAMPLE, sampleRate);
        for (double sample : samples) {
            wave.putShort(pcm(sample));
        }
        Files.write(file, wave.array());
    }

    private static void writeHeader(ByteBuffer wave, int dataBytes, int sampleRate) {
        wave.put("RIFF".getBytes(US_ASCII)).putInt(HEADER - 8 + dataBytes)
                .put("WAVEfmt ".getBytes(US_ASCII)).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(sampleRate).putInt(sampleRate * BYTES_PER_SAMPLE)
                .putShort((short) BYTES_PER_SAMPLE).putShort((short) 16)
                .put("data".getBytes(US_ASCII)).putInt(dataBytes);
    }

    private static short pcm(double sample) {
        return (short) Math.rint(Math.clamp(sample, -1.0, 1.0) * Short.MAX_VALUE);
    }
}
