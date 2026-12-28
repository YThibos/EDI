package io.github.ythibos.edi.speech.world;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

import io.github.ythibos.edi.speech.NativeCall;
import io.github.ythibos.edi.speech.SpeechFailure;

public final class World {

    private static final double FRAME_PERIOD_MS = 5.0;
    private static final Linker LINKER = Linker.nativeLinker();
    private static final StructLayout DIO_OPTION = MemoryLayout.structLayout(
            JAVA_DOUBLE, JAVA_DOUBLE, JAVA_DOUBLE, JAVA_DOUBLE, JAVA_INT, MemoryLayout.paddingLayout(4), JAVA_DOUBLE);
    private static final StructLayout CHEAPTRICK_OPTION = MemoryLayout.structLayout(
            JAVA_DOUBLE.withName("q1"), JAVA_DOUBLE.withName("f0_floor"), JAVA_INT.withName("fft_size"), MemoryLayout.paddingLayout(4));
    private static final StructLayout D4C_OPTION = MemoryLayout.structLayout(JAVA_DOUBLE);
    private static final long FFT_SIZE_OFFSET = CHEAPTRICK_OPTION.byteOffset(MemoryLayout.PathElement.groupElement("fft_size"));

    private final SymbolLookup library;
    private final MethodHandle initialiseDio;
    private final MethodHandle framesForDio;
    private final MethodHandle dio;
    private final MethodHandle stoneMask;
    private final MethodHandle initialiseCheapTrick;
    private final MethodHandle cheapTrick;
    private final MethodHandle initialiseD4c;
    private final MethodHandle d4c;
    private final MethodHandle synthesis;

    private World(SymbolLookup library) {
        this.library = library;
        this.initialiseDio = function("InitializeDioOption", FunctionDescriptor.ofVoid(ADDRESS));
        this.framesForDio = function("GetSamplesForDIO", FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_INT, JAVA_DOUBLE));
        this.dio = function("Dio", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, ADDRESS));
        this.stoneMask = function("StoneMask", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, ADDRESS));
        this.initialiseCheapTrick = function("InitializeCheapTrickOption", FunctionDescriptor.ofVoid(JAVA_INT, ADDRESS));
        this.cheapTrick = function("CheapTrick", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS));
        this.initialiseD4c = function("InitializeD4COption", FunctionDescriptor.ofVoid(ADDRESS));
        this.d4c = function("D4C", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS));
        this.synthesis = function("Synthesis", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, JAVA_DOUBLE, JAVA_INT, JAVA_INT, ADDRESS));
    }

    @SuppressWarnings("restricted") // WORLD is the C library the build compiles from its vendored source, loaded once for the program's life
    public static World load(Path library) {
        return new World(SymbolLookup.libraryLookup(library, Arena.global()));
    }

    public VoiceAnalysis analysed(double[] voice, int sampleRate) {
        Arena arena = Arena.ofConfined();
        try {
            return analysedIn(arena, voice, sampleRate);
        } catch (RuntimeException failure) {
            arena.close();
            throw failure;
        }
    }

    public double[] synthesised(VoiceAnalysis analysis, double[] pitch) {
        MemorySegment contour = analysis.arena().allocateFrom(JAVA_DOUBLE, pitch);
        int length = (int) (pitch.length * FRAME_PERIOD_MS * analysis.sampleRate() / 1000);
        MemorySegment voice = analysis.arena().allocate(JAVA_DOUBLE, length);
        NativeCall.performed("WORLD could not synthesise the voice", () -> {
            synthesis.invokeExact(contour, pitch.length, analysis.spectralEnvelope(), analysis.aperiodicity(), analysis.fftSize(),
                    FRAME_PERIOD_MS, analysis.sampleRate(), length, voice);
        });
        return voice.toArray(JAVA_DOUBLE);
    }

    @SuppressWarnings("restricted") // each descriptor states the signature declared in WORLD's own header for that function
    private MethodHandle function(String name, FunctionDescriptor descriptor) {
        MemorySegment address = library.find(name).orElseThrow(() -> new SpeechFailure("WORLD has no function " + name));
        return LINKER.downcallHandle(address, descriptor);
    }

    private VoiceAnalysis analysedIn(Arena arena, double[] voice, int sampleRate) {
        MemorySegment samples = arena.allocateFrom(JAVA_DOUBLE, voice);
        int frames = framesFor(voice.length, sampleRate);
        MemorySegment times = arena.allocate(JAVA_DOUBLE, frames);
        MemorySegment pitch = refinedPitch(samples, voice.length, sampleRate, times, frames, arena);
        MemorySegment cheapTrickOption = cheapTrickOption(sampleRate, arena);
        int fftSize = cheapTrickOption.get(JAVA_INT, FFT_SIZE_OFFSET);
        MemorySegment envelope = frameRows(frames, fftSize, arena);
        MemorySegment aperiodicity = frameRows(frames, fftSize, arena);
        NativeCall.performed("WORLD could not estimate the spectral envelope", () -> {
            cheapTrick.invokeExact(samples, voice.length, sampleRate, times, pitch, frames, cheapTrickOption, envelope);
        });
        MemorySegment d4cOption = d4cOption(arena);
        NativeCall.performed("WORLD could not estimate the aperiodicity", () -> {
            d4c.invokeExact(samples, voice.length, sampleRate, times, pitch, frames, fftSize, d4cOption, aperiodicity);
        });
        return new VoiceAnalysis(arena, pitch.toArray(JAVA_DOUBLE), envelope, aperiodicity, fftSize, sampleRate);
    }

    private int framesFor(int length, int sampleRate) {
        return NativeCall.made("WORLD could not count the frames", () -> (int) framesForDio.invokeExact(sampleRate, length, FRAME_PERIOD_MS));
    }

    private MemorySegment refinedPitch(MemorySegment samples, int length, int sampleRate, MemorySegment times, int frames, Arena arena) {
        MemorySegment option = arena.allocate(DIO_OPTION);
        MemorySegment rough = arena.allocate(JAVA_DOUBLE, frames);
        MemorySegment refined = arena.allocate(JAVA_DOUBLE, frames);
        NativeCall.performed("WORLD could not start DIO", () -> {
            initialiseDio.invokeExact(option);
        });
        NativeCall.performed("WORLD could not estimate the pitch", () -> {
            dio.invokeExact(samples, length, sampleRate, option, times, rough);
        });
        NativeCall.performed("WORLD could not refine the pitch", () -> {
            stoneMask.invokeExact(samples, length, sampleRate, times, rough, frames, refined);
        });
        return refined;
    }

    private MemorySegment cheapTrickOption(int sampleRate, Arena arena) {
        MemorySegment option = arena.allocate(CHEAPTRICK_OPTION);
        NativeCall.performed("WORLD could not start CheapTrick", () -> {
            initialiseCheapTrick.invokeExact(sampleRate, option);
        });
        return option;
    }

    private static MemorySegment frameRows(int frames, int fftSize, Arena arena) {
        MemorySegment rows = arena.allocate(ADDRESS, frames);
        for (int frame = 0; frame < frames; frame++) {
            rows.setAtIndex(ADDRESS, frame, arena.allocate(JAVA_DOUBLE, fftSize / 2 + 1));
        }
        return rows;
    }

    private MemorySegment d4cOption(Arena arena) {
        MemorySegment option = arena.allocate(D4C_OPTION);
        NativeCall.performed("WORLD could not start D4C", () -> {
            initialiseD4c.invokeExact(option);
        });
        return option;
    }
}
