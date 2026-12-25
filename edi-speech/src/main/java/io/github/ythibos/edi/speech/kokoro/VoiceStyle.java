package io.github.ythibos.edi.speech.kokoro;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.ythibos.edi.speech.SpeechFailure;

final class VoiceStyle {

    private static final int ROWS = 510;
    private static final int WIDTH = 256;
    private static final String FLOATS = "'descr': '<f4'";
    private static final String SHAPE = "'shape': (" + ROWS + ", 1, " + WIDTH + ")";

    private final float[][] rows;

    private VoiceStyle(float[][] rows) {
        this.rows = rows;
    }

    static VoiceStyle read(Path voices, String name) {
        try (ZipFile archive = new ZipFile(voices.toFile())) {
            ZipEntry entry = archive.getEntry(name + ".npy");
            if (entry == null) {
                throw new SpeechFailure("Kokoro has no voice " + name);
            }
            try (InputStream array = archive.getInputStream(entry)) {
                return new VoiceStyle(rowsOf(array.readAllBytes(), name));
            }
        } catch (IOException failure) {
            throw new SpeechFailure("cannot read the Kokoro voices in " + voices, failure);
        }
    }

    float[] forTokens(int count) {
        return rows[Math.min(count, rows.length) - 1].clone();
    }

    private static float[][] rowsOf(byte[] array, String name) {
        ByteBuffer buffer = ByteBuffer.wrap(array).order(ByteOrder.LITTLE_ENDIAN);
        int headerLength = Short.toUnsignedInt(buffer.getShort(8));
        String header = new String(array, 10, headerLength, StandardCharsets.ISO_8859_1);
        if (!header.contains(FLOATS) || !header.contains(SHAPE)) {
            throw new SpeechFailure("the Kokoro voice " + name + " is not " + ROWS + " rows of " + WIDTH + " floats: " + header.strip());
        }
        buffer.position(10 + headerLength);
        float[][] rows = new float[ROWS][WIDTH];
        for (float[] row : rows) {
            buffer.asFloatBuffer().get(row);
            buffer.position(buffer.position() + WIDTH * Float.BYTES);
        }
        return rows;
    }
}
