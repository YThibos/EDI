package io.github.ythibos.edi.speech.kokoro;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtLoggingLevel;
import io.github.ythibos.edi.speech.NativeCall;
import io.github.ythibos.edi.speech.SpeechFailure;

final class OnnxRuntimeWithoutTelemetry {

    private static final String TELEMETRY_SWITCH = "ORT_DISABLE_TELEMETRY";

    private OnnxRuntimeWithoutTelemetry() {
    }

    static synchronized OrtEnvironment environment() {
        switchTelemetryOff();
        return OrtEnvironment.getEnvironment(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR);
    }

    @SuppressWarnings("restricted") // setenv takes two NUL-terminated strings, which the confined arena allocates and keeps alive for the call
    private static void switchTelemetryOff() {
        Linker linker = Linker.nativeLinker();
        MemorySegment address = linker.defaultLookup().find("setenv").orElseThrow(() -> new SpeechFailure("the C library has no setenv"));
        MethodHandle setenv = linker.downcallHandle(address, FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT));
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment name = arena.allocateFrom(TELEMETRY_SWITCH);
            MemorySegment value = arena.allocateFrom("1");
            int status = NativeCall.made("cannot switch ONNX Runtime's telemetry off", () -> (int) setenv.invokeExact(name, value, 1));
            if (status != 0) {
                throw new SpeechFailure("cannot switch ONNX Runtime's telemetry off");
            }
        }
    }
}
