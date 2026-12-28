package io.github.ythibos.edi.speech.kokoro;

import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtLoggingLevel;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.OrtSession.SessionOptions;
import io.github.ythibos.edi.speech.SpeechDevice;
import io.github.ythibos.edi.speech.SpeechFailure;
import io.github.ythibos.edi.speech.SpeechFiles;

final class KokoroModel implements AutoCloseable {

    private static final String CONFIGURATION = "kokoro_config";
    private static final long PAD = 0;

    private final OrtEnvironment environment;
    private final OrtSession session;

    private KokoroModel(OrtEnvironment environment, OrtSession session) {
        this.environment = environment;
        this.session = session;
    }

    static KokoroModel load(SpeechFiles files, SpeechDevice device, int threads) {
        OrtEnvironment environment = OnnxRuntimeWithoutTelemetry.environment();
        try (SessionOptions options = optionsFor(device, threads, files)) {
            return new KokoroModel(environment, environment.createSession(files.kokoroModel().toString(), options));
        } catch (OrtException failure) {
            throw new SpeechFailure("cannot load the Kokoro model on the " + device, failure);
        }
    }

    PhonemeVocabulary vocabulary() {
        try {
            String configuration = session.getMetadata().getCustomMetadataValue(CONFIGURATION)
                    .orElseThrow(() -> new SpeechFailure("the Kokoro model carries no " + CONFIGURATION));
            return PhonemeVocabulary.fromConfiguration(configuration);
        } catch (OrtException failure) {
            throw new SpeechFailure("cannot read the Kokoro model's vocabulary", failure);
        }
    }

    ModelOutput spoken(long[] tokens, float[] style, float speed) {
        try (OnnxTensor ids = OnnxTensor.createTensor(environment, LongBuffer.wrap(padded(tokens)), new long[] {1, tokens.length + 2L});
             OnnxTensor voice = OnnxTensor.createTensor(environment, FloatBuffer.wrap(style), new long[] {1, style.length});
             OnnxTensor pace = OnnxTensor.createTensor(environment, FloatBuffer.wrap(new float[] {speed}), new long[] {1});
             OrtSession.Result result = session.run(Map.of("input_ids", ids, "style", voice, "speed", pace))) {
            return new ModelOutput(floats((OnnxTensor) result.get(0)), longs((OnnxTensor) result.get(1)));
        } catch (OrtException failure) {
            throw new SpeechFailure("the Kokoro model could not speak", failure);
        }
    }

    @Override
    public void close() {
        try {
            session.close();
        } catch (OrtException failure) {
            throw new SpeechFailure("cannot close the Kokoro model", failure);
        }
    }

    private static SessionOptions optionsFor(SpeechDevice device, int threads, SpeechFiles files) throws OrtException {
        SessionOptions options = new SessionOptions();
        options.setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR);
        options.setIntraOpNumThreads(threads);
        options.setInterOpNumThreads(1);
        if (device == SpeechDevice.CUDA) {
            CudaLibraries.load(files.cuda());
            options.addCUDA(0);
        }
        return options;
    }

    private static long[] padded(long[] tokens) {
        long[] padded = new long[tokens.length + 2];
        padded[0] = PAD;
        System.arraycopy(tokens, 0, padded, 1, tokens.length);
        padded[padded.length - 1] = PAD;
        return padded;
    }

    private static float[] floats(OnnxTensor tensor) {
        FloatBuffer buffer = tensor.getFloatBuffer();
        float[] values = new float[buffer.remaining()];
        buffer.get(values);
        return values;
    }

    private static long[] longs(OnnxTensor tensor) {
        LongBuffer buffer = tensor.getLongBuffer();
        long[] values = new long[buffer.remaining()];
        buffer.get(values);
        return values;
    }
}
