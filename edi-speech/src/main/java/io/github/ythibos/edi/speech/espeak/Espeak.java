package io.github.ythibos.edi.speech.espeak;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import io.github.ythibos.edi.speech.NativeCall;
import io.github.ythibos.edi.speech.SpeechFailure;

final class Espeak {

    private static final String LIBRARY = "libespeak-ng.so.1";
    private static final String BRITISH_ENGLISH = "gmw/en";
    private static final int SYNCHRONOUS_OUTPUT = 2;
    private static final int UTF8_TEXT = 1;
    private static final int IPA_WITH_UNDERSCORES = '_' << 8 | 2;
    private static final Linker LINKER = Linker.nativeLinker();

    private final SymbolLookup library;
    private final MethodHandle textToPhonemes;

    private Espeak(SymbolLookup library) {
        this.library = library;
        this.textToPhonemes = function("espeak_TextToPhonemes", FunctionDescriptor.of(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT));
    }

    @SuppressWarnings("restricted") // espeak-ng is the installed C library of the speech files, loaded once for the program's life
    static Espeak load(Path directory) {
        Espeak espeak = new Espeak(SymbolLookup.libraryLookup(directory.resolve(LIBRARY), Arena.global()));
        espeak.initialise(directory);
        espeak.speakBritishEnglish();
        return espeak;
    }

    synchronized String phonemes(String text) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment cursor = arena.allocate(ADDRESS);
            cursor.set(ADDRESS, 0, arena.allocateFrom(text));
            List<String> clauses = new ArrayList<>();
            while (!MemorySegment.NULL.equals(cursor.get(ADDRESS, 0))) {
                String clause = nextClause(cursor);
                if (!clause.isEmpty()) {
                    clauses.add(clause);
                }
            }
            return String.join(" ", clauses);
        }
    }

    @SuppressWarnings("restricted") // each descriptor states the signature speak_lib.h declares for that function
    private MethodHandle function(String name, FunctionDescriptor descriptor) {
        MemorySegment address = library.find(name).orElseThrow(() -> new SpeechFailure("espeak-ng has no function " + name));
        return LINKER.downcallHandle(address, descriptor);
    }

    private void initialise(Path directory) {
        MethodHandle initialise = function("espeak_Initialize", FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT));
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment path = arena.allocateFrom(directory.toString());
            int sampleRate = NativeCall.made("espeak-ng could not start", () -> (int) initialise.invokeExact(SYNCHRONOUS_OUTPUT, 0, path, 0));
            if (sampleRate <= 0) {
                throw new SpeechFailure("espeak-ng found no data in " + directory);
            }
        }
    }

    private void speakBritishEnglish() {
        MethodHandle setVoice = function("espeak_SetVoiceByName", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment name = arena.allocateFrom(BRITISH_ENGLISH);
            int status = NativeCall.made("espeak-ng could not choose its voice", () -> (int) setVoice.invokeExact(name));
            if (status != 0) {
                throw new SpeechFailure("espeak-ng has no voice " + BRITISH_ENGLISH);
            }
        }
    }

    @SuppressWarnings("restricted") // espeak_TextToPhonemes returns a NUL-terminated string in its own buffer, read before the next call
    private String nextClause(MemorySegment cursor) {
        MemorySegment phonemes = NativeCall.made("espeak-ng could not phonemise",
                () -> (MemorySegment) textToPhonemes.invokeExact(cursor, UTF8_TEXT, IPA_WITH_UNDERSCORES));
        return MemorySegment.NULL.equals(phonemes) ? "" : phonemes.reinterpret(Long.MAX_VALUE).getString(0);
    }
}
