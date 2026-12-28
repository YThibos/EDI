package io.github.ythibos.edi.speech;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class ParityFixtures {

    private ParityFixtures() {
    }

    public static float[] floats(String name) {
        ByteBuffer bytes = ByteBuffer.wrap(bytes(name)).order(ByteOrder.LITTLE_ENDIAN);
        float[] values = new float[bytes.remaining() / Float.BYTES];
        bytes.asFloatBuffer().get(values);
        return values;
    }

    public static long[] longs(String name) {
        ByteBuffer bytes = ByteBuffer.wrap(bytes(name)).order(ByteOrder.LITTLE_ENDIAN);
        long[] values = new long[bytes.remaining() / Long.BYTES];
        bytes.asLongBuffer().get(values);
        return values;
    }

    public static JsonNode json(String name) {
        return JsonMapper.shared().readTree(bytes(name));
    }

    public static double[] inDoublePrecision(float[] values) {
        double[] precise = new double[values.length];
        for (int at = 0; at < values.length; at++) {
            precise[at] = values[at];
        }
        return precise;
    }

    private static byte[] bytes(String name) {
        try (InputStream fixture = ParityFixtures.class.getResourceAsStream("/parity/" + name)) {
            if (fixture == null) {
                throw new IllegalStateException("no parity fixture " + name);
            }
            return fixture.readAllBytes();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
